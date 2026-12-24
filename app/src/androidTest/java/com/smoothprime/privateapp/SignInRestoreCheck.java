package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Real restored Activity/WebView and Cancel/Back lifecycle; no entered credentials. */
final class SignInRestoreCheck {
    private final Instrumentation instrument;private MainActivity activity;private String stage="startup";
    SignInRestoreCheck(Instrumentation instrument){this.instrument=instrument;}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] result={null};instrument.runOnMainSync(()->result[0]=action.get());return(T)result[0];}
    private Object field(String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private void invoke(String name){try{Method method=MainActivity.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private static void require(boolean yes,String message)throws IOException{if(!yes)throw new IOException(message);}
    private void await(String label,Supplier<Boolean> condition)throws Exception{stage=label;long end=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<end){if(ui(condition))return;SystemClock.sleep(100);}throw new IOException("Native sign-in restoration check timed out: "+label);}
    private static Button button(View view,String name){if(view instanceof Button b&&b.getText().toString().equals(name))return b;if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){Button found=button(group.getChildAt(i),name);if(found!=null)return found;}return null;}
    void run(){Context context=instrument.getTargetContext();Diagnostics log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("signin_restore_check");Bundle output=new Bundle();JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"scope","actual restored native Android Activity/WebView and provider navigation; Cancel/Back cleanup","credentials_entered_or_read",false,"authenticated_login_verified",false,"physical_onn_tested",false);
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await("catalog_ready",()->field("page")!=null&&!((PrimeView)field("scene")).busy&&activity.hasWindowFocus());
            ui(()->{invoke("signIn");return null;});
            require(ui(()->field("portal") instanceof WebView&&button((View)field("loginLayout"),"Done")!=null&&button((View)field("loginLayout"),"Cancel")!=null),"Original native sign-in toolbar did not open");
            require(ui(()->(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0),"Sign-in secure window missing");
            await("real_provider_page_finished",()->{Diagnostics.Operation login=(Diagnostics.Operation)field("login");return login!=null&&((Diagnostics)field("log")).report().lines().anyMatch(line->{try{JSONObject row=new JSONObject(line);return row.optString("event").equals("signin_page_finished")&&row.optString("operation_id").equals(login.id);}catch(Exception e){return false;}});});
            Diagnostics.put(facts,"original_native_done_cancel_toolbar_opened",true);Diagnostics.put(facts,"real_provider_page_finished",true);Diagnostics.put(facts,"secure_signin_window",true);Diagnostics.put(facts,"single_link_state_field_present",ui(()->field("loginLinkFollowed") instanceof Boolean));
            Diagnostics.put(facts,"observed_provider_route",ui(()->Diagnostics.route(((WebView)field("portal")).getUrl())));
            ui(()->{button((View)field("loginLayout"),"Cancel").performClick();return null;});
            await("cancel_restores_catalog",()->field("portal")==null&&field("loginLayout")==null&&field("login")==null&&field("page")!=null&&!((PrimeView)field("scene")).busy);
            require(ui(()->(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0&&!activity.isFinishing()),"Cancel did not release sign-in window");Diagnostics.put(facts,"cancel_destroys_portal_and_returns_catalog",true);
            ui(()->{invoke("signIn");return null;});await("second_signin_opened",()->field("portal")!=null&&activity.hasWindowFocus());instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            await("back_restores_catalog",()->field("portal")==null&&field("loginLayout")==null&&field("login")==null&&field("page")!=null&&!((PrimeView)field("scene")).busy);
            require(ui(()->(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0&&!activity.isFinishing()),"Back did not return to catalog");Diagnostics.put(facts,"back_destroys_portal_and_returns_catalog_without_exit",true);op.finish(log,"success",facts);output.putString("facts",facts.toString());
        }catch(Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));op.finish(log,"failure",facts);output.putString("failure",facts.toString());}
        try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"signin-restore-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}catch(Exception error){log.event("signin_restore_report","diagnostics","failure",op,Diagnostics.exception(error));}
        instrument.finish(output.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,output);
    }
}
