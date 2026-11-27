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
    private final SharedPreferences preferences;
    final String userAgent,deviceId;
    private final Context context;
    volatile Account account;
    record Reply(byte[] body,String address,int status,String contentType) { String text(){return new String(body,StandardCharsets.UTF_8);} }
    record Account(String market,String base,String endpoint,boolean global) {}
    record Catalog(List<ProviderDocuments.Title> titles,String next,boolean verified) {}
    record Subtitle(String url,String language,boolean forced) {}
    record Playback(String manifest,List<Subtitle> subtitles,String securityLevel,String quality,ProviderDocuments.Title title) {}
    static final class ServiceFailure extends IOException {
        final String stage;final int status;final List<String> codes;
        ServiceFailure(String stage,int status,List<String> codes){super("Amazon did not complete "+stage+" (HTTP "+status+").");this.stage=stage;this.status=status;this.codes=codes;}
    }
    static final class SignInRequired extends IOException { SignInRequired(){super("Amazon sign-in is not verified");} }
    PrimeApi(Context context,Diagnostics log,String userAgent){
        this.context=context;this.log=log;this.userAgent=userAgent;preferences=context.getSharedPreferences("account",Context.MODE_PRIVATE);
        String saved=preferences.getString("device","");if(saved.isEmpty()){saved=UUID.randomUUID().toString().replace("-","");preferences.edit().putString("device",saved).apply();}deviceId=saved;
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
        JSONObject response=json(request("https://atv-ps.amazon.com/cdp/usage/v3/GetAppStartupConfig?"+query(q),null,headers(),"region_discovery",op,8*1024*1024));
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
        Account result=new Account(market,"https://www."+host,endpoint,!CLASSIC.contains(market));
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
        List<ProviderDocuments.Title> titles=doc.catalog(reply.address());
        // First private milestone: a provider storefront, not a fabricated Prime-only catalog.
        if(titles.isEmpty())throw new IOException("Amazon returned no recognized catalog cards. Save the diagnostic report.");
        if(doc.truncated)throw new IOException("Amazon catalog exceeded parser limits.");
        log.event("catalog_ready","catalog_parse","success",op,Diagnostics.object("cards",titles.size(),"session_verified",authenticated,"pagination_link_present",!doc.nextPage(reply.address()).isEmpty(),"scope","provider_storefront_first_page"));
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
        if(account==null)discover(op);
        String level=drmLevel(op);String quality=level.equals("L1")?(supportsUhd(op)?"UHD":"HD"):"SD";
        JSONObject value=json(request(resourceAddress(title.id(),"PlaybackUrls,SubtitleUrls,ForcedNarratives,TransitionTimecodes",level,quality),new byte[0],headers(),"playback_resources",op,8*1024*1024));
        log.event("media_protocol_structure","playback_resources","observed",op,shape(value));
        JSONObject playback=value.optJSONObject("playbackUrls");String manifest="";int count=0;
        if(playback!=null){
            JSONObject sets=playback.optJSONObject("urlSets");
            if(sets!=null){List<String> order=new ArrayList<>();String defaultId=playback.optString("defaultUrlSetId");if(sets.has(defaultId))order.add(defaultId);sets.keys().forEachRemaining(k->{if(!order.contains(k))order.add(k);});
                for(String key:order){JSONObject item=sets.optJSONObject(key);if(item==null)continue;JSONObject urls=item.optJSONObject("urls");JSONObject m=urls==null?item:urls.optJSONObject("manifest");if(m==null)continue;String candidate=m.optString("url");if(validHttps(candidate)){count++;if(manifest.isEmpty())manifest=candidate;}}
            }
        }
        if(manifest.isEmpty()){
            JSONObject av=value.optJSONObject("audioVideoUrls");JSONArray sets=av==null?null:av.optJSONArray("avCdnUrlSets");
            if(sets!=null)for(int i=0;i<sets.length();i++){JSONObject set=sets.optJSONObject(i);JSONArray list=set==null?null:set.optJSONArray("avUrlInfoList");if(list==null)continue;
                for(int j=0;j<list.length();j++){JSONObject m=list.optJSONObject(j);String candidate=m==null?"":m.optString("url");if(validHttps(candidate)){count++;if(manifest.isEmpty())manifest=candidate;}}}
        }
        if(manifest.isEmpty())throw new IOException("Amazon returned no supported DASH manifest.");
        List<Subtitle> subs=new ArrayList<>();
        for(String key:new String[]{"subtitleUrls","forcedNarratives"}){JSONArray list=value.optJSONArray(key);if(list==null)continue;for(int i=0;i<list.length();i++){JSONObject item=list.optJSONObject(i);if(item!=null&&validHttps(item.optString("url")))subs.add(new Subtitle(item.getString("url"),item.optString("languageCode","und"),key.equals("forcedNarratives")));}}
        log.event("playback_resources_ready","resource_selection","success",op,Diagnostics.object("manifest_candidates",count,"manifest",Diagnostics.route(manifest),"exact_provider_url",true,"requested_quality",quality,"subtitles",subs.size(),"security_level",level));
        return new Playback(manifest,subs,level,quality,title);
    }
    String resourceAddress(String id,String wanted,String level,String quality)throws IOException{
        if(account==null||!id.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,249}"))throw new IOException("Invalid playback account/title context");
        Map<String,String> p=new LinkedHashMap<>();
        p.put("asin",id);p.put("deviceTypeID",WEB_DEVICE);p.put("firmware","1");p.put("deviceID",deviceId);p.put("marketplaceID",account.market());p.put("format","json");p.put("version","2");p.put("gascEnabled",Boolean.toString(account.global()));
        p.put("resourceUsage","ImmediateConsumption");p.put("consumptionType","Streaming");p.put("deviceDrmOverride","CENC");p.put("deviceStreamingTechnologyOverride","DASH");p.put("deviceProtocolOverride","Https");p.put("deviceBitrateAdaptationsOverride","CVBR,CBR");p.put("audioTrackId","all");p.put("languageFeature","MLFv2");p.put("videoMaterialType","Feature");p.put("desiredResources",wanted);p.put("supportedDRMKeyScheme","DUAL_KEY");p.put("deviceVideoQualityOverride",quality);
        if(level.equals("L1")){p.put("operatingSystemName","Windows");p.put("deviceVideoCodecOverride",quality.equals("UHD")?"H264,H265":"H264");p.put("deviceHdrFormatsOverride","None");}
        if(wanted.contains("SubtitleUrls"))p.put("subtitleFormat","TTMLv2");
        return account.endpoint()+"/cdp/catalog/GetPlaybackResources?"+query(p);
    }
    byte[] license(Playback selected,byte[] challenge,Diagnostics.Operation op)throws Exception{
        if(challenge.length==0||challenge.length>1024*1024)throw new IOException("Invalid Widevine challenge size");
        String encoded=android.util.Base64.encodeToString(challenge,android.util.Base64.NO_WRAP);
        JSONObject value=json(request(resourceAddress(selected.title().id(),"Widevine2License",selected.securityLevel(),selected.quality()),query(headers("widevine2Challenge",encoded)).getBytes(StandardCharsets.UTF_8),
            headers("Content-Type","application/octet-stream"),"widevine_license",op,4*1024*1024));
        log.event("license_protocol_structure","widevine_license","observed",op,shape(value));
        JSONObject wrapped=value.optJSONObject("widevine2License");String license=wrapped==null?"":wrapped.optString("license");
        if(license.isEmpty())throw new IOException("Amazon did not grant a Widevine license.");
        byte[] decoded=android.util.Base64.decode(license,android.util.Base64.DEFAULT);
        if(decoded.length==0||decoded.length>2*1024*1024)throw new IOException("Invalid Widevine license size");
        log.event("license_received","widevine_license","success",op,Diagnostics.object("challenge_bytes",challenge.length,"license_bytes",decoded.length));return decoded;
    }
    byte[] image(String url,Diagnostics.Operation op)throws Exception{if(!imageUrl(url))throw new IOException("Untrusted image URL");return request(url,null,headers(),"artwork",op,12*1024*1024).body();}
    private boolean supportsUhd(Diagnostics.Operation op){
        boolean secureHevc=false,display4k=false;
        try{
            android.media.MediaFormat format=android.media.MediaFormat.createVideoFormat("video/hevc",3840,2160);
            format.setFeatureEnabled(android.media.MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback,true);
            secureHevc=new android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).findDecoderForFormat(format)!=null;
            android.hardware.display.DisplayManager displays=(android.hardware.display.DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE);
            android.view.Display display=displays.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if(display!=null){android.view.Display.Mode mode=display.getMode();display4k=Math.max(mode.getPhysicalWidth(),mode.getPhysicalHeight())>=3840&&Math.min(mode.getPhysicalWidth(),mode.getPhysicalHeight())>=2160;}
        }catch(Exception e){log.event("uhd_capability_probe","drm_capability","failure",op,Diagnostics.exception(e));}
        log.event("uhd_capability","drm_capability","observed",op,Diagnostics.object("secure_hevc_2160p_decoder",secureHevc,"current_display_2160p",display4k,"provider_authorization_established",false));
        return secureHevc&&display4k;
    }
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
                    if(!art){String cookie=CookieManager.getInstance().getCookie(current);if(cookie!=null&&!cookie.isEmpty())connection.setRequestProperty("Cookie",cookie);}
                    if(media&&account!=null){connection.setRequestProperty("Origin",account.base());connection.setRequestProperty("Referer",account.base()+"/");}
                    if(body!=null){connection.setRequestMethod("POST");connection.setDoOutput(true);try(OutputStream output=connection.getOutputStream()){output.write(body);}}
                    int status=connection.getResponseCode();op.check();
                    if(!art)for(var h:connection.getHeaderFields().entrySet())if(h.getKey()!=null&&h.getKey().equalsIgnoreCase("Set-Cookie"))for(String cookie:h.getValue())CookieManager.getInstance().setCookie(current,cookie);
                    redirects.put(Diagnostics.object("route",Diagnostics.route(current),"http_status",status));
                    if(status>=300&&status<=399){
                        String target=ProviderDocuments.resolve(current,connection.getHeaderField("Location"));
                        if(body!=null||media||art||!website(target))throw new IOException("Unsupported provider redirect; credentials were not forwarded");
                        current=target;continue;
                    }
                    InputStream raw=status>=400?connection.getErrorStream():connection.getInputStream();
                    byte[] bytes;
                    if(raw==null)bytes=new byte[0];else try(InputStream input="gzip".equalsIgnoreCase(connection.getContentEncoding())?new GZIPInputStream(raw):raw;ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buffer=new byte[16384];int read;while((read=input.read(buffer))!=-1){op.check();if(out.size()+read>limit)throw new IOException("Provider response exceeded size limit");out.write(buffer,0,read);}bytes=out.toByteArray();}
                    List<String> codes=errorCodes(bytes);
                    log.event("http_request",stage,status>=200&&status<300?"success":"failure",op,Diagnostics.object("attempt_id",attempt,"http_status",status,"duration_ms",SystemClock.elapsedRealtime()-begin,"redirect_chain",redirects,"response_bytes",bytes.length,"content_type",contentKind(connection.getContentType()),"server_error_codes",new JSONArray(codes)));
                    if(status<200||status>=300)throw new ServiceFailure(stage,status,codes);
                    return new Reply(bytes,current,status,connection.getContentType());
                }finally{op.remove(connection);connection.disconnect();}
            }
            throw new IOException("Provider redirect limit exceeded");
        }catch(Exception e){log.event("request_exception",stage,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"duration_ms",SystemClock.elapsedRealtime()-begin,"route",Diagnostics.route(address),"redirect_chain",redirects,"exception",Diagnostics.exception(e)));throw e;}
    }
    private JSONObject json(Reply response)throws Exception{
        JSONObject value=new JSONObject(response.text());
        List<String> errors=errorCodes(response.body());
        JSONObject by=value.optJSONObject("errorsByResource");boolean failed=value.has("error")||value.has("errors")||(by!=null&&(by.has("PlaybackUrls")||by.has("AudioVideoUrls")||by.has("Widevine2License")));
        if(failed){log.event("provider_refusal","media_protocol","failure",null,Diagnostics.object("http_status",response.status(),"server_error_codes",new JSONArray(errors),"protocol",shape(value)));throw new ServiceFailure("media protocol",response.status(),errors);}
        return value;
    }
    static JSONObject shape(JSONObject value){
        JSONArray keys=new JSONArray();int other=0;Set<String> known=new HashSet<>(Arrays.asList("territoryConfig","customerConfig","playbackUrls","audioVideoUrls","subtitleUrls","forcedNarratives","widevine2License","errorsByResource","error","errors","message","code","type","urlSets","defaultUrlSetId","license"));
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
