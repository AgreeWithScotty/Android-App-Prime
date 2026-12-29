package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import android.text.method.PasswordTransformationMethod;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

/** Real anonymous Amazon form -> native Android controls, no credential submission. */
final class NativeSignInCheck {
    private final Instrumentation instrument;private MainActivity activity;private String stage="startup";
    NativeSignInCheck(Instrumentation instrument){this.instrument=instrument;}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] result={null};instrument.runOnMainSync(()->result[0]=action.get());return(T)result[0];}
    private Object field(String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private void invoke(String name){try{Method f=MainActivity.class.getDeclaredMethod(name);f.setAccessible(true);f.invoke(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private void await(String name,Supplier<Boolean> condition)throws Exception{stage=name;long end=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<end){if(ui(condition))return;SystemClock.sleep(100);}throw new IOException("Native sign-in check timed out: "+name);}
    private static <T extends View>List<T> views(View root,Class<T> kind){List<T> result=new ArrayList<>();if(kind.isInstance(root))result.add(kind.cast(root));if(root instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)result.addAll(views(group.getChildAt(i),kind));return result;}
    private static void require(boolean yes,String message)throws IOException{if(!yes)throw new IOException(message);}
    void run(){Context context=instrument.getTargetContext();Diagnostics log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("native_signin_check");JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","actual anonymous Amazon account form and native Android TV dialog","credentials_entered_or_read",false,"credential_post_sent",false,"authenticated_login_verified",false,"physical_onn_tested",false);Bundle output=new Bundle();
        try{activity=(MainActivity)instrument.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));await("catalog_ready",()->activity.hasWindowFocus()&&field("page")!=null&&!((PrimeView)field("scene")).busy);ui(()->{invoke("signIn");return null;});await("native_email_prompt",()->field("portal") instanceof NativeSignIn nativeUi&&!views(nativeUi.nativeRoot(),EditText.class).isEmpty());
            NativeSignIn nativeUi=ui(()->(NativeSignIn)field("portal"));List<EditText> fields=ui(()->views(nativeUi.nativeRoot(),EditText.class));List<String> labels=ui(()->fields.stream().map(v->Objects.toString(v.getContentDescription(),"")).toList());require(labels.contains("Email or mobile number")||labels.contains("Password"),"Actual Amazon credential prompt was not represented natively");
            require(ui(()->views(nativeUi.nativeRoot(),WebView.class).isEmpty()&&views(activity.getWindow().getDecorView(),WebView.class).isEmpty()),"Sign-in created a browser view");require(ui(()->(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0),"Native sign-in window not secure");require(ui(()->fields.stream().allMatch(v->v.getText().length()==0&&!v.isSaveEnabled())),"Native fields retained input or enabled state saving");for(EditText input:fields)if(input.getContentDescription().toString().equals("Password"))require(ui(()->input.getTransformationMethod() instanceof PasswordTransformationMethod),"Native password input was not masked");require(ui(()->fields.stream().anyMatch(View::hasFocus)),"Native input did not receive focus");
            instrument.waitForIdleSync();
            EditText email=fields.stream().filter(v->Objects.toString(v.getContentDescription(),"").equals("Email or mobile number")).findFirst().orElseThrow();
            android.graphics.Rect visible=new android.graphics.Rect();boolean fieldVisible=ui(()->email.getGlobalVisibleRect(visible)&&visible.width()>0&&visible.height()>=email.getHeight()&&email.getHeight()>0);
            Diagnostics.put(facts,"email_field_measured_height",ui(email::getHeight));Diagnostics.put(facts,"email_field_visible_height",visible.height());
            require(fieldVisible,"Email field exists but is clipped or has no visible layout space");
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            await("remote_ok_opens_keyboard",()->email.getRootWindowInsets()!=null&&email.getRootWindowInsets().isVisible(WindowInsets.Type.ime()));
            instrument.sendStringSync("entry-check");require(ui(()->email.getText().toString().equals("entry-check")),"Native email editor did not accept keyboard input");ui(()->{email.getText().clear();return null;});
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            await("keyboard_back_retains_signin",()->field("portal")==nativeUi&&!email.getRootWindowInsets().isVisible(WindowInsets.Type.ime()));
            Button primary=ui(()->views(nativeUi.nativeRoot(),Button.class).stream().filter(v->v.getText().toString().equals("Continue")).findFirst().orElseThrow());
            await("keyboard_back_focuses_submit",primary::hasFocus);
            SystemClock.sleep(350); // Let the real IME dismissal animation finish before reopening it.
            require(ui(()->primary.getCurrentTextColor()==android.graphics.Color.BLACK&&((android.graphics.drawable.GradientDrawable)primary.getBackground().getCurrent()).getColor().getDefaultColor()==android.graphics.Color.WHITE),"Focused submit button lacks high contrast");
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);Button adjacent=ui(()->views(nativeUi.nativeRoot(),Button.class).stream().filter(View::hasFocus).findFirst().orElseThrow());
            require(adjacent!=primary&&ui(()->adjacent.getCurrentTextColor()==android.graphics.Color.BLACK&&primary.getCurrentTextColor()==android.graphics.Color.WHITE),"D-pad focus highlight did not follow the selected button");
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);await("left_restores_submit_focus",primary::hasFocus);
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);await("up_returns_editor",email::hasFocus);instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);await("keyboard_reopened",()->email.getRootWindowInsets().isVisible(WindowInsets.Type.ime()));
            android.view.inputmethod.EditorInfo editorInfo=new android.view.inputmethod.EditorInfo();ui(()->email.onCreateInputConnection(editorInfo));require((editorInfo.imeOptions&android.view.inputmethod.EditorInfo.IME_MASK_ACTION)==android.view.inputmethod.EditorInfo.IME_ACTION_DONE&&"Continue".contentEquals(editorInfo.actionLabel),"Keyboard submit action was not labelled Continue");
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);await("keyboard_enter_invokes_required_validation",()->email.getError()!=null&&field("portal")==nativeUi);require(ui(()->email.getText().length()==0),"Validation supplied unexpected account text");
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await("validation_keyboard_back_focus",primary::hasFocus);
            Diagnostics.put(facts,"keyboard_action_label","Continue");Diagnostics.put(facts,"keyboard_enter_reaches_submit_validation_without_back",true);Diagnostics.put(facts,"blank_validation_sent_no_account_request",true);Diagnostics.put(facts,"back_from_keyboard_focuses_primary_submit",true);Diagnostics.put(facts,"focused_button_white_with_black_text",true);Diagnostics.put(facts,"dpad_highlight_moves_between_buttons",true);
            Diagnostics.put(facts,"email_field_fully_visible",true);Diagnostics.put(facts,"remote_ok_opens_keyboard",true);Diagnostics.put(facts,"noncredential_keyboard_text_entered_and_cleared",true);Diagnostics.put(facts,"keyboard_back_keeps_signin_open",true);
            Diagnostics.put(facts,"actual_provider_form_native_labels",new JSONArray(labels));Diagnostics.put(facts,"native_edit_text_fields",fields.size());Diagnostics.put(facts,"webviews_created",0);Diagnostics.put(facts,"external_browser_handoff",false);Diagnostics.put(facts,"native_field_focus",true);Diagnostics.put(facts,"native_input_state_not_saved",true);Diagnostics.put(facts,"actual_password_field_observed",labels.contains("Password"));Diagnostics.put(facts,"password_mask_verified_on_actual_form",labels.contains("Password"));Diagnostics.put(facts,"secure_window",true);
            stage="actual_form_policy_and_encoding";PrimeApi api=(PrimeApi)field("api");NativeAuthTransport transport=new NativeAuthTransport(api);NativeAuthProtocol.Page page=NativeAuthProtocol.parse(transport.get("https://www.primevideo.com/settings/",op),api,op);if(page.forms().isEmpty()&&!page.links().isEmpty())page=NativeAuthProtocol.parse(transport.get(page.links().get(0),op),api,op);require(!page.forms().isEmpty(),"Actual account response had no native forms");NativeAuthProtocol.Form form=page.forms().get(0);require(NativeAuthTransport.authAction(form.source(),form.target())&&!NativeAuthTransport.authAction(form.source(),"https://example.com/ap/signin")&&!NativeAuthTransport.authAction(form.source(),"https://www.amazon.com/storefront"),"Credential action origin/route policy failed");List<Map.Entry<String,String>> prepared=NativeAuthProtocol.submission(form,Map.of());require(prepared.equals(form.fixed()),"Actual hidden/submit field ordering or duplicate keys changed");Diagnostics.put(facts,"actual_hidden_and_submit_fields_preserved",true);Diagnostics.put(facts,"negative_external_and_non_auth_action_checks_only",true);
            ui(()->{for(Button b:views(nativeUi.nativeRoot(),Button.class))if(b.getText().toString().equals("Cancel")){b.performClick();break;}return null;});await("cancel_returns_catalog",()->field("portal")==null&&field("login")==null&&field("page")!=null&&!((PrimeView)field("scene")).busy);require(ui(()->!activity.isFinishing()&&(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0),"Cancel failed cleanup");Diagnostics.put(facts,"native_cancel_returns_catalog",true);
            ui(()->{invoke("signIn");return null;});await("second_native_prompt",()->field("portal") instanceof NativeSignIn n&&!views(n.nativeRoot(),EditText.class).isEmpty());instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await("back_returns_catalog",()->field("portal")==null&&field("login")==null&&field("page")!=null&&!((PrimeView)field("scene")).busy);SystemClock.sleep(1000);require(ui(()->field("portal")==null&&!activity.isFinishing()),"Stale callbacks reopened sign-in or exited app");Diagnostics.put(facts,"native_back_and_stale_callback_cleanup",true);op.finish(log,"success",facts);output.putString("facts",facts.toString());
        }catch(Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));op.finish(log,"failure",facts);output.putString("failure",facts.toString());}
        try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"native-signin-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}catch(Exception error){log.event("native_signin_check_report","diagnostics","failure",op,Diagnostics.exception(error));}instrument.finish(output.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,output);
    }
}
