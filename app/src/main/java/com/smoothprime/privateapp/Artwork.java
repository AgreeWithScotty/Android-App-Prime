package com.smoothprime.privateapp;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.util.*;
import java.util.concurrent.*;

final class Artwork {
    private final PrimeApi api;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService workers=Executors.newFixedThreadPool(3);
    private final Set<String> pending=Collections.synchronizedSet(new HashSet<>()),failed=Collections.synchronizedSet(new HashSet<>());
    private final LruCache<String,Bitmap> cache=new LruCache<>(48*1024*1024){@Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}};
    private Diagnostics.Operation operation=new Diagnostics.Operation("artwork");
    Artwork(PrimeApi api){this.api=api;}
    Bitmap get(String url,Runnable changed){
        if(url==null||url.isEmpty())return null;
        Bitmap bitmap=cache.get(url);if(bitmap!=null)return bitmap;
        if(!PrimeApi.imageUrl(url)||failed.contains(url)||!pending.add(url))return null;
        Diagnostics.Operation op=operation;
        workers.submit(()->{
            try{byte[] bytes=api.image(url,op);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
                if(bounds.outWidth<=0||bounds.outHeight<=0||((long)bounds.outWidth*bounds.outHeight)>60000000)throw new java.io.IOException("Unsupported artwork dimensions");
                BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
                while(bounds.outWidth/options.inSampleSize>1920||bounds.outHeight/options.inSampleSize>1080)options.inSampleSize*=2;
                Bitmap decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(decoded==null)throw new java.io.IOException("Artwork decode failed");op.check();cache.put(url,decoded);
            }catch(Exception e){if(!op.cancelled.get())failed.add(url);api.log.event("artwork_decode","artwork",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(url),"exception",Diagnostics.exception(e)));}
            finally{pending.remove(url);main.post(changed);}
        });
        return null;
    }
    void clear(){operation.cancel();operation.finish(api.log,"cancelled",Diagnostics.object());operation=new Diagnostics.Operation("artwork");cache.evictAll();failed.clear();}
    void close(){clear();operation.cancel();workers.shutdownNow();}
}
