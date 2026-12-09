package com.smoothprime.privateapp;

import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Artwork belongs to a declared season, never to the first unrelated detail node. */
final class SeasonArtwork {
    private record Art(String image,String hero,String plot,String year,String logo) {}
    private final PrimeApi api;
    private final ExecutorService workers=Executors.newFixedThreadPool(3);
    private final Map<String,Art> cache=new ConcurrentHashMap<>();
    private final AtomicLong generation=new AtomicLong();
    SeasonArtwork(PrimeApi api){this.api=api;}
    private static Art selected(ProviderDocuments doc,ProviderDocuments.Title season){
        for(ProviderDocuments.Located located:doc.locations){
            if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value();String id=state.optString("pageTitleId","");if(id.isEmpty())return null;
            JSONObject self=state.optJSONObject("self"),own=self==null?null:self.optJSONObject(id);boolean bound=own!=null&&season.id().equals(own.optString("compactGTI"));
            JSONObject lists=state.optJSONObject("seasons");JSONArray entries=lists==null?null:lists.optJSONArray(id);
            if(entries!=null)for(int i=0;i<entries.length();i++){JSONObject entry=entries.optJSONObject(i);if(entry!=null&&Boolean.TRUE.equals(entry.opt("isSelected"))&&id.equals(entry.optString("seasonId"))&&season.id().equals(ProviderDocuments.id(MenuDocuments.link(entry,season.detail()))))bound=true;}
            if(!bound)return null;
            JSONObject detail=state.optJSONObject("detail"),record=new JSONObject();
            for(JSONObject map:new JSONObject[]{self,detail==null?null:detail.optJSONObject("detail"),detail==null?null:detail.optJSONObject("headerDetail")}){
                JSONObject value=map==null?null:map.optJSONObject(id);if(value!=null)for(Iterator<String> keys=value.keys();keys.hasNext();){String key=keys.next();Diagnostics.put(record,key,value.opt(key));}
            }
            String image=image(record,"packshot","landscape","covershot","thumbnail"),hero=image(record,"heroshot","hero","covershot","background","backdrop");
            return image.isEmpty()&&hero.isEmpty()?null:new Art(image.isEmpty()?hero:image,hero,ProviderDocuments.first(record,"synopsis","plot","description"),ProviderDocuments.first(record,"releaseYear","year"),MenuDocuments.logo(record));
        }return null;
    }
    private static String image(JSONObject record,String... roles){JSONObject images=record.optJSONObject("images");if(images==null)return "";for(String role:roles){String value=ProviderDocuments.image(images.opt(role),new String[]{},0);if(!value.isEmpty())return value;}return "";}
    private static JSONObject facts(ProviderDocuments doc,ProviderDocuments.Title season){
        for(ProviderDocuments.Located located:doc.locations){if(!located.path().equals(Arrays.asList("body","atf","state")))continue;JSONObject state=located.value();String id=state.optString("pageTitleId","");JSONObject self=state.optJSONObject("self"),own=self==null?null:self.optJSONObject(id),lists=state.optJSONObject("seasons"),detail=state.optJSONObject("detail"),headers=detail==null?null:detail.optJSONObject("headerDetail"),header=headers==null?null:headers.optJSONObject(id);JSONArray seasons=lists==null?null:lists.optJSONArray(id);JSONObject images=header==null?null:header.optJSONObject("images");JSONArray roles=new JSONArray();if(images!=null)for(String role:new String[]{"packshot","landscape","covershot","thumbnail","heroshot","hero","background","backdrop"})if(images.has(role))roles.put(role);
            return Diagnostics.object("main_state",true,"compact_identity_matches",own!=null&&season.id().equals(own.optString("compactGTI")),"own_season_list_entries",seasons==null?0:seasons.length(),"own_header",header!=null,"image_roles",roles,"document",doc.facts());
        }return Diagnostics.object("main_state",false,"document",doc.facts());
    }
    private static ProviderDocuments.Title apply(ProviderDocuments.Title season,Art art){return art==null?season:new ProviderDocuments.Title(season.id(),season.name(),season.detail(),art.image(),art.hero(),art.plot(),season.type(),art.year(),art.logo(),season.watch());}
    List<ProviderDocuments.Title> resolve(List<ProviderDocuments.Title> seasons,ProviderDocuments current,Diagnostics.Operation op)throws Exception{
        long token=generation.get();List<Future<ProviderDocuments.Title>> pending=new ArrayList<>();
        try{
            for(int i=0;i<seasons.size();i++){
                ProviderDocuments.Title season=seasons.get(i);int ordinal=i;Art own=selected(current,season);String key=java.net.URI.create(season.detail()).getHost()+":"+season.id();Art existing=own==null?cache.get(key):own;
                if(existing!=null){pending.add(CompletableFuture.completedFuture(apply(season,existing)));continue;}
                pending.add(workers.submit(()->{
                    long began=android.os.SystemClock.elapsedRealtime();
                    try{
                        op.check();api.log.secret(season.id());PrimeApi.Reply reply=api.request(season.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"season_artwork_metadata",op,8*1024*1024);
                        if(!season.id().equals(ProviderDocuments.id(reply.address())))throw new IOException("Season artwork redirected to a different season");
                        ProviderDocuments doc=new ProviderDocuments(reply.text());api.log.event("season_artwork_document","season_artwork_binding","observed",op,Diagnostics.object("season_ordinal",ordinal,"structure",facts(doc,season)));Art art=selected(doc,season);op.check();if(art==null)throw new IOException("Season artwork has no matching selected-season identity");
                        if(token==generation.get()){if(cache.size()>=128)cache.clear();cache.put(key,art);}
                        api.log.event("season_artwork_bound","season_artwork","success",op,Diagnostics.object("season_ordinal",ordinal,"duration_ms",android.os.SystemClock.elapsedRealtime()-began,"image_present",!art.image().isEmpty(),"hero_present",!art.hero().isEmpty(),"binding","selected_season_metadata","owner_image_substituted",false));return apply(season,art);
                    }catch(Exception error){api.log.event("season_artwork_bound","season_artwork",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("season_ordinal",ordinal,"duration_ms",android.os.SystemClock.elapsedRealtime()-began,"exception",Diagnostics.exception(error),"owner_image_substituted",false));op.check();return season;}
                }));
            }
            List<ProviderDocuments.Title> result=new ArrayList<>();for(Future<ProviderDocuments.Title> future:pending){while(true){op.check();try{result.add(future.get(100,TimeUnit.MILLISECONDS));break;}catch(TimeoutException waiting){}}}
            api.log.event("season_artwork_complete","season_artwork","success",op,Diagnostics.object("seasons",result.size(),"with_own_image",result.stream().filter(s->!s.image().isEmpty()).count(),"parent_fallback_used",false));return result;
        }finally{for(Future<?> future:pending)if(!future.isDone())future.cancel(true);}
    }
    void clear(){generation.incrementAndGet();cache.clear();}
    void close(){clear();workers.shutdownNow();}
}
