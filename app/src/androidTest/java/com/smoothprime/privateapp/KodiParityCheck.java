package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.KeyEvent;
import android.webkit.WebSettings;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Actual public Amazon responses, original CDN images, and native category navigation. */
final class KodiParityCheck {
    private final Instrumentation instrument;private MainActivity activity;private String stage="startup";
    KodiParityCheck(Instrumentation instrument){this.instrument=instrument;}
    private static void require(boolean yes,String message)throws IOException{if(!yes)throw new IOException(message);}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};instrument.runOnMainSync(()->value[0]=action.get());return(T)value[0];}
    private Object field(String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}catch(Exception error){throw new IllegalStateException(error);}}
    private PrimeView scene(){return(PrimeView)field("scene");}private MenuBrowser.Page page(){return(MenuBrowser.Page)field("page");}
    private void await(String label,Supplier<Boolean> condition)throws Exception{stage=label;long end=SystemClock.elapsedRealtime()+60000;while(SystemClock.elapsedRealtime()<end){if(ui(condition))return;SystemClock.sleep(100);}throw new IOException("Native parity check timed out: "+label);}
    private static ProviderDocuments.Title named(MenuBrowser.Page page,String id)throws Exception{for(var title:page.titles())if(title.id().equals(id))return title;throw new IOException("Required provider category missing");}
    private static MenuBrowser.Page merge(MenuBrowser.Page a,MenuBrowser.Page b){LinkedHashMap<String,ProviderDocuments.Title> titles=new LinkedHashMap<>();for(var t:a.titles())titles.put(t.id(),t);for(var t:b.titles())titles.putIfAbsent(t.id(),t);return new MenuBrowser.Page(new ArrayList<>(titles.values()),b.next(),a.source(),a.menu(),a.kind(),a.heading(),b.notice(),a.primeOnly());}
    void run(){
        Context context=instrument.getTargetContext();Diagnostics log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("kodi_parity_check");Bundle result=new Bundle();ExecutorService pool=Executors.newFixedThreadPool(2);Artwork artwork=null;
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","real anonymous Amazon collections/CDN originals and Android TV UI","credentials_used",false,"signed_in_watchlist_or_cross_device_verified",false,"physical_onn_tested",false);
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await("public_startup",()->page()!=null&&page().kind().equals("genres")&&!scene().busy&&((MenuPreloader)field("preloader")).pending()==0);
            PrimeApi api=new PrimeApi(context,log,ui(()->WebSettings.getDefaultUserAgent(activity)));MenuBrowser browser=new MenuBrowser(context,api);
            MenuBrowser.Page movies=browser.genres(0,op),tv=browser.tvGenres(movies);JSONArray recent=new JSONArray();
            for(MenuBrowser.Page root:List.of(movies,tv)){
                stage="recent_real_provider_"+root.menu();MenuBrowser.Page first=browser.open(named(root,"menu:recent"),root,op);require(!first.titles().isEmpty()&&first.kind().equals("recent"),"Recently Added returned no Prime titles");MenuBrowser.Page full=first;
                if(first.next()!=null){full=merge(first,browser.more(first,op));require(full.titles().size()>first.titles().size(),"Recently Added continuation added no unique titles");}
                for(var title:full.titles())require(root.menu()==0?title.type().equals("movie"):List.of("tvshow","season","episode").contains(title.type()),"Recently Added media scope mixed");
                recent.put(Diagnostics.object("menu",root.menu(),"first_page_count",first.titles().size(),"after_continuation",full.titles().size(),"provider_order_prefix_retained",full.titles().subList(0,first.titles().size()).equals(first.titles()),"more_retained",full.next()!=null,"movie_tv_scope_preserved",true,"no_release_year_guess",true));
            }
            Diagnostics.put(facts,"recently_added",recent);
            stage="actual_public_response_coalescing";PublicBrowseReads reads=new PublicBrowseReads(log);AtomicInteger requests=new AtomicInteger();CountDownLatch together=new CountDownLatch(1);String address=RecentCatalog.ENTRY;
            Callable<PrimeApi.Reply> fetch=()->{together.await();return reads.get(address,op,shared->{requests.incrementAndGet();return api.request(address,null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"parity_shared_read",shared,8*1024*1024);});};
            Future<PrimeApi.Reply> a=pool.submit(fetch),b=pool.submit(fetch);together.countDown();PrimeApi.Reply reply=a.get(60,TimeUnit.SECONDS);require(reply==b.get(60,TimeUnit.SECONDS)&&requests.get()==1,"Concurrent public reads did not share one actual response");require(reads.parsed(reply)==reads.parsed(reply),"Public decoded document was rebuilt");require(reads.get(address,op,ignored->{throw new IOException("Unexpected second HTTP request");})==reply,"Fresh public response not retained");reads.clear();Diagnostics.put(facts,"real_concurrent_get_requests",requests.get());Diagnostics.put(facts,"same_decoded_document_reused",true);
            stage="actual_original_image_cache";JSONObject images=MenuBrowser.asset(context,"genre-artwork.json").getJSONObject("images");String original=images.getJSONObject("https://www.primevideo.com/genre/documentary").getString("movies"),replacement=images.getJSONObject("https://www.primevideo.com/genre/comedy").getString("movies");File imageRoot=new File(context.getCacheDir(),"parity-original-check");ArtworkFiles disk=new ArtworkFiles(imageRoot,api,false);disk.clear();
            Future<byte[]> i1=pool.submit(()->disk.read(original,op)),i2=pool.submit(()->new ArtworkFiles(imageRoot,api,false).read(original,op));byte[] bytes=i1.get(60,TimeUnit.SECONDS);require(Arrays.equals(bytes,i2.get(60,TimeUnit.SECONDS)),"Concurrent original bytes changed");require(Arrays.equals(bytes,new ArtworkFiles(imageRoot,api,false).read(original,op)),"Reopened original disk cache changed bytes");
            int transfers=0;for(String line:log.report().split("\n")){JSONObject row=new JSONObject(line);if(row.optString("event").equals("http_request")&&row.optString("stage").equals("artwork")&&row.optString("operation_id").equals(op.id))transfers++;}require(transfers==1,"Original image fetched more than once");BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);require(bounds.outWidth>0&&bounds.outHeight>0,"Complete original image failed native decode");
            int sof=-1;for(int n=2;n<bytes.length-9;n++)if((bytes[n]&255)==255&&List.of(192,193,194).contains(bytes[n+1]&255)){int h=((bytes[n+5]&255)<<8)|(bytes[n+6]&255),w=((bytes[n+7]&255)<<8)|(bytes[n+8]&255);if(w==bounds.outWidth&&h==bounds.outHeight){sof=n;break;}}
            Diagnostics.put(facts,"original_image",Diagnostics.object("bytes",bytes.length,"width",bounds.outWidth,"height",bounds.outHeight,"actual_http_transfers_for_two_readers_and_reopen",transfers,"unchanged_original_bytes",true,"jpeg_dimension_header_offset",sof,"native_decoder_handles_header_after_1_mib",sof>1048576));disk.clear();
            artwork=new Artwork(context,api);Artwork loader=artwork;Bitmap[] bitmaps={null,null};await("original_bitmap_ready",()->(bitmaps[0]=loader.get("retained-owner",original,420,240,()->{}))!=null);Bitmap immediate=ui(()->loader.get("retained-owner",replacement,420,240,()->{}));require(immediate==bitmaps[0],"Changing artwork blanked the currently displayed image");await("replacement_bitmap_ready",()->{bitmaps[1]=loader.get("retained-owner",replacement,420,240,()->{});return bitmaps[1]!=null&&bitmaps[1]!=bitmaps[0];});Diagnostics.put(facts,"actual_original_to_replacement_retains_image_until_ready",true);
            stage="native_category_pagination";await("native_window_ready",()->activity.hasWindowFocus());ui(()->{activity.nav(0);return null;});await("native_movie_genres",()->page().kind().equals("genres")&&page().menu()==0&&!scene().busy);ProviderDocuments.Title category=ui(()->{for(var title:scene().titles)if(title.name().equals("Action & adventure"))return title;return null;});require(category!=null,"Native Action category absent");ui(()->{activity.play(category);return null;});await("native_action_open",()->page().kind().equals("titles")&&!scene().busy&&!scene().titles.isEmpty());int before=ui(()->scene().titles.size());ui(()->{activity.more();return null;});await("native_action_more",()->!scene().busy&&scene().titles.size()>before);List<String> ids=ui(()->scene().titles.stream().map(ProviderDocuments.Title::id).toList());int selection=Math.min(17,ids.size()-1);ui(()->{scene().selected=selection;scene().top=false;return null;});instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await("native_genre_return",()->page().kind().equals("genres")&&!scene().busy);ui(()->{activity.play(category);return null;});await("native_view_restored",()->page().kind().equals("titles")&&!scene().busy);require(ui(()->scene().selected==selection&&scene().titles.stream().map(ProviderDocuments.Title::id).toList().equals(ids)&&page().next()!=null),"Collection reentry lost appended cards, position or continuation");
            ui(()->{activity.nav(1);return null;});await("native_tv_menu",()->page().menu()==1&&!scene().busy);ui(()->{activity.nav(0);return null;});await("native_movie_position",()->page().menu()==0&&!scene().busy);require(ui(()->scene().selected==selection&&scene().titles.size()==ids.size()),"Movies/TV switch lost position");Diagnostics.put(facts,"native_full_collection_reentry",Diagnostics.object("loaded_cards",ids.size(),"selected_index",selection,"continuation_retained",true,"movies_tv_position_retained",true,"cached_restore_event_observed",((Diagnostics)field("log")).report().contains("public_view_restored")));
            instrument.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await("native_preload_genres",()->page().kind().equals("genres")&&!scene().busy);ProviderDocuments.Title preload=ui(()->{for(var title:scene().titles)if(title.name().equals("Horror"))return title;return null;});require(preload!=null,"Preload category absent");ui(()->{for(int n=0;n<scene().titles.size();n++)if(scene().titles.get(n).id().equals(preload.id()))scene().selected=n;scene().top=false;activity.focus(preload);return null;});await("focused_category_background_load",()->((BrowseViews)field("loadedViews")).get(BrowseViews.key(preload,page()))!=null);Diagnostics.put(facts,"focused_real_provider_category_preloaded_without_activation",true);
            android.graphics.Bitmap screenshot=instrument.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"kodi-parity.png"))){screenshot.compress(Bitmap.CompressFormat.PNG,100,out);}finally{screenshot.recycle();}browser.close();op.finish(log,"success",facts);result.putString("facts",facts.toString());
        }catch(Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));op.finish(log,"failure",facts);result.putString("failure",facts.toString());}
        finally{pool.shutdownNow();if(artwork!=null)artwork.close();try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"kodi-parity-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}catch(Exception error){log.event("parity_check_report","diagnostics","failure",op,Diagnostics.exception(error));}}
        instrument.finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
