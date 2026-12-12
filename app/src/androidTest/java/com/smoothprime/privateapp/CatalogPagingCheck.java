package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.KeyEvent;
import android.webkit.WebSettings;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

/** Actual provider pages/continuations and native remote navigation; no account fixtures. */
final class CatalogPagingCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private String stage="startup";
    private Diagnostics log;
    CatalogPagingCheck(Instrumentation instrument){this.instrument=instrument;}
    private static void require(boolean condition,String message)throws IOException{if(!condition)throw new IOException(message);}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] result={null};instrument.runOnMainSync(()->result[0]=action.get());return(T)result[0];}
    private Object field(String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private PrimeView scene(){return(PrimeView)field("scene");}
    private MenuBrowser.Page page(){return(MenuBrowser.Page)field("page");}
    private void key(int key){instrument.sendKeyDownUpSync(key);instrument.waitForIdleSync();}
    private void await(String label,Supplier<Boolean> condition)throws IOException{stage=label;long until=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<until){if(ui(condition))return;SystemClock.sleep(100);}throw new IOException("Catalog native check timed out: "+label);}
    private static MenuBrowser.Page merge(MenuBrowser.Page old,MenuBrowser.Page next){LinkedHashMap<String,ProviderDocuments.Title> rows=new LinkedHashMap<>();for(ProviderDocuments.Title title:old.titles())rows.put(title.id(),title);for(ProviderDocuments.Title title:next.titles())rows.putIfAbsent(title.id(),title);return new MenuBrowser.Page(new ArrayList<>(rows.values()),next.next(),old.source(),old.menu(),old.kind(),old.heading(),next.notice(),old.primeOnly());}
    private static ProviderDocuments.Title named(MenuBrowser.Page page,String name)throws IOException{for(ProviderDocuments.Title title:page.titles())if(title.name().equals(name))return title;throw new IOException("Required provider genre missing");}
    void run(){
        Context context=instrument.getTargetContext();log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("catalog_paging_check");Bundle output=new Bundle();JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","real public Amazon pages and continuations plus native TV navigation","credentials_used",false,"authenticated_account_verified",false,"physical_onn_tested",false);
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await("public_startup",()->page()!=null&&page().kind().equals("genres")&&!scene().busy&&((MenuPreloader)field("preloader")).pending()==0);
            PrimeApi api=new PrimeApi(context,log,ui(()->WebSettings.getDefaultUserAgent(activity)));MenuBrowser browser=new MenuBrowser(context,api);MenuBrowser.Page movies=browser.genres(0,op),tv=browser.tvGenres(movies);JSONArray observations=new JSONArray();
            for(String genre:new String[]{"Action & adventure","Comedy","Horror","Anime"})for(MenuBrowser.Page root:List.of(movies,tv)){
                stage="real_"+genre+"_"+root.menu();MenuBrowser.Page current=browser.open(named(root,genre),root,op);List<Integer> counts=new ArrayList<>();counts.add(current.titles().size());
                require(current.source()!=null&&PrimeApi.website(current.source().address()),"Genre source is missing");
                if(current.next()!=null){require(current.next().form().optString("featureScheme").equals("web-search-v4")&&!current.next().form().optString("widgetScheme").equals("web-alexa-v1"),"Wrong browser grid protocol");}
                for(int i=0;i<5&&current.next()!=null;i++){int before=current.titles().size();current=merge(current,browser.more(current,op));require(current.titles().size()>before,"Pagination did not add unique titles");counts.add(current.titles().size());}
                final int menu=root.menu();require(current.titles().stream().allMatch(t->menu==0?t.type().equals("movie"):Arrays.asList("tvshow","season","episode").contains(t.type())),"Movie/TV scope mixed");
                require(current.next()==null||current.titles().size()>100,"Catalog stopped near the old 60-title limit");
                observations.put(Diagnostics.object("genre",genre,"menu",menu,"unique_count_after_each_page",new JSONArray(counts),"more_retained",current.next()!=null,"movie_tv_type_scope_preserved",true));
            }
            Diagnostics.put(facts,"real_genre_pagination",observations);
            stage="real_all_genres";JSONArray allFacts=new JSONArray();
            for(MenuBrowser.Page root:List.of(movies,tv)){
                MenuBrowser.Page all=browser.open(named(root,root.menu()==0?"All movies":"All TV shows"),root,op);require(all.next()!=null&&all.source().all()!=null,"All does not have a genre frontier");JSONArray counts=new JSONArray().put(all.titles().size());
                for(int i=0;i<7&&all.next()!=null;i++){all=merge(all,browser.more(all,op));counts.put(all.titles().size());}
                require(all.titles().size()>200&&all.next()!=null,"All did not pass the storefront shelf limit");allFacts.put(Diagnostics.object("menu",root.menu(),"unique_count_after_each_batch",counts,"genre_sources",root.titles().size()-1,"more_retained",true,"recommendation_fallback",false));
            }
            Diagnostics.put(facts,"all_catalogs",allFacts);
            // Constructed contamination of an actual public response is a parser isolation check only.
            stage="nested_related_card_isolation";MenuBrowser.Page anime=browser.open(named(movies,"Anime"),movies,op);PrimeApi.Reply actual=api.request(anime.source().address(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"catalog_parser_isolation_source",op,8*1024*1024);ProviderDocuments original=new ProviderDocuments(actual.text());ProviderDocuments grid=MenuDocuments.grid(original,false,true);JSONObject root=grid.nodes.get(0),first=root.getJSONArray("entities").getJSONObject(0);List<ProviderDocuments.Title> before=MenuDocuments.cards(grid,actual.address(),0,true);JSONObject unrelated=new JSONObject(first.toString());unrelated.put("title","Nested related card isolation fixture").put("link",Diagnostics.object("url","https://www.primevideo.com/detail/constructed-unrelated-title"));first.put("related",new JSONArray().put(unrelated));List<ProviderDocuments.Title> after=MenuDocuments.cards(grid,actual.address(),0,true);require(before.size()==after.size()&&after.stream().noneMatch(t->t.id().equals("constructed-unrelated-title")),"Nested recommendation leaked into grid");Diagnostics.put(facts,"constructed_nested_related_card_excluded",true);
            stage="native_genre_scroll";int index=ui(()->{for(int i=0;i<scene().titles.size();i++)if(scene().titles.get(i).name().equals("Action & adventure"))return i;return -1;});require(index>0,"Native genre fixture missing");key(KeyEvent.KEYCODE_DPAD_DOWN);for(int i=0;i<index;i++)key(KeyEvent.KEYCODE_DPAD_RIGHT);key(KeyEvent.KEYCODE_DPAD_CENTER);await("native_action_grid",()->page()!=null&&page().kind().equals("titles")&&!scene().busy&&!scene().titles.isEmpty());
            for(int round=0;round<3;round++){
                int count=ui(()->scene().titles.size());ui(()->{scene().selected=count-6;scene().top=false;scene().invalidate();return null;});key(KeyEvent.KEYCODE_DPAD_RIGHT);int selected=ui(()->scene().selected);await("native_automatic_next_page",()->!scene().busy&&scene().titles.size()>count);require(ui(()->scene().selected==selected),"Pagination moved focus");
            }
            require(ui(()->scene().titles.size()>100&&page().next()!=null),"Native catalog did not pass old limit");Diagnostics.put(facts,"native_cards_after_three_automatic_pages",ui(()->scene().titles.size()));Diagnostics.put(facts,"native_near_end_auto_load_and_focus_preserved",true);
            android.graphics.Bitmap screenshot=instrument.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"catalog-paging.png"))){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{screenshot.recycle();}
            key(KeyEvent.KEYCODE_BACK);await("native_back_restores_genre",()->page()!=null&&page().kind().equals("genres")&&!scene().busy);require(ui(()->scene().selected==index),"Back lost genre selection");Diagnostics.put(facts,"native_back_restores_genre",true);
            browser.close();op.finish(log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"catalog-paging-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}output.putString("facts",facts.toString());instrument.finish(Activity.RESULT_OK,output);
        }catch(Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));op.finish(log,"failure",facts);try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"catalog-paging-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}catch(Exception logging){log.event("catalog_check_report","diagnostics","failure",op,Diagnostics.exception(logging));}output.putString("failure",facts.toString());instrument.finish(Activity.RESULT_CANCELED,output);}
    }
}
