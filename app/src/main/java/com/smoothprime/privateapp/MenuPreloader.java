package com.smoothprime.privateapp;

import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Account-epoch-scoped in-memory menu pages; foreground navigation shares real startup work. */
final class MenuPreloader {
    interface Listener {void changed(int menu,MenuBrowser.Page page);}
    private static final String[] NAMES={"MOVIES","TV","IN PROGRESS","EXTRAS","WATCHLIST","SEARCH","SETTINGS"};
    private final MenuBrowser browser;
    private final Diagnostics log;
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService workers=Executors.newFixedThreadPool(4);
    private final Map<Integer,Slot> slots=new HashMap<>();
    private long generation;
    private boolean signedIn,closed;
    private static final class Slot {MenuBrowser.Page page;Load load;Throwable failure;long loadedAt;}
    private static final class Load {
        final CompletableFuture<MenuBrowser.Page> future=new CompletableFuture<>();
        final Diagnostics.Operation operation=new Diagnostics.Operation("menu_preload");
        final long generation,started=SystemClock.elapsedRealtime();
        Load(long generation){this.generation=generation;}
    }
    MenuPreloader(MenuBrowser browser,Diagnostics log,Listener listener){this.browser=browser;this.log=log;this.listener=listener;}
    void reset(boolean authenticated){
        clear();synchronized(this){if(closed)return;signedIn=authenticated;for(int i=0;i<7;i++)slots.put(i,new Slot());}
        log.event("menu_preload_batch","startup_preload","started",null,Diagnostics.object("menus",7,"account_menus_authorized",authenticated,"memory_only",true,"generation",generation));
        Load movies,television;
        synchronized(this){movies=newLoad(0);television=newLoad(1);}
        movies.future.whenComplete((page,error)->{if(error==null)finish(1,television,browser.tvGenres(page),null);else finish(1,television,null,unwrap(error));});
        submit(0,movies);for(int i:new int[]{2,3,4,5,6})refresh(i);
    }
    void clear(){
        List<Load> cancelled=new ArrayList<>();synchronized(this){generation++;for(Slot slot:slots.values())if(slot.load!=null){slot.load.operation.cancel();cancelled.add(slot.load);}slots.clear();}
        browser.clearPrepared();
        for(Load load:cancelled){load.operation.finish(log,"cancelled",Diagnostics.object("reason","account_or_activity_changed"));load.future.completeExceptionally(new InterruptedIOException("Preload cancelled"));}
    }
    synchronized boolean authenticated(){return signedIn;}
    synchronized MenuBrowser.Page peek(int menu){Slot slot=slots.get(menu);return slot==null?null:slot.page;}
    synchronized int pending(){int count=0;for(Slot slot:slots.values())if(slot.load!=null&&!slot.load.future.isDone())count++;return count;}
    synchronized int entries(){return slots.size();}
    synchronized int failures(){int count=0;for(Slot slot:slots.values())if(slot.failure!=null)count++;return count;}
    synchronized Throwable failure(int menu){Slot slot=slots.get(menu);return slot==null?null:slot.failure;}
    CompletableFuture<MenuBrowser.Page> get(int menu){
        synchronized(this){Slot slot=slots.get(menu);if(slot!=null&&slot.page!=null){log.event("menu_cache_view","menu_navigation","success",null,Diagnostics.object("menu",menu,"age_ms",SystemClock.elapsedRealtime()-slot.loadedAt,"refreshing",slot.load!=null&&!slot.load.future.isDone()));return CompletableFuture.completedFuture(slot.page);}if(slot!=null&&slot.load!=null&&!slot.load.future.isCompletedExceptionally())return slot.load.future;}
        return refresh(menu);
    }
    CompletableFuture<MenuBrowser.Page> refresh(int menu){
        Load load;boolean needsAuth;
        synchronized(this){if(closed)return failed(new IOException("Preloader closed"));Slot slot=slots.computeIfAbsent(menu,index->new Slot());if(slot.load!=null&&!slot.load.future.isDone())return slot.load.future;needsAuth=!signedIn&&(menu==2||menu==4);load=newLoad(menu);}
        if(menu==6){finish(menu,load,MenuBrowser.landing(6,NAMES[6],"Press OK for account and diagnostic options."),null);}
        else if(needsAuth){finish(menu,load,MenuBrowser.landing(menu,NAMES[menu],"Sign in to your Amazon account to see "+(menu==2?"In Progress.":"your Watchlist.")),null);}
        else submit(menu,load);
        return load.future;
    }
    void refreshPersonal(int menu){if(menu==2||menu==4)refresh(menu);}
    void invalidatePersonal(int menu){
        invalidatePersonal(menu,"playback_changed_progress");
    }
    void invalidatePersonal(int menu,String reason){
        Load old;synchronized(this){Slot slot=slots.get(menu);if(slot==null)return;old=slot.load;slot.load=null;}
        if(old!=null&&!old.future.isDone()){old.operation.cancel();old.operation.finish(log,"cancelled",Diagnostics.object("menu",menu,"reason",reason));old.future.completeExceptionally(new InterruptedIOException("Personal collection invalidated"));}
    }
    void refreshAll(){for(int i=0;i<7;i++)refresh(i);}
    private Load newLoad(int menu){
        Slot slot=slots.computeIfAbsent(menu,index->new Slot());Load load=new Load(generation);slot.load=load;slot.failure=null;
        log.event("menu_preload_queued","startup_preload","started",load.operation,Diagnostics.object("menu",menu,"generation",generation,"already_has_page",slot.page!=null));return load;
    }
    private void submit(int menu,Load load){
        workers.submit(()->{
            try{load.operation.check();MenuBrowser.Page page=switch(menu){case 0,1->browser.genres(menu,load.operation);case 2,4->browser.personal(menu,load.operation);case 3->browser.extras(load.operation);case 5->browser.prepareSearch(load.operation);default->throw new IOException("Unknown menu");};load.operation.check();finish(menu,load,page,null);}
            catch(Exception error){finish(menu,load,null,error);}
        });
    }
    private void finish(int menu,Load load,MenuBrowser.Page page,Throwable failure){
        boolean accepted;int remaining;
        synchronized(this){Slot slot=slots.get(menu);accepted=!closed&&load.generation==generation&&slot!=null&&slot.load==load&&!load.operation.cancelled.get();
            if(accepted){slot.failure=failure;if(failure==null){slot.page=page;slot.loadedAt=SystemClock.elapsedRealtime();}}
            remaining=0;for(Slot value:slots.values())if(value.load!=null&&value.load!=load&&!value.load.future.isDone())remaining++;
        }
        if(!accepted){load.operation.cancel();load.operation.finish(log,"cancelled",Diagnostics.object("menu",menu,"reason","obsolete_preload"));load.future.completeExceptionally(new InterruptedIOException("Obsolete preload"));return;}
        String outcome=failure==null?"success":load.operation.cancelled.get()?"cancelled":"failure";
        log.event("menu_preload_finished","startup_preload",outcome,load.operation,Diagnostics.object("menu",menu,"generation",load.generation,"duration_ms",SystemClock.elapsedRealtime()-load.started,"cards",page==null?0:page.titles().size(),"remaining",remaining,"exception",failure==null?null:Diagnostics.exception(failure)));
        load.operation.finish(log,outcome,Diagnostics.object("menu",menu,"duration_ms",SystemClock.elapsedRealtime()-load.started));
        if(failure==null)load.future.complete(page);else load.future.completeExceptionally(failure);
        main.post(()->{synchronized(MenuPreloader.this){Slot slot=slots.get(menu);if(closed||generation!=load.generation||slot==null||slot.load!=load)return;}listener.changed(menu,failure==null?page:null);});
    }
    static Throwable unwrap(Throwable error){while((error instanceof CompletionException||error instanceof ExecutionException)&&error.getCause()!=null)error=error.getCause();return error;}
    private static <T>CompletableFuture<T> failed(Throwable error){CompletableFuture<T> future=new CompletableFuture<>();future.completeExceptionally(error);return future;}
    void close(){synchronized(this){closed=true;}clear();workers.shutdownNow();}
}
