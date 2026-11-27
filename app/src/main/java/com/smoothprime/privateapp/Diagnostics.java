package com.smoothprime.privateapp;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;
import org.json.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Deliberately accepts structural facts, never arbitrary provider bodies or exception messages. */
final class Diagnostics {
    private final File file;
    private volatile boolean writeFailed;
    private final List<String> memory = new ArrayList<>();
    private final String run = UUID.randomUUID().toString();
    private final Set<String> secrets=Collections.synchronizedSet(new HashSet<>());
    void secret(String value){if(value!=null&&value.length()>=4)secrets.add(value);}
    String safeMessage(String value){
        if(value==null)return "";String result=value;
        synchronized(secrets){for(String secret:secrets)result=result.replace(secret,"[redacted]");}
        result=result.replaceAll("https?://[^\\s<>\"]+","[redacted-url]").replaceAll("[A-Za-z0-9_.+-]+@[A-Za-z0-9.-]+","[redacted-email]")
            .replaceAll("\\b[A-Za-z0-9_-]{24,}\\b","[redacted-id]").replaceAll("\\b[A-Z0-9]{8,32}\\b","[redacted-id]")
            .replaceAll("\\b[0-9]{4,}\\b","[redacted-number]").replaceAll("[\\p{Cntrl}]"," ");
        return result.length()>600?result.substring(0,600):result;
    }
    private static final Set<String> ROUTES = new HashSet<>(Arrays.asList(
        "cdp","usage","v3","GetAppStartupConfig","catalog","GetPlaybackResources","UpdateStream",
        "playback","prs","GetVodPlaybackResources","drm-vod","GetWidevineLicense","storefront","subscription",
        "prime","gp","video","detail","dp","ap","signin","signout","mfa","cvf","challenge","auth-redirect",
        "mystuff","watchlist","api","auth","register","store","ref","sso","redirect","ax","-","en"));
    Diagnostics(Context context) {
        file = new File(context.getFilesDir(), "diagnostics.jsonl");
        // Keep the last real failure across a process restart. Never erase a crash report on launch.
        if(file.isFile()){
            try{
                if(file.length()<=16*1024*1024)memory.addAll(java.nio.file.Files.readAllLines(file.toPath(),StandardCharsets.UTF_8));
                else {
                    File previous=new File(context.getFilesDir(),"diagnostics-previous.jsonl");
                    if(previous.exists()&&!previous.delete())writeFailed=true;
                    if(!file.renameTo(previous))writeFailed=true;
                    memory.add(object("event","report_history_rollover","previous_report_retained",previous.isFile(),"limit_bytes",16*1024*1024).toString());
                }
            }catch(IOException e){writeFailed=true;Log.e("SmoothPrime","diagnostic_history_read_failed");}
        }
        JSONObject web = object();
        try { web.put("version", WebView.getCurrentWebViewPackage() == null ? "unavailable" : WebView.getCurrentWebViewPackage().versionName); }
        catch(Exception e) { put(web,"exception",exception(e)); }
        event("environment","startup","observed",null,object("release",BuildConfig.VERSION_NAME,
            "android_api",Build.VERSION.SDK_INT,"android_release",Build.VERSION.RELEASE,
            "manufacturer",Build.MANUFACTURER,"model",Build.MODEL,"abis",new JSONArray(Arrays.asList(Build.SUPPORTED_ABIS)),
            "webview",web,"logging_failure",writeFailed));
    }
    static JSONObject object(Object... pairs) {
        JSONObject o=new JSONObject();
        for(int i=0;i+1<pairs.length;i+=2) put(o,String.valueOf(pairs[i]),pairs[i+1]);
        return o;
    }
    static void put(JSONObject o,String key,Object value) { try{o.put(key,value==null?JSONObject.NULL:value);}catch(JSONException ignored){Log.e("SmoothPrime","diagnostic_json_write_failed");} }
    static JSONObject exception(Throwable error) {
        JSONArray chain=new JSONArray();
        for(int i=0;error!=null && i<5;i++,error=error.getCause()) {
            JSONArray locations=new JSONArray();
            for(StackTraceElement at:error.getStackTrace()) {
                if(at.getClassName().startsWith("com.smoothprime")) locations.put(object("class",at.getClassName(),"method",at.getMethodName(),"line",at.getLineNumber()));
                if(locations.length()>=6) break;
            }
            chain.put(object("type",error.getClass().getName(),"locations",locations));
        }
        return object("chain",chain);
    }
    static JSONObject route(String address) {
        try {
            URI u=new URI(address); StringBuilder path=new StringBuilder();
            for(String segment:Optional.ofNullable(u.getPath()).orElse("").split("/")) {
                if(segment.isEmpty())continue;
                path.append('/').append(ROUTES.contains(segment)?segment:"[redacted]");
            }
            Set<String> known=new HashSet<>(Arrays.asList("deviceTypeID","firmware","format","version","gascEnabled",
                "asin","titleId","deviceID","marketplaceID","desiredResources","resourceUsage","consumptionType","deviceDrmOverride",
                "deviceStreamingTechnologyOverride","deviceProtocolOverride","deviceVideoQualityOverride","subtitleFormat"));
            JSONArray query=new JSONArray();int other=0;
            for(String p:Optional.ofNullable(u.getRawQuery()).orElse("").split("&")) {
                if(p.isEmpty())continue;String key=p.split("=",2)[0];if(known.contains(key))query.put(key);else other++;
            }
            // Unrecognized hosts can contain account/CDN identifiers. Log a stable hash instead.
            String host=u.getHost();
            if(host!=null && !PrimeApi.knownPublicHost(host)) host="redacted-host-"+Integer.toHexString(host.hashCode());
            return object("scheme",u.getScheme(),"host",host,"path",path.toString(),"query_fields",query,"other_query_fields",other);
        }catch(Exception e){return object("invalid_address",true);}
    }
    synchronized void event(String name,String stage,String outcome,Operation op,JSONObject details) {
        JSONObject row=object("time_utc",java.time.Instant.now().toString(),"run_id",run,"event",name,
            "stage",stage,"outcome",outcome,"operation_id",op==null?null:op.id,"operation",op==null?null:op.kind,
            "elapsed_ms",op==null?0:SystemClock.elapsedRealtime()-op.started,"details",details);
        String line=row.toString();memory.add(line);
        try(FileOutputStream out=new FileOutputStream(file,true)) { out.write((line+"\n").getBytes(StandardCharsets.UTF_8)); }
        catch(IOException e){writeFailed=true;Log.e("SmoothPrime","diagnostic_file_write_failed:"+e.getClass().getSimpleName());}
    }
    synchronized String report() {
        JSONObject summary=object("event","report_status","release",BuildConfig.VERSION_NAME,"run_id",run,"logging_failure",writeFailed,
            "events",memory.size(),"privacy","No passwords, codes, tokens, cookie values, title IDs or private account identifiers.");
        return summary+"\n"+String.join("\n",memory)+"\n";
    }
    boolean loggingFailed(){return writeFailed;}
    static final class Operation {
        final String id=UUID.randomUUID().toString(),kind;
        final long started=SystemClock.elapsedRealtime();
        final AtomicBoolean cancelled=new AtomicBoolean();
        private final AtomicBoolean finished=new AtomicBoolean();
        private final Set<java.net.HttpURLConnection> connections=Collections.synchronizedSet(new HashSet<>());
        Operation(String kind){this.kind=kind;}
        void check() throws IOException {if(cancelled.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");}
        void add(java.net.HttpURLConnection c)throws IOException {connections.add(c);if(cancelled.get()){c.disconnect();check();}}
        void remove(java.net.HttpURLConnection c){connections.remove(c);}
        void cancel(){cancelled.set(true);synchronized(connections){for(java.net.HttpURLConnection c:connections)c.disconnect();}}
        void finish(Diagnostics log,String outcome,JSONObject details){if(finished.compareAndSet(false,true))log.event("operation_finished",kind,outcome,this,details);}
    }
}
