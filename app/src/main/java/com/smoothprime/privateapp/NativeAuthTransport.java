package com.smoothprime.privateapp;

import android.os.*;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

/** Exact declared Amazon form transport; no browser and no changes to playback HTTP. */
final class NativeAuthTransport {
    record Reply(byte[] body,String address,int status,String contentType) {}
    private final PrimeApi api;private final Handler main=new Handler(Looper.getMainLooper());
    NativeAuthTransport(PrimeApi api){this.api=api;}
    static boolean authAction(String source,String target){try{return PrimeApi.website(source)&&PrimeApi.website(target)&&!URI.create(target).getHost().endsWith("primevideo.com")&&origin(source).equals(origin(target))&&URI.create(target).getPath().startsWith("/ap/");}catch(Exception e){return false;}}
    static String origin(String url){URI u=URI.create(url);return u.getScheme()+"://"+u.getHost();}
    private static boolean securityImage(String url){return PrimeApi.validHttps(url)&&(PrimeApi.website(url)||PrimeApi.imageUrl(url)||URI.create(url).getHost().equals("opfcaptcha-prod.s3.amazonaws.com"));}
    private void setCookie(String url,String cookie,Diagnostics.Operation op)throws Exception{String first=cookie.split(";",2)[0];int at=first.indexOf('=');if(at>=0)api.log.secret(first.substring(at+1));CompletableFuture<Boolean> done=new CompletableFuture<>();main.post(()->CookieManager.getInstance().setCookie(url,cookie,done::complete));while(true){op.check();try{boolean accepted=done.get(100,TimeUnit.MILLISECONDS);api.log.event("native_signin_cookie_update","native_signin_session",accepted?"success":"failure",op,Diagnostics.object("route",Diagnostics.route(url),"cookie_name",api.log.safeMessage(at<0?"invalid":first.substring(0,at)),"accepted",accepted,"values_logged",false));return;}catch(TimeoutException waiting){}}}
    Reply get(String address,Diagnostics.Operation op)throws Exception{return request(address,null,"",false,op);}
    byte[] image(String address,Diagnostics.Operation op)throws Exception{return request(address,null,"",true,op).body();}
    Reply submit(String source,String target,List<Map.Entry<String,String>> fields,Diagnostics.Operation op)throws Exception{
        if(!authAction(source,target))throw new IOException("Amazon form action was not a same-origin account action");List<String> encoded=new ArrayList<>();for(var field:fields){api.log.secret(field.getValue());encoded.add(URLEncoder.encode(field.getKey(),StandardCharsets.UTF_8)+"="+URLEncoder.encode(field.getValue(),StandardCharsets.UTF_8));}
        byte[] body=String.join("&",encoded).getBytes(StandardCharsets.UTF_8);try{return request(target,body,source,false,op);}finally{Arrays.fill(body,(byte)0);encoded.clear();}
    }
    private Reply request(String address,byte[] body,String source,boolean image,Diagnostics.Operation op)throws Exception{
        if(!(image?securityImage(address):PrimeApi.website(address)))throw new IOException("Untrusted Amazon sign-in destination");String current=address,attempt=UUID.randomUUID().toString(),stage=image?"native_signin_image":body==null?"native_signin_read":"native_signin_submit";byte[] data=body;long started=SystemClock.elapsedRealtime();JSONArray chain=new JSONArray();
        try{for(int redirects=0;redirects<=8;redirects++){
            op.check();HttpURLConnection connection=(HttpURLConnection)new URL(current).openConnection();op.add(connection);
            try{connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);connection.setConnectTimeout(15000);connection.setReadTimeout(20000);connection.setRequestProperty("User-Agent",api.userAgent);connection.setRequestProperty("Accept",image?"image/*":"text/html,application/xhtml+xml");connection.setRequestProperty("Accept-Language","en-US,en;q=0.9");connection.setRequestProperty("Accept-Encoding","gzip");String cookies=CookieManager.getInstance().getCookie(current);if(cookies!=null&&!cookies.isEmpty()){connection.setRequestProperty("Cookie",cookies);for(String cookie:cookies.split(";")){int at=cookie.indexOf('=');if(at>=0)api.log.secret(cookie.substring(at+1).trim());}}
                if(data!=null){connection.setRequestMethod("POST");connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded");connection.setRequestProperty("Origin",origin(source));connection.setRequestProperty("Referer",source);connection.setFixedLengthStreamingMode(data.length);try(OutputStream out=connection.getOutputStream()){out.write(data);}}
                int status=connection.getResponseCode();op.check();if(PrimeApi.website(current))for(var header:connection.getHeaderFields().entrySet())if(header.getKey()!=null&&header.getKey().equalsIgnoreCase("Set-Cookie"))for(String cookie:header.getValue())setCookie(current,cookie,op);
                chain.put(Diagnostics.object("route",Diagnostics.route(current),"http_status",status));
                if(status>=300&&status<400){String location=connection.getHeaderField("Location"),target=location==null?"":URI.create(current).resolve(location).toString();boolean allowed=image?securityImage(target):PrimeApi.website(target),preserves=data!=null&&(status==307||status==308);if(preserves)allowed&=authAction(current,target);api.log.event("native_signin_redirect",stage,allowed?"observed":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"source",Diagnostics.route(current),"target",Diagnostics.route(target),"body_forwarded",allowed&&preserves,"duration_ms",SystemClock.elapsedRealtime()-started));if(!allowed)throw new IOException("Amazon sign-in redirect was rejected");if(data!=null&&!preserves){if(status!=301&&status!=302&&status!=303)throw new IOException("Unsupported Amazon form redirect");data=null;}current=target;continue;}
                int limit=image?4*1024*1024:8*1024*1024;InputStream stream=status>=400?connection.getErrorStream():connection.getInputStream();byte[] bytes;if(stream==null)bytes=new byte[0];else try(InputStream input="gzip".equalsIgnoreCase(connection.getContentEncoding())?new GZIPInputStream(stream):stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[16384];int n;while((n=input.read(buffer))!=-1){op.check();if(out.size()+n>limit)throw new IOException("Amazon sign-in response exceeded bounds");out.write(buffer,0,n);}bytes=out.toByteArray();}
                String content=Objects.toString(connection.getContentType(),"");api.log.event("native_signin_http",stage,status>=200&&status<400?"success":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"method",connection.getRequestMethod(),"request_bytes",data==null?0:data.length,"response_bytes",bytes.length,"content_type",content.split(";",2)[0],"route",Diagnostics.route(current),"redirect_chain",chain,"duration_ms",SystemClock.elapsedRealtime()-started));
                if(image&&status!=200)throw new IOException("Amazon security image was unavailable");if(!image&&!content.toLowerCase(Locale.ROOT).contains("html"))throw new IOException("Amazon did not return an account form");return new Reply(bytes,current,status,content);
            }finally{op.remove(connection);connection.disconnect();}
        }throw new IOException("Amazon sign-in redirect limit exceeded");}catch(Exception error){api.log.event("native_signin_request_error",stage,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(current),"redirect_chain",chain,"duration_ms",SystemClock.elapsedRealtime()-started,"exception",Diagnostics.exception(error)));throw error;}
    }
}
