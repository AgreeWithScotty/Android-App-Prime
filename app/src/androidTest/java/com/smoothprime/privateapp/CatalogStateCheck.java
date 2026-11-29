package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.graphics.Bitmap;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

/** Real catalogs, production remote keys and fresh per-season provider artwork. No account or fake HTTP. */
final class CatalogStateCheck {
    private final Instrumentation test;
    private MainActivity activity;
    private PrimeView scene;
    private String stage="launch";
    CatalogStateCheck(Instrumentation test){this.test=test;}
    private Object read(String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}catch(Exception e){throw new IllegalStateException(e);}}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> call){Object[] value={null};RuntimeException[] error={null};test.runOnMainSync(()->{try{value[0]=call.get();}catch(RuntimeException e){error[0]=e;}});if(error[0]!=null)throw error[0];return (T)value[0];}
    private MenuBrowser.Page page(){return (MenuBrowser.Page)read("page");}
    private void require(boolean value)throws IOException{if(!value)throw new IOException("Catalog state observation failed at "+stage);}
    private void await(String name,Supplier<Boolean> check,long ms)throws IOException{stage=name;long until=SystemClock.elapsedRealtime()+ms;while(SystemClock.elapsedRealtime()<until){if(ui(check))return;if(ui(()->scene.message.startsWith("Could not")||scene.message.startsWith("Amazon did not")||scene.message.startsWith("Amazon refused")))throw new IOException("Real provider step failed at "+stage);SystemClock.sleep(80);}throw new IOException("Catalog state timed out at "+stage);}
    private void ready(String kind)throws IOException{await("provider_"+kind,()->!scene.busy&&page()!=null&&page().kind().equals(kind)&&!scene.titles.isEmpty(),90000);}
    private void key(int code){test.sendKeyDownUpSync(code);test.waitForIdleSync();}
    private void header(int menu)throws IOException{if(!ui(()->scene.top))key(KeyEvent.KEYCODE_DPAD_UP);require(ui(()->scene.top));for(int steps=0;ui(()->scene.nav)!=menu&&steps<9;steps++)key(ui(()->scene.nav)<menu?KeyEvent.KEYCODE_DPAD_RIGHT:KeyEvent.KEYCODE_DPAD_LEFT);require(ui(()->scene.nav)==menu);await("header_ready",()->!scene.busy,60000);}
    private void select(int index){if(ui(()->scene.top))key(KeyEvent.KEYCODE_DPAD_DOWN);while(ui(()->scene.selected)!=index)key(ui(()->scene.selected)<index?KeyEvent.KEYCODE_DPAD_RIGHT:KeyEvent.KEYCODE_DPAD_LEFT);}
    private int actionGenre()throws IOException{int index=ui(()->{for(int i=0;i<scene.titles.size();i++)if(MenuDocuments.normalized(scene.titles.get(i).name()).equals("actionadventure"))return i;return -1;});require(index>=0);return index;}
    private void screenshot(String name)throws IOException{SystemClock.sleep(200);Bitmap image=test.getUiAutomation().takeScreenshot();if(image==null)throw new IOException("Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
    private boolean contains(AccessibilityNodeInfo root,String text){if(root==null)return false;if(root.getText()!=null&&root.getText().toString().contains(text))return true;for(int i=0;i<root.getChildCount();i++)if(contains(root.getChild(i),text))return true;return false;}
    void run(){
        Bundle output=new Bundle();Diagnostics log=null;Diagnostics.Operation op=new Diagnostics.Operation("native_catalog_state_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","actual public Amazon pages and production TV remote navigation","credentials_used",false,"onn_device_tested",false,"authenticated_watchlist_write_verified",false);
        try{
            activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));scene=(PrimeView)read("scene");PrimeApi api=(PrimeApi)read("api");log=api.log;
            ready("genres");await("startup_preload",()->((MenuPreloader)read("preloader")).pending()==0,60000);
            int movieGenre=actionGenre();select(movieGenre);key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");int movieIndex=Math.min(3,ui(()->scene.titles.size())-1);select(movieIndex);String movie=ui(()->scene.titles.get(scene.selected).id());int movieDepth=ui(()->((Deque<?>)read("browseBack")).size());
            header(4);require(ui(()->page().kind().equals("landing")));header(0);ready("titles");require(ui(()->scene.selected==movieIndex&&scene.titles.get(scene.selected).id().equals(movie)&&((Deque<?>)read("browseBack")).size()==movieDepth));Diagnostics.put(facts,"movies_restores_same_genre_title_and_back_path_after_watchlist",true);
            header(1);ready("genres");int tvGenre=actionGenre();select(tvGenre);key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");int tvIndex=Math.min(4,ui(()->scene.titles.size())-1);select(tvIndex);String show=ui(()->scene.titles.get(scene.selected).id());int tvDepth=ui(()->((Deque<?>)read("browseBack")).size());
            header(4);header(1);ready("titles");require(ui(()->scene.selected==tvIndex&&scene.titles.get(scene.selected).id().equals(show)&&((Deque<?>)read("browseBack")).size()==tvDepth));screenshot("menu-tv-restored.png");Diagnostics.put(facts,"tv_restores_same_genre_show_and_back_path_after_watchlist",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_BACK);ready("genres");require(ui(()->scene.selected==tvGenre));Diagnostics.put(facts,"restored_tv_back_returns_to_its_genre",true);
            header(0);ready("titles");require(ui(()->scene.selected==movieIndex&&scene.titles.get(scene.selected).id().equals(movie)));key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_BACK);ready("genres");require(ui(()->scene.selected==movieGenre));Diagnostics.put(facts,"movies_and_tv_positions_are_independent",true);
            header(1);ready("genres");select(tvGenre);key(KeyEvent.KEYCODE_DPAD_CENTER);ready("titles");List<ProviderDocuments.Title> shows=ui(()->List.copyOf(scene.titles));int seasonShow=-1,probed=0;
            for(int i=0;i<shows.size()&&probed<8;i++){
                ProviderDocuments.Title title=shows.get(i);if(!title.type().equals("tvshow"))continue;probed++;
                PrimeApi.Reply reply=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"season_coverage_probe",op,8*1024*1024);ProviderDocuments doc=new ProviderDocuments(reply.text());if(MenuDocuments.seasons(doc,reply.address(),title).size()>1){seasonShow=i;break;}
            }
            require(seasonShow>=0);select(seasonShow);key(KeyEvent.KEYCODE_DPAD_CENTER);ready("seasons");List<ProviderDocuments.Title> seasons=ui(()->List.copyOf(scene.titles));require(seasons.size()>1);Set<String> images=new HashSet<>();
            for(ProviderDocuments.Title season:seasons){
                require(!season.image().isEmpty());PrimeApi.Reply reply=api.request(season.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"season_artwork_independent_check",op,8*1024*1024);require(season.id().equals(ProviderDocuments.id(reply.address())));
                JSONObject state=new JSONObject(reply.text()).getJSONObject("body").getJSONObject("atf").getJSONObject("state"),own=state.getJSONObject("detail").getJSONObject("headerDetail").getJSONObject(state.getString("pageTitleId")),art=own.getJSONObject("images");
                String expected="";for(String role:new String[]{"packshot","landscape","covershot","thumbnail"})if(PrimeApi.imageUrl(art.optString(role))){expected=art.getString(role);break;}
                require(season.image().equals(expected));images.add(season.image());
            }
            Diagnostics.put(facts,"actual_multi_season_cards",seasons.size());Diagnostics.put(facts,"artwork_verified_against_each_season_page",true);Diagnostics.put(facts,"distinct_provider_season_image_urls",images.size());screenshot("season-artwork.png");
            int rememberedSeason=ui(()->scene.selected);String seasonId=ui(()->scene.titles.get(scene.selected).id());header(4);header(1);ready("seasons");require(ui(()->scene.selected==rememberedSeason&&scene.titles.get(scene.selected).id().equals(seasonId)));Diagnostics.put(facts,"season_screen_and_history_also_survive_menu_switch",true);
            key(KeyEvent.KEYCODE_DPAD_DOWN);test.sendKeySync(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));SystemClock.sleep(ViewConfiguration.getLongPressTimeout()+200);test.sendKeySync(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));test.waitForIdleSync();
            stage="long_ok_watchlist_options";long optionsUntil=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<optionsUntil&&!contains(test.getUiAutomation().getRootInActiveWindow(),"Sign in to add programs"))SystemClock.sleep(80);require(contains(test.getUiAutomation().getRootInActiveWindow(),"Sign in to add programs"));require(ui(()->read("playback")==null));screenshot("watchlist-options.png");key(KeyEvent.KEYCODE_BACK);require(!activity.isFinishing());Diagnostics.put(facts,"hold_ok_opens_watchlist_options_without_playing",true);Diagnostics.put(facts,"guest_watchlist_actions_require_sign_in",true);Diagnostics.put(facts,"watchlist_dialog_back_does_not_exit",true);
            op.finish(log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"catalog-state-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}output.putString("facts",facts.toString());test.finish(Activity.RESULT_OK,output);
        }catch(Exception error){if(log!=null){log.event("catalog_state_check_failed",stage,"failure",op,Diagnostics.exception(error));op.finish(log,"failure",Diagnostics.exception(error));}try{screenshot("catalog-state-failure-private.png");}catch(Exception ignored){}output.putString("stage",stage);output.putString("failure",Diagnostics.exception(error).toString());test.finish(Activity.RESULT_CANCELED,output);}
    }
}
