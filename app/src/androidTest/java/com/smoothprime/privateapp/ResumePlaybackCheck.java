package com.smoothprime.privateapp;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.KeyEvent;
import android.webkit.WebSettings;
import androidx.annotation.OptIn;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import org.json.JSONObject;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Real native playback, native seeking/ending and durable storage across two process runs. */
@OptIn(markerClass=UnstableApi.class)
final class ResumePlaybackCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private PrimeApi api;
    private Diagnostics log;
    private ResumeStore store;
    private Field playbackField;
    private String stage="startup";
    private final ProviderDocuments.Title title=new ProviderDocuments.Title("0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","Public resume check","https://www.primevideo.com/detail/0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","","","","episode","");
    ResumePlaybackCheck(Instrumentation instrument){this.instrument=instrument;}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] failure={null};instrument.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){failure[0]=e;}});if(failure[0]!=null)throw failure[0];return (T)value[0];}
    private PrimePlayer active(){try{return (PrimePlayer)playbackField.get(activity);}catch(Exception e){throw new IllegalStateException(e);}}
    private void await(String label,Supplier<Boolean> ready,long timeout)throws IOException{stage=label;long end=SystemClock.elapsedRealtime()+timeout;while(SystemClock.elapsedRealtime()<end){if(ui(ready))return;SystemClock.sleep(100);}throw new IOException("Resume check timeout");}
    private void frame()throws IOException{await("actual_video_frame",()->active()!=null&&active().player!=null&&active().player.getVideoDecoderCounters()!=null&&active().player.getVideoDecoderCounters().renderedOutputBufferCount>0&&active().player.isPlaying(),40000);}
    private void key(int key){instrument.sendKeyDownUpSync(key);instrument.waitForIdleSync();}
    private void open(String phase)throws Exception{
        stage="prepare_"+phase;Diagnostics.Operation playback=new Diagnostics.Operation("public_resume_"+phase);
        PrimeApi.Playback media=api.prepare(title,playback);ui(()->{activity.openPlayback(media,playback);return null;});frame();
    }
    private static void require(boolean condition)throws IOException{if(!condition)throw new IOException("Resume observation did not match expectation");}
    void run(String mode){
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"phase",mode,"credentials_used",false,"onn_device_tested",false,"source","actual public provider video on isolated TV emulator");
        Bundle result=new Bundle();Diagnostics.Operation op=new Diagnostics.Operation("native_resume_"+mode);
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            playbackField=MainActivity.class.getDeclaredField("playback");playbackField.setAccessible(true);
            log=new Diagnostics(activity);store=new ResumeStore(activity,log);api=new PrimeApi(activity,log,ui(()->WebSettings.getDefaultUserAgent(activity)));api.discover(op);
            if("write".equals(mode)){
                stage="clean_public_fixture_bookmark";require(store.clear(title,"test_setup",true,op));open("write");
                // Observe the actual periodic checkpoint before using a seek or stop save.
                stage="periodic_checkpoint";SystemClock.sleep(10500);ResumeStore.Bookmark periodic=store.load(title,op);require(periodic!=null&&periodic.positionMs()>0);Diagnostics.put(facts,"periodic_checkpoint_from_actual_playback",true);
                key(KeyEvent.KEYCODE_MEDIA_PAUSE);long target=45000;
                ui(()->{active().player.seekTo(target);return null;});await("seek_to_bookmark",()->active().player.getPlaybackState()==Player.STATE_READY&&active().player.getContentPosition()>=target,15000);
                ui(()->{active().player.play();return null;});frame();key(KeyEvent.KEYCODE_MEDIA_PAUSE);
                long stopped=ui(()->active().player.getContentPosition());key(KeyEvent.KEYCODE_MEDIA_STOP);await("explicit_stop",()->active()==null,5000);
                ResumeStore.Bookmark saved=store.load(title,op);require(saved!=null&&Math.abs(saved.positionMs()-stopped)<500);
                Diagnostics.put(facts,"stop_position_ms",stopped);Diagnostics.put(facts,"durably_saved_position_ms",saved.positionMs());Diagnostics.put(facts,"stop_position_saved",true);
            }else if("read".equals(mode)){
                stage="read_after_process_restart";ResumeStore.Bookmark previous=store.load(title,op);require(previous!=null&&previous.positionMs()>=45000);
                open("after_restart");long resumed=ui(()->active().player.getContentPosition());require(Math.abs(resumed-previous.positionMs())<2500);
                Diagnostics.put(facts,"saved_position_before_reopen_ms",previous.positionMs());Diagnostics.put(facts,"rendered_resume_position_ms",resumed);Diagnostics.put(facts,"resumed_after_process_restart",true);
                PrimeApi.Catalog catalog=api.catalog("",op,false);ProviderDocuments.Title other=catalog.titles().stream().filter(t->!t.id().equals(title.id())).findFirst().orElseThrow();
                stage="other_title_isolation";require(store.load(other,op)==null);Diagnostics.put(facts,"other_title_does_not_inherit_position",true);
                stage="actual_natural_completion";long duration=ui(()->active().player.getContentDuration());require(duration>60000);
                ui(()->{active().player.seekTo(duration-800);active().player.play();return null;});await("natural_stream_end",()->active()==null,40000);
                require(store.load(title,op)==null);Diagnostics.put(facts,"natural_completion_clears_bookmark",true);
                open("restart_after_completion");long fresh=ui(()->active().player.getContentPosition());require(fresh<2500);Diagnostics.put(facts,"completed_title_starts_at_beginning",true);Diagnostics.put(facts,"fresh_position_ms",fresh);
                key(KeyEvent.KEYCODE_MEDIA_STOP);await("stop_fresh_playback",()->active()==null,5000);
            }else throw new IllegalArgumentException("Unknown resume check mode");
            op.finish(log,"success",facts);result.putString("facts",facts.toString());
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"resume-"+mode+".json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            instrument.finish(Activity.RESULT_OK,result);
        }catch(Exception failure){
            Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(failure));if(log!=null)op.finish(log,"failure",facts);result.putString("failure",facts.toString());instrument.finish(Activity.RESULT_CANCELED,result);
        }
    }
}
