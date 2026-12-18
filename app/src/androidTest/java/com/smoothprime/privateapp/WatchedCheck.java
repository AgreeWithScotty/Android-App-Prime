package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.*;
import android.widget.FrameLayout;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Constructed state/UI regressions and a saved real public schema, never authenticated-account proof. */
final class WatchedCheck {
    private final Instrumentation instrument;
    WatchedCheck(Instrumentation instrument){this.instrument=instrument;}
    private static void require(boolean ok,String why)throws IOException{if(!ok)throw new IOException(why);}
    private static WatchState parse(Object... pairs){return WatchState.parse(Diagnostics.object(pairs));}
    void run(){
        Bundle output=new Bundle();Context context=instrument.getTargetContext();Diagnostics log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("watched_presentation_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"credentials_used",false,"physical_onn_tested",false,"authenticated_account_progress_verified",false,"positive_states","constructed parser and native UI regression inputs");
        try{
            require(parse("playbackStatus","FeatureFinished").label().equals("Watched"),"Finished flag");
            require(parse("playbackStatus","FeatureNotStarted").label().equals("Unwatched"),"Explicit unwatched");
            require(parse("duration",1200).label().isEmpty()&&WatchState.UNKNOWN.label().isEmpty(),"Unknown must stay blank");
            WatchState inProgress=parse("playbackStatus","FeatureInProgress","resumeTime",360,"runTime",1800);
            require(inProgress.label().equals("6:00 played  ·  24:00 left")&&inProgress.percent()==20,"Exact played and remaining seconds");
            require(inProgress.local(new ResumeStore.Bookmark(180000,1800000)).positionMs()==360000&&parse("resumeTime",180,"runTime",1800).local(new ResumeStore.Bookmark(360000,1800000)).positionMs()==360000,"Farthest positive source");
            require(parse("progress",Diagnostics.object("percentage",2.327)).percentage()==2.327&&parse("progress",Diagnostics.object("percentage",10.098)).percentage()==10.098,"Provider percentages are 0 to 100");
            require(parse("progress",Diagnostics.object("percentage",.2,"unit","fraction")).percentage()==20,"Explicit fraction");
            require(parse("duration",1800,"minutesRemaining",24).label().equals("~6:00 played  ·  ~24:00 left"),"Estimated minutes marked");
            require(parse("resumeTime",360,"progress",Diagnostics.object("percentage",20)).label().equals("6:00 played  ·  ~24:00 left"),"Estimated total marked");
            require(WatchState.duration("PT1H2M3S")==3723000&&WatchState.duration("1:02:03")==3723000&&WatchState.duration("1 hr 2 min 3 sec")==3723000&&WatchState.duration("bad")==0,"Duration formats");
            require(!parse("videoMaterialType","Trailer","resumeTime",500).known()&&!parse("isTrailer",true,"resumeTime",500).known(),"Trailer isolation");
            require(!parse("related",Diagnostics.object("resumeTime",400)).known(),"Related map isolation");
            String raw=new String(Files.readAllBytes(new File(context.getFilesDir(),"cloud-resume-fixture-private.response").toPath()),StandardCharsets.UTF_8);JSONObject fixture=new JSONObject(new String(Files.readAllBytes(new File(context.getFilesDir(),"cloud-resume-fixture-private.json").toPath()),StandardCharsets.UTF_8));
            ProviderDocuments.Title title=new ProviderDocuments.Title(fixture.getString("id"),"Selected episode",fixture.getString("address"),"","","","episode","");
            WatchState publicState=WatchState.selected(new ProviderDocuments(raw),title);require(publicState.status().equals("unwatched")&&publicState.positionMs()==0,"Real public selected episode schema");
            JSONObject changed=new JSONObject(raw),state=changed.getJSONObject("body").getJSONObject("atf").getJSONObject("state"),self=state.getJSONObject("self");String canonical="";
            for(Iterator<String> keys=self.keys();keys.hasNext();){String key=keys.next();JSONObject record=self.getJSONObject(key);if(title.id().equals(key)||title.id().equals(record.optString("compactGTI")))canonical=key;}
            require(!canonical.isEmpty(),"Own canonical record");
            JSONObject playback=state.getJSONObject("action").getJSONObject("atf").getJSONObject(state.getString("pageTitleId")).getJSONArray("primaryActions").getJSONObject(0).getJSONObject("payload").getJSONObject("playback");
            List<JSONObject> bindings=new ArrayList<>();bindings(changed,canonical,bindings);require(!bindings.isEmpty(),"Own feature bindings");
            for(JSONObject binding:bindings)binding.put("playbackStatus","FeatureInProgress").put("resumeTime",360).put("runTime",1800);
            WatchState joined=WatchState.selected(new ProviderDocuments(changed.toString()),title);
            require(joined.label().equals(inProgress.label()),"Selected feature progress joins own runtime: "+joined+"; label="+joined.label()+"; changed bindings="+bindings.size());
            for(JSONObject binding:bindings)binding.put("playbackID","other-episode");require(!WatchState.selected(new ProviderDocuments(changed.toString()),title).known(),"Sibling action cannot supply progress");
            for(JSONObject binding:bindings)binding.put("playbackID",canonical).put("videoMaterialType","Trailer");require(!WatchState.selected(new ProviderDocuments(changed.toString()),title).known(),"Trailer cannot supply selected progress");
            for(JSONObject binding:bindings)binding.put("videoMaterialType","Feature").put("playbackStatus","FeatureFinished");
            ProviderDocuments.Title stale=new ProviderDocuments.Title(title.id(),title.name(),title.detail(),"","","","episode","","",inProgress);
            require(WatchState.selected(new ProviderDocuments(changed.toString()),stale).label().equals("Watched"),"Fresh finished supersedes embedded prior position");
            Diagnostics.put(facts,"real_public_unwatched_schema_read",true);Diagnostics.put(facts,"selected_sibling_trailer_and_stale_card_cases",true);Diagnostics.put(facts,"kodi_labels_percent_units_durations_and_farthest_position",true);
            context.getSharedPreferences("account",Context.MODE_PRIVATE).edit().putBoolean("session_verified",false).commit();
            MainActivity activity=(MainActivity)instrument.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            java.lang.reflect.Field preloaderField=MainActivity.class.getDeclaredField("preloader"),activeField=MainActivity.class.getDeclaredField("active");preloaderField.setAccessible(true);activeField.setAccessible(true);
            boolean[] idle={false};long deadline=android.os.SystemClock.elapsedRealtime()+20000;
            while(android.os.SystemClock.elapsedRealtime()<deadline&&!idle[0]){
                instrument.runOnMainSync(()->{try{idle[0]=((MenuPreloader)preloaderField.get(activity)).pending()==0&&activeField.get(activity)==null;}catch(Exception error){throw new IllegalStateException(error);}});android.os.SystemClock.sleep(100);
            }
            require(idle[0],"Public startup settled before isolated UI scope fixture");
            PrimeView[] scene={null};CatalogProgress[] progress={null};PrimeApi[] api={null};Artwork[] art={null};FrameLayout root=(FrameLayout)activity.findViewById(android.R.id.content);
            SharedPreferences prefs=context.getSharedPreferences("amazon_profile",Context.MODE_PRIVATE);String original=prefs.getString("confirmed_resume_scope",null);
            try{
                prefs.edit().putString("confirmed_resume_scope","constructed-ui-scope-a").commit();
                instrument.runOnMainSync(()->{
                    api[0]=new PrimeApi(activity,log,"UI fixture");api[0].markVerified(true);art[0]=new Artwork(activity,api[0]);progress[0]=new CatalogProgress(activity,api[0],()->{});
                    progress[0].focus(List.of(),0,true);
                    scene[0]=new PrimeView(activity,art[0],new PrimeView.Actions(){public void nav(int i){}public void play(ProviderDocuments.Title t){}public void more(){}public void account(){}public void focus(ProviderDocuments.Title t){}});
                    scene[0].progress=progress[0];scene[0].diagnostics=log;scene[0].signedIn=true;scene[0].profileName="UI fixture";
                    scene[0].catalog(List.of(new ProviderDocuments.Title("fixture-progress","In progress",title.detail(),"","","Constructed UI states: played time and time left, completed, and explicitly unwatched.","movie","2026","",inProgress),new ProviderDocuments.Title("fixture-watched","Completed",title.detail(),"","","","movie","2026","",parse("isWatched",true)),new ProviderDocuments.Title("fixture-unwatched","Not started",title.detail(),"","","","movie","2026","",parse("playbackStatus","FeatureNotStarted"))),false);
                    scene[0].top=false;root.addView(scene[0],new FrameLayout.LayoutParams(-1,-1));scene[0].requestFocus();
                });
                require(progress[0].state(scene[0].titles.get(0)).label().equals(inProgress.label()),"Confirmed scope rendering");
                prefs.edit().remove("confirmed_resume_scope").commit();require(!progress[0].state(scene[0].titles.get(0)).known(),"Unconfirmed profile must hide state");
                prefs.edit().putString("confirmed_resume_scope","constructed-ui-scope-b").commit();require(!progress[0].state(scene[0].titles.get(0)).known(),"Changed profile must hide prior card state");
                prefs.edit().putString("confirmed_resume_scope","constructed-ui-scope-a").commit();
                instrument.runOnMainSync(()->scene[0].invalidate());
                instrument.waitForIdleSync();android.os.SystemClock.sleep(500);
                require(progress[0].state(scene[0].titles.get(0)).known(),"UI scope remains confirmed for screenshot");
                Bitmap image=instrument.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"watched-cards.png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}finally{image.recycle();}
                Diagnostics.put(facts,"native_card_and_hero_screenshot",true);Diagnostics.put(facts,"unconfirmed_profile_hides_state",true);Diagnostics.put(facts,"changed_profile_hides_prior_card_state",true);
            }finally{
                instrument.runOnMainSync(()->{if(scene[0]!=null)root.removeView(scene[0]);if(progress[0]!=null)progress[0].close();if(art[0]!=null)art[0].close();if(api[0]!=null)api[0].markVerified(false);});
                context.getSharedPreferences("account",Context.MODE_PRIVATE).edit().putBoolean("session_verified",false).commit();
                if(original==null)prefs.edit().remove("confirmed_resume_scope").commit();else prefs.edit().putString("confirmed_resume_scope",original).commit();
            }
            op.finish(log,"success",facts);output.putString("result",facts.toString());
            Files.write(new File(context.getFilesDir(),"watched-check.json").toPath(),facts.toString(2).getBytes(StandardCharsets.UTF_8));instrument.finish(Activity.RESULT_OK,output);
        }catch(Exception error){op.finish(log,"failure",Diagnostics.exception(error));output.putString("error",error.toString());instrument.finish(Activity.RESULT_CANCELED,output);}
    }
    private static void bindings(Object raw,String canonical,List<JSONObject> result){
        if(raw instanceof JSONObject node){if(canonical.equals(node.optString("playbackID"))&&"Feature".equals(node.optString("videoMaterialType")))result.add(node);for(Iterator<String> keys=node.keys();keys.hasNext();)bindings(node.opt(keys.next()),canonical,result);}
        else if(raw instanceof JSONArray rows)for(int i=0;i<rows.length();i++)bindings(rows.opt(i),canonical,result);
    }
}
