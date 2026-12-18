package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import androidx.annotation.OptIn;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import org.json.*;

/** Actual provider hero envelope, PRS/DRM/media and native SurfaceView; no mocked HTTP. */
@OptIn(markerClass=UnstableApi.class)
final class HeroPreviewCheck {
    private final Instrumentation test;
    private MainActivity activity;
    private PrimeView scene;
    private HeroPreview previews;
    private String stage="launch";
    HeroPreviewCheck(Instrumentation test){this.test=test;}
    private Object read(Object target,String name){try{Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(target);}catch(Exception e){throw new IllegalStateException(e);}}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] error={null};test.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){error[0]=e;}});if(error[0]!=null)throw error[0];return (T)value[0];}
    private void require(boolean value)throws IOException{if(!value)throw new IOException("Preview observation failed at "+stage);}
    private void await(String label,Supplier<Boolean> check,long limit)throws IOException{stage=label;long end=SystemClock.elapsedRealtime()+limit;while(SystemClock.elapsedRealtime()<end){if(ui(check))return;SystemClock.sleep(80);}throw new IOException("Preview observation timed out at "+stage);}
    private void screenshot(String name)throws IOException{SystemClock.sleep(200);Bitmap image=test.getUiAutomation().takeScreenshot();if(image==null)throw new IOException("Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
    private void key(int key){test.sendKeyDownUpSync(key);test.waitForIdleSync();}
    void run(){
        Bundle output=new Bundle();Diagnostics log=null;Diagnostics.Operation op=new Diagnostics.Operation("native_hero_preview_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","real provider-declared autoplay hero clip and native Android TV rendering","credentials_used",false,"onn_device_tested",false);
        try{
            activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            scene=(PrimeView)read(activity,"scene");previews=(HeroPreview)read(activity,"previews");PrimeApi api=(PrimeApi)read(activity,"api");log=api.log;
            await("startup_menus",()->!scene.busy&&((MenuPreloader)read(activity,"preloader")).pending()==0&&activity.hasWindowFocus(),60000);
            Map<String,?> resumeBefore=new HashMap<>(activity.getSharedPreferences("playback_resume",0).getAll());
            stage="actual_selected_metadata";String address="https://www.primevideo.com/detail/0H4ZVIGOQLCA0IGQUWZ7FZ5PG1";
            PrimeApi.Reply reply=api.request(address,null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"preview_check_metadata",op,8*1024*1024);
            require(Objects.equals(ProviderDocuments.id(reply.address()),ProviderDocuments.id(address)));ProviderDocuments document=new ProviderDocuments(reply.text());ProviderDocuments.Preview clip=document.preview();require(clip!=null);
            Diagnostics.put(facts,"provider_preview_binding",clip.binding());
            ProviderDocuments.Feature feature=document.feature(ProviderDocuments.id(address));require(!feature.envelope().equals(clip.envelope()));
            JSONObject state=new JSONObject(reply.text()).getJSONObject("body").getJSONObject("atf").getJSONObject("state"),details=state.getJSONObject("detail").getJSONObject("headerDetail").getJSONObject(state.getString("pageTitleId"));
            String image=ProviderDocuments.image(details.opt("images"),new String[]{"heroshot","hero","background","packshot"},0);require(PrimeApi.imageUrl(image));
            ProviderDocuments.Title title=new ProviderDocuments.Title(ProviderDocuments.id(address),ProviderDocuments.first(details,"title","displayTitle","name"),address,image,image,"Provider-declared browsing preview","episode","");
            Artwork art=(Artwork)read(activity,"artwork");ui(()->{art.get(image,scene::invalidate);return null;});await("hero_art_loaded",()->art.get(image,scene::invalidate)!=null,20000);
            ui(()->{scene.catalog(List.of(title),false);scene.layout="titles";scene.section="BROWSING PREVIEW";scene.top=false;scene.message="";scene.requestFocus();activity.focus(title);return null;});
            require(!ui(()->(Boolean)read(scene,"previewVisible")));require(ui(()->read(previews,"player")==null));screenshot("preview-artwork.png");
            Diagnostics.put(facts,"artwork_visible_during_dwell",true);Diagnostics.put(facts,"dedicated_hero_envelope_distinct_from_feature",true);
            await("native_first_preview_frame",()->(Boolean)read(scene,"previewVisible"),55000);
            PreviewPlayer player=ui(()->(PreviewPlayer)read(previews,"player"));require(player!=null);
            require(ui(()->(activity.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)==0&&!((View)read(player,"viewport")).getKeepScreenOn()&&!((View)read(player,"surface")).getKeepScreenOn()));Diagnostics.put(facts,"autoplay_preview_does_not_inhibit_ambient_mode",true);
            await("preview_audio_decoder",()->player.player.getAudioFormat()!=null,6000);
            require(ui(()->player.player.getVolume()==1&&!player.player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO)&&player.player.getAudioDecoderCounters()!=null));
            long position=ui(()->player.player.getCurrentPosition());await("preview_advancing",()->player.player.getCurrentPosition()>position+700,6000);SystemClock.sleep(2000);screenshot("preview-video.png");
            require(ui(()->player.player.getVideoDecoderCounters().renderedOutputBufferCount>0));require(ui(()->read(activity,"playback")==null));
            await("uncropped_right_preview_surface",()->{View viewport=(View)read(player,"viewport"),surface=(View)read(player,"surface");VideoSize size=player.player.getVideoSize();if(size.height<=0)return false;float aspect=size.width*size.pixelWidthHeightRatio/size.height;return viewport.getLeft()==640&&viewport.getTop()==0&&viewport.getWidth()==1280&&viewport.getHeight()==720&&surface.getWidth()>0&&surface.getHeight()>0&&surface.getLeft()>=0&&surface.getTop()>=0&&surface.getRight()<=1280&&surface.getBottom()<=720&&Math.abs(surface.getWidth()/(float)surface.getHeight()-aspect)<.005f&&player.player.getVideoScalingMode()==C.VIDEO_SCALING_MODE_SCALE_TO_FIT;},6000);
            await("actual_preview_scene_after_intro",()->player.player.getCurrentPosition()>7000,10000);screenshot("preview-video.png");
            Diagnostics.put(facts,"right_panel_and_source_aspect_ratio_verified",true);Diagnostics.put(facts,"preview_scaling_is_fit_without_crop",true);Diagnostics.put(facts,"hero_layout",HeroLayout.facts());
            require(ui(()->player.player.getAudioDecoderCounters().renderedOutputBufferCount>0));Diagnostics.put(facts,"native_audio_output_buffers",ui(()->player.player.getAudioDecoderCounters().renderedOutputBufferCount));
            Bitmap poster=android.graphics.BitmapFactory.decodeFile(new File(activity.getFilesDir(),"preview-artwork.png").getPath()),video=android.graphics.BitmapFactory.decodeFile(new File(activity.getFilesDir(),"preview-video.png").getPath());int matching=0,total=0;
            for(int y=735;y<900;y+=13)for(int x=90;x<430;x+=17){total++;if(poster.getPixel(x,y)==video.getPixel(x,y))matching++;}poster.recycle();video.recycle();require(matching==total);Diagnostics.put(facts,"catalog_thumbnail_pixels_unchanged_during_video",true);
            Diagnostics.put(facts,"actual_prs_and_native_decoded_preview",true);Diagnostics.put(facts,"artwork_handoff_after_first_frame",true);Diagnostics.put(facts,"sound_enabled_audio_track_decoded",true);Diagnostics.put(facts,"feature_player_not_started",true);
            key(KeyEvent.KEYCODE_DPAD_UP);require(ui(()->read(previews,"player")==null&&read(previews,"operation")==null&&!(Boolean)read(scene,"previewVisible")));require(ui(()->(Boolean)read(player,"closed")));screenshot("preview-artwork-restored.png");
            Diagnostics.put(facts,"up_to_menu_releases_preview_and_restores_artwork",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);Diagnostics.Operation cancelled=ui(()->(Diagnostics.Operation)read(previews,"operation"));require(cancelled!=null);key(KeyEvent.KEYCODE_DPAD_UP);SystemClock.sleep(1400);require(cancelled.cancelled.get()&&ui(()->read(previews,"player")==null));Diagnostics.put(facts,"leaving_during_dwell_cancels_without_starting_player",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);await("second_actual_preview_frame",()->(Boolean)read(scene,"previewVisible"),55000);key(KeyEvent.KEYCODE_MENU);require(ui(()->read(previews,"player")==null&&!(Boolean)read(scene,"previewVisible")));key(KeyEvent.KEYCODE_BACK);Diagnostics.put(facts,"account_dialog_releases_preview",true);
            await("preview_after_dialog",()->(Boolean)read(scene,"previewVisible"),55000);
            PreviewPlayer ending=ui(()->(PreviewPlayer)read(previews,"player"));await("preview_duration",()->ending.player.getDuration()>2000,6000);ui(()->{ending.player.seekTo(ending.player.getDuration()-800);return null;});await("natural_clip_end_restores_artwork",()->read(previews,"player")==null&&!(Boolean)read(scene,"previewVisible"),15000);Diagnostics.put(facts,"natural_clip_end_restores_artwork",true);
            key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_DOWN);await("preview_before_background",()->(Boolean)read(scene,"previewVisible"),55000);key(KeyEvent.KEYCODE_HOME);await("background_releases_preview",()->read(previews,"player")==null&&!(Boolean)read(scene,"previewVisible"),6000);Diagnostics.put(facts,"background_releases_preview",true);
            require(resumeBefore.equals(activity.getSharedPreferences("playback_resume",0).getAll()));Diagnostics.put(facts,"resume_preferences_unchanged",true);
            op.finish(log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"hero-preview-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            output.putString("facts",facts.toString());test.finish(Activity.RESULT_OK,output);
        }catch(Exception error){if(log!=null){log.event("native_preview_check_failed",stage,"failure",op,Diagnostics.exception(error));op.finish(log,"failure",Diagnostics.exception(error));}try{screenshot("preview-failure-private.png");}catch(Exception ignored){}output.putString("stage",stage);output.putString("failure",Diagnostics.exception(error).toString());test.finish(Activity.RESULT_CANCELED,output);}
    }
}
