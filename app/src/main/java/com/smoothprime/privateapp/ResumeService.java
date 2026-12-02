package com.smoothprime.privateapp;

import android.content.Context;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.util.*;

/** Fresh, profile-bound Amazon progress; movie transport remains with WebPlayback. */
final class ResumeService {
    record Cloud(long positionMs,long durationMs,String status,String binding) {}
    record Choice(String label,long positionMs,String source) {}
    record Plan(String scope,ResumeStore.Bookmark local,Cloud cloud,boolean cloudAvailable) {
        List<Choice> choices(){
            List<Choice> result=new ArrayList<>();
            if(cloud!=null&&cloud.positionMs()>0)result.add(new Choice("Resume from "+time(cloud.positionMs())+" · Prime Video",cloud.positionMs(),"prime_video"));
            if(local!=null&&(cloud==null||cloud.positionMs()<=0||Math.abs(local.positionMs()-cloud.positionMs())>=1000))
                result.add(new Choice("Resume from "+time(local.positionMs())+(cloud!=null&&cloud.positionMs()>0?" · This TV":""),local.positionMs(),"this_tv"));
            return List.copyOf(result);
        }
    }
    private final Context context;
    private final PrimeApi api;
    ResumeService(Context context,PrimeApi api){this.context=context.getApplicationContext();this.api=api;}
    Plan read(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        String scope=api.profiles.ensure(op).scope();checkScope(scope,op);
        ResumeStore.Bookmark local=new ResumeStore(context,api.log).loadChecked(title,op);
        String attempt=UUID.randomUUID().toString();long began=SystemClock.elapsedRealtime();
        try{
            if(!PrimeApi.website(title.detail())||!Objects.equals(ProviderDocuments.id(title.detail()),title.id()))throw new IOException("Resume address does not match selected title");
            PrimeApi.Reply reply=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest","Cache-Control","no-cache","Pragma","no-cache"),"cloud_resume_metadata",op,8*1024*1024);
            checkScope(scope,op);
            if(!Objects.equals(ProviderDocuments.id(reply.address()),title.id()))throw new IOException("Resume metadata redirected to another title");
            ProviderDocuments document=new ProviderDocuments(reply.text());
            if(document.signInForm||!api.cookiePresent(reply.address()))throw new PrimeApi.SignInRequired();
            api.log.event("cloud_resume_document","playback_resume","observed",op,Diagnostics.object("document",document.facts(),"selected_state",facts(document,title.id())));
            Cloud cloud=parse(document,title.id());checkScope(scope,op);
            api.log.event("cloud_resume_lookup","playback_resume","success",op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"http_status",reply.status(),"route",Diagnostics.route(reply.address()),"profile_scoped",true,"position_ms",cloud.positionMs(),"content_duration_ms",cloud.durationMs(),"playback_status",cloud.status(),"identity_binding",cloud.binding(),"provider_unit","seconds","player_unit","milliseconds","fresh_request",true,"document",document.facts()));
            return new Plan(scope,local,cloud,true);
        }catch(Exception error){
            api.log.event("cloud_resume_lookup","playback_resume",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"profile_scoped",true,"fresh_request",true,"local_bookmark_present",local!=null,"exception",Diagnostics.exception(error)));
            checkScope(scope,op);
            if(error instanceof PrimeApi.SignInRequired)throw error;
            return new Plan(scope,local,null,false);
        }
    }
    void checkScope(String scope,Diagnostics.Operation op)throws IOException{
        op.check();if(scope.isEmpty()||!api.hasVerifiedAccount()||!scope.equals(ProfileService.resumeScope(context)))throw new InterruptedIOException("Resume profile changed");
    }
    static Cloud parse(ProviderDocuments document,String selected)throws IOException{
        if(document.truncated)throw new IOException("Resume document exceeded parser limits");
        for(ProviderDocuments.Located located:document.locations){
            if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value();String page=state.optString("pageTitleId","");
            JSONObject selves=state.optJSONObject("self"),own=null;String canonical="";
            for(Iterator<String> keys=selves==null?Collections.emptyIterator():selves.keys();keys.hasNext();){String id=keys.next();JSONObject record=selves.optJSONObject(id);
                if(record==null||!(selected.equals(id)||selected.equals(record.optString("compactGTI"))))continue;
                if(!canonical.isEmpty()&&!canonical.equals(id))throw new IOException("Resume has conflicting selected identities");
                own=record;canonical=id;
            }
            if(own==null||page.isEmpty()||!canonical.equals(own.optString("gti",canonical)))throw new IOException("Resume page identity is not the selected program");
            String type=MenuDocuments.kind(ProviderDocuments.first(own,"titleType","entityType"));
            if(!Arrays.asList("movie","episode","video").contains(type))throw new IOException("Resume belongs to a collection or live program");
            JSONObject actions=state.optJSONObject("action"),atf=actions==null?null:actions.optJSONObject("atf"),record=atf==null?null:atf.optJSONObject(page);
            JSONArray primary=record==null?null:record.optJSONArray("primaryActions");Cloud found=null;
            for(int i=0;primary!=null&&i<primary.length();i++){
                JSONObject item=primary.optJSONObject(i),payload=item==null?null:item.optJSONObject("payload"),playback=payload==null?null:payload.optJSONObject("playback");
                if(playback==null||!canonical.equals(playback.optString("playbackID"))||!"Feature".equals(playback.optString("videoMaterialType"))||Boolean.TRUE.equals(playback.opt("isTrailer")))continue;
                String status=playback.optString("playbackStatus","");
                if(!Arrays.asList("FeatureInProgress","FeatureNotStarted","FeatureFinished").contains(status))throw new IOException("Resume playback status is not recognized");
                long position=milliseconds(playback.opt("resumeTime")),duration=playback.has("runTime")?milliseconds(playback.opt("runTime")):0;
                if(status.equals("FeatureFinished"))position=0;
                else if(status.equals("FeatureNotStarted")&&position>0||duration>0&&position>=duration)throw new IOException("Resume position conflicts with the selected timeline");
                Cloud value=new Cloud(position,duration,status,selected.equals(canonical)?"exact_selected_playback_id":"selected_compact_to_canonical_playback_id");
                if(found!=null&&(found.positionMs()!=value.positionMs()||found.durationMs()!=value.durationMs()||!found.status().equals(value.status())))throw new IOException("Selected program has conflicting resume actions");
                found=value;
            }
            if(found==null)throw new IOException("Selected program has no recognized primary feature progress");
            return found;
        }
        throw new IOException("Selected program resume state is missing");
    }
    private static JSONObject facts(ProviderDocuments document,String selected){
        int states=0,selectedRecords=0,primary=0,feature=0;Set<String> types=new LinkedHashSet<>();
        for(ProviderDocuments.Located located:document.locations){if(!located.path().equals(Arrays.asList("body","atf","state")))continue;states++;JSONObject state=located.value(),self=state.optJSONObject("self");
            for(Iterator<String> keys=self==null?Collections.emptyIterator():self.keys();keys.hasNext();){String id=keys.next();JSONObject record=self.optJSONObject(id);if(record!=null&&(id.equals(selected)||selected.equals(record.optString("compactGTI")))){selectedRecords++;String type=MenuDocuments.kind(ProviderDocuments.first(record,"titleType","entityType"));if(Arrays.asList("movie","episode","video","season","tvshow","live").contains(type))types.add(type);}}
            JSONObject actions=state.optJSONObject("action"),atf=actions==null?null:actions.optJSONObject("atf"),own=atf==null?null:atf.optJSONObject(state.optString("pageTitleId"));JSONArray rows=own==null?null:own.optJSONArray("primaryActions");primary+=rows==null?0:rows.length();
            for(int i=0;rows!=null&&i<rows.length();i++){JSONObject item=rows.optJSONObject(i),payload=item==null?null:item.optJSONObject("payload"),playback=payload==null?null:payload.optJSONObject("playback");if(playback!=null&&"Feature".equals(playback.optString("videoMaterialType")))feature++;}
        }return Diagnostics.object("states",states,"selected_records",selectedRecords,"selected_types",new JSONArray(types),"primary_actions",primary,"feature_actions",feature);
    }
    private static long milliseconds(Object value)throws IOException{
        if(!(value instanceof Number number))throw new IOException("Resume time is not numeric");
        double seconds=number.doubleValue();
        if(!Double.isFinite(seconds)||seconds<0||seconds>Long.MAX_VALUE/1000d)throw new IOException("Resume time is outside supported range");
        return Math.round(seconds*1000d);
    }
    static String time(long milliseconds){long seconds=milliseconds/1000;return seconds>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60):String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
}
