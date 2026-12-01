package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import org.json.*;

/** Real public selected-title metadata/PNG and native screen pixels, without account data. */
final class HeroBrandingCheck {
    private final Instrumentation test;
    private MainActivity activity;
    private PrimeView scene;
    private TitleLogos logos;
    private Artwork artwork;
    private PrimeApi api;
    private String stage="launch";
    HeroBrandingCheck(Instrumentation test){this.test=test;}
    private Object read(Object target,String name){try{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(Exception e){throw new IllegalStateException(e);}}
    private boolean finished(Diagnostics.Operation op){return op!=null&&((java.util.concurrent.atomic.AtomicBoolean)read(op,"finished")).get();}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] error={null};test.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){error[0]=e;}});if(error[0]!=null)throw error[0];return (T)value[0];}
    private void require(boolean value)throws IOException{if(!value)throw new IOException("Hero branding observation failed at "+stage);}
    private void await(String label,Supplier<Boolean> check,long limit)throws IOException{stage=label;long end=SystemClock.elapsedRealtime()+limit;while(SystemClock.elapsedRealtime()<end){if(ui(check))return;SystemClock.sleep(80);}throw new IOException("Hero branding observation timed out at "+stage);}
    private Bitmap screenshot(String name)throws IOException{test.waitForIdleSync();SystemClock.sleep(180);Bitmap b=test.getUiAutomation().takeScreenshot();if(b==null)throw new IOException("Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),name))){b.compress(Bitmap.CompressFormat.PNG,100,out);}return b;}
    private ProviderDocuments.Title actual(String address,Diagnostics.Operation op,boolean expectedLogo)throws Exception{
        PrimeApi.Reply reply=api.request(address,null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"branding_check_metadata",op,8*1024*1024);
        require(Objects.equals(ProviderDocuments.id(address),ProviderDocuments.id(reply.address())));
        JSONObject state=new JSONObject(reply.text()).getJSONObject("body").getJSONObject("atf").getJSONObject("state"),header=state.getJSONObject("detail").getJSONObject("headerDetail").getJSONObject(state.getString("pageTitleId"));
        require(!MenuDocuments.logo(header).isEmpty()==expectedLogo);
        String image=ProviderDocuments.image(header.opt("images"),new String[]{"heroshot","hero","background","packshot"},0);require(PrimeApi.imageUrl(image));
        // Deliberately leave optional catalog logo empty: exercise selected-title enrichment.
        String cover=ProviderDocuments.image(header.opt("images"),new String[]{"packshot","landscape","covershot"},0);
        return new ProviderDocuments.Title(ProviderDocuments.id(address),ProviderDocuments.first(header,"title","displayTitle","name"),address,cover.isEmpty()?image:cover,image,ProviderDocuments.first(header,"synopsis","plot","description"),"movie",ProviderDocuments.first(header,"releaseYear","year"));
    }
    private void select(ProviderDocuments.Title title){ui(()->{scene.catalog(List.of(title),false);scene.layout="titles";scene.section="MOVIES";scene.top=true;scene.message="";scene.requestFocus();activity.focus(title);return null;});}
    private void warm(ProviderDocuments.Title title)throws Exception{ui(()->{artwork.get(title.hero(),scene::invalidate);artwork.get(title.image(),scene::invalidate);return null;});await("actual_hero_image",()->artwork.get(title.hero(),scene::invalidate)!=null&&artwork.get(title.image(),scene::invalidate)!=null,25000);}
    void run(){
        Bundle output=new Bundle();Diagnostics.Operation op=new Diagnostics.Operation("native_hero_branding_check");
        JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"source","real public selected-title metadata, transparent provider PNGs and native Android TV screenshot pixels","credentials_used",false,"onn_device_tested",false);
        try{
            activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));scene=(PrimeView)read(activity,"scene");logos=(TitleLogos)read(activity,"logos");artwork=(Artwork)read(activity,"artwork");api=(PrimeApi)read(activity,"api");
            await("startup",()->!scene.busy&&((MenuPreloader)read(activity,"preloader")).pending()==0&&activity.hasWindowFocus(),60000);
            require(read(read(scene,"compactTitle"),"atlas")==read(read(scene,"titleArt"),"atlas"));Diagnostics.put(facts,"compact_title_reuses_original_glyph_bitmap",true);
            Map<String,?> resumeBefore=new HashMap<>(activity.getSharedPreferences("playback_resume",0).getAll());
            stage="fresh_provider_logo_and_absence";
            ProviderDocuments.Title branded=actual("https://www.primevideo.com/detail/0NBVXAJ6EQW7OTHPOIWASZ9313",op,true),plain=actual("https://www.primevideo.com/detail/0QX0P3ZM596JCYJY9I870O0K5D",op,false);
            warm(branded);warm(plain);ui(()->{logos.clear();return null;});select(branded);
            require(ui(()->logos.graphic(branded)==null));
            await("real_transparent_logo_decode",()->logos.graphic(branded)!=null,25000);
            TitleLogos.Graphic graphic=ui(()->logos.graphic(branded));require(graphic.bitmap().hasAlpha()&&graphic.ink().width()>0&&graphic.ink().height()>0);
            RectF bounds=ui(()->new RectF((RectF)read(scene,"logoBounds")));require(bounds.width()<=HeroLayout.TEXT_WIDTH+.01f&&bounds.height()<=HeroLayout.TITLE_HEIGHT+.01f&&bounds.right<HeroLayout.LEFT);
            Bitmap screen=screenshot("hero-title-logo.png");require(screen.getWidth()==1920&&screen.getHeight()==1080);
            stage="native_black_left_and_bright_right";
            require((screen.getPixel(30,220)&0xFFFFFF)==0&&(screen.getPixel(620,220)&0xFFFFFF)==0);
            Bitmap original=ui(()->artwork.get(branded.hero(),scene::invalidate));Bitmap expected=Bitmap.createBitmap(1920,720,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(expected);canvas.drawColor(Color.BLACK);float scale=Math.min(1280f/original.getWidth(),720f/original.getHeight()),w=original.getWidth()*scale,h=original.getHeight()*scale;canvas.drawBitmap(original,null,new RectF(640+(1280-w)/2,(720-h)/2,640+(1280+w)/2,(720+h)/2),new Paint(Paint.FILTER_BITMAP_FLAG));
            long delta=0,total=0;int bright=0;for(int y=160;y<350;y+=23)for(int x=780;x<1880;x+=23){int a=screen.getPixel(x,y),b=expected.getPixel(x,y);delta+=Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))+Math.abs(Color.blue(a)-Color.blue(b));total+=3;if((a&0xFFFFFF)!=0)bright++;}require(delta/(double)total<4&&bright>20);
            long edgeDelta=0;int edgeChannels=0;for(int x=652;x<736;x+=12)for(int y=160;y<350;y+=23){int a=screen.getPixel(x,y),b=expected.getPixel(x,y);float opacity=(x-640)/96f;edgeDelta+=Math.abs(Color.red(a)-Math.round(Color.red(b)*opacity))+Math.abs(Color.green(a)-Math.round(Color.green(b)*opacity))+Math.abs(Color.blue(a)-Math.round(Color.blue(b)*opacity));edgeChannels+=3;}require(edgeDelta/(double)edgeChannels<4);expected.recycle();screen.recycle();
            Diagnostics.put(facts,"hero_layout",HeroLayout.facts());Diagnostics.put(facts,"narrow_edge_pixel_mean_channel_difference",edgeDelta/(double)edgeChannels);Diagnostics.put(facts,"image_fits_right_panel_without_crop",true);Diagnostics.put(facts,"logo_stays_in_black_text_column",true);
            Diagnostics.put(facts,"native_left_hero_black",true);Diagnostics.put(facts,"native_right_hero_matches_undimmed_source",true);Diagnostics.put(facts,"right_pixel_mean_channel_difference",delta/(double)total);Diagnostics.put(facts,"transparent_png_decoded",true);Diagnostics.put(facts,"logo_ink_width",graphic.ink().width());Diagnostics.put(facts,"logo_ink_height",graphic.ink().height());
            select(plain);require(ui(()->logos.graphic(plain)==null));await("actual_missing_logo_fallback",()->finished((Diagnostics.Operation)read(logos,"operation")),25000);require(ui(()->logos.url(plain).isEmpty()&&logos.graphic(plain)==null));Bitmap fallback=screenshot("hero-title-text-fallback.png");int left=632,right=-1,top=326,bottom=-1;for(int y=148;y<326;y++)for(int x=72;x<632;x++){int color=fallback.getPixel(x,y);if(Color.red(color)>100&&Color.green(color)>100&&Color.blue(color)>100){left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);}}fallback.recycle();require(right>left&&bottom-top+1>=54&&bottom-top+1<=58&&right<612);Diagnostics.put(facts,"native_fallback_primary_ink_height",bottom-top+1);Diagnostics.put(facts,"native_fallback_ink_width",right-left+1);Diagnostics.put(facts,"real_missing_titleLogo_uses_original_text",true);
            select(branded);require(ui(()->logos.graphic(branded)==graphic));Diagnostics.put(facts,"return_to_same_title_uses_decoded_cache",true);
            ui(()->{logos.clear();return null;});select(branded);Diagnostics.Operation abandoned=ui(()->(Diagnostics.Operation)read(logos,"operation"));select(plain);SystemClock.sleep(700);require(abandoned.cancelled.get()&&ui(()->logos.graphic(plain)==null));Diagnostics.put(facts,"selection_change_cancels_old_logo_operation",true);
            await("plain_after_cancel",()->finished((Diagnostics.Operation)read(logos,"operation")),25000);
            ui(()->{logos.clear();return null;});require(ui(()->logos.graphic(branded)==null&&logos.url(branded).isEmpty()&&read(api.selectedMetadata,"cached")==null));Diagnostics.put(facts,"context_clear_drops_logo_and_shared_metadata",true);
            require(resumeBefore.equals(activity.getSharedPreferences("playback_resume",0).getAll()));Diagnostics.put(facts,"resume_preferences_unchanged",true);
            op.finish(api.log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"hero-branding-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}output.putString("facts",facts.toString());test.finish(Activity.RESULT_OK,output);
        }catch(Exception error){if(api!=null){api.log.event("native_hero_branding_failed",stage,"failure",op,Diagnostics.exception(error));op.finish(api.log,"failure",Diagnostics.exception(error));}try{screenshot("hero-branding-failure-private.png").recycle();}catch(Exception ignored){}output.putString("stage",stage);output.putString("failure",Diagnostics.exception(error).toString());test.finish(Activity.RESULT_CANCELED,output);}
    }
}
