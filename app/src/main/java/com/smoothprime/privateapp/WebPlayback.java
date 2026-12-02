package com.smoothprime.privateapp;

import android.os.Build;
import org.json.*;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Provider-published envelope/session protocol. DRM and decoding stay native to Android. */
final class WebPlayback {
    static final String REVISION="android-envelope-session-v2-site-domain";
    private final PrimeApi api;
    private final Diagnostics log;
    private final PrimeApi.Account account;
    private final ProviderDocuments.Title selected;
    private final String level,quality;
    private String envelope="",canonical="",handoff="",certificate="",origin="",referer="",endpoint="";
    private boolean preview;
    private final AndroidPlaybackCapabilities capabilities;
    private final String progressScope;
    record ProgressContext(String endpoint,String origin,String referer,String canonical,String envelope,String handoff,String watchId,ProviderDocuments.Title title,PrimeApi.Account account,String profileScope) {
        @Override public String toString(){return "ProgressContext[redacted]";}
    }
    ProgressContext progressContext(){return preview||envelope.isEmpty()||handoff.isEmpty()||canonical.isEmpty()?null:new ProgressContext(endpoint,origin,referer,canonical,envelope,handoff,UUID.randomUUID().toString(),selected,account,progressScope);}
    WebPlayback(PrimeApi api,ProviderDocuments.Title selected,String level,String quality,AndroidPlaybackCapabilities capabilities){
        this.api=api;this.log=api.log;this.account=api.account;this.selected=selected;this.level=level;this.quality=quality;this.capabilities=capabilities;this.progressScope=api.profiles.confirmedScope();
    }
    PrimeApi.Playback prepare(Diagnostics.Operation op)throws Exception{
        log.secret(selected.id());
        if(!PrimeApi.website(selected.detail())||!Objects.equals(ProviderDocuments.id(selected.detail()),selected.id()))throw new IOException("Selected title address does not match its provider identity");
        PrimeApi.Reply detail=api.request(selected.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"selected_title_envelope",op,8*1024*1024);
        if(!Objects.equals(ProviderDocuments.id(detail.address()),selected.id()))throw new IOException("Amazon redirected away from the selected detail identity");
        ProviderDocuments documents=new ProviderDocuments(detail.text());
        if(documents.signInForm)throw new PrimeApi.SignInRequired();
        ProviderDocuments.Feature feature;
        try{feature=documents.feature(selected.id());}
        catch(IOException error){log.event("feature_envelope","selected_title_envelope","failure",op,Diagnostics.object("document",documents.facts(),"feature_structure",documents.featureFacts(selected.id()),"exception",Diagnostics.exception(error)));throw error;}
        canonical=feature.title();envelope=feature.envelope();origin="https://"+URI.create(detail.address()).getHost();referer=detail.address();
        endpoint=PrimeApi.playbackEndpoint(origin,account.endpoint());
        log.event("playback_endpoint","playback_resources","selected",op,Diagnostics.object("selection","provider_sdk_current_website_domain","website",Diagnostics.route(origin),"discovery_endpoint",Diagnostics.route(account.endpoint()),"selected_endpoint",Diagnostics.route(endpoint),"site_authentication_cookie_present",api.cookiePresent(origin),"endpoint_authentication_cookie_present",api.cookiePresent(endpoint),"cookie_domain_scope_preserved",true));
        log.secret(canonical);log.secret(envelope);
        log.event("feature_envelope","selected_title_envelope","success",op,Diagnostics.object("protocol_revision",REVISION,"document",documents.facts(),"feature_candidates",feature.candidates(),"selected_ordinal",feature.ordinal(),"canonical_page_alias",feature.canonicalAlias(),"identity_binding",feature.identityBinding(),"selection","provider_primary_action_order","envelope_present",true,"title_substituted",false));
        return resources(op);
    }
    PrimeApi.Playback preparePreview(Diagnostics.Operation op)throws Exception{
        preview=true;log.secret(selected.id());
        if(!PrimeApi.website(selected.detail())||!Objects.equals(ProviderDocuments.id(selected.detail()),selected.id()))throw new IOException("Preview title address does not match its provider identity");
        PrimeApi.Reply detail=api.selectedMetadata.read(selected,op,"preview_title_metadata");
        if(!Objects.equals(ProviderDocuments.id(detail.address()),selected.id()))throw new IOException("Preview metadata redirected away from the selected title");
        ProviderDocuments documents=new ProviderDocuments(detail.text());if(documents.signInForm)throw new PrimeApi.SignInRequired();
        ProviderDocuments.Preview clip=documents.preview();
        log.event("preview_metadata","preview_selection",clip==null?"unavailable":"success",op,Diagnostics.object("document",documents.facts(),"preview_structure",documents.previewFacts(),"identity_binding",clip==null?null:clip.binding(),"feature_substituted",false));
        if(clip==null)return null;
        canonical=clip.title();envelope=clip.envelope();log.secret(canonical);log.secret(envelope);
        origin="https://"+URI.create(detail.address()).getHost();referer=detail.address();endpoint=PrimeApi.playbackEndpoint(origin,account.endpoint());
        return resources(op);
    }
    private PrimeApi.Playback resources(Diagnostics.Operation op)throws Exception{
        JSONObject body=body();
        log.event("native_playback_request","playback_resources","prepared",op,Diagnostics.object("protocol_revision",REVISION,"os","Android","device_capability_family","WebPlayer","requested_quality",quality,"security_level",level,"measured_capabilities",capabilities.facts(),"envelope_present",true,"json_body_fields",PrimeApi.shape(body)));
        JSONObject value=call("prs/GetVodPlaybackResources",body,preview?"preview_resources":"playback_resources",op);
        JSONObject playlisted=value.optJSONObject("vodPlaylistedPlaybackUrls");
        JSONObject result=playlisted==null?null:playlisted.optJSONObject("result");
        JSONObject playback=result==null?null:result.optJSONObject("playbackUrls");
        JSONArray playlist=playback==null?null:playback.optJSONArray("intraTitlePlaylist");
        if(playlist==null||playlist.length()!=1||playlist.optJSONObject(0)==null||!"Main".equals(playlist.getJSONObject(0).optString("type")))throw new IOException("Amazon returned an unsupported selected-title playlist");
        JSONObject main=playlist.getJSONObject(0);JSONArray choices=main.optJSONArray("urls");
        JSONObject policy=playback.optJSONObject("failoverPolicy");JSONArray order=policy==null?null:policy.optJSONArray("cdnOrder");
        List<JSONObject> manifests=new ArrayList<>();
        if(choices!=null)for(int i=0;i<choices.length();i++){JSONObject candidate=choices.optJSONObject(i);if(candidate!=null&&PrimeApi.validHttps(candidate.optString("url")))manifests.add(candidate);}
        manifests.sort(Comparator.comparingInt(c->cdnRank(c.optString("cdn"),order)));
        JSONObject session=value.optJSONObject("sessionization");handoff=session==null?"":session.optString("sessionHandoffToken","");
        if(manifests.isEmpty()||handoff.isEmpty())throw new IOException("Amazon returned incomplete playback session data");
        log.secret(handoff);
        JSONObject certificateResource=value.optJSONObject("widevineServiceCertificate");JSONObject certificateResult=certificateResource==null?null:certificateResource.optJSONObject("result");
        certificate=certificateResult==null?"":certificateResult.optString("encodedServiceCertificate","");log.secret(certificate);
        if(!certificate.isEmpty()&&decode(certificate,65536).length==0)throw new IOException("Empty provider service certificate");
        JSONObject timed=value.optJSONObject("timedTextUrls");JSONObject text=timed==null?null:timed.optJSONObject("result");
        List<PrimeApi.Subtitle> subtitles=new ArrayList<>();
        if(text!=null)for(String key:new String[]{"subtitleUrls","forcedNarrativeUrls"}){JSONArray list=text.optJSONArray(key);if(list==null)continue;
            for(int i=0;i<list.length();i++){JSONObject item=list.optJSONObject(i);if(item!=null&&PrimeApi.validHttps(item.optString("url")))subtitles.add(new PrimeApi.Subtitle(item.getString("url"),item.optString("languageCode","und"),key.equals("forcedNarrativeUrls")));}}
        JSONObject metadata=main.optJSONObject("manifestMetadata");String declared=metadata==null?"":metadata.optString("videoQuality","");
        log.event("playback_resources_ready","resource_selection","success",op,Diagnostics.object("protocol_revision",REVISION,"manifest_candidates",manifests.size(),"exact_provider_url",true,"provider_declared_quality",Arrays.asList("SD","HD","UHD").contains(declared)?declared:null,"requested_quality",quality,"subtitles",subtitles.size(),"session_handoff_present",true,"certificate_present",!certificate.isEmpty()));
        return new PrimeApi.Playback(manifests.get(0).getString("url"),subtitles,level,quality,selected,this);
    }
    private static int cdnRank(String cdn,JSONArray order){if(order==null)return 0;for(int i=0;i<order.length();i++)if(cdn.equals(order.optString(i)))return i;return order.length();}
    JSONObject body()throws JSONException{
        String strength=switch(level){case "L1"->quality.equals("UHD")||!capabilities.hdrFormats().equals(Collections.singletonList("None"))?"L40":"L30";case "L2"->"L20";default->"L10";};
        JSONObject dash=Diagnostics.object("bitrateAdaptations",new JSONArray(Arrays.asList("CBR","CVBR")),"codecs",new JSONArray(capabilities.codecs()),"drmKeyScheme","DualKey","drmType","Widevine","drmStrength",strength,
            "dynamicRangeFormats",new JSONArray(capabilities.hdrFormats()),"edgeDeliveryAuthorizationSchemes",new JSONArray(Arrays.asList("PVExchangeV1","Transparent")),"fragmentRepresentations",new JSONArray(Arrays.asList("ByteOffsetRange","SeparateFile")),
            "frameRates",new JSONArray(Collections.singletonList("Standard")),"stitchType","MultiPeriod","segmentInfoType","Base","timedTextRepresentations",new JSONArray(Arrays.asList("NotInManifestNorStream","SeparateStreamInManifest")),
            "trickplayRepresentations",new JSONArray(Collections.singletonList("NotInManifestNorStream")),"variableAspectRatio","supported");
        JSONObject device=Diagnostics.object("maxVideoResolution",quality.equals("UHD")?"2160p":quality.equals("HD")?"1080p":"576p","supportedStreamingTechnologies",new JSONArray(Collections.singletonList("DASH")),"streamingTechnologies",Diagnostics.object("DASH",dash));
        if(capabilities.hdcp()!=null)device.put("hdcpLevel",capabilities.hdcp());
        JSONObject discriminators=Diagnostics.object("operatingSystem",Diagnostics.object("name","Android","version",Build.VERSION.RELEASE),"nativeApplication",Diagnostics.object("name","SmoothPrimePrivateTV","version",BuildConfig.VERSION_NAME),"hfrControlMode","Legacy");
        if(capabilities.width()>0&&capabilities.height()>0)discriminators.put("displayResolution",Diagnostics.object("width",capabilities.width(),"height",capabilities.height()));
        return Diagnostics.object("globalParameters",Diagnostics.object("deviceCapabilityFamily","WebPlayer","playbackEnvelope",envelope,"capabilityDiscriminators",discriminators),
            "auditPingsRequest",new JSONObject(),"widevineServiceCertificateRequest",new JSONObject(),"playbackDataRequest",new JSONObject(),"timedTextUrlsRequest",Diagnostics.object("supportedTimedTextFormats",new JSONArray(Arrays.asList("TTMLv2","DFXP"))),
            "transitionTimecodesRequest",new JSONObject(),"vodPlaylistedPlaybackUrlsRequest",Diagnostics.object("device",device));
    }
    private JSONObject call(String operation,JSONObject body,String stage,Diagnostics.Operation op)throws Exception{
        if(!Arrays.asList("prs/GetVodPlaybackResources","drm-vod/GetWidevineLicense").contains(operation)||canonical.isEmpty()||envelope.isEmpty())throw new IOException("Invalid playback session operation");
        Map<String,String> query=PrimeApi.headers("deviceID",api.deviceId,"deviceTypeID",PrimeApi.WEB_DEVICE,"gascEnabled",Boolean.toString(account.global()),"marketplaceID",account.market(),"firmware","1","titleId",canonical);
        String address=endpoint+"/playback/"+operation+"?"+PrimeApi.query(query);
        PrimeApi.Reply response=api.request(address,body.toString().getBytes(StandardCharsets.UTF_8),PrimeApi.headers("Origin",origin,"Referer",referer,"Content-Type","text/plain;charset=UTF-8","Accept","application/json"),stage,op,8*1024*1024);
        JSONObject value=api.json(response,op,stage);String required=operation.startsWith("prs/")?"vodPlaylistedPlaybackUrls":"widevineLicense";
        JSONObject resource=value.optJSONObject(required);
        if(resource==null||PrimeApi.failure(resource.opt("error"))||PrimeApi.failure(resource.opt("errors"))||Boolean.FALSE.equals(resource.opt("ok")))throw new PrimeApi.ServiceFailure(stage,response.status(),PrimeApi.errorCodes(response.body()));
        return value;
    }
    byte[] license(byte[] challenge,Diagnostics.Operation op)throws Exception{
        if(challenge.length==0||challenge.length>1024*1024||handoff.isEmpty())throw new IOException("Invalid or expired selected-title DRM session");
        if(Arrays.equals(challenge,new byte[]{8,4})){
            if(certificate.isEmpty())throw new IOException("Amazon supplied no requested Widevine service certificate");
            byte[] bytes=decode(certificate,65536);log.event("service_certificate_delivered","widevine_certificate","success",op,Diagnostics.object("certificate_bytes",bytes.length,"license_requested",false));return bytes;
        }
        String encoded=android.util.Base64.encodeToString(challenge,android.util.Base64.NO_WRAP);log.secret(encoded);
        JSONObject value=call("drm-vod/GetWidevineLicense",Diagnostics.object("includeHdcpTestKey",true,"playbackEnvelope",envelope,"sessionHandoffToken",handoff,"licenseChallenge",encoded),preview?"preview_widevine_license":"widevine_license",op);
        JSONObject license=value.getJSONObject("widevineLicense");String encodedLicense=license.optString("license","");
        if(encodedLicense.isEmpty())throw new IOException("Amazon did not grant a Widevine license");log.secret(encodedLicense);
        byte[] bytes=decode(encodedLicense,2*1024*1024);log.event("license_received","widevine_license","success",op,Diagnostics.object("protocol_revision",REVISION,"challenge_bytes",challenge.length,"license_bytes",bytes.length,"challenge_altered",false));return bytes;
    }
    private static byte[] decode(String encoded,int limit)throws IOException{
        if(encoded.length()>(limit*4L/3)+16)throw new IOException("Provider DRM data exceeds its size limit");
        try{byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);if(bytes.length==0||bytes.length>limit)throw new IOException("Invalid provider DRM data size");return bytes;}catch(IllegalArgumentException e){throw new IOException("Invalid provider DRM encoding",e);}
    }
    void close(){envelope="";canonical="";handoff="";certificate="";referer="";endpoint="";}
}
