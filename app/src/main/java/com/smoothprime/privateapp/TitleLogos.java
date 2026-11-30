package com.smoothprime.privateapp;

import android.os.*;
import android.util.LruCache;
import android.graphics.*;
import java.io.IOException;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Optional provider title art, bound to the selected title with a permanent text fallback. */
final class TitleLogos {
    private record Result(String url,long at) {}
    record Graphic(Bitmap bitmap,Rect ink) {}
    private final PrimeApi api;
    private final Runnable changed;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LruCache<String,Result> cache=new LruCache<>(128);
    private final LruCache<String,Graphic> graphics=new LruCache<>(12*1024*1024){@Override protected int sizeOf(String key,Graphic value){return value.bitmap().getAllocationByteCount();}};
    private ProviderDocuments.Title selected;
    private Diagnostics.Operation operation;
    private Future<?> request;
    private Runnable pending;
    private String rendered="";
    private boolean closed;
    TitleLogos(PrimeApi api,Runnable changed){this.api=api;this.changed=changed;}
    private static String key(ProviderDocuments.Title title){return title.id()+"\n"+title.detail();}
    String url(ProviderDocuments.Title title){if(PrimeApi.imageUrl(title.logo()))return title.logo();Result result=cache.get(key(title));return result!=null&&SystemClock.elapsedRealtime()-result.at()<300000?result.url():"";}
    Graphic graphic(ProviderDocuments.Title title){return graphics.get(url(title));}
    void focus(ProviderDocuments.Title title){
        if(closed)return;if(title!=null&&selected!=null&&key(title).equals(key(selected))&&Objects.equals(title.logo(),selected.logo()))return;
        stop("selection_changed");if(title==null||!PrimeApi.website(title.detail())||Arrays.asList("genre","service").contains(MenuDocuments.kind(title.type())))return;
        selected=title;rendered="";Diagnostics.Operation op=new Diagnostics.Operation("title_logo");operation=op;
        String supplied=PrimeApi.imageUrl(title.logo())?title.logo():"";
        Result previous=cache.get(key(title));if(supplied.isEmpty()&&previous!=null&&SystemClock.elapsedRealtime()-previous.at()<300000)supplied=previous.url();
        if((!supplied.isEmpty()&&graphics.get(supplied)!=null)||(previous!=null&&supplied.isEmpty()&&SystemClock.elapsedRealtime()-previous.at()<300000)){op.finish(api.log,"success",Diagnostics.object("source","context_cache","logo_present",!supplied.isEmpty()));changed.run();return;}
        String provided=supplied;
        api.log.event("title_logo_scheduled","title_logo","started",op,Diagnostics.object("dwell_ms",500,"text_fallback_visible",true));
        pending=()->{
            if(!current(op))return;pending=null;
            request=worker.submit(()->{
                String stage="title_logo_metadata",address=provided;
                try{
                    api.log.secret(title.id());
                    if(address.isEmpty()){
                        PrimeApi.Reply reply=api.selectedMetadata.read(title,op,stage);ProviderDocuments doc=new ProviderDocuments(reply.text());if(doc.signInForm)throw new PrimeApi.SignInRequired();boolean ownHeader=false;
                        for(ProviderDocuments.Located located:doc.locations){if(!located.path().equals(Arrays.asList("body","atf","state")))continue;JSONObject state=located.value();String id=state.optString("pageTitleId","");JSONObject detail=state.optJSONObject("detail"),headers=detail==null?null:detail.optJSONObject("headerDetail"),header=headers==null?null:headers.optJSONObject(id);ownHeader=header!=null;if(header!=null)address=MenuDocuments.logo(header);break;}
                        api.log.event("title_logo_metadata","title_logo","success",op,Diagnostics.object("document",doc.facts(),"selected_page_header",ownHeader,"declared_logo_present",!address.isEmpty(),"binding","selected_page_header_titleLogo","other_title_substituted",false));
                    }
                    op.check();String logo=address;
                    if(logo.isEmpty()){main.post(()->{if(current(op)){cache.put(key(title),new Result("",SystemClock.elapsedRealtime()));op.finish(api.log,"success",Diagnostics.object("logo_present",false,"text_fallback",true));changed.run();}});return;}
                    stage="title_logo_image";byte[] bytes=api.image(logo,op);stage="title_logo_decode";Graphic graphic=decode(bytes);op.check();
                    api.log.event("title_logo_decoded",stage,"success",op,Diagnostics.object("bytes",bytes.length,"width",graphic.bitmap().getWidth(),"height",graphic.bitmap().getHeight(),"visible_width",graphic.ink().width(),"visible_height",graphic.ink().height(),"transparent_background",true));
                    main.post(()->{if(!current(op))return;cache.put(key(title),new Result(logo,SystemClock.elapsedRealtime()));graphics.put(logo,graphic);op.finish(api.log,"success",Diagnostics.object("logo_present",true,"text_fallback",false));changed.run();});
                }catch(Exception error){api.log.event("title_logo_failure",stage,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(address),"exception",Diagnostics.exception(error),"text_fallback",true));op.finish(api.log,op.cancelled.get()?"cancelled":"failure",Diagnostics.object("text_fallback",true));main.post(()->{if(current(op)){cache.put(key(title),new Result("",SystemClock.elapsedRealtime()));changed.run();}});}
            });
        };main.postDelayed(pending,500);
    }
    private boolean current(Diagnostics.Operation op){return !closed&&operation==op&&!op.cancelled.get();}
    private static Graphic decode(byte[] bytes)throws IOException{
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<4||bounds.outHeight<4||(long)bounds.outWidth*bounds.outHeight>60000000)throw new IOException("Unsupported title logo dimensions");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(bounds.outWidth/options.inSampleSize>2048||bounds.outHeight/options.inSampleSize>1080)options.inSampleSize*=2;
        Bitmap image=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(image==null)throw new IOException("Title logo decode failed");
        int w=image.getWidth(),h=image.getHeight(),left=w,top=h,right=-1,bottom=-1;boolean transparent=false;int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){int alpha=pixels[y*w+x]>>>24;transparent|=alpha<250;if(alpha>8){left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x);bottom=Math.max(bottom,y);}}
        if(!transparent||right<left||bottom<top){image.recycle();throw new IOException("Title logo is empty or has no transparent background");}
        return new Graphic(image,new Rect(left,top,right+1,bottom+1));
    }
    void rendered(ProviderDocuments.Title title,String url,boolean bitmapReady){
        if(selected==null||!key(selected).equals(key(title)))return;String mode=bitmapReady?"provider_logo":url.isEmpty()?"title_text":"title_text_while_loading";if(rendered.equals(mode))return;rendered=mode;
        api.log.event("hero_title_rendered","hero_rendering","success",operation,Diagnostics.object("mode",mode,"logo_available",!url.isEmpty(),"aspect_ratio_preserved",true,"plain_name_retained_for_cards_and_accessibility",true));
    }
    void stop(String reason){if(pending!=null)main.removeCallbacks(pending);pending=null;if(operation!=null){operation.cancel();operation.finish(api.log,"cancelled",Diagnostics.object("reason",reason));operation=null;}if(request!=null)request.cancel(true);request=null;selected=null;rendered="";}
    void clear(){stop("context_changed");cache.evictAll();graphics.evictAll();api.selectedMetadata.clear();changed.run();}
    void close(){clear();closed=true;worker.shutdownNow();}
}
