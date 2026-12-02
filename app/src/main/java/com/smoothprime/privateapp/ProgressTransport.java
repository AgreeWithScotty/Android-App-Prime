package com.smoothprime.privateapp;

import android.os.SystemClock;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** PES only. Pins the original session's cookies; never mutates the current profile's jar. */
final class ProgressTransport {
    record Ack(String token,long intervalMs) {}
    static final class Refused extends IOException {
        final int status;final List<String> codes;
        Refused(int status,List<String> codes){super("Amazon progress request refused");this.status=status;this.codes=codes;}
    }
    private final PrimeApi api;
    private WebPlayback.ProgressContext binding;
    private String mediaCookie,siteCookie,envelope;
    ProgressTransport(PrimeApi api,WebPlayback.ProgressContext binding){
        this.api=api;this.binding=binding;this.envelope=binding.envelope();
        mediaCookie=cookie(binding.endpoint());siteCookie=cookie(binding.origin());
        api.log.secret(binding.canonical());api.log.secret(binding.handoff());api.log.secret(binding.envelope());
    }
    private String cookie(String address){String value=CookieManager.getInstance().getCookie(address);if(value==null)return "";for(String pair:value.split(";")){String[] parts=pair.trim().split("=",2);if(parts.length==2)api.log.secret(parts[1]);}return value;}
    static JSONObject streamInfo(String event,long position,String observedAt){
        if(!Arrays.asList("START","PLAY","PAUSE","STOP").contains(event)||position<0)throw new IllegalArgumentException("Invalid progress event");
        return Diagnostics.object("eventType",event,"streamUpdateTime",observedAt,"vodProgressInfo",Diagnostics.object("currentProgressTime",Duration.ofMillis(position).toString(),"timeFormat","ISO8601DURATION"));
    }
    Ack send(String operation,String token,long position,String event,String observedAt,Diagnostics.Operation op)throws Exception{
        if(binding==null||!Arrays.asList("StartSession","UpdateSession","StopSession").contains(operation))throw new IOException("Progress session is closed");
        JSONObject body=Diagnostics.object("streamInfo",streamInfo(event,position,observedAt));
        if(operation.equals("StartSession")){body.put("sessionHandoff",binding.handoff());body.put("playbackEnvelope",envelope);body.put("userWatchSessionId",binding.watchId());}
        else{if(token.isEmpty())throw new IOException("Amazon progress session has no token");body.put("sessionToken",token);}
        Map<String,String> query=PrimeApi.headers("deviceID",api.deviceId,"deviceTypeID",PrimeApi.WEB_DEVICE,"gascEnabled",Boolean.toString(binding.account().global()),"marketplaceID",binding.account().market(),"firmware","1","version","1");
        String address=binding.endpoint()+"/cdp/playback/pes/"+operation+"?"+PrimeApi.query(query);
        PrimeApi.Reply reply=request(address,body.toString().getBytes(StandardCharsets.UTF_8),mediaCookie,"cloud_progress_"+operation,op);
        JSONObject value=reply.body().length==0?new JSONObject():api.json(reply,op,"cloud_progress_"+operation);
        List<String> codes=pesCodes(value);if(!codes.isEmpty())throw new Refused(reply.status(),codes);
        if(operation.equals("StopSession"))return new Ack("",0);
        String next=value.optString("sessionToken","");Object interval=value.opt("callbackIntervalInSeconds");
        api.log.secret(next);
        api.log.event("cloud_progress_response","cloud_progress_"+operation,"observed",op,Diagnostics.object("http_status",reply.status(),"session_token_present",!next.isEmpty(),"callback_interval_numeric",interval instanceof Number,"callback_interval_seconds",interval instanceof Number number&&Double.isFinite(number.doubleValue())?number:null,"protocol",shape(value)));
        if(next.isEmpty()||next.length()>1024*1024||!(interval instanceof Number number)||!Double.isFinite(number.doubleValue())||number.doubleValue()<1||number.doubleValue()>3600)throw new IOException("Amazon progress session response is incomplete");
        return new Ack(next,Math.round(number.doubleValue()*1000));
    }
    void refreshEnvelope(Diagnostics.Operation op)throws Exception{
        PrimeApi.Reply reply=detail(op);ProviderDocuments document=new ProviderDocuments(reply.text());if(document.signInForm)throw new PrimeApi.SignInRequired();
        ProviderDocuments.Feature selected=document.feature(binding.title().id());if(!selected.title().equals(binding.canonical()))throw new IOException("Progress refresh changed the selected identity");
        envelope=selected.envelope();api.log.secret(envelope);api.log.event("cloud_progress_envelope_refresh","cloud_progress","success",op,Diagnostics.object("same_selected_identity",true,"route",Diagnostics.route(reply.address())));
    }
    ResumeService.Cloud readBack(Diagnostics.Operation op)throws Exception{return ResumeService.parse(new ProviderDocuments(detail(op).text()),binding.title().id());}
    private PrimeApi.Reply detail(Diagnostics.Operation op)throws Exception{
        if(binding==null)throw new IOException("Progress session is closed");String address=binding.title().detail();
        if(!Objects.equals(URI.create(address).getHost(),URI.create(binding.origin()).getHost())||!Objects.equals(ProviderDocuments.id(address),binding.title().id()))throw new IOException("Progress detail identity changed");
        return request(address,null,siteCookie,"cloud_progress_readback",op);
    }
    private PrimeApi.Reply request(String address,byte[] body,String cookie,String stage,Diagnostics.Operation op)throws Exception{
        if(binding==null||!(body==null?PrimeApi.website(address)&&Objects.equals(URI.create(address).getHost(),URI.create(binding.origin()).getHost()):PrimeApi.mediaApi(address)&&Objects.equals(URI.create(address).getHost(),URI.create(binding.endpoint()).getHost())))throw new IOException("Untrusted progress destination");
        String attempt=UUID.randomUUID().toString();long began=SystemClock.elapsedRealtime();int status=0;HttpURLConnection connection=null;
        try{
            op.check();connection=(HttpURLConnection)new URL(address).openConnection();op.add(connection);connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(6000);connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent",api.userAgent);connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("Accept-Encoding","gzip");connection.setRequestProperty("Cache-Control","no-cache");
            connection.setRequestProperty("Origin",binding.origin());connection.setRequestProperty("Referer",binding.referer());if(!cookie.isEmpty())connection.setRequestProperty("Cookie",cookie);
            if(body!=null){connection.setRequestMethod("POST");connection.setRequestProperty("Content-Type","application/json");connection.setDoOutput(true);try(OutputStream output=connection.getOutputStream()){output.write(body);}}
            else connection.setRequestProperty("X-Requested-With","XMLHttpRequest");
            status=connection.getResponseCode();op.check();if(status>=300&&status<400)throw new IOException("Progress redirect refused; credentials were not forwarded");
            InputStream raw=status>=400?connection.getErrorStream():connection.getInputStream();byte[] bytes;
            if(raw==null)bytes=new byte[0];else try(InputStream input="gzip".equalsIgnoreCase(connection.getContentEncoding())?new GZIPInputStream(raw):raw;ByteArrayOutputStream output=new ByteArrayOutputStream()){
                byte[] buffer=new byte[16384];int count;while((count=input.read(buffer))!=-1){op.check();if(output.size()+count>8*1024*1024)throw new IOException("Progress response exceeds size limit");output.write(buffer,0,count);}bytes=output.toByteArray();}
            JSONObject value=null;try{if(bytes.length>0)value=new JSONObject(new String(bytes,StandardCharsets.UTF_8));}catch(JSONException ignored){}
            List<String> codes=value==null?List.of():pesCodes(value);
            api.log.event("cloud_progress_http",stage,status>=200&&status<300&&codes.isEmpty()?"success":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"method",body==null?"GET":"POST","duration_ms",SystemClock.elapsedRealtime()-began,"route",Diagnostics.route(address),"redirect_chain",new JSONArray().put(Diagnostics.object("route",Diagnostics.route(address),"http_status",status)),"request_bytes",body==null?0:body.length,"response_bytes",bytes.length,"server_error_codes",new JSONArray(codes),"protocol",shape(value),"cookie_binding","original_playback_session","current_cookie_jar_changed",false));
            if(status<200||status>=300||!codes.isEmpty())throw new Refused(status,codes);
            return new PrimeApi.Reply(bytes,address,status,connection.getContentType());
        }catch(Exception error){api.log.event("cloud_progress_request_error",stage,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status==0?null:status,"duration_ms",SystemClock.elapsedRealtime()-began,"route",Diagnostics.route(address),"exception",Diagnostics.exception(error)));throw error;}
        finally{if(connection!=null){op.remove(connection);connection.disconnect();}}
    }
    private static JSONObject shape(JSONObject value){JSONArray keys=new JSONArray();int other=0;if(value!=null)for(Iterator<String> it=value.keys();it.hasNext();){String key=it.next();if(Arrays.asList("sessionToken","callbackIntervalInSeconds","error","globalError","errors","code","errorCode","message","type").contains(key))keys.put(key);else other++;}return Diagnostics.object("json_object",value!=null,"known_fields",keys,"other_fields",other);}
    static List<String> pesCodes(JSONObject value){
        Set<String> codes=new LinkedHashSet<>();ArrayDeque<Object> stack=new ArrayDeque<>();stack.push(value);int visited=0;
        while(!stack.isEmpty()&&visited++<10000){Object next=stack.pop();if(next instanceof JSONObject object)for(Iterator<String> keys=object.keys();keys.hasNext();){String key=keys.next();Object item=object.opt(key);if(item instanceof JSONObject||item instanceof JSONArray)stack.push(item);else if(Arrays.asList("code","errorCode","errorType","type").contains(key)&&item instanceof String text&&text.matches("(?:pes\\.|envelope\\.refresh\\.|PRS|PV|Playback)[A-Za-z0-9_.:-]{1,140}"))codes.add(text);}else if(next instanceof JSONArray array)for(int i=0;i<array.length();i++){Object item=array.opt(i);if(item instanceof JSONObject||item instanceof JSONArray)stack.push(item);}}
        return List.copyOf(codes);
    }
    void clear(){binding=null;mediaCookie="";siteCookie="";envelope="";}
}
