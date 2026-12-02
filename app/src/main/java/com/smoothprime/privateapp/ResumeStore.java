package com.smoothprime.privateapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.JSONObject;
import java.net.URI;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;

/** Private local per-title positions; never stores credentials, URLs or raw title identifiers. */
final class ResumeStore {
    record Bookmark(long positionMs,long durationMs) {}
    private static final ExecutorService WRITER=Executors.newSingleThreadExecutor(task->{Thread t=new Thread(task,"SmoothPrime-resume-store");t.setDaemon(true);return t;});
    private final Diagnostics log;
    private SharedPreferences preferences;
    private final String scope;
    static void bindLegacyOwner(Context context,String scope,Diagnostics log,Diagnostics.Operation op)throws Exception{
        if(scope.isEmpty())return;Future<Boolean> bound=WRITER.submit(()->{long began=SystemClock.elapsedRealtime();String attempt=UUID.randomUUID().toString();try{SharedPreferences store=context.getSharedPreferences("playback_resume",Context.MODE_PRIVATE);if(!store.getString("legacy_profile_owner","").isEmpty())return true;boolean saved=store.edit().putString("legacy_profile_owner",scope).commit();log.event("resume_profile_owner","resume_storage",saved?"success":"failure",op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"bound_on_first_verified_profile",true));return saved;}catch(Exception error){log.event("resume_profile_owner","resume_storage","failure",op,Diagnostics.object("attempt_id",attempt,"exception",Diagnostics.exception(error)));return false;}});
        try{if(!bound.get(3,TimeUnit.SECONDS))throw new IOException("Resume migration owner could not be saved");}catch(Exception error){log.event("resume_profile_owner_wait","resume_storage","failure",op,Diagnostics.exception(error));throw error;}
    }
    ResumeStore(Context context,Diagnostics log){
        this.log=log;String selectedScope="";
        try{selectedScope=ProfileService.resumeScope(context);preferences=context.getApplicationContext().getSharedPreferences("playback_resume",Context.MODE_PRIVATE);}
        catch(RuntimeException error){log.event("resume_store_init","resume_storage","failure",null,Diagnostics.exception(error));}
        this.scope=selectedScope;
    }
    private static String host(ProviderDocuments.Title title){
        String host=URI.create(title.detail()).getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.","");
        if(host.matches("(?:na|eu|fe)\\.primevideo\\.com"))host="primevideo.com";
        return host;
    }
    private String key(ProviderDocuments.Title title)throws Exception{return key(host(title).equals("amazon.com")?"primevideo.com":host(title),title.id(),scope);}
    private java.util.List<String> aliases(ProviderDocuments.Title title){String host=host(title);return host.equals("amazon.com")||host.equals("primevideo.com")?java.util.List.of("primevideo.com","amazon.com"):java.util.List.of(host);}
    private static String key(String host,String id,String scope)throws Exception{byte[] bytes=MessageDigest.getInstance("SHA-256").digest((scope.isEmpty()?host+"\n"+id:scope+"\n"+host+"\n"+id).getBytes(StandardCharsets.UTF_8));StringBuilder value=new StringBuilder(scope.isEmpty()?"v1_":"v2_");for(byte b:bytes)value.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return value.toString();}
    private void migrate(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        String target=key(title),best=preferences.getString(target,null);long at=best==null?-1:new JSONObject(best).optLong("updated_at_ms",0);int migrated=0;
        boolean legacy=!scope.isEmpty()&&scope.equals(preferences.getString("legacy_profile_owner",""));SharedPreferences.Editor edit=preferences.edit();
        for(String host:aliases(title))for(String candidateScope:legacy?new String[]{scope,""}:new String[]{scope}){
            String old=key(host,title.id(),candidateScope);if(old.equals(target))continue;String value=preferences.getString(old,null);if(value==null)continue;
            long updated=new JSONObject(value).optLong("updated_at_ms",0);if(best==null||updated>at){best=value;at=updated;}edit.remove(old);migrated++;
        }
        if(migrated==0)return;edit.putString(target,best);boolean saved=edit.commit();
        log.event("resume_profile_migration","resume_storage",saved?"success":"failure",op,Diagnostics.object("alias_records",migrated,"legacy_owner_checked",legacy,"same_title_identity",true,"profile_values_omitted",true));if(!saved)throw new IllegalStateException("Resume migration failed");
    }
    Bookmark load(ProviderDocuments.Title title,Diagnostics.Operation op){
        try{return loadChecked(title,op);}catch(Exception error){return null;}
    }
    Bookmark loadChecked(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        Future<Bookmark> result=WRITER.submit(()->{
            String attempt=UUID.randomUUID().toString();long began=SystemClock.elapsedRealtime();
            try{
                if(preferences==null)throw new IllegalStateException("Resume storage unavailable");
                migrate(title,op);
                String value=preferences.getString(key(title),null);
                if(value==null){event("load","none",op,attempt,began,0,0,"open",null);return null;}
                JSONObject record=new JSONObject(value);long position=record.getLong("position_ms"),duration=record.getLong("duration_ms");
                if(record.optInt("schema")!=1||position<=0||duration<=0||position>=duration){
                    boolean removed=preferences.edit().remove(key(title)).commit();event("clear",removed?"success":"failure",op,attempt,began,0,0,"invalid_record",null);return null;
                }
                event("load","success",op,attempt,began,position,duration,"open",null);return new Bookmark(position,duration);
            }catch(Exception error){event("load","failure",op,attempt,began,0,0,"open",error);throw error;}
        });
        try{return result.get(3,TimeUnit.SECONDS);}catch(Exception error){if(error instanceof InterruptedException)Thread.currentThread().interrupt();log.event("resume_storage_wait","resume_storage","failure",op,Diagnostics.exception(error));throw error;}
    }
    boolean save(ProviderDocuments.Title title,long position,long duration,String trigger,boolean durable,Diagnostics.Operation op){
        if(position<=0)return clear(title,trigger,durable,op);
        return write(title,position,duration,trigger,durable,op,false);
    }
    boolean clear(ProviderDocuments.Title title,String trigger,boolean durable,Diagnostics.Operation op){return write(title,0,0,trigger,durable,op,true);}
    private boolean write(ProviderDocuments.Title title,long position,long duration,String trigger,boolean durable,Diagnostics.Operation op,boolean remove){
        Future<Boolean> result=WRITER.submit(()->{
            String attempt=UUID.randomUUID().toString();long began=SystemClock.elapsedRealtime();
            try{
                if(preferences==null)throw new IllegalStateException("Resume storage unavailable");
                migrate(title,op);
                SharedPreferences.Editor edit=preferences.edit();String name=key(title);
                if(remove)edit.remove(name);
                else{
                    if(duration<=0||position>=duration)throw new IllegalArgumentException("Invalid resume position");
                    edit.putString(name,Diagnostics.object("schema",1,"position_ms",position,"duration_ms",duration,"updated_at_ms",System.currentTimeMillis()).toString());
                }
                boolean saved=edit.commit();event(remove?"clear":"save",saved?"success":"failure",op,attempt,began,position,duration,trigger,null);return saved;
            }catch(Exception error){event(remove?"clear":"save","failure",op,attempt,began,position,duration,trigger,error);return false;}
        });
        return !durable||waitFor(result,false,op);
    }
    private <T>T waitFor(Future<T> result,T fallback,Diagnostics.Operation op){
        try{return result.get(3,TimeUnit.SECONDS);}
        catch(Exception error){if(error instanceof InterruptedException)Thread.currentThread().interrupt();log.event("resume_storage_wait","resume_storage","failure",op,Diagnostics.exception(error));return fallback;}
    }
    private void event(String action,String outcome,Diagnostics.Operation op,String attempt,long began,long position,long duration,String trigger,Exception error){
        log.event("resume_"+action,"resume_storage",outcome,op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"position_ms",position,"content_duration_ms",duration,"trigger",trigger,"profile_scoped",!scope.isEmpty(),"exception",error==null?null:Diagnostics.exception(error)));
    }
}
