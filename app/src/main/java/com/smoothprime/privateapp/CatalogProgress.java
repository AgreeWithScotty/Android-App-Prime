package com.smoothprime.privateapp;

import android.content.Context;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Visible-card read-ahead, isolated by confirmed account/profile and catalog visit. */
final class CatalogProgress {
    private record Entry(String scope,WatchState value) {}
    private final PrimeApi api;
    private final Context context;
    private final Runnable changed;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Entry> cache=new HashMap<>();
    private final Set<String> pending=new HashSet<>();
    private final Set<Diagnostics.Operation> operations=new HashSet<>();
    private long generation;
    private String boundScope="";
    private boolean closed;
    CatalogProgress(Context context,PrimeApi api,Runnable changed){this.context=context.getApplicationContext();this.api=api;this.changed=changed;}
    private static String key(ProviderDocuments.Title title){return title.id()+"\n"+title.detail();}
    synchronized WatchState state(ProviderDocuments.Title title){
        String scope=api.profiles.confirmedScope();if(!api.hasVerifiedAccount()||scope.isEmpty()||!scope.equals(boundScope))return WatchState.UNKNOWN;
        Entry entry=cache.get(key(title));return entry!=null&&entry.scope().equals(scope)?entry.value():title.watch();
    }
    synchronized void focus(List<ProviderDocuments.Title> titles,int selected,boolean signedIn){
        if(closed||!signedIn||!api.hasVerifiedAccount())return;
        String current=api.profiles.confirmedScope();if(!boundScope.isEmpty()&&!boundScope.equals(current))clear("profile_changed");boundScope=current;
        // One bounded window prevents scrolling from building an unbounded request queue.
        for(int i=selected;i<Math.min(titles.size(),selected+5);i++){
            ProviderDocuments.Title title=titles.get(i);if(Arrays.asList("genre","service","live").contains(title.type()))continue;
            String key=key(title),scope=api.profiles.confirmedScope();Entry entry=cache.get(key);
            if(pending.contains(key)||entry!=null&&entry.scope().equals(scope)||pending.size()>=5)continue;
            pending.add(key);long expected=generation;Diagnostics.Operation op=new Diagnostics.Operation("catalog_watch_state");operations.add(op);
            worker.submit(()->read(title,key,expected,op));
        }
    }
    private void check(long expected,String scope,Diagnostics.Operation op)throws IOException{
        op.check();synchronized(this){if(closed||expected!=generation||!api.hasVerifiedAccount()||!scope.equals(api.profiles.confirmedScope()))throw new InterruptedIOException("Catalog progress profile or visit changed");}
    }
    private void read(ProviderDocuments.Title title,String key,long expected,Diagnostics.Operation op){
        long began=SystemClock.elapsedRealtime();String attempt=UUID.randomUUID().toString();
        try{
            op.check();String scope=api.profiles.ensure(op).scope();check(expected,scope,op);
            if(scope.isEmpty()||!PrimeApi.website(title.detail())||!title.id().equals(ProviderDocuments.id(title.detail())))throw new IOException("Catalog progress identity is unavailable");
            ResumeStore.Bookmark local=Arrays.asList("movie","episode","video").contains(title.type())?new ResumeStore(context,api.log).loadChecked(title,op):null;
            if(local!=null){check(expected,scope,op);synchronized(this){check(expected,scope,op);boundScope=scope;cache.put(key,new Entry(scope,title.watch().local(local)));}main.post(changed);}
            PrimeApi.Reply reply=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest","Cache-Control","no-cache","Pragma","no-cache"),"catalog_watch_metadata",op,8*1024*1024);
            check(expected,scope,op);if(!title.id().equals(ProviderDocuments.id(reply.address())))throw new IOException("Catalog progress redirected to another title");
            ProviderDocuments document=new ProviderDocuments(reply.text());if(document.signInForm||!api.cookiePresent(reply.address()))throw new PrimeApi.SignInRequired();
            WatchState value=WatchState.selected(document,title);
            value=value.local(local);
            check(expected,scope,op);synchronized(this){check(expected,scope,op);boundScope=scope;cache.put(key,new Entry(scope,value));}
            op.finish(api.log,"success",Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"http_status",reply.status(),"route",Diagnostics.route(reply.address()),"document",document.facts(),"profile_scoped",true,"identity_binding","own_record_and_matching_feature_actions","known_state",value.known(),"watch_status",value.status(),"position_ms",value.positionMs(),"content_duration_ms",value.durationMs(),"percentage",value.percent(),"estimated",value.estimated(),"label",value.label(),"fresh_request",true));
        }catch(Exception error){op.finish(api.log,op.cancelled.get()?"cancelled":"failure",Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"embedded_state_retained",true,"unknown_is_not_unwatched",true,"exception",Diagnostics.exception(error)));}
        finally{synchronized(this){operations.remove(op);if(expected==generation)pending.remove(key);}main.post(changed);}
    }
    synchronized void clear(String reason){generation++;boundScope="";cache.clear();pending.clear();for(Diagnostics.Operation op:operations){op.cancel();op.finish(api.log,"cancelled",Diagnostics.object("reason",reason));}operations.clear();}
    synchronized void close(){clear("activity_destroyed");closed=true;worker.shutdownNow();}
}
