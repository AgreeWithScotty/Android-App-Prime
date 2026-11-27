package com.smoothprime.privateapp;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.media.*;
import android.os.Build;
import android.view.Display;
import java.util.*;

/** Measured Android decode/output capabilities; no fabricated Windows or CDM profile. */
record AndroidPlaybackCapabilities(int width,int height,boolean secureHevcHd,boolean secureHevcUhd,boolean secureHdr10,boolean secureDolbyVision,List<String> hdrFormats,String hdcp,String level) {
    static AndroidPlaybackCapabilities read(Context context,String level,Diagnostics log,Diagnostics.Operation op){
        int width=0,height=0;List<String> hdr=new ArrayList<>();String hdcp=null;
        boolean hevcHd=secureDecoder("video/hevc",1920,1080),hevcUhd=secureDecoder("video/hevc",3840,2160),hdr10=secureHdr10Decoder(),dolbyVision=secureDecoder("video/dolby-vision",1920,1080);
        try{DisplayManager displays=(DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE);Display display=displays.getDisplay(Display.DEFAULT_DISPLAY);
            if(display!=null){Display.Mode mode=display.getMode();width=mode.getPhysicalWidth();height=mode.getPhysicalHeight();
                if(level.equals("L1"))for(int type:display.getHdrCapabilities().getSupportedHdrTypes()){
                    if(type==Display.HdrCapabilities.HDR_TYPE_HDR10&&hdr10)hdr.add("Hdr10");
                    if(type==Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION&&dolbyVision)hdr.add("DolbyVision");
                }}
        }catch(Exception e){log.event("display_capability_probe","drm_capability","failure",op,Diagnostics.exception(e));}
        // The provider SDK advertises 1.4 or 2.2 after a policy check. Android's
        // generic V1 value does not prove 1.4, so leave that field absent.
        if(Build.VERSION.SDK_INT>=28)try{MediaDrm drm=new MediaDrm(PrimeApi.WIDEVINE);try{hdcp=switch(drm.getConnectedHdcpLevel()){case MediaDrm.HDCP_V2_2,MediaDrm.HDCP_V2_3->"2.2";default->null;};}finally{drm.release();}}
        catch(Exception e){log.event("hdcp_capability_probe","drm_capability","unavailable",op,Diagnostics.exception(e));}
        if(hdr.isEmpty())hdr.add("None");
        AndroidPlaybackCapabilities measured=new AndroidPlaybackCapabilities(width,height,hevcHd,hevcUhd,hdr10,dolbyVision,Collections.unmodifiableList(hdr),hdcp,level);
        log.event("android_playback_capabilities","drm_capability","observed",op,measured.facts());return measured;
    }
    private static boolean secureDecoder(String mime,int width,int height){
        try{MediaFormat format=MediaFormat.createVideoFormat(mime,width,height);format.setFeatureEnabled(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback,true);return new MediaCodecList(MediaCodecList.ALL_CODECS).findDecoderForFormat(format)!=null;}catch(Exception e){return false;}
    }
    private static boolean secureHdr10Decoder(){try{MediaFormat format=MediaFormat.createVideoFormat("video/hevc",1920,1080);format.setFeatureEnabled(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback,true);format.setInteger(MediaFormat.KEY_PROFILE,MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10);return new MediaCodecList(MediaCodecList.ALL_CODECS).findDecoderForFormat(format)!=null;}catch(Exception e){return false;}}
    String quality(){return !level.equals("L1")?"SD":Math.max(width,height)>=3840&&Math.min(width,height)>=2160&&secureHevcUhd?"UHD":"HD";}
    List<String> codecs(){List<String> codecs=new ArrayList<>();codecs.add("H264");if(level.equals("L1")&&secureHevcHd)codecs.add("H265");return codecs;}
    org.json.JSONObject facts(){return Diagnostics.object("os","Android","display_width",width,"display_height",height,"security_level",level,"secure_hevc_1080p",secureHevcHd,"secure_hevc_2160p",secureHevcUhd,"secure_hdr10",secureHdr10,"secure_dolby_vision",secureDolbyVision,
        "hdr_formats",new org.json.JSONArray(hdrFormats),"measured_hdcp",hdcp,"requested_quality",quality(),"codecs",new org.json.JSONArray(codecs()),"provider_authorization_established",false);}
}
