package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.KeyEvent;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Private existing-session validation against actual Amazon HTTP; fixtures are deleted, never packaged. */
final class ProfileCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private PrimeApi api;
    private PrimeView scene;
    private MenuPreloader preloader;
    private String stage="startup";
    ProfileCheck(Instrumentation instrument){this.instrument=instrument;}
    private <T>T ui(Callable<T> action)throws Exception{AtomicReference<T> value=new AtomicReference<>();AtomicReference<Exception> error=new AtomicReference<>();instrument.runOnMainSync(()->{try{value.set(action.call());}catch(Exception failure){error.set(failure);}});if(error.get()!=null)throw error.get();return value.get();}
    private static Object field(Object object,String name)throws Exception{Field value=object.getClass().getDeclaredField(name);value.setAccessible(true);return value.get(object);}
    private void require(boolean value)throws IOException{if(!value){if(api!=null&&scene!=null)api.log.event("profile_check_ui_state",stage,"failure",null,Diagnostics.object("menu",scene.nav,"top",scene.top,"profile_focus",scene.profileFocus,"scene_has_focus",scene.hasFocus(),"activity_has_window_focus",activity.hasWindowFocus()));throw new IOException("Actual profile check failed at "+stage);}}
    private void await(Callable<Boolean> condition,long timeout)throws Exception{long end=SystemClock.elapsedRealtime()+timeout;while(SystemClock.elapsedRealtime()<end){if(ui(condition))return;SystemClock.sleep(100);}throw new IOException("Actual profile check timed out at "+stage);}
    private void key(int code){instrument.sendKeyDownUpSync(code);instrument.waitForIdleSync();SystemClock.sleep(100);}
    private void invoke(String name,Class<?>[] types,Object... args)throws Exception{Method method=MainActivity.class.getDeclaredMethod(name,types);method.setAccessible(true);ui(()->{method.invoke(activity,args);return null;});}
    private void storage(ProviderDocuments.Title title,ProfileService.Snapshot snapshot,Diagnostics log,Diagnostics.Operation op,JSONObject facts)throws Exception{
        stage="real_private_resume_storage";SharedPreferences context=activity.getSharedPreferences("amazon_profile",Context.MODE_PRIVATE);String a=snapshot.scope(),b=ProfileService.hash("local-storage-boundary-check\n"+UUID.randomUUID());
        require(context.edit().putString("confirmed_resume_scope","").commit());ResumeStore legacy=new ResumeStore(activity,log);require(legacy.save(title,11000,600000,"private_storage_check",true,op));
        require(context.edit().putString("confirmed_resume_scope",b).commit());require(new ResumeStore(activity,log).load(title,op)==null);Diagnostics.put(facts,"other_profile_cannot_claim_legacy_before_first_playback",true);
        require(context.edit().putString("confirmed_resume_scope",a).commit());ResumeStore first=new ResumeStore(activity,log);require(first.load(title,op).positionMs()==11000);
        Diagnostics.put(facts,"legacy_position_bound_to_first_verified_profile",true);
        require(context.edit().putString("confirmed_resume_scope",b).commit());ResumeStore second=new ResumeStore(activity,log);require(second.load(title,op)==null);
        require(first.save(title,33000,600000,"captured_profile_write",true,op));require(second.save(title,22000,600000,"independent_profile_storage",true,op));
        require(first.load(title,op).positionMs()==33000&&second.load(title,op).positionMs()==22000);
        require(context.edit().putString("confirmed_resume_scope",a).commit());require(new ResumeStore(activity,log).load(title,op).positionMs()==33000);
        require(second.clear(title,"completion_in_other_namespace",true,op));require(first.load(title,op).positionMs()==33000);
        require(first.clear(title,"private_check_cleanup",true,op));
        Diagnostics.put(facts,"real_android_storage_namespace_isolation",true);Diagnostics.put(facts,"old_player_store_keeps_original_profile",true);Diagnostics.put(facts,"completion_clear_is_profile_local",true);Diagnostics.put(facts,"second_namespace_is_local_storage_check_not_amazon_profile",true);
    }
    void run(){
        Bundle result=new Bundle();Diagnostics log=new Diagnostics(instrument.getTargetContext());Diagnostics.Operation op=new Diagnostics.Operation("actual_amazon_profile_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","production Android profile service, actual Amazon HTTP, native TV keys and private Android storage","existing_private_session_used",true,"new_password_login_tested",false,"onn_device_tested",false,"watch_history_mutated",false,"profile_creation_requested",false,"second_amazon_profile_switch_verified",false,"pin_roundtrip_verified",false);
        File input=new File(instrument.getTargetContext().getFilesDir(),"profile-session-private.json");
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            api=(PrimeApi)field(activity,"api");scene=(PrimeView)field(activity,"scene");preloader=(MenuPreloader)field(activity,"preloader");
            JSONObject session=new JSONObject(new String(java.nio.file.Files.readAllBytes(input.toPath()),StandardCharsets.UTF_8));JSONArray cookies=session.getJSONArray("cookies");
            stage="private_session_setup";ui(()->{for(int i=0;i<cookies.length();i++){JSONObject cookie=cookies.getJSONObject(i);CookieManager.getInstance().setCookie(cookie.getString("url"),cookie.getString("cookie"));}CookieManager.getInstance().flush();return null;});
            java.nio.file.Files.delete(input.toPath());
            stage="actual_session_verification";api.discover(op);PrimeApi.Catalog catalog=api.catalog(MenuBrowser.HOME,op,true);require(catalog.verified());api.markVerified(catalog.verified());
            ui(()->{scene.signedIn=catalog.verified();preloader.reset(true);activity.menuFocus(6);return null;});
            stage="actual_profile_list";ProfileService.Snapshot snapshot=api.profiles.refresh(op);require(snapshot.active()!=null);Diagnostics.put(facts,"real_profile_count",snapshot.profiles().size());Diagnostics.put(facts,"active_profile_verified",true);
            String expectedName=snapshot.active().name();stage="native_top_right_picker";ui(()->{activity.menuFocus(6);return null;});await(()->scene.top&&scene.nav==6&&scene.hasFocus()&&activity.hasWindowFocus(),5000);key(KeyEvent.KEYCODE_DPAD_RIGHT);require(ui(()->scene.profileFocus));key(KeyEvent.KEYCODE_DPAD_CENTER);
            await(()->{if((boolean)field(activity,"profileBusy"))return false;var root=instrument.getUiAutomation().getRootInActiveWindow();if(root==null)return false;for(var node:root.findAccessibilityNodeInfosByText("Amazon profiles"))if(node.getText()!=null&&"Amazon profiles".contentEquals(node.getText()))return true;return false;},35000);
            require(ui(()->scene.profileName.equals(expectedName)));Diagnostics.put(facts,"top_right_picker_opened_by_tv_remote",true);Diagnostics.put(facts,"active_name_in_top_right",true);
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"profile-picker-private.png"))){android.graphics.Bitmap shot=instrument.getUiAutomation().takeScreenshot();if(shot==null)throw new IOException("No native picker screenshot");shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);shot.recycle();}
            key(KeyEvent.KEYCODE_BACK);require(!ui(()->activity.isFinishing()));Diagnostics.put(facts,"picker_back_returns_without_signout",true);
            stage="actual_declared_switch_post_same_profile";snapshot=api.profiles.refresh(op);String initial=snapshot.activeId();ProfileService.Profile target=snapshot.active();
            Method post=ProfileService.class.getDeclaredMethod("post",ProfileService.Action.class,JSONObject.class,String.class,Diagnostics.Operation.class,String.class);post.setAccessible(true);
            PrimeApi.Reply switched=(PrimeApi.Reply)post.invoke(api.profiles,target.action(),new JSONObject(target.action().query().toString()),snapshot.source(),op,"profile_switch");
            snapshot=api.profiles.refresh(op);require(initial.equals(snapshot.activeId()));Diagnostics.put(facts,"declared_switch_action_http_status",switched.status());Diagnostics.put(facts,"same_profile_remained_selected_after_actual_post",true);
            stage="profile_transition_cache_reset";long epoch=(int)field(activity,"epoch");long oldGeneration=(long)field(preloader,"generation");invoke("selectProfile",new Class<?>[]{ProfileService.Profile.class,String.class},snapshot.active(),"");
            await(()->!(boolean)field(activity,"profileBusy")&&preloader.pending()==0,45000);require((int)field(activity,"epoch")>epoch&&(long)field(preloader,"generation")>oldGeneration);
            require(preloader.peek(4)!=null&&preloader.peek(4).kind().equals("watchlist"));require(preloader.peek(2)!=null&&preloader.peek(2).kind().equals("progress"));
            Diagnostics.put(facts,"old_menu_generation_invalidated",true);Diagnostics.put(facts,"real_watchlist_refetched_for_confirmed_profile",true);Diagnostics.put(facts,"real_in_progress_refetched_for_confirmed_profile",true);
            storage(catalog.titles().get(0),snapshot,log,op,facts);
            op.finish(log,"success",facts);
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"profiles-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            result.putString("facts",facts.toString());
        }catch(Exception error){log.event("actual_profile_check_failure",stage,"failure",op,Diagnostics.exception(error));op.finish(log,"failure",Diagnostics.object("stage",stage,"exception",Diagnostics.exception(error)));result.putString("failure",stage+": "+Diagnostics.exception(error));}
        finally{
            try{java.nio.file.Files.deleteIfExists(input.toPath());if(api!=null){api.profiles.invalidate(true);api.markVerified(false);}CountDownLatch removed=new CountDownLatch(1);ui(()->{CookieManager.getInstance().removeAllCookies(value->removed.countDown());return null;});if(!removed.await(10,TimeUnit.SECONDS))throw new IOException("Private test cookie cleanup timeout");CookieManager.getInstance().flush();if(activity!=null){invoke("signOut",new Class<?>[]{});if(!activity.getSharedPreferences("account",Context.MODE_PRIVATE).edit().putBoolean("session_verified",false).commit())throw new IOException("Private test sign-in flag cleanup failed");if(!activity.getSharedPreferences("amazon_profile",Context.MODE_PRIVATE).edit().remove("confirmed_resume_scope").remove("display_name").commit())throw new IOException("Private test profile cleanup failed");}}
            catch(Exception error){log.event("private_profile_check_cleanup","profile_check","failure",op,Diagnostics.exception(error));result.putString("cleanup_failure",Diagnostics.exception(error).toString());}
        }
        instrument.finish(result.containsKey("failure")||result.containsKey("cleanup_failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
