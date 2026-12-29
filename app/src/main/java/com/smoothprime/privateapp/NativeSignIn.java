package com.smoothprime.privateapp;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Native TV account screens. No WebView, custom tab, ACTION_VIEW or external browser. */
final class NativeSignIn {
    private final Activity activity;private final PrimeApi api;private final Diagnostics log;private final Diagnostics.Operation login;
    private final Runnable completed,cancelled,report;private final NativeAuthTransport transport;private final ExecutorService worker=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
    private final AlertDialog dialog;private final LinearLayout content;private final TextView status;private final Button submit,retry;private final Map<String,EditText> inputs=new LinkedHashMap<>();private final Map<String,RadioGroup> groups=new LinkedHashMap<>();private final Map<Integer,NativeAuthProtocol.Choice> choices=new HashMap<>();
    private volatile boolean closed;private volatile Diagnostics.Operation attempt;private NativeAuthProtocol.Page page;private NativeAuthProtocol.Form form;private int steps,generation;private final String entry;private boolean keyboardVisible;
    NativeSignIn(Activity activity,PrimeApi api,Diagnostics log,Diagnostics.Operation login,Runnable completed,Runnable cancelled,Runnable report){
        this.activity=activity;this.api=api;this.log=log;this.login=login;this.completed=completed;this.cancelled=cancelled;this.report=report;transport=new NativeAuthTransport(api);entry="https://www.primevideo.com/settings/";
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(32,20,32,16);root.setBackgroundColor(0xFF101820);root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        status=new TextView(activity);status.setTextColor(Color.WHITE);status.setTextSize(19);status.setPadding(0,0,0,16);root.addView(status);
        ScrollView scroll=new ScrollView(activity);content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout buttons=new LinearLayout(activity);submit=new Button(activity);submit.setText("Continue");submit.setOnClickListener(v->submit());buttons.addView(submit);retry=new Button(activity);retry.setText("Try again");retry.setOnClickListener(v->start());buttons.addView(retry);Button cancel=new Button(activity);cancel.setText("Cancel");cancel.setOnClickListener(v->cancel());buttons.addView(cancel);Button save=new Button(activity);save.setText("Save diagnostic report");save.setOnClickListener(v->report.run());buttons.addView(save);root.addView(buttons);
        styleButton(submit,"submit");styleButton(retry,"retry");styleButton(cancel,"cancel");styleButton(save,"report");
        root.setOnApplyWindowInsetsListener((view,insets)->{if(Build.VERSION.SDK_INT>=30){boolean shown=insets.isVisible(WindowInsets.Type.ime());if(keyboardVisible&&!shown&&submit.isEnabled()&&inputs.values().stream().anyMatch(View::hasFocus))submit.requestFocus();keyboardVisible=shown;}return insets;});
        dialog=new AlertDialog.Builder(activity).setTitle("SMooth Prime · Amazon sign-in").setView(root).create();dialog.setOnCancelListener(d->cancel());dialog.setOnDismissListener(d->{if(!closed)cancel();});dialog.setOnShowListener(d->{Window window=dialog.getWindow();if(window!=null){window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);android.util.DisplayMetrics screen=activity.getResources().getDisplayMetrics();window.setLayout((int)(screen.widthPixels*.88),(int)(screen.heightPixels*.84));}cancel.requestFocus();});
    }
    private void styleButton(Button button,String control){
        button.setId(View.generateViewId());button.setAllCaps(false);button.setStateListAnimator(null);
        StateListDrawable background=new StateListDrawable();int[][] states={{-android.R.attr.state_enabled},{android.R.attr.state_focused},{android.R.attr.state_pressed},{}};int[] fills={0xFF182129,Color.WHITE,Color.WHITE,0xFF243440};int[] text={0xFF88959E,Color.BLACK,Color.BLACK,Color.WHITE};
        float density=activity.getResources().getDisplayMetrics().density;for(int i=0;i<states.length;i++){GradientDrawable shape=new GradientDrawable();shape.setColor(fills[i]);shape.setCornerRadius(6*density);shape.setStroke((int)((i==1?3:1)*density),i==1?0xFF00CAFF:0xFF718596);background.addState(states[i],shape);}button.setBackground(background);button.setTextColor(new ColorStateList(states,text));button.setPadding((int)(12*density),0,(int)(12*density),0);
        button.setOnFocusChangeListener((view,focused)->{if(focused)log.event("native_signin_control_focus","native_signin_ui","observed",login,Diagnostics.object("control",control,"enabled",button.isEnabled(),"high_contrast_focus",true));});
    }
    void start(){if(closed)return;if(!dialog.isShowing())dialog.show();steps=0;page=null;form=null;run("opening_account",()->advance(transport.get(entry,attempt)));}
    private interface Read {NativeAuthProtocol.Page read()throws Exception;}
    private void run(String stage,Read read){
        clearValues();content.removeAllViews();status.setText("Connecting to Amazon…");submit.setEnabled(false);retry.setVisibility(View.GONE);int turn=++generation;Diagnostics.Operation request=new Diagnostics.Operation("native_signin_attempt");attempt=request;
        log.event("native_signin_attempt_started",stage,"started",request,Diagnostics.object("parent_operation_id",login.id,"native_ui",true,"browser_created",false));
        worker.submit(()->{try{NativeAuthProtocol.Page value=read.read();request.check();byte[] image=null;if(value!=null&&!value.forms().isEmpty()&&value.forms().get(0).prompts().stream().anyMatch(p->p.kind().equals("captcha"))&&!value.image().isEmpty())image=transport.image(value.image(),request);byte[] securityImage=image;
                request.finish(log,"success",Diagnostics.object("result",value==null?"server_session_ready_for_verification":"native_prompt_ready","authenticated_login_claimed",false));main.post(()->{if(closed||turn!=generation)return;if(value==null){clearValues();completed.run();return;}page=value;form=value.forms().get(0);render(securityImage);});
            }catch(Exception error){request.finish(log,request.cancelled.get()?"cancelled":"failure",Diagnostics.exception(error));main.post(()->{if(closed||turn!=generation)return;error("Amazon sign-in could not continue. Try again, or save the diagnostic report.");});}});
    }
    private NativeAuthProtocol.Page advance(NativeAuthTransport.Reply reply)throws Exception{
        Set<String> followed=new HashSet<>();for(int n=0;n<5;n++){attempt.check();if(++steps>24)throw new IOException("Amazon sign-in step limit exceeded");NativeAuthProtocol.Page value=NativeAuthProtocol.parse(reply,api,attempt);
            if(value.signedIn()&&api.cookiePresent(value.address())&&URI.create(value.address()).getHost().endsWith("primevideo.com"))return null;
            if(!value.forms().isEmpty())return value;String next="";for(String link:value.links())if(followed.add(link)){next=link;break;}if(next.isEmpty()||n>=3)throw new IOException("Amazon did not provide a supported native sign-in step");log.event("native_signin_declared_navigation","native_signin_read","observed",attempt,Diagnostics.object("navigation_step",n+1,"route",Diagnostics.route(next),"credentials_forwarded",false));reply=transport.get(next,attempt);
        }throw new IOException("Amazon native sign-in navigation exhausted");
    }
    private void render(byte[] image){
        clearValues();content.removeAllViews();status.setText(!page.error().isEmpty()?page.error():form.approval()?"Approve the sign-in using Amazon's message, then choose Continue.":form.prompts().stream().anyMatch(p->p.kind().equals("code"))?"Enter the verification code from Amazon.":"Sign in with your Amazon account.");
        if(image!=null){BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(image,0,image.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>8000000){error("Amazon's security image could not be displayed. Try again or save the diagnostic report.");return;}Bitmap bitmap=BitmapFactory.decodeByteArray(image,0,image.length);ImageView view=new ImageView(activity);view.setAdjustViewBounds(true);view.setScaleType(ImageView.ScaleType.FIT_CENTER);view.setImageBitmap(bitmap);content.addView(view,new LinearLayout.LayoutParams(-1,160));}
        for(NativeAuthProtocol.Prompt prompt:form.prompts()){
            if(inputs.containsKey(prompt.name()))continue;TextView label=new TextView(activity);label.setText(prompt.label());label.setTextColor(Color.WHITE);label.setTextSize(17);content.addView(label);EditText input=new EditText(activity);input.setId(View.generateViewId());input.setSingleLine(true);input.setHint(prompt.label());input.setContentDescription(prompt.label());input.setTextColor(Color.WHITE);input.setSaveEnabled(false);input.setFreezesText(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            input.setInputType(InputType.TYPE_CLASS_TEXT|(prompt.kind().equals("email")?InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS:prompt.masked()?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));if(prompt.masked())input.setTransformationMethod(PasswordTransformationMethod.getInstance());inputs.put(prompt.name(),input);content.addView(input,new LinearLayout.LayoutParams(-1,-2));
        }
        for(NativeAuthProtocol.Choice choice:form.choices()){
            RadioGroup group=groups.get(choice.name());if(group==null){group=new RadioGroup(activity);group.setOrientation(RadioGroup.VERTICAL);groups.put(choice.name(),group);content.addView(group);}RadioButton radio=new RadioButton(activity);radio.setId(View.generateViewId());radio.setText(choice.label().isEmpty()?"Verification option "+(group.getChildCount()+1):choice.label());radio.setTextColor(Color.WHITE);choices.put(radio.getId(),choice);group.addView(radio);if(group.getCheckedRadioButtonId()==-1)group.check(radio.getId());
        }
        // AlertDialog was shown before its asynchronous account fields existed.
        // Remove its no-editor IME flag when real native fields arrive.
        Window window=dialog.getWindow();if(window!=null){window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        submit.setText(form.prompts().stream().anyMatch(p->p.kind().equals("password"))?"Sign in":form.prompts().stream().anyMatch(p->p.kind().equals("code"))?"Verify":"Continue");submit.setEnabled(true);retry.setVisibility(View.GONE);if(inputs.isEmpty())submit.requestFocus();else inputs.values().iterator().next().requestFocus();
        List<EditText> editors=new ArrayList<>(inputs.values());for(int i=0;i<editors.size();i++){EditText input=editors.get(i),next=i+1<editors.size()?editors.get(i+1):null;int action=next==null?EditorInfo.IME_ACTION_DONE:EditorInfo.IME_ACTION_NEXT;
            input.setImeOptions(action|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);input.setImeActionLabel(next==null?submit.getText():"Next",action);input.setNextFocusDownId(next==null?submit.getId():next.getId());input.setNextFocusForwardId(next==null?submit.getId():next.getId());
            input.setOnEditorActionListener((view,actionId,key)->{boolean enter=key!=null&&key.getKeyCode()==KeyEvent.KEYCODE_ENTER;if(actionId!=EditorInfo.IME_ACTION_DONE&&actionId!=EditorInfo.IME_ACTION_GO&&actionId!=EditorInfo.IME_ACTION_SEND&&actionId!=EditorInfo.IME_ACTION_NEXT&&!enter)return false;if(enter&&key.getAction()!=KeyEvent.ACTION_UP)return true;if(closed||!submit.isEnabled())return true;
                log.event("native_signin_editor_action","native_signin_ui","observed",login,Diagnostics.object("action",next==null?"submit":"next_field","ime_action_id",actionId,"hardware_enter",enter,"values_logged",false));
                if(next==null)submit();else{next.requestFocus();activity.getSystemService(InputMethodManager.class).showSoftInput(next,InputMethodManager.SHOW_IMPLICIT);}return true;});
        }if(!editors.isEmpty())submit.setNextFocusUpId(editors.get(editors.size()-1).getId());
        log.event("native_signin_prompt_presented","native_signin_ui","success",login,Diagnostics.object("field_count",inputs.size(),"choice_groups",groups.size(),"approval",form.approval(),"native_edit_text",true,"browser_created",false,"password_or_code_saved",false));
    }
    private void submit(){
        if(closed||form==null||!submit.isEnabled())return;Map<String,String> values=new LinkedHashMap<>();for(var item:inputs.entrySet()){String value=item.getValue().getText().toString();if(value.isEmpty()){item.getValue().setError("Required");item.getValue().requestFocus();log.event("native_signin_required_field","native_signin_ui","failure",login,Diagnostics.object("field_index",new ArrayList<>(inputs.keySet()).indexOf(item.getKey()),"request_sent",false));return;}log.secret(value);values.put(item.getKey(),value);}for(var entry:groups.entrySet()){NativeAuthProtocol.Choice chosen=choices.get(entry.getValue().getCheckedRadioButtonId());if(chosen==null)return;values.put(chosen.name(),chosen.value());}
        NativeAuthProtocol.Form selected=form;List<Map.Entry<String,String>> fields=NativeAuthProtocol.submission(selected,values);values.clear();run("submitting_account_form",()->{try{NativeAuthTransport.Reply reply=transport.submit(selected.source(),selected.target(),fields,attempt);NativeAuthProtocol.Page value=NativeAuthProtocol.parse(reply,api,attempt);if(selected.approval()&&(value.approvalStatus().equals("TransactionCompleted")||value.approvalStatus().equals("TransactionCompletionTimeout")))return advance(transport.get(entry,attempt));return advance(reply);}finally{fields.clear();}});
    }
    private void clearValues(){for(EditText input:inputs.values())input.getText().clear();inputs.clear();groups.clear();choices.clear();}
    private void error(String message){clearValues();content.removeAllViews();form=null;page=null;status.setText(message);submit.setEnabled(false);retry.setVisibility(View.VISIBLE);retry.requestFocus();log.event("native_signin_step_failed","native_signin_ui","failure",login,Diagnostics.object("native_error_visible",true,"browser_fallback",false,"retry_available",true));}
    void cancel(){if(closed)return;close();cancelled.run();}
    void close(){if(closed)return;closed=true;generation++;Diagnostics.Operation request=attempt;if(request!=null){request.cancel();request.finish(log,"cancelled",Diagnostics.object("reason","native_signin_closed"));}clearValues();content.removeAllViews();page=null;form=null;dialog.dismiss();worker.shutdownNow();}
    boolean showing(){return !closed&&dialog.isShowing();}
    View nativeRoot(){return dialog.getWindow()==null?content:dialog.getWindow().getDecorView();}
}
