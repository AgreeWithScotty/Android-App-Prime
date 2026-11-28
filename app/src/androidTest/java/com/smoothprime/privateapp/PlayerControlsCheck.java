package com.smoothprime.privateapp;

import android.app.Instrumentation;
import android.os.SystemClock;
import android.view.*;
import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.*;
import org.json.JSONObject;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Actual public stream, production Activity dispatch and native Android key events. */
@OptIn(markerClass=UnstableApi.class)
final class PlayerControlsCheck {
    private final Instrumentation instrument;
    private final MainActivity activity;
    private final PrimeApi api;
    private final Diagnostics log;
    private final Field playbackField,sceneField,rootField,sessionField;
    PlayerControlsCheck(Instrumentation instrument,MainActivity activity,PrimeApi api,Diagnostics log)throws Exception{
        this.instrument=instrument;this.activity=activity;this.api=api;this.log=log;
        playbackField=field(MainActivity.class,"playback");sceneField=field(MainActivity.class,"scene");rootField=field(MainActivity.class,"root");sessionField=field(PrimePlayer.class,"mediaSession");
    }
    private static Field field(Class<?> type,String name)throws Exception{Field f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private Object read(Field field,Object owner){try{return field.get(owner);}catch(Exception e){throw new IllegalStateException(e);}}
    private PrimePlayer active(){return (PrimePlayer)read(playbackField,activity);}
    private PrimeView scene(){return (PrimeView)read(sceneField,activity);}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){
        Object[] value={null};RuntimeException[] error={null};
        instrument.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){error[0]=e;}});
        if(error[0]!=null)throw error[0];return (T)value[0];
    }
    private void await(Supplier<Boolean> state,String label,long timeoutMs)throws IOException{
        long end=SystemClock.elapsedRealtime()+timeoutMs;
        while(SystemClock.elapsedRealtime()<end){if(ui(state))return;SystemClock.sleep(100);}
        throw new IOException("TV control check timed out: "+label);
    }
    private void key(int key){instrument.sendKeyDownUpSync(key);instrument.waitForIdleSync();}
    private void hide()throws IOException{ui(()->{active().view.hideController();return null;});await(()->!active().view.isControllerFullyVisible(),"controls hidden",3000);SystemClock.sleep(300);}
    private void frame()throws IOException{await(()->active()!=null&&active().player!=null&&active().player.getVideoDecoderCounters()!=null&&active().player.getVideoDecoderCounters().renderedOutputBufferCount>0&&active().player.isPlaying(),"real rendered playing video",40000);}
    private void stopped(int selected,String action)throws IOException{
        await(()->active()==null,"stopped: "+action,5000);
        boolean returned=ui(()->{
            ViewGroup root=(ViewGroup)read(rootField,activity);
            return root.getChildCount()==1&&root.getChildAt(0)==scene()&&scene().hasFocus()&&scene().selected==selected&&!activity.isFinishing();
        });
        if(!returned)throw new IOException("Stop did not restore the selected catalog card: "+action);
    }
    private void openAgain(ProviderDocuments.Title title,String label)throws Exception{
        Diagnostics.Operation operation=new Diagnostics.Operation("public_controls_"+label);
        PrimeApi.Playback media=api.prepare(title,operation);ui(()->{activity.openPlayback(media,operation);return null;});frame();
    }
    JSONObject exercise(PrimeApi.Playback media,Diagnostics.Operation playback,PrimeApi.Catalog catalog)throws Exception{
        Diagnostics.Operation check=new Diagnostics.Operation("tv_remote_control_check");JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","real public provider feature on isolated Android TV emulator","credentials_used",false,"onn_remote_tested",false);
        try{
            int selected=ui(()->{scene().catalog(catalog.titles(),!catalog.next().isEmpty());scene().selected=Math.min(2,catalog.titles().size()-1);scene().top=false;activity.openPlayback(media,playback);return scene().selected;});
            frame();await(()->active().view.isControllerFullyVisible(),"initial controls visible",3000);
            Diagnostics.put(facts,"first_video_frame",true);Diagnostics.put(facts,"initial_controls_visible",true);
            hide();key(KeyEvent.KEYCODE_DPAD_CENTER);await(()->!active().player.getPlayWhenReady()&&active().view.isControllerFullyVisible(),"center pauses",3000);Diagnostics.put(facts,"center_pauses_and_shows_controls",true);
            key(KeyEvent.KEYCODE_DPAD_CENTER);await(()->active().player.getPlayWhenReady(),"center resumes",3000);Diagnostics.put(facts,"center_resumes",true);
            key(KeyEvent.KEYCODE_MEDIA_PAUSE);await(()->!active().player.getPlayWhenReady(),"media pause",3000);Diagnostics.put(facts,"dedicated_pause",true);
            hide();long before=ui(()->active().player.getCurrentPosition());key(KeyEvent.KEYCODE_DPAD_RIGHT);
            await(()->active().player.getCurrentPosition()>=before+9500,"right seeks ten seconds",3000);Diagnostics.put(facts,"right_seeks_ten_seconds",true);
            key(KeyEvent.KEYCODE_DPAD_LEFT);await(()->active().player.getCurrentPosition()<=before+1000,"left seeks back",4000);Diagnostics.put(facts,"left_seeks_ten_seconds",true);
            long heldBefore=ui(()->active().player.getCurrentPosition()),downTime=SystemClock.uptimeMillis();
            for(int i=0;i<4;i++){instrument.sendKeySync(new KeyEvent(downTime,SystemClock.uptimeMillis(),KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,i));SystemClock.sleep(120);}
            instrument.sendKeySync(new KeyEvent(downTime,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT,0));
            await(()->active().player.getCurrentPosition()>=heldBefore+29000,"held right scrubs",4000);
            Diagnostics.put(facts,"held_direction_scrubs",true);Diagnostics.put(facts,"seeking_keeps_paused_state",ui(()->!active().player.getPlayWhenReady()));
            key(KeyEvent.KEYCODE_MEDIA_PLAY);frame();Diagnostics.put(facts,"dedicated_play",true);
            hide();key(KeyEvent.KEYCODE_DPAD_UP);await(()->active().view.isControllerFullyVisible(),"up reveals",3000);Diagnostics.put(facts,"up_reveals_without_pausing",ui(()->active().player.getPlayWhenReady()));
            key(KeyEvent.KEYCODE_DPAD_UP);await(()->active().view.findViewById(R.id.player_stop).hasFocus(),"Stop focus via remote",3000);
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"player-controls.png"))){android.graphics.Bitmap shot=instrument.getUiAutomation().takeScreenshot();if(shot==null)throw new IOException("No control screenshot");shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);shot.recycle();}
            PrimePlayer first=ui(this::active);key(KeyEvent.KEYCODE_DPAD_CENTER);stopped(selected,"visible Stop button");Diagnostics.put(facts,"stop_button_releases_player_and_returns_catalog",first.player==null);
            openAgain(media.title(),"back");PrimePlayer back=ui(this::active);key(KeyEvent.KEYCODE_BACK);stopped(selected,"Back");Diagnostics.put(facts,"back_releases_player_and_returns_catalog",back.player==null);
            openAgain(media.title(),"media_stop");PrimePlayer mediaStop=ui(this::active);key(KeyEvent.KEYCODE_MEDIA_STOP);stopped(selected,"media Stop");Diagnostics.put(facts,"media_stop_releases_player_and_returns_catalog",mediaStop.player==null);
            openAgain(media.title(),"session_stop");PrimePlayer sessionStop=ui(this::active);
            var future=ui(()->new MediaController.Builder(activity,((MediaSession)read(sessionField,active())).getToken()).buildAsync());
            MediaController controller=future.get(10,TimeUnit.SECONDS);
            try{ui(()->{controller.stop();return null;});stopped(selected,"media session Stop");Diagnostics.put(facts,"session_stop_releases_player_and_returns_catalog",sessionStop.player==null);}
            finally{ui(()->{controller.release();return null;});}
            check.finish(log,"success",facts);
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"tv-remote-controls.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            return facts;
        }catch(Exception failure){check.finish(log,"failure",Diagnostics.exception(failure));throw failure;}
        finally{ui(()->{if(active()!=null)active().requestStop("test_cleanup");return null;});}
    }
}
