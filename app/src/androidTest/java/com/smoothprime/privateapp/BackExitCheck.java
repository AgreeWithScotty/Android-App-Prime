package com.smoothprime.privateapp;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import org.json.JSONObject;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Actual Activity lifetime, Android remote keys and on-screen toast; no account success assertions. */
final class BackExitCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private Field exitField;
    private String stage="start";
    BackExitCheck(Instrumentation instrument){this.instrument=instrument;}
    private <T>T ui(Callable<T> action)throws Exception{
        AtomicReference<T> value=new AtomicReference<>();AtomicReference<Exception> error=new AtomicReference<>();
        instrument.runOnMainSync(()->{try{value.set(action.call());}catch(Exception failure){error.set(failure);}});
        if(error.get()!=null)throw error.get();return value.get();
    }
    private void key(int code){instrument.sendKeyDownUpSync(code);instrument.waitForIdleSync();SystemClock.sleep(100);}
    private boolean armed()throws Exception{return ui(()->exitField.get(activity)!=null);}
    private void alive()throws Exception{if(ui(()->activity.isFinishing()||activity.isDestroyed()))throw new IOException("Activity exited before confirmation: "+stage);}
    private void require(boolean condition)throws IOException{if(!condition)throw new IOException("Native Back check failed: "+stage);}
    private void screenshot()throws IOException{
        android.graphics.Bitmap shot=instrument.getUiAutomation().takeScreenshot();if(shot==null)throw new IOException("Screenshot unavailable");
        try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"back-exit-prompt.png"))){shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{shot.recycle();}
    }
    void run(){
        Bundle result=new Bundle();Diagnostics log=new Diagnostics(instrument.getTargetContext());Diagnostics.Operation op=new Diagnostics.Operation("native_back_exit_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","production Activity and actual Android key events on isolated TV emulator","credentials_used",false,"onn_remote_tested",false);
        try{
            exitField=MainActivity.class.getDeclaredField("exitAttempt");exitField.setAccessible(true);
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ui(()->{activity.menuFocus(6);return null;});instrument.waitForIdleSync();
            stage="dismiss_settings";key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_BACK);alive();require(!armed());Diagnostics.put(facts,"dialog_back_does_not_arm_exit",true);
            AtomicReference<Boolean> observedToast=new AtomicReference<>(false);
            instrument.getUiAutomation().setOnAccessibilityEventListener(event->{if(event.getEventType()==AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED&&event.getText().toString().contains("push back again to exit"))observedToast.set(true);});
            stage="first_root_back";key(KeyEvent.KEYCODE_BACK);alive();require(armed());SystemClock.sleep(250);screenshot();Diagnostics.put(facts,"first_root_back_keeps_application_open",true);
            Diagnostics.put(facts,"prompt_screenshot_captured",true);Diagnostics.put(facts,"toast_text_observed_in_accessibility_event",observedToast.get());
            stage="expired_confirmation";SystemClock.sleep(3200);require(!armed());key(KeyEvent.KEYCODE_BACK);alive();require(armed());Diagnostics.put(facts,"expired_confirmation_requires_new_first_back",true);
            stage="other_remote_action";key(KeyEvent.KEYCODE_DPAD_LEFT);alive();require(!armed());Diagnostics.put(facts,"menu_navigation_cancels_exit_confirmation",true);
            stage="held_back";long began=SystemClock.uptimeMillis();
            for(int repeat=0;repeat<5;repeat++)instrument.sendKeySync(new KeyEvent(began,SystemClock.uptimeMillis(),KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK,repeat));
            instrument.sendKeySync(new KeyEvent(began,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK,0));instrument.waitForIdleSync();alive();require(armed());Diagnostics.put(facts,"held_back_counts_as_one_press",true);
            stage="second_root_back";key(KeyEvent.KEYCODE_BACK);long deadline=SystemClock.elapsedRealtime()+5000;
            while(!ui(()->activity.isFinishing()||activity.isDestroyed())&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
            require(ui(()->activity.isFinishing()||activity.isDestroyed()));Diagnostics.put(facts,"second_distinct_root_back_exits_application",true);
            instrument.getUiAutomation().setOnAccessibilityEventListener(null);
            op.finish(log,"success",facts);
            try(FileOutputStream out=new FileOutputStream(new File(instrument.getTargetContext().getFilesDir(),"back-exit-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            result.putString("facts",facts.toString());instrument.finish(Activity.RESULT_OK,result);
        }catch(Exception error){log.event("native_back_exit_failure",stage,"failure",op,Diagnostics.exception(error));op.finish(log,"failure",Diagnostics.object("stage",stage,"exception",Diagnostics.exception(error)));result.putString("failure",stage+": "+Diagnostics.exception(error));instrument.finish(Activity.RESULT_CANCELED,result);}
    }
}
