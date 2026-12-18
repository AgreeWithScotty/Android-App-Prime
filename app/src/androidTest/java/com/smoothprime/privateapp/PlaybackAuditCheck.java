package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.view.*;
import androidx.annotation.OptIn;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.*;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.json.*;

/** Real public stream, native D-pad/controller/audio-focus and Home lifecycle checks. */
@OptIn(markerClass=UnstableApi.class)
final class PlaybackAuditCheck {
    private final Instrumentation test;
    private MainActivity activity;
    private PrimeApi api;
    private Diagnostics log;
    private String stage="launch";
    private AudioManager audio;
    private AudioFocusRequest focus;
    private MediaController controller;
    private final JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","actual public provider stream and native Android TV integration","credentials_used",false,"physical_onn_tested",false,"physical_bluetooth_disconnect_tested",false,"hdmi_cec_tested",false,"authenticated_profile_verified",false);
    PlaybackAuditCheck(Instrumentation test){this.test=test;}
    private Object read(Object owner,String name){try{Field field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);}catch(Exception e){throw new IllegalStateException(e);}}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] error={null};test.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){error[0]=e;}});if(error[0]!=null)throw error[0];return (T)value[0];}
    private PrimePlayer active(){return (PrimePlayer)read(activity,"playback");}
    private void require(boolean ok,String label)throws IOException{if(!ok)throw new IOException(stage+": "+label);}
    private void await(String label,Supplier<Boolean> state,long timeout)throws IOException{stage=label;long end=SystemClock.elapsedRealtime()+timeout;while(SystemClock.elapsedRealtime()<end){if(ui(state))return;SystemClock.sleep(100);}throw new IOException(stage+": timeout");}
    private void key(int key){test.sendKeyDownUpSync(key);test.waitForIdleSync();}
    private void frame()throws IOException{await("real_native_video",()->active()!=null&&active().player!=null&&active().player.isPlaying()&&active().player.getVideoDecoderCounters()!=null&&active().player.getVideoDecoderCounters().renderedOutputBufferCount>0,40000);}
    private void open(ProviderDocuments.Title title,String operation)throws Exception{Diagnostics.Operation op=new Diagnostics.Operation(operation);PrimeApi.Playback media=api.prepare(title,op);boolean loading=ui(()->{activity.openPlayback(media,op);return active().player.getPlaybackState()==Player.STATE_BUFFERING&&active().view.findViewById(androidx.media3.ui.R.id.exo_buffering).getVisibility()==View.VISIBLE&&!active().view.getKeepScreenOn();});require(loading,"real initial buffering shows spinner without keeping screen awake");Diagnostics.put(facts,"real_initial_buffering_indicator_visible",true);frame();}
    private String focusName(){View target=activity.getCurrentFocus();if(target==null)return "none";try{return activity.getResources().getResourceEntryName(target.getId());}catch(Exception e){return target.getClass().getSimpleName();}}
    private void menu(String id)throws Exception{
        int wanted=activity.getResources().getIdentifier(id,"id",activity.getPackageName());View button=ui(()->active().view.findViewById(wanted));require(button!=null&&ui(button::isShown)&&ui(button::isEnabled),id+" available");
        // Drive the production Activity's real D-pad dispatch. Restarting at the
        // native play/pause focus bounds the search; no direct click is used.
        boolean found=false;JSONArray path=new JSONArray();
        int[][] routes={{20,20,22,22,22,22},{19,22,22,22,22},{20,22,22,19,22},{19,19,22,22,22}};
        for(int[] route:routes){
            ui(()->{active().view.showController();active().view.findViewById(androidx.media3.ui.R.id.exo_play_pause).requestFocus();return null;});
            await("native_controls_visible",()->activity.hasWindowFocus()&&active().view.isControllerFullyVisible(),3000);
            for(int code:route){key(code);String name=ui(this::focusName);path.put(name);if(id.equals(name)){found=true;break;}}
            if(found)break;
        }
        Diagnostics.put(facts,id+"_dpad_focus_path",path);require(found,id+" reachable using only D-pad");
        key(KeyEvent.KEYCODE_DPAD_CENTER);SystemClock.sleep(250);
        await("native_track_popup",()->!activity.hasWindowFocus(),3000);
        // A native popup window receives focus. Back dismisses it without stopping.
        require(ui(()->active()!=null&&active().player!=null),"menu selection retained playback");
        key(KeyEvent.KEYCODE_BACK);require(ui(()->active()!=null&&active().player!=null),"Back from track menu does not stop video");
        await("native_popup_dismissed",activity::hasWindowFocus,3000);
        Diagnostics.put(facts,id+"_opens_and_back_dismisses",true);
    }
    void run(){
        Bundle result=new Bundle();Diagnostics.Operation op=new Diagnostics.Operation("android_tv_playback_audit_check");
        try{
            activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));api=(PrimeApi)read(activity,"api");log=api.log;
            await("startup_complete",()->!((PrimeView)read(activity,"scene")).busy&&((MenuPreloader)read(activity,"preloader")).pending()==0&&activity.hasWindowFocus(),90000);
            require(ui(()->(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)==0),"browsing has no global keep-screen flag");Diagnostics.put(facts,"browsing_allows_ambient_mode",true);
            ProviderDocuments.Title title=new ProviderDocuments.Title("0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","Public provider playback audit","https://www.primevideo.com/detail/0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","","","","episode","");
            open(title,"playback_audit_native_feature");await("active_video_keeps_screen_on",()->active().view.getKeepScreenOn(),3000);Diagnostics.put(facts,"active_video_prevents_ambient",true);
            stage="native_control_safe_bounds";JSONArray bounds=new JSONArray();
            for(int id:new int[]{androidx.media3.ui.R.id.exo_progress,androidx.media3.ui.R.id.exo_position,androidx.media3.ui.R.id.exo_duration,androidx.media3.ui.R.id.exo_subtitle,androidx.media3.ui.R.id.exo_settings}){
                int[] box=ui(()->{View item=active().view.findViewById(id);int[] point=new int[2],origin=new int[2];item.getLocationOnScreen(point);active().view.getLocationOnScreen(origin);return new int[]{point[0]-origin[0],point[1]-origin[1],item.getWidth(),item.getHeight(),active().view.getWidth(),active().view.getHeight()};});
                require(box[0]>=Math.ceil(box[4]*.05)&&box[1]>=Math.ceil(box[5]*.05)&&box[0]+box[2]<=Math.floor(box[4]*.95)&&box[1]+box[3]<=Math.floor(box[5]*.95),"control inside five-percent safe area");bounds.put(Diagnostics.object("left",box[0],"top",box[1],"width",box[2],"height",box[3]));
            }
            Diagnostics.put(facts,"native_controls_inside_five_percent_safe_area",bounds);
            await("initial_native_control_window_ready",()->activity.hasWindowFocus()&&active().view.isControllerFullyVisible(),5000);Diagnostics.put(facts,"initial_native_focus",ui(this::focusName));
            key(KeyEvent.KEYCODE_DPAD_CENTER);await("paused_video_allows_ambient",()->!active().player.getPlayWhenReady()&&!active().view.getKeepScreenOn(),3000);Diagnostics.put(facts,"paused_video_allows_ambient",true);
            key(KeyEvent.KEYCODE_DPAD_CENTER);frame();
            key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);await("dedicated_toggle_pauses",()->!active().player.getPlayWhenReady()&&!active().view.getKeepScreenOn(),3000);key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);frame();Diagnostics.put(facts,"dedicated_play_pause_key_toggles_both_directions",true);
            // Android's audio focus manager actually suppresses/resumes this player.
            stage="request_competing_transient_focus";audio=activity.getSystemService(AudioManager.class);focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener(change->{},new Handler(Looper.getMainLooper())).build();
            require(ui(()->audio.requestAudioFocus(focus))==AudioManager.AUDIOFOCUS_REQUEST_GRANTED,"OS granted competing focus");
            await("audio_focus_suppresses_video",()->active().player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE&&!active().player.isPlaying()&&!active().view.getKeepScreenOn(),5000);Diagnostics.put(facts,"os_audio_focus_loss_suppresses_video_and_allows_ambient",true);
            ui(()->{audio.abandonAudioFocusRequest(focus);return null;});focus=null;frame();await("focus_restored_screen_policy",()->active().view.getKeepScreenOn(),3000);Diagnostics.put(facts,"os_audio_focus_gain_resumes_video",true);
            stage="system_audio_disconnect_broadcast";String broadcast;
            ParcelFileDescriptor[] command=test.getUiAutomation().executeShellCommandRwe("am broadcast -a android.media.AUDIO_BECOMING_NOISY -p com.smoothprime.privateapp");command[1].close();
            try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(command[0]);InputStream errors=new ParcelFileDescriptor.AutoCloseInputStream(command[2])){broadcast=new String(input.readAllBytes(),StandardCharsets.UTF_8)+new String(errors.readAllBytes(),StandardCharsets.UTF_8);}
            boolean blocked=broadcast.contains("Permission Denial")||broadcast.contains("SecurityException");Diagnostics.put(facts,"os_disconnect_broadcast_injection_blocked",blocked);
            if(!blocked){require(broadcast.contains("Broadcast completed"),"OS disconnect broadcast completed");await("disconnect_auto_pause",()->!active().player.getPlayWhenReady()&&!active().view.getKeepScreenOn(),5000);Diagnostics.put(facts,"os_disconnect_broadcast_pauses_native_player",true);key(KeyEvent.KEYCODE_DPAD_CENTER);frame();}
            var future=ui(()->new MediaController.Builder(activity,((MediaSession)read(active(),"mediaSession")).getToken()).buildAsync());controller=future.get(10,TimeUnit.SECONDS);
            require(ui(()->!controller.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM)&&!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)),"controller cannot replace selected source");
            MediaItem original=ui(()->active().player.getCurrentMediaItem());ui(()->{controller.clearMediaItems();return null;});SystemClock.sleep(200);require(ui(()->active().player.getCurrentMediaItem()==original),"blocked controller clear retains exact selected media item");Diagnostics.put(facts,"controller_media_replacement_and_clear_blocked",true);
            ui(()->{controller.pause();return null;});await("controller_pause",()->!active().player.getPlayWhenReady()&&!active().view.getKeepScreenOn(),3000);
            long before=ui(()->active().player.getContentPosition());ui(()->{controller.seekForward();return null;});await("controller_fifteen_second_skip",()->Math.abs(active().player.getContentPosition()-before-15000)<100,5000);ui(()->{controller.play();return null;});frame();Diagnostics.put(facts,"controller_pause_seek_play_retained",true);
            stage="native_track_controls";menu("exo_settings");menu("exo_subtitle");
            ui(()->{controller.release();return null;});controller=null;
            // Home is a real system transition; onStop must checkpoint/release.
            PrimePlayer departed=ui(this::active);long leavePosition=ui(()->active().player.getContentPosition());key(KeyEvent.KEYCODE_HOME);await("home_releases_player",()->active()==null&&departed.player==null&&departed.view==null,6000);Diagnostics.put(facts,"home_releases_native_player_and_surface",true);
            ResumeStore.Bookmark saved=new ResumeStore(activity,log).load(title,op);require(saved!=null&&saved.positionMs()>=leavePosition-1000,"Home retained actual checkpoint");Diagnostics.put(facts,"home_saves_real_resume_position",true);
            ui(()->{activity.startActivity(new Intent(activity,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));return null;});await("return_from_home",activity::hasWindowFocus,10000);require(ui(()->active()==null&&(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)==0),"return remains browsing without autoplay/global wake");Diagnostics.put(facts,"return_from_home_has_no_feature_autoplay",true);
            PrimeApi.Catalog catalog=api.catalog("",op,false);Diagnostics.Operation remote=new Diagnostics.Operation("audit_full_remote_regression");PrimeApi.Playback media=api.prepare(title,remote);JSONObject controls=new PlayerControlsCheck(test,activity,api,log).exercise(media,remote,catalog);Diagnostics.put(facts,"full_native_remote_regression",controls);
            op.finish(log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"playback-audit-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}result.putString("facts",facts.toString());test.finish(Activity.RESULT_OK,result);
        }catch(Exception error){try{android.graphics.Bitmap image=test.getUiAutomation().takeScreenshot();if(image!=null){try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"audit-failure-private.png"))){image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}image.recycle();}}catch(Exception ignored){}if(log!=null)op.finish(log,"failure",Diagnostics.object("stage",stage,"facts",facts,"exception",Diagnostics.exception(error)));result.putString("failure",stage+": "+error);result.putString("facts",facts.toString());test.finish(Activity.RESULT_CANCELED,result);}
        finally{if(activity!=null)ui(()->{if(controller!=null)controller.release();if(focus!=null)audio.abandonAudioFocusRequest(focus);if(active()!=null)active().requestStop("audit_cleanup");return null;});}
    }
}
