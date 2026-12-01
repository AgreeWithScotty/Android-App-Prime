package com.smoothprime.privateapp;

import org.json.JSONObject;

/** Shared scene coordinates for the artwork and the separately bounded native preview. */
final class HeroLayout {
    static final int LEFT=640,WIDTH=1280,HEIGHT=720,EDGE=96;
    static final int TEXT_WIDTH=536,TITLE_HEIGHT=176;
    static final float TITLE_CAP=56,SECONDARY_CAP=28;
    static JSONObject facts(){return Diagnostics.object("revision","right_16_9_edge_fade_v1","scene_width",1920,"scene_height",1080,"media_left",LEFT,"media_width",WIDTH,"media_height",HEIGHT,"left_edge_fade_width",EDGE,"media_scaling","aspect_fit_no_crop","text_width",TEXT_WIDTH,"fallback_primary_cap",TITLE_CAP,"fallback_secondary_cap",SECONDARY_CAP,"fallback_title_height",TITLE_HEIGHT);}
    private HeroLayout(){}
}
