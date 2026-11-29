package com.smoothprime.privateapp;

import org.json.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Uses only the selected title's declared Add/Remove endpoint and fresh confirmation. */
final class WatchlistService {
    record Status(boolean inWatchlist,String scope,String address,String referer,Map<String,String> fields) {}
    private final PrimeApi api;
    WatchlistService(PrimeApi api){this.api=api;}
    Status read(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        if(!api.hasVerifiedAccount())throw new PrimeApi.SignInRequired();
        String scope=api.profiles.ensure(op).scope();
        if(scope.isEmpty()||!PrimeApi.website(title.detail())||!title.id().equals(ProviderDocuments.id(title.detail())))throw new IOException("Watchlist title or profile context is invalid");
        api.log.secret(title.id());PrimeApi.Reply reply=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest","Cache-Control","no-cache"),"watchlist_title_state",op,8*1024*1024);
        if(!title.id().equals(ProviderDocuments.id(reply.address())))throw new IOException("Watchlist state redirected away from the selected title");
        ProviderDocuments doc=new ProviderDocuments(reply.text());if(doc.signInForm)throw new PrimeApi.SignInRequired();
        for(ProviderDocuments.Located located:doc.locations){
            if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value();String id=state.optString("pageTitleId","");JSONObject list=state.optJSONObject("watchlist"),action=list==null?null:list.optJSONObject(id);
            api.log.secret(id);
            if(action==null){api.log.event("watchlist_action_structure","watchlist_state","failure",op,Diagnostics.object("main_state",true,"own_action",false,"document",doc.facts()));break;}
            JSONObject endpoint=action.optJSONObject("endpoint"),query=endpoint==null?null:endpoint.optJSONObject("query");String tag=action.optString("tag","");
            String address=endpoint==null?"":ProviderDocuments.resolve(reply.address(),endpoint.optString("partialURL",""));
            api.log.event("watchlist_action_structure","watchlist_state","observed",op,Diagnostics.object("main_state",true,"own_action",true,"ajax_enabled",action.optBoolean("ajaxEnabled",false),"declared_route",Diagnostics.route(address),"action",Arrays.asList("Add","Remove").contains(tag)?tag:null,"query_shape",query==null?null:PrimeApi.shape(query),"document",doc.facts()));
            if(address.endsWith("/auth-redirect"))throw new PrimeApi.SignInRequired();
            if(!action.optBoolean("ajaxEnabled",false))throw new IOException("Amazon disabled this title's Watchlist action");
            if(!Arrays.asList("Add","Remove").contains(tag)||query==null||!PrimeApi.website(address)||!sameOrigin(address,reply.address())||!Arrays.asList("/api/watchlistToggle","/gp/video/api/watchlistToggle").contains(URI.create(address).getPath()))throw new IOException("Amazon did not declare a supported selected-title Watchlist action");
            Map<String,String> fields=new LinkedHashMap<>();
            for(Iterator<String> keys=query.keys();keys.hasNext();){String key=keys.next();Object value=query.opt(key);if(!(value instanceof String||value instanceof Number||value instanceof Boolean))throw new IOException("Unsupported Watchlist action field");String text=String.valueOf(value);if(text.length()>65536)throw new IOException("Watchlist action field exceeds limit");fields.put(key,text);if(key.toLowerCase(Locale.ROOT).matches(".*(?:token|csrf|title|customer|profile).*"))api.log.secret(text);}
            String declared=fields.getOrDefault("titleID",fields.getOrDefault("titleId",""));
            if(!declared.equals(id)||!tag.equals(fields.get("tag")))throw new IOException("Watchlist action is not bound to the selected page identity");
            op.check();return new Status(tag.equals("Remove"),scope,address,reply.address(),Collections.unmodifiableMap(fields));
        }
        throw new IOException("Amazon did not return this title's Watchlist state");
    }
    Status set(ProviderDocuments.Title title,Status expected,boolean add,Diagnostics.Operation op)throws Exception{
        Status fresh=read(title,op);if(!expected.scope().equals(fresh.scope()))throw new IOException("Watchlist profile changed before the action");
        if(fresh.inWatchlist()==add){api.log.event("watchlist_confirmed","watchlist_update","success",op,Diagnostics.object("action",add?"Add":"Remove","already_in_requested_state",true,"provider_write",false));return fresh;}
        op.check();PrimeApi.Reply result=api.request(fresh.address(),PrimeApi.query(fresh.fields()).getBytes(StandardCharsets.UTF_8),PrimeApi.headers("Origin",origin(fresh.referer()),"Referer",fresh.referer(),"Content-Type","application/x-www-form-urlencoded","Accept","application/json","X-Requested-With","XMLHttpRequest"),"watchlist_update",op,1024*1024);
        api.log.event("watchlist_action_sent","watchlist_update","success",op,Diagnostics.object("action",add?"Add":"Remove","http_status",result.status(),"declared_endpoint",true,"profile_context_verified",true));
        for(int attempt=0;attempt<3;attempt++){
            op.check();Status confirmed=read(title,op);if(!expected.scope().equals(confirmed.scope()))throw new IOException("Watchlist profile changed during confirmation");
            boolean success=confirmed.inWatchlist()==add;api.log.event("watchlist_confirmation","watchlist_update",success?"success":"pending",op,Diagnostics.object("action",add?"Add":"Remove","attempt",attempt+1,"state_matches",success,"fresh_selected_title_read",true));
            if(success)return confirmed;
            if(attempt<2)Thread.sleep(300);
        }
        throw new IOException("Amazon did not confirm the requested Watchlist change");
    }
    private static String origin(String url){URI value=URI.create(url);return value.getScheme()+"://"+value.getRawAuthority();}
    private static boolean sameOrigin(String a,String b){return origin(a).equalsIgnoreCase(origin(b));}
}
