package com.smoothprime.privateapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaDrm;
import android.os.SystemClock;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

/** Existing Smooth Prime wire contracts, with Android cookies/MediaDrm replacing Kodi services. */
final class PrimeApi {
    static final UUID WIDEVINE=UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed");
    static final String WEB_DEVICE="AOAGZA014O5RE";
    static final Set<String> DOMAINS=new HashSet<>(Arrays.asList("amazon.com","amazon.ca","amazon.com.mx","amazon.com.br",
        "amazon.co.uk","amazon.de","amazon.fr","amazon.it","amazon.es","amazon.nl","amazon.com.be","amazon.ie",
        "amazon.pl","amazon.se","amazon.com.tr","amazon.ae","amazon.sa","amazon.eg","amazon.in","amazon.co.jp",
        "amazon.com.au","amazon.sg","amazon.co.za","primevideo.com"));
    private static final Set<String> CLASSIC=new HashSet<>(Arrays.asList("ATVPDKIKX0DER","A1F83G8C2ARO7P","A1PA6795UKMFR9","A1VC38T7YXB528"));
    final Diagnostics log;
    Runnable catalogProgressChanged=()->{};
    private final SharedPreferences preferences;
    final String userAgent,deviceId;
    private final Context context;
    volatile Account account;
    final ProfileService profiles;
    final SelectedTitleMetadata selectedMetadata;
    record Reply(byte[] body,String address,int status,String contentType) { String text(){return new String(body,StandardCharsets.UTF_8);} }
    record Account(String market,String base,String endpoint,boolean global) {}
    record Catalog(List<ProviderDocuments.Title> titles,String next,boolean verified) {}
    record Subtitle(String url,String language,boolean forced) {}
    record Playback(String manifest,List<Subtitle> subtitles,String securityLevel,String quality,ProviderDocuments.Title title,WebPlayback session) {}
    static final class ServiceFailure extends IOException {
        final String stage;final int status;final List<String> codes;
        ServiceFailure(String stage,int status,List<String> codes){super("Amazon did not complete "+stage+" (HTTP "+status+").");this.stage=stage;this.status=status;this.codes=codes;}
    }
    static final class SignInRequired extends IOException { SignInRequired(){super("Amazon sign-in is not verified");} }
    PrimeApi(Context context,Diagnostics log,String userAgent){
        this.context=context;this.log=log;this.userAgent=userAgent;preferences=context.getSharedPreferences("account",Context.MODE_PRIVATE);
        String saved=preferences.getString("device","");if(saved.isEmpty()){saved=UUID.randomUUID().toString().replace("-","");preferences.edit().putString("device",saved).apply();}deviceId=saved;log.secret(deviceId);
        profiles=new ProfileService(context,this);
        selectedMetadata=new SelectedTitleMetadata(this);
    }
    static boolean validHttps(String address){
        try{URI u=new URI(address);return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getRawUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&!address.contains("\\")&&!Pattern.compile("[\\p{Cntrl} ]").matcher(address).find();}
        catch(Exception e){return false;}
    }
    static boolean website(String address){
        if(!validHttps(address))return false;String host=URI.create(address).getHost().toLowerCase(Locale.ROOT);
        if(host.equals("eu.account.amazon.com")||host.equals("apac.account.amazon.com"))return true;
        if(Arrays.asList("na.primevideo.com","eu.primevideo.com","fe.primevideo.com").contains(host))return true;
        if(host.startsWith("www."))host=host.substring(4);return DOMAINS.contains(host);
    }
    static boolean mediaApi(String address){
        if(!validHttps(address))return false;String h=URI.create(address).getHost();
        for(String domain:new String[]{"amazon.com","amazon.co.uk","amazon.de","amazon.co.jp","primevideo.com"})
            for(String prefix:new String[]{"atv-ps.","atv-ps-eu.","atv-ps-fe."})if(h.equals(prefix+domain))return true;
        return false;
    }
    static String playbackEndpoint(String website,String discoveredEndpoint)throws IOException{
        if(!website(website)||!mediaApi(discoveredEndpoint))throw new IOException("Unsupported playback account origin");
        String domain=URI.create(website).getHost().toLowerCase(Locale.ROOT);
        if(domain.startsWith("www."))domain=domain.substring(4);
        if(domain.matches("(?:na|eu|fe)\\.primevideo\\.com"))domain="primevideo.com";
        if(!DOMAINS.contains(domain))throw new IOException("Unsupported playback website domain");
        String regionHost=URI.create(discoveredEndpoint).getHost().split("\\.",2)[0];
        String endpoint="https://"+regionHost+"."+domain;
        if(!mediaApi(endpoint))throw new IOException("Unsupported playback service domain");
        return endpoint;
    }
    static boolean imageUrl(String address){return validHttps(address)&&Arrays.asList("m.media-amazon.com","images-na.ssl-images-amazon.com").contains(URI.create(address).getHost());}
    static boolean knownPublicHost(String host){return website("https://"+host)||mediaApi("https://"+host)||imageUrl("https://"+host);}
    boolean cookiePresent(String address){
        String cookies=CookieManager.getInstance().getCookie(address);if(cookies==null)return false;
        for(String c:cookies.split(";")){String k=c.trim().split("=",2)[0];if(k.equals("at-main")||k.startsWith("at-acb")||k.startsWith("at-"))return true;}
        return false;
    }
    boolean hasVerifiedAccount(){return preferences.getBoolean("session_verified",false);}
    void markVerified(boolean value){preferences.edit().putBoolean("session_verified",value).apply();}
    Account discover(Diagnostics.Operation op)throws Exception{
        Map<String,String> q=new LinkedHashMap<>();q.put("deviceTypeID","A28RQHJKHM2A2W");q.put("deviceID",deviceId);q.put("firmware","1");q.put("version","1");q.put("supportedLocales","en_US");q.put("format","json");
        JSONObject response=json(request("https://atv-ps.amazon.com/cdp/usage/v3/GetAppStartupConfig?"+query(q),null,headers(),"region_discovery",op,8*1024*1024),op,"region_discovery");
        log.event("region_structure","region_discovery","observed",op,shape(response));
        JSONObject territory=response.getJSONObject("territoryConfig"),customer=response.getJSONObject("customerConfig");
        String market=territory.getString("avMarketplace"),site=territory.getString("defaultVideoWebsite");
        if(!market.matches("[A-Z0-9]{8,32}")||!website(site))throw new IOException("Unsupported Amazon account discovery structure");
        String region=customer.getString("homeRegion").toUpperCase(Locale.ROOT);
        String suffix=switch(region){case "NA"->"";case "EU"->"-eu";case "FE"->"-fe";default->throw new IOException("Unsupported account region");};
        String host=URI.create(site).getHost().replaceFirst("^www\\.","");
        if(host.matches("(?:na|eu|fe)\\.primevideo\\.com"))host="primevideo.com";
        String endpoint="https://atv-ps"+suffix+"."+host;
        if(!mediaApi(endpoint))throw new IOException("Unsupported Amazon media endpoint");
        String savedOrigin=preferences.getString("verified_origin","");
        Account result=new Account(market,hasVerifiedAccount()&&website(savedOrigin)?savedOrigin:"https://www."+host,endpoint,!CLASSIC.contains(market));
        account=result;
        log.event("account_region","region_discovery","success",op,Diagnostics.object("website",Diagnostics.route(result.base()),"media_endpoint",Diagnostics.route(endpoint),"catalog_class",result.global()?"global":"classic","private_identifiers_omitted",true));
        return result;
    }
    Catalog catalog(String requested,Diagnostics.Operation op,boolean verify)throws Exception{
        String url=requested.isEmpty()?"https://www.primevideo.com/storefront":requested;
        if(!website(url))throw new IOException("Untrusted catalog address");
        Reply reply=request(url,null,headers("Accept","text/html,application/json"),verify?"session_verify":"catalog",op,8*1024*1024);
        ProviderDocuments doc=new ProviderDocuments(reply.text());
        log.event("catalog_document","catalog_parse","observed",op,doc.facts());
        boolean authenticated=!doc.signInForm&&doc.signedIn&&cookiePresent(reply.address());
        if(verify&&!authenticated)throw new SignInRequired();
        if(doc.signInForm)throw new SignInRequired();
        if(authenticated&&account!=null){String actualOrigin="https://"+URI.create(reply.address()).getHost();account=new Account(account.market(),actualOrigin,account.endpoint(),account.global());preferences.edit().putString("verified_origin",actualOrigin).apply();}
        List<ProviderDocuments.Title> titles=doc.catalog(reply.address());
        // First private milestone: a provider storefront, not a fabricated Prime-only catalog.
        if(titles.isEmpty())throw new IOException("Amazon returned no recognized catalog cards. Save the diagnostic report.");
        if(doc.truncated)throw new IOException("Amazon catalog exceeded parser limits.");
        log.event("catalog_ready","catalog_parse","success",op,Diagnostics.object("cards",titles.size(),"session_verified",authenticated,"pagination_link_present",!doc.nextPage(reply.address()).isEmpty(),"scope","provider_storefront_first_page","detail_link_resolution",doc.catalogLinkFacts()));
        return new Catalog(titles,doc.nextPage(reply.address()),authenticated);
    }
    String drmLevel(Diagnostics.Operation op)throws Exception{
        MediaDrm drm=new MediaDrm(WIDEVINE);
        try{
            String level=drm.getPropertyString("securityLevel");
            log.event("drm_environment","drm_capability","observed",op,Diagnostics.object("scheme","Widevine","security_level",level,
                "vendor",drm.getPropertyString("vendor"),"version",drm.getPropertyString("version"),"hdcp_level",android.os.Build.VERSION.SDK_INT>=28?drm.getConnectedHdcpLevel():null,"max_hdcp_level",android.os.Build.VERSION.SDK_INT>=28?drm.getMaxHdcpLevel():null));
            return level;
        }finally{drm.release();}
    }
    Playback prepare(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        if(hasVerifiedAccount())profiles.ensure(op);
        if(account==null)discover(op);
        String level=drmLevel(op);
        AndroidPlaybackCapabilities capabilities=AndroidPlaybackCapabilities.read(context,level,log,op);
        WebPlayback session=new WebPlayback(this,title,level,capabilities.quality(),capabilities);
        try{return session.prepare(op);}catch(Exception error){session.close();throw error;}
    }
    Playback preview(ProviderDocuments.Title title,Diagnostics.Operation op)throws Exception{
        if(hasVerifiedAccount())profiles.ensure(op);
        if(account==null)discover(op);op.check();
        String level=drmLevel(op);AndroidPlaybackCapabilities capabilities=AndroidPlaybackCapabilities.read(context,level,log,op);
        WebPlayback session=new WebPlayback(this,title,level,capabilities.quality(),capabilities);
        try{Playback value=session.preparePreview(op);op.check();if(value==null)session.close();return value;}catch(Exception error){session.close();throw error;}
    }
    byte[] license(Playback selected,byte[] challenge,Diagnostics.Operation op)throws Exception{
        if(selected.session()==null)throw new IOException("No selected-title playback session");
        return selected.session().license(challenge,op);
    }
    byte[] image(String url,Diagnostics.Operation op)throws Exception{if(!imageUrl(url))throw new IOException("Untrusted image URL");return request(url,null,headers(),"artwork",op,12*1024*1024).body();}
    Reply request(String address,byte[] body,Map<String,String> headers,String stage,Diagnostics.Operation op,int limit)throws Exception{
        boolean media=mediaApi(address),art=imageUrl(address);String initialHost=URI.create(address).getHost();
        if(!media&&!art&&!website(address))throw new IOException("Untrusted request destination");
        String current=address;JSONArray redirects=new JSONArray();String attempt=UUID.randomUUID().toString();long begin=SystemClock.elapsedRealtime();
        try{
            for(int redirect=0;redirect<=8;redirect++){
                op.check();HttpURLConnection connection=(HttpURLConnection)new URL(current).openConnection();op.add(connection);
                try{
                    connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(15000);connection.setReadTimeout(20000);
                    connection.setRequestProperty("User-Agent",userAgent);connection.setRequestProperty("Accept-Encoding","gzip");
                    connection.setRequestProperty("Accept","application/json");
                    for(var h:headers.entrySet())connection.setRequestProperty(h.getKey(),h.getValue());
                    boolean authenticationCookiePresent=!art&&cookiePresent(current);
                    if(!art){String cookie=CookieManager.getInstance().getCookie(current);if(cookie!=null&&!cookie.isEmpty()){connection.setRequestProperty("Cookie",cookie);for(String entry:cookie.split(";")){String[] parts=entry.trim().split("=",2);if(parts.length==2)log.secret(parts[1]);}}}
                    if(media&&account!=null){if(!headers.containsKey("Origin"))connection.setRequestProperty("Origin",account.base());if(!headers.containsKey("Referer"))connection.setRequestProperty("Referer",account.base()+"/");}
                    if(body!=null){connection.setRequestMethod("POST");connection.setDoOutput(true);try(OutputStream output=connection.getOutputStream()){output.write(body);}}
                    int status=connection.getResponseCode();op.check();
                    if(!art)for(var h:connection.getHeaderFields().entrySet())if(h.getKey()!=null&&h.getKey().equalsIgnoreCase("Set-Cookie"))for(String cookie:h.getValue())CookieManager.getInstance().setCookie(current,cookie);
                    redirects.put(Diagnostics.object("route",Diagnostics.route(current),"http_status",status));
                    if(status>=300&&status<=399){
                        String target=ProviderDocuments.resolve(current,connection.getHeaderField("Location"));
                        // Amazon's declared profile switch sets its cookie and redirects. Do
                        // not forward the POST or its tokens; ProfileService verifies with GET.
                        if(body!=null&&stage.equals("profile_switch")&&(status==302||status==303)){
                            log.event("profile_action_redirect",stage,"observed",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"method","POST","request_bytes",body.length,"duration_ms",SystemClock.elapsedRealtime()-begin,"redirect_chain",redirects,"target",Diagnostics.route(target),"redirect_target_recognized",website(target),"redirect_followed",false,"post_body_forwarded",false,"fresh_profile_verification_required",true));
                            return new Reply(new byte[0],current,status,connection.getContentType());
                        }
                        if(stage.startsWith("menu_")&&body!=null)log.event("menu_redirect_rejected",stage,"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"source",Diagnostics.route(current),"target",Diagnostics.route(target),"post_body_forwarded",false));
                        if(body!=null||media||art||!website(target))throw new IOException("Unsupported provider redirect; credentials were not forwarded");
                        current=target;continue;
                    }
                    InputStream raw=status>=400?connection.getErrorStream():connection.getInputStream();
                    byte[] bytes;
                    if(raw==null)bytes=new byte[0];else try(InputStream input="gzip".equalsIgnoreCase(connection.getContentEncoding())?new GZIPInputStream(raw):raw;ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buffer=new byte[16384];int read;while((read=input.read(buffer))!=-1){op.check();if(out.size()+read>limit)throw new IOException("Provider response exceeded size limit");out.write(buffer,0,read);}bytes=out.toByteArray();}
                    List<String> codes=errorCodes(bytes);
                    log.event("http_request",stage,status>=200&&status<300&&codes.isEmpty()?"success":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"method",connection.getRequestMethod(),"request_bytes",body==null?0:body.length,"authentication_cookie_present",authenticationCookiePresent,
                        "origin",headers.containsKey("Origin")?Diagnostics.route(headers.get("Origin")):media&&account!=null?Diagnostics.route(account.base()):null,
                        "duration_ms",SystemClock.elapsedRealtime()-begin,"redirect_chain",redirects,"response_bytes",bytes.length,"content_type",contentKind(connection.getContentType()),"server_error_codes",new JSONArray(codes),"server_errors",media?safeErrors(bytes):new JSONArray()));
                    if(status<200||status>=300)throw new ServiceFailure(stage,status,codes);
                    return new Reply(bytes,current,status,connection.getContentType());
                }finally{op.remove(connection);connection.disconnect();}
            }
            throw new IOException("Provider redirect limit exceeded");
        }catch(Exception e){log.event("request_exception",stage,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-begin,"route",Diagnostics.route(address),"redirect_chain",redirects,"exception",Diagnostics.exception(e)));throw e;}
    }
    JSONObject json(Reply response,Diagnostics.Operation op,String stage)throws Exception{
        JSONObject value;
        try{value=new JSONObject(response.text());registerPrivate(value);}
        catch(JSONException error){log.event("json_decode_failed",stage,"failure",op,Diagnostics.object("http_status",response.status(),"response_bytes",response.body().length,"exception",Diagnostics.exception(error)));throw error;}
        List<String> errors=errorCodes(response.body());
        JSONObject by=value.optJSONObject("errorsByResource");boolean failed=failure(value.opt("globalError"))||failure(value.opt("error"))||failure(value.opt("errors"))||(by!=null&&(failure(by.opt("PlaybackUrls"))||failure(by.opt("AudioVideoUrls"))||failure(by.opt("Widevine2License"))));
        for(String key:new String[]{"vodPlaylistedPlaybackUrls","widevineLicense"}){JSONObject resource=value.optJSONObject(key);if(resource!=null&&(failure(resource.opt("error"))||failure(resource.opt("errors"))||Boolean.FALSE.equals(resource.opt("ok"))))failed=true;}
        log.event(failed?"provider_refusal":"media_protocol_parsed",stage,failed?"failure":"success",op,Diagnostics.object("http_status",response.status(),"server_error_codes",new JSONArray(errors),"server_errors",failed?safeErrors(response.body()):new JSONArray(),"protocol",shape(value)));
        if(failed)throw new ServiceFailure(stage,response.status(),errors);
        return value;
    }
    static boolean failure(Object value){return value!=null&&value!=JSONObject.NULL&&(!(value instanceof JSONObject o)||o.length()>0)&&(!(value instanceof JSONArray a)||a.length()>0)&&(!(value instanceof String s)||!s.isEmpty())&&!Boolean.FALSE.equals(value);}
    private void registerPrivate(Object value){
        ArrayDeque<Object> stack=new ArrayDeque<>();stack.push(value);int count=0;
        while(!stack.isEmpty()&&count++<100000){Object item=stack.pop();if(item instanceof JSONObject object){Iterator<String> keys=object.keys();while(keys.hasNext()){String key=keys.next();Object v=object.opt(key);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(v);
            else if(v instanceof String text&&key.toLowerCase(Locale.ROOT).matches(".*(?:token|cookie|customer|device|secret|envelope|license|challenge|account|email).*"))log.secret(text);}}
            else if(item instanceof JSONArray array)for(int i=0;i<array.length();i++){Object v=array.opt(i);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(v);}}
    }
    private JSONArray safeErrors(byte[] bytes){
        JSONArray result=new JSONArray();
        try{Object root=new JSONTokener(new String(bytes,StandardCharsets.UTF_8)).nextValue();registerPrivate(root);ArrayDeque<Object[]> stack=new ArrayDeque<>();stack.push(new Object[]{root,false});int count=0;
            while(!stack.isEmpty()&&count++<10000&&result.length()<12){Object[] entry=stack.pop();Object value=entry[0];boolean inError=(boolean)entry[1];
                if(value instanceof JSONObject object){JSONObject safe=new JSONObject();Iterator<String> keys=object.keys();while(keys.hasNext()){String key=keys.next();Object v=object.opt(key);boolean childError=inError||key.toLowerCase(Locale.ROOT).contains("error");
                    if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,childError});else if(inError&&Arrays.asList("errorCode","error_code","code","type","message","reason").contains(key)&&v instanceof String text)Diagnostics.put(safe,key,log.safeMessage(text));}
                    if(safe.length()>0)result.put(safe);
                }else if(value instanceof JSONArray array)for(int i=0;i<array.length();i++){Object v=array.opt(i);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,inError});}}
        }catch(Exception ignored){}return result;
    }
    static JSONObject shape(JSONObject value){
        JSONArray keys=new JSONArray();int other=0;Set<String> known=new HashSet<>(Arrays.asList("territoryConfig","customerConfig","playbackUrls","audioVideoUrls","subtitleUrls","forcedNarratives","widevine2License","errorsByResource","error","errors","message","code","type","urlSets","defaultUrlSetId","license","globalError","globalParameters","playbackEnvelope","vodPlaylistedPlaybackUrlsRequest","widevineServiceCertificateRequest","timedTextUrlsRequest","playbackDataRequest","auditPingsRequest","transitionTimecodesRequest","vodPlaylistedPlaybackUrls","widevineServiceCertificate","widevineLicense","sessionization","timedTextUrls","result","ok"));
        Iterator<String> iter=value.keys();while(iter.hasNext()){String k=iter.next();if(known.contains(k))keys.put(k);else other++;}return Diagnostics.object("known_fields",keys,"other_fields",other);
    }
    static List<String> errorCodes(byte[] body){
        LinkedHashSet<String> codes=new LinkedHashSet<>();
        try{ArrayDeque<Object> stack=new ArrayDeque<>();stack.push(new JSONTokener(new String(body,StandardCharsets.UTF_8)).nextValue());int count=0;
            while(!stack.isEmpty()&&count++<10000){Object n=stack.pop();if(n instanceof JSONObject o){Iterator<String> keys=o.keys();while(keys.hasNext()){String key=keys.next();Object v=o.opt(key);
                if(v instanceof JSONObject||v instanceof JSONArray)stack.push(v);else if(Arrays.asList("errorCode","error_code","code","type","errorType").contains(key)&&v instanceof String s&&s.matches("(?:PRS|PR|PV|DRM|Widevine|NoRights|License|Invalid|Not|Denied|Forbidden|Playback)[A-Za-z0-9_.:-]{0,140}"))codes.add(s);}}
                else if(n instanceof JSONArray a)for(int i=0;i<a.length();i++){Object v=a.opt(i);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(v);}}
        }catch(Exception ignored){}
        return new ArrayList<>(codes);
    }
    static Map<String,String> headers(String... fields){Map<String,String> map=new LinkedHashMap<>();for(int i=0;i+1<fields.length;i+=2)map.put(fields[i],fields[i+1]);return map;}
    static String query(Map<String,String> fields){List<String> out=new ArrayList<>();try{for(var e:fields.entrySet())out.add(URLEncoder.encode(e.getKey(),"UTF-8")+"="+URLEncoder.encode(e.getValue(),"UTF-8"));}catch(UnsupportedEncodingException e){throw new AssertionError(e);}return String.join("&",out);}
    static String contentKind(String raw){if(raw==null)return "unknown";String value=raw.split(";",2)[0];return Arrays.asList("text/html","application/json","text/plain","application/octet-stream","image/jpeg","image/png","image/webp").contains(value)?value:"other";}
}
