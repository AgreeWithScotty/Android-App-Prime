package com.smoothprime.privateapp;

import org.json.*;
import java.io.IOException;
import java.lang.reflect.Method;

/** Real public Main data plus explicit shape regressions; no mocked HTTP/account success. */
final class PlaylistCheck {
    static JSONObject run(WebPlayback session,Diagnostics log,Diagnostics.Operation op)throws Exception{
        Method call=WebPlayback.class.getDeclaredMethod("call",String.class,JSONObject.class,String.class,Diagnostics.Operation.class);call.setAccessible(true);
        JSONObject reply=(JSONObject)call.invoke(session,"prs/GetVodPlaybackResources",session.body(),"playlist_public_resource_check",op);
        JSONObject playback=reply.getJSONObject("vodPlaylistedPlaybackUrls").getJSONObject("result").getJSONObject("playbackUrls");
        JSONObject main=WebPlaylist.mainFeature(playback,log,op);String exact=main.toString();
        JSONObject card=Diagnostics.object("type","Card"),mixed=Diagnostics.object("intraTitlePlaylist",new JSONArray().put(card).put(main));
        if(WebPlaylist.mainFeature(mixed,log,op)!=main||!main.toString().equals(exact))throw new IOException("Card/Main did not retain the exact provider Main");
        for(JSONArray bad:new JSONArray[]{new JSONArray().put(card),new JSONArray().put(main).put(main),new JSONArray().put(Diagnostics.object("type","unrecognized")).put(main),new JSONArray().put(JSONObject.NULL).put(main)}){
            boolean refused=false;try{WebPlaylist.mainFeature(Diagnostics.object("intraTitlePlaylist",bad),log,op);}catch(IOException expected){refused=true;}if(!refused)throw new IOException("Ambiguous or unsupported playlist accepted");
        }
        return Diagnostics.object("fresh_public_resource_read",true,"card_main_shape_regression_retains_exact_main",true,"main_urls_and_quality_untouched",true,"malformed_or_ambiguous_cases_rejected",4,"constructed_mixed_shape_not_a_real_neagley_response",true,"authenticated_neagley_playback_verified",false);
    }
}
