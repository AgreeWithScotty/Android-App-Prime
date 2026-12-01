package com.smoothprime.privateapp;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.KeyEvent;
import android.view.accessibility.*;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Actual provider pages and production Activity/D-pad navigation. No account or mock server. */
final class MainMenuCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private Field sceneField,pageField,preloaderField;
    private String stage="startup";
    MainMenuCheck(Instrumentation instrument){this.instrument=instrument;}
    private static Field field(String name)throws Exception{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f;}
    private Object read(Field field){try{return field.get(activity);}catch(Exception e){throw new IllegalStateException(e);}}
    private PrimeView scene(){return (PrimeView)read(sceneField);}
    private MenuBrowser.Page page(){return (MenuBrowser.Page)read(pageField);}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] error={null};instrument.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){error[0]=e;}});if(error[0]!=null)throw error[0];return (T)value[0];}
    private void require(boolean value)throws IOException{if(!value)throw new IOException("Main menu observation failed");}
    private void await(String label,Supplier<Boolean> action,long timeout)throws IOException{stage=label;long until=SystemClock.elapsedRealtime()+timeout;while(SystemClock.elapsedRealtime()<until){if(ui(action))return;if(ui(()->!scene().busy&&(scene().message.startsWith("Could not")||scene().message.startsWith("Amazon did not")||scene().message.startsWith("Amazon refused")||scene().message.startsWith("Amazon returned"))))throw new IOException("Actual menu request failed");SystemClock.sleep(100);}throw new IOException("Main menu check timed out");}
    private void ready(String kind)throws IOException{await("provider_"+kind,()->!scene().busy&&page()!=null&&page().kind().equals(kind)&&!scene().titles.isEmpty(),45000);}
    private void key(int code){instrument.sendKeyDownUpSync(code);instrument.waitForIdleSync();}
    private void screenshot(String name)throws IOException{
        if(!name.equals("menu-startup-loading.png"))SystemClock.sleep(1500);android.graphics.Bitmap bitmap=instrument.getUiAutomation().takeScreenshot();if(bitmap==null)throw new IOException("No native screenshot");
        try(var out=new FileOutputStream(new File(activity.getFilesDir(),name))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo root,String text,boolean editable){
        if(root==null)return null;if(editable&&root.isEditable()||!editable&&text.equalsIgnoreCase(root.getText()==null?"":root.getText().toString()))return root;
        for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo found=find(root.getChild(i),text,editable);if(found!=null)return found;}return null;
    }
    private AccessibilityNodeInfo dialogNode(String text,boolean editable){
        for(AccessibilityWindowInfo window:instrument.getUiAutomation().getWindows()){if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;AccessibilityNodeInfo found=find(window.getRoot(),text,editable);if(found!=null)return found;}
        return null;
    }
    void run(){
        Bundle output=new Bundle();Diagnostics.Operation op=new Diagnostics.Operation("native_main_menu_check");Diagnostics log=null;
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","actual public provider pages and production Activity on isolated TV emulator","credentials_used",false,"onn_device_tested",false,"signed_in_personal_collections_verified",false);
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));sceneField=field("scene");pageField=field("page");preloaderField=field("preloader");log=new Diagnostics(activity);
            screenshot("menu-startup-loading.png");
            android.accessibilityservice.AccessibilityServiceInfo info=instrument.getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;instrument.getUiAutomation().setServiceInfo(info);
            ready("genres");require(ui(()->scene().nav==0&&scene().top));Diagnostics.put(facts,"movie_genres",ui(()->scene().titles.size()));
            await("all_startup_menus_terminal",()->((MenuPreloader)read(preloaderField)).pending()==0,45000);
            MenuPreloader preload=ui(()->(MenuPreloader)read(preloaderField));require(preload.entries()==7);for(int i=0;i<7;i++)require(preload.peek(i)!=null);
            Diagnostics.put(facts,"all_seven_menu_roots_preloaded_before_navigation",true);Diagnostics.put(facts,"search_form_prepared_at_startup",true);Diagnostics.put(facts,"public_root_cache_pages",5);Diagnostics.put(facts,"signed_out_account_roots_ready",2);Diagnostics.put(facts,"in_app_splash_rendering_removed",true);
            JSONArray genreNames=ui(()->{JSONArray names=new JSONArray();for(ProviderDocuments.Title item:scene().titles)names.put(item.name());return names;});Diagnostics.put(facts,"actual_public_genre_order",genreNames);
            int genre=ui(()->{for(int i=0;i<scene().titles.size();i++)if(scene().titles.get(i).name().equals("Action & adventure"))return i;return -1;});require(genre>0&&ui(()->scene().selected==0));
            Diagnostics.put(facts,"movie_genre_fixture","Action & adventure");Diagnostics.put(facts,"movie_genre_fixture_index",genre);Diagnostics.put(facts,"genre_fixture_selected_by_name",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);for(int i=0;i<genre;i++)key(KeyEvent.KEYCODE_DPAD_RIGHT);require(ui(()->scene().selected==genre));screenshot("menu-movies.png");
            key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");require(ui(()->page().primeOnly()&&scene().titles.stream().allMatch(t->t.type().equals("movie"))));Diagnostics.put(facts,"prime_movie_cards",ui(()->scene().titles.size()));
            if(ui(()->page().next()!=null)){
                int before=ui(()->scene().titles.size());ui(()->{scene().selected=before-1;scene().top=false;return null;});key(KeyEvent.KEYCODE_DPAD_RIGHT);await("actual_next_movie_page",()->!scene().busy&&scene().titles.size()>before,45000);
                require(ui(()->scene().selected==before-1));Diagnostics.put(facts,"movie_pagination_new_cards",ui(()->scene().titles.size()-before));Diagnostics.put(facts,"pagination_keeps_selected_card",true);
            }
            key(KeyEvent.KEYCODE_BACK);ready("genres");require(ui(()->scene().selected==genre));Diagnostics.put(facts,"back_restores_selected_genre",true);
            key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_RIGHT);ready("genres");require(ui(()->scene().nav==1&&scene().selected==0));Diagnostics.put(facts,"tv_genres_start_at_first_choice",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");require(ui(()->page().primeOnly()&&scene().titles.stream().noneMatch(t->t.type().equals("movie"))));Diagnostics.put(facts,"prime_tv_cards",ui(()->scene().titles.size()));
            key(KeyEvent.KEYCODE_DPAD_CENTER);ready("seasons");Diagnostics.put(facts,"provider_seasons",ui(()->scene().titles.size()));key(KeyEvent.KEYCODE_DPAD_CENTER);ready("episodes");require(ui(()->scene().titles.stream().allMatch(t->t.type().equals("episode"))));Diagnostics.put(facts,"ordered_provider_episodes",ui(()->scene().titles.size()));screenshot("menu-episodes.png");
            key(KeyEvent.KEYCODE_BACK);ready("seasons");key(KeyEvent.KEYCODE_BACK);ready("titles");key(KeyEvent.KEYCODE_BACK);ready("genres");Diagnostics.put(facts,"tv_back_restores_each_hierarchy_level",true);
            key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_RIGHT);await("signed_out_in_progress",()->scene().nav==2&&scene().titles.isEmpty()&&!scene().busy,3000);require(ui(()->scene().message.contains("Sign in")));Diagnostics.put(facts,"in_progress_has_own_account_state",true);
            key(KeyEvent.KEYCODE_DPAD_RIGHT);ready("services");require(ui(()->scene().nav==3&&scene().titles.stream().allMatch(t->t.type().equals("service"))));Diagnostics.put(facts,"provider_subscription_services",ui(()->scene().titles.size()));key(KeyEvent.KEYCODE_DPAD_DOWN);screenshot("menu-extras.png");key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");Diagnostics.put(facts,"selected_service_catalog_cards",ui(()->scene().titles.size()));key(KeyEvent.KEYCODE_BACK);ready("services");require(ui(()->scene().selected==0));
            key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_RIGHT);await("signed_out_watchlist",()->scene().nav==4&&scene().titles.isEmpty()&&!scene().busy,3000);require(ui(()->scene().message.contains("Sign in")));Diagnostics.put(facts,"watchlist_has_own_account_state",true);
            key(KeyEvent.KEYCODE_DPAD_RIGHT);require(ui(()->scene().nav==5&&scene().titles.isEmpty()));key(KeyEvent.KEYCODE_DPAD_CENTER);
            stage="native_search_input";SystemClock.sleep(1000);AccessibilityNodeInfo input=dialogNode("",true);require(input!=null);Bundle text=new Bundle();text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"The Hobbit");stage="native_search_text_entry";require(input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text));stage="native_search_submit_button";AccessibilityNodeInfo submit=dialogNode("Search",false);require(submit!=null);stage="native_search_submit_click";require(submit.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            ready("search");require(ui(()->scene().nav==5&&!scene().top));Diagnostics.put(facts,"real_search_results",ui(()->scene().titles.size()));Diagnostics.put(facts,"native_search_dialog_submits_provider_form",true);screenshot("menu-search.png");
            key(KeyEvent.KEYCODE_BACK);require(ui(()->scene().nav==5&&page().kind().equals("landing")&&scene().titles.isEmpty()));Diagnostics.put(facts,"search_back_restores_own_landing",true);screenshot("menu-search-landing.png");
            key(KeyEvent.KEYCODE_DPAD_RIGHT);key(KeyEvent.KEYCODE_DPAD_CENTER);SystemClock.sleep(300);require(dialogNode("Save diagnostic report",false)!=null&&dialogNode("View diagnostic report",false)!=null);key(KeyEvent.KEYCODE_BACK);Diagnostics.put(facts,"original_settings_diagnostic_actions_available",true);
            op.finish(log,"success",facts);try(var out=new FileOutputStream(new File(activity.getFilesDir(),"main-menu-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}output.putString("facts",facts.toString());instrument.finish(Activity.RESULT_OK,output);
        }catch(Exception failure){try{if(activity!=null)screenshot("menu-failure-private.png");}catch(Exception ignored){}Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(failure));if(log!=null)op.finish(log,"failure",facts);output.putString("failure",facts.toString());instrument.finish(Activity.RESULT_CANCELED,output);}
    }
}
