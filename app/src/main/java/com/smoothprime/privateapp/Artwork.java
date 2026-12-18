package com.smoothprime.privateapp;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.*;
import android.util.LruCache;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Visible-first background loading; retained originals and in-place replacements. */
final class Artwork {
    private final PrimeApi api;private final ArtworkFiles files;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor workers;private final int queueLimit;
    private final Map<String,Job> pending=new HashMap<>();private final Map<String,Long> failed=new HashMap<>();private final Map<String,Integer> priorities=new HashMap<>();
    private final AtomicLong sequence=new AtomicLong();
    private final LruCache<String,Bitmap> cache,displayed;
    private Diagnostics.Operation operation=new Diagnostics.Operation("artwork");private boolean closed;
    private final class Job implements Runnable,Comparable<Job>{
        final String url,key;final Diagnostics.Operation op;final long order=sequence.getAndIncrement(),queued=SystemClock.elapsedRealtime();volatile int priority;volatile int width,height;volatile Runnable changed;
        Job(String url,String key,int width,int height,Runnable changed){this.url=url;this.key=key;this.width=width;this.height=height;this.changed=changed;this.op=operation;priority=priorities.getOrDefault(url,20);}
        @Override public int compareTo(Job other){int p=Integer.compare(priority,other.priority);return p==0?Long.compare(order,other.order):p;}
        @Override public void run(){
            long started=SystemClock.elapsedRealtime();try{op.check();byte[] bytes=files.read(url,op);op.check();int targetWidth=width,targetHeight=height;
                if(targetWidth>0){BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||((long)bounds.outWidth*bounds.outHeight)>60000000)throw new java.io.IOException("Unsupported artwork dimensions");
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(bounds.outWidth/(options.inSampleSize*2)>=targetWidth&&bounds.outHeight/(options.inSampleSize*2)>=targetHeight)options.inSampleSize*=2;
                    Bitmap decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(decoded==null)throw new java.io.IOException("Artwork decode failed");synchronized(Artwork.this){op.check();if(!closed&&op==operation)cache.put(key,decoded);}
                    api.log.event("artwork_ready","artwork_decode","success",op,Diagnostics.object("queue_wait_ms",started-queued,"duration_ms",SystemClock.elapsedRealtime()-started,"priority",priority,"width",decoded.getWidth(),"height",decoded.getHeight(),"source_width",bounds.outWidth,"source_height",bounds.outHeight,"original_url_retained",true));
                }
            }catch(Exception error){synchronized(Artwork.this){if(!op.cancelled.get())failed.put(key,SystemClock.elapsedRealtime());}api.log.event("artwork_decode","artwork",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(url),"exception",Diagnostics.exception(error)));}
            finally{synchronized(Artwork.this){pending.remove(key,this);}Runnable callback=changed;if(callback!=null)main.post(callback);}
        }
    }
    Artwork(Context context,PrimeApi api){
        this.api=api;ActivityManager manager=context.getSystemService(ActivityManager.class);boolean low=manager!=null&&manager.isLowRamDevice();int threads=low?1:3;queueLimit=low?16:64;
        cache=bitmaps((low?16:32)*1024*1024);displayed=bitmaps((low?16:32)*1024*1024);files=new ArtworkFiles(context.getCacheDir(),api,low);
        workers=new ThreadPoolExecutor(threads,threads,0,TimeUnit.MILLISECONDS,new PriorityBlockingQueue<>());
        api.log.event("artwork_budget","artwork_setup","success",operation,Diagnostics.object("android_low_ram",low,"workers",threads,"pending_limit",queueLimit,"memory_cache_bytes",cache.maxSize(),"display_cache_bytes",displayed.maxSize(),"quality_cap_added",false));
    }
    private static LruCache<String,Bitmap> bitmaps(int bytes){return new LruCache<>(bytes){@Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}};}
    Bitmap get(String url,Runnable changed){return get("",url,1920,1080,changed);}
    synchronized Bitmap get(String owner,String url,int width,int height,Runnable changed){
        if(url==null||url.isEmpty())return owner.isEmpty()?null:displayed.get(owner);String key=url+"\n"+width+"x"+height;Bitmap bitmap=cache.get(key);
        if(bitmap!=null){if(!owner.isEmpty())displayed.put(owner,bitmap);return bitmap;}
        queue(url,key,Math.max(1,width),Math.max(1,height),changed);return owner.isEmpty()?null:displayed.get(owner);
    }
    synchronized void prefetch(Collection<String> originals){for(String url:originals)queue(url,url+"\nencoded",0,0,null);}
    synchronized void visible(List<ProviderDocuments.Title> rows,int selected,String layout,Runnable changed){
        priorities.clear();if(closed||rows.isEmpty())return;int first=layout.equals("genres")?Math.max(0,selected-1):Math.max(0,Math.min(selected-2,rows.size()-5));int count=layout.equals("genres")?3:5;
        for(int i=first;i<Math.min(rows.size(),first+count);i++)priorities.put(rows.get(i).image(),i-first);
        ProviderDocuments.Title focused=rows.get(Math.max(0,Math.min(selected,rows.size()-1)));priorities.putIfAbsent(focused.hero(),4);
        List<Job> queued=new ArrayList<>();for(Runnable task:workers.getQueue())if(task instanceof Artwork.Job job)queued.add(job);for(Job job:queued)if(workers.remove(job)){job.priority=priorities.getOrDefault(job.url,20);workers.execute(job);}
        for(int i=first;i<Math.min(rows.size(),first+count);i++){ProviderDocuments.Title row=rows.get(i);get("",row.image(),layout.equals("genres")?1920:420,layout.equals("genres")?1080:240,changed);}
        if(!layout.equals("genres")&&!layout.equals("services"))get("",focused.hero().isEmpty()?focused.image():focused.hero(),1280,720,changed);
    }
    private void queue(String url,String key,int width,int height,Runnable changed){
        if(closed||!PrimeApi.imageUrl(url))return;Long failure=failed.get(key);if(failure!=null&&SystemClock.elapsedRealtime()-failure<30000)return;
        Job prior=pending.get(key);if(prior!=null){if(changed!=null)prior.changed=changed;return;}
        if(pending.size()>=queueLimit){Job victim=null;for(Runnable task:workers.getQueue())if(task instanceof Artwork.Job candidate&&(victim==null||candidate.priority>victim.priority))victim=candidate;int requested=priorities.getOrDefault(url,20);if(victim==null||victim.priority<=requested||!workers.remove(victim))return;pending.remove(victim.key,victim);}
        Job job=new Job(url,key,width,height,changed);pending.put(key,job);workers.execute(job);
    }
    private synchronized void cancel(boolean erase){operation.cancel();workers.getQueue().clear();pending.clear();priorities.clear();cache.evictAll();displayed.evictAll();failed.clear();if(erase)files.clear();operation.finish(api.log,"cancelled",Diagnostics.object("account_cache_erased",erase));operation=new Diagnostics.Operation("artwork");}
    void clear(){cancel(true);}
    void close(){synchronized(this){closed=true;}cancel(false);operation.cancel();workers.shutdownNow();}
}
