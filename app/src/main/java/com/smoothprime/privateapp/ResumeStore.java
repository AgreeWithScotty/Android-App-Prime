package com.smoothprime.privateapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.JSONObject;
import java.net.URI;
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
    ResumeStore(Context context,Diagnostics log){
        this.log=log;
        try{preferences=context.getApplicationContext().getSharedPreferences("playback_resume",Context.MODE_PRIVATE);}
        catch(RuntimeException error){log.event("resume_store_init","resume_storage","failure",null,Diagnostics.exception(error));}
    }
    private String key(ProviderDocuments.Title title)throws Exception{
        String host=URI.create(title.detail()).getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.","");
        if(host.matches("(?:na|eu|fe)\\.primevideo\\.com"))host="primevideo.com";
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest((host+"\n"+title.id()).getBytes(StandardCharsets.UTF_8));
        StringBuilder value=new StringBuilder("v1_");for(byte b:bytes)value.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return value.toString();
    }
    Bookmark load(ProviderDocuments.Title title,Diagnostics.Operation op){
        return waitFor(WRITER.submit(()->{
            String attempt=UUID.randomUUID().toString();long began=SystemClock.elapsedRealtime();
            try{
                if(preferences==null)throw new IllegalStateException("Resume storage unavailable");
                String value=preferences.getString(key(title),null);
                if(value==null){event("load","none",op,attempt,began,0,0,"open",null);return null;}
                JSONObject record=new JSONObject(value);long position=record.getLong("position_ms"),duration=record.getLong("duration_ms");
                if(record.optInt("schema")!=1||position<=0||duration<=0||position>=duration){
                    boolean removed=preferences.edit().remove(key(title)).commit();event("clear",removed?"success":"failure",op,attempt,began,0,0,"invalid_record",null);return null;
                }
                event("load","success",op,attempt,began,position,duration,"open",null);return new Bookmark(position,duration);
            }catch(Exception error){event("load","failure",op,attempt,began,0,0,"open",error);return null;}
        }),null,op);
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
        log.event("resume_"+action,"resume_storage",outcome,op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-began,"position_ms",position,"content_duration_ms",duration,"trigger",trigger,"exception",error==null?null:Diagnostics.exception(error)));
    }
}
