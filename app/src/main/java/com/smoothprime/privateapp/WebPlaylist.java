package com.smoothprime.privateapp;

import org.json.*;
import java.io.IOException;

/** Shared selected-feature selector, matching the Kodi Card/Main repair. */
final class WebPlaylist {
    static JSONObject mainFeature(JSONObject playback,Diagnostics log,Diagnostics.Operation op)throws IOException{
        JSONArray playlist=playback==null?null:playback.optJSONArray("intraTitlePlaylist"),sequence=new JSONArray();
        boolean supported=playlist!=null&&playlist.length()>0&&playlist.length()<=32;
        int mains=0,cards=0,index=-1;JSONObject selected=null;
        if(supported)for(int i=0;i<playlist.length();i++){
            JSONObject item=playlist.optJSONObject(i);String type=item==null?"":item.optString("type","");
            sequence.put(type.equals("Main")||type.equals("Card")?type:"unrecognized");
            if(type.equals("Main")){mains++;selected=item;index=i;}else if(type.equals("Card"))cards++;else supported=false;
        }
        supported=supported&&mains==1;
        JSONArray urls=selected==null?null:selected.optJSONArray("urls");
        log.event("web_playback_playlist_selected","resource_selection",supported?"success":"failure",op,Diagnostics.object("playlist_entries",playlist==null?0:playlist.length(),"main_entries",mains,"sequence",sequence,"startup_cards",cards,"selected_index",supported?index:null,"selected_type",supported?"Main":null,"feature_url_count",supported&&urls!=null?urls.length():0,"source","provider_selected_title_playlist"));
        if(!supported)throw new IOException("Amazon returned an unsupported or ambiguous selected-title playlist");
        return selected;
    }
}
