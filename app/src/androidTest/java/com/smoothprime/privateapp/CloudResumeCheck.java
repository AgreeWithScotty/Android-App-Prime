package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.KeyEvent;
import android.webkit.WebSettings;
import androidx.annotation.OptIn;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Supplier;

/** Actual native choice/storage/player checks. Modified parser inputs never certify account progress. */
@OptIn(markerClass=UnstableApi.class)
final class CloudResumeCheck {
    private final Instrumentation instrument;
    private final boolean progressProbe;
    private MainActivity activity;
    private Diagnostics log;
    private Field playerField;
    private String stage="startup";
    private final JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"credentials_used",false,"physical_onn_tested",false,"signed_in_cloud_progress_verified",false,"positive_progress_input","modified real public response; parser and native UI regression only");
    CloudResumeCheck(Instrumentation instrument){this(instrument,false);}
    CloudResumeCheck(Instrumentation instrument,boolean progressProbe){this.instrument=instrument;this.progressProbe=progressProbe;}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] failure={null};instrument.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException error){failure[0]=error;}});if(failure[0]!=null)throw failure[0];return (T)value[0];}
    private void require(boolean condition)throws IOException{if(!condition)throw new IOException("Native resume observation failed at "+stage);}
    private void await(String step,Supplier<Boolean> ready,long timeout)throws IOException{stage=step;long end=SystemClock.elapsedRealtime()+timeout;while(SystemClock.elapsedRealtime()<end){if(ui(ready))return;SystemClock.sleep(100);}throw new IOException("Native resume check timed out at "+stage);}
    private void key(int code){instrument.sendKeyDownUpSync(code);instrument.waitForIdleSync();}
    private void promptReady(AlertDialog dialog)throws IOException{await("resume_dialog_remote_focus",()->dialog.isShowing()&&dialog.getWindow().getDecorView().hasWindowFocus(),5000);}
    private String read(String name)throws IOException{return new String(java.nio.file.Files.readAllBytes(new File(activity.getFilesDir(),name).toPath()),StandardCharsets.UTF_8);}
    private PrimePlayer active(){try{return (PrimePlayer)playerField.get(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private void frame()throws IOException{await("actual_native_video_frame",()->active()!=null&&active().player!=null&&active().player.isPlaying()&&active().player.getVideoDecoderCounters()!=null&&active().player.getVideoDecoderCounters().renderedOutputBufferCount>0,40000);}
    private static String oldKey(String scope,String host,String id)throws Exception{byte[] bytes=MessageDigest.getInstance("SHA-256").digest((scope+"\n"+host+"\n"+id).getBytes(StandardCharsets.UTF_8));StringBuilder result=new StringBuilder("v2_");for(byte b:bytes)result.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return result.toString();}
    private void rejects(ProviderDocuments document,String id)throws Exception{try{ResumeService.parse(document,id);throw new IllegalStateException("Unrelated progress accepted");}catch(IOException expected){}}
    private void controlsAndChoice(ProviderDocuments.Title title,ResumeStore store,ResumeService.Cloud cloud,Diagnostics.Operation op)throws Exception{
        AtomicReference<ResumeService.Choice> chosen=new AtomicReference<>();AtomicBoolean cancelled=new AtomicBoolean(),retried=new AtomicBoolean();
        ResumeService.Plan plan=new ResumeService.Plan(ProfileService.resumeScope(activity),store.loadChecked(title,op),cloud,true);
        stage="native_resume_choice";AlertDialog dialog=ui(()->ResumePrompt.show(activity,"Native resume choice check",plan,log,op,chosen::set,()->retried.set(true),()->cancelled.set(true)));
        promptReady(dialog);
        ui(()->{activity.getWindow().getDecorView().invalidate();return null;});instrument.waitForIdleSync();
        android.graphics.Bitmap shot=instrument.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"resume-choice.png"))){shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{shot.recycle();}
        AlertDialog firstDialog=dialog;require(ui(()->firstDialog.getListView().getSelectedItemPosition()==0));key(KeyEvent.KEYCODE_DPAD_CENTER);require(chosen.get()!=null&&chosen.get().positionMs()==60000&&chosen.get().source().equals("this_tv"));
        Diagnostics.put(facts,"native_remote_default_resume_selects_farthest_position",true);require(plan.choices().size()==1);Diagnostics.put(facts,"only_one_farthest_resume_choice",true);
        ResumeService.Plan fartherCloud=new ResumeService.Plan(plan.scope(),new ResumeStore.Bookmark(180000,1800000),new ResumeService.Cloud(360000,1800000,"FeatureInProgress","test"),true);
        ResumeService.Plan fartherTv=new ResumeService.Plan(plan.scope(),new ResumeStore.Bookmark(360000,1800000),new ResumeService.Cloud(180000,1800000,"FeatureInProgress","test"),true);
        for(ResumeService.Plan sample:java.util.List.of(fartherCloud,fartherTv)){require(sample.choices().size()==1&&sample.choices().get(0).positionMs()==360000&&sample.choices().get(0).label().equals("Resume from 6:00"));}
        Diagnostics.put(facts,"three_vs_six_minutes_selects_six_in_either_direction",true);
        chosen.set(null);dialog=ui(()->ResumePrompt.show(activity,"Start over check",plan,log,op,chosen::set,()->{},()->cancelled.set(true)));
        promptReady(dialog);for(int i=0;i<plan.choices().size();i++)key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);await("start_over_remote_choice",()->chosen.get()!=null,3000);require(chosen.get().positionMs()==0);
        require(store.loadChecked(title,op).positionMs()==60000);Diagnostics.put(facts,"start_over_choice_does_not_erase_before_playback",true);
        chosen.set(null);dialog=ui(()->ResumePrompt.show(activity,"Cancel resume check",plan,log,op,chosen::set,()->{},()->cancelled.set(true)));promptReady(dialog);key(KeyEvent.KEYCODE_BACK);await("back_cancels_resume_dialog",cancelled::get,3000);require(chosen.get()==null&&store.loadChecked(title,op).positionMs()==60000);
        Diagnostics.put(facts,"native_back_cancels_and_preserves_bookmark",true);
        ResumeService.Plan failed=new ResumeService.Plan(plan.scope(),null,null,false);dialog=ui(()->ResumePrompt.show(activity,"Retry check",failed,log,op,chosen::set,()->retried.set(true),()->{}));promptReady(dialog);key(KeyEvent.KEYCODE_DPAD_CENTER);await("retry_remote_choice",retried::get,3000);require(chosen.get()==null);Diagnostics.put(facts,"failed_lookup_defaults_to_retry_not_start_over",true);
    }
    void run(){
        Bundle result=new Bundle();Diagnostics.Operation op=new Diagnostics.Operation("native_cloud_resume_check");
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));log=new Diagnostics(activity);
            JSONObject fixture=new JSONObject(read("cloud-resume-fixture-private.json"));String raw=read("cloud-resume-fixture-private.response");
            ProviderDocuments.Title title=new ProviderDocuments.Title(fixture.getString("id"),"Public declared episode resume check",fixture.getString("address"),"","","","episode","");
            stage="real_public_selected_progress_schema";ResumeService.Cloud unsigned=ResumeService.parse(new ProviderDocuments(raw),title.id());require(unsigned.positionMs()==0);Diagnostics.put(facts,"real_public_selected_episode_unwatched_schema_read",true);
            JSONObject changed=new JSONObject(raw),state=changed.getJSONObject("body").getJSONObject("atf").getJSONObject("state"),self=state.getJSONObject("self");String canonical="",sibling="";
            for(Iterator<String> keys=self.keys();keys.hasNext();){String id=keys.next();JSONObject record=self.getJSONObject(id);if(title.id().equals(record.optString("compactGTI")))canonical=id;else if("episode".equals(record.optString("titleType")))sibling=record.optString("compactGTI");}
            if(sibling.isEmpty()){sibling="sibling-resume-regression";self.put("amzn1.dv.gti.resume-regression-sibling",Diagnostics.object("gti","amzn1.dv.gti.resume-regression-sibling","compactGTI",sibling,"titleType","episode"));}
            JSONArray primary=state.getJSONObject("action").getJSONObject("atf").getJSONObject(state.getString("pageTitleId")).getJSONArray("primaryActions");JSONObject playback=null;
            for(int i=0;i<primary.length();i++){JSONObject item=primary.getJSONObject(i).optJSONObject("payload"),p=item==null?null:item.optJSONObject("playback");if(p!=null&&canonical.equals(p.optString("playbackID"))){playback=p;break;}}
            require(playback!=null);playback.put("resumeTime",45.125).put("playbackStatus","FeatureInProgress");
            ResumeService.Cloud cloud=ResumeService.parse(new ProviderDocuments(changed.toString()),title.id());require(cloud.positionMs()==45125);require(!sibling.isEmpty());rejects(new ProviderDocuments(changed.toString()),sibling);
            playback.put("isTrailer",true);rejects(new ProviderDocuments(changed.toString()),title.id());playback.put("isTrailer",false).put("playbackStatus","FeatureFinished");require(ResumeService.parse(new ProviderDocuments(changed.toString()),title.id()).positionMs()==0);
            Diagnostics.put(facts,"parser_regression_seconds_conversion_sibling_trailer_finished_cases",true);
            stage="profile_scoped_legacy_host_migration";String scope=ProfileService.hash("native-resume-check-profile-one");activity.getSharedPreferences("amazon_profile",0).edit().putString("confirmed_resume_scope",scope).commit();
            String old=oldKey(scope,"amazon.com",title.id());activity.getSharedPreferences("playback_resume",0).edit().putString(old,Diagnostics.object("schema",1,"position_ms",60000,"duration_ms",unsigned.durationMs(),"updated_at_ms",100).toString()).commit();
            ResumeStore store=new ResumeStore(activity,log);require(store.loadChecked(title,op).positionMs()==60000);require(!activity.getSharedPreferences("playback_resume",0).contains(old));
            activity.getSharedPreferences("amazon_profile",0).edit().putString("confirmed_resume_scope",ProfileService.hash("native-resume-check-profile-two")).commit();require(new ResumeStore(activity,log).loadChecked(title,op)==null);
            activity.getSharedPreferences("amazon_profile",0).edit().putString("confirmed_resume_scope",scope).commit();Diagnostics.put(facts,"legacy_same_title_host_migration_and_local_profile_isolation",true);
            controlsAndChoice(title,store,cloud,op);Diagnostics.put(facts,"native_choice_storage_checks_passed",true);
            stage="fresh_real_public_feature_prepare";PrimeApi api=new PrimeApi(activity,log,ui(()->WebSettings.getDefaultUserAgent(activity)));api.discover(op);Diagnostics.Operation movie=new Diagnostics.Operation("real_public_resume_selected_position");PrimeApi.Playback media=api.prepare(title,movie);
            Diagnostics.put(facts,"shared_playlist_check",PlaylistCheck.run(media.session(),log,op));
            playerField=MainActivity.class.getDeclaredField("playback");playerField.setAccessible(true);
            PrimeApi.Playback firstMedia=media;Diagnostics.Operation firstMovie=movie;ui(()->{activity.openPlayback(firstMedia,firstMovie);return null;});frame();key(KeyEvent.KEYCODE_MEDIA_PAUSE);require(Math.abs(ui(()->active().player.getContentPosition())-60000)<3000);Diagnostics.put(facts,"actual_public_feature_local_resume_frame",true);
            key(KeyEvent.KEYCODE_MEDIA_STOP);await("explicit_native_stop",()->active()==null,5000);
            // The explicit choice overload is the same path used by MainActivity's cloud handoff.
            movie=new Diagnostics.Operation("real_public_explicit_resume_position");media=api.prepare(title,movie);PrimeApi.Playback ready=media;Diagnostics.Operation playbackOp=movie;
            ui(()->{try{java.lang.reflect.Method open=MainActivity.class.getDeclaredMethod("openPlayback",PrimeApi.Playback.class,Diagnostics.Operation.class,Long.class);open.setAccessible(true);open.invoke(activity,ready,playbackOp,45125L);return null;}catch(Exception error){throw new IllegalStateException(error);}});frame();key(KeyEvent.KEYCODE_DPAD_CENTER);long resumed=ui(()->active().player.getContentPosition());require(!ui(()->active().player.getPlayWhenReady())&&Math.abs(resumed-45125)<3000);Diagnostics.put(facts,"actual_public_feature_explicit_resume_frame_ms",resumed);
            key(KeyEvent.KEYCODE_DPAD_RIGHT);await("right_exact_15_seconds",()->Math.abs(active().player.getContentPosition()-(resumed+15000))<500,10000);key(KeyEvent.KEYCODE_DPAD_LEFT);await("left_exact_15_seconds",()->Math.abs(active().player.getContentPosition()-resumed)<500,10000);
            ProgressProbe probe=progressProbe?new ProgressProbe(instrument,api,ready.session().progressContext(),ui(()->active().player.getContentPosition())):null;
            key(KeyEvent.KEYCODE_BACK);await("back_stops_actual_feature",()->active()==null,5000);if(probe!=null){probe.stop(resumed);Diagnostics.put(facts,"cloud_progress_protocol",probe.facts);}
            require(Math.abs(store.loadChecked(title,op).positionMs()-resumed)<500);Diagnostics.put(facts,"actual_native_pause_15s_back_stop_and_saved_position",true);
            // Return the test-only confirmed scope to guest state; no account is forged.
            activity.getSharedPreferences("amazon_profile",0).edit().remove("confirmed_resume_scope").commit();
            op.finish(log,"success",facts);result.putString("facts",facts.toString());writeFacts();instrument.finish(Activity.RESULT_OK,result);
        }catch(Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));if(log!=null)op.finish(log,"failure",facts);result.putString("failure",facts.toString());try{writeFacts();}catch(Exception logging){if(log!=null)log.event("resume_check_output","diagnostics","failure",op,Diagnostics.exception(logging));}instrument.finish(Activity.RESULT_CANCELED,result);}
    }
    private void writeFacts()throws Exception{try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"cloud-resume-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}}
}
