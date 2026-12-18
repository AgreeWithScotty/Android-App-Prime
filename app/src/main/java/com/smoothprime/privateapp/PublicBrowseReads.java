package com.smoothprime.privateapp;

import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Exact public GET sharing. No personal responses, disk snapshots or saved tokens. */
final class PublicBrowseReads {
    interface Read {PrimeApi.Reply read(Diagnostics.Operation operation)throws Exception;}
    private static final long FRESH_MS=15*60*1000;
    private static final int MAX_BYTES=8*1024*1024;
    private static final class Entry {final Diagnostics.Operation op=new Diagnostics.Operation("public_catalog_read");final CompletableFuture<PrimeApi.Reply> future=new CompletableFuture<>();long at;PrimeApi.Reply reply;ProviderDocuments document;}
    private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>(16,.75f,true);
    private final Diagnostics log;
    PublicBrowseReads(Diagnostics log){this.log=log;}
    PrimeApi.Reply get(String address,Diagnostics.Operation caller,Read read)throws Exception{
        Entry entry;boolean owner=false;long began=SystemClock.elapsedRealtime();
        synchronized(this){entry=entries.get(address);if(entry!=null&&entry.future.isDone()&&(entry.future.isCompletedExceptionally()||began-entry.at>=FRESH_MS)){entries.remove(address);entry=null;}if(entry==null){entry=new Entry();entries.put(address,entry);owner=true;}}
        if(owner){try{PrimeApi.Reply value=read.read(entry.op);entry.op.check();synchronized(this){entry.reply=value;entry.at=SystemClock.elapsedRealtime();trim();}entry.future.complete(value);entry.op.finish(log,"success",Diagnostics.object("bytes",value.body().length,"route",Diagnostics.route(address)));}
            catch(Exception error){entry.future.completeExceptionally(error);entry.op.finish(log,entry.op.cancelled.get()?"cancelled":"failure",Diagnostics.exception(error));}}
        while(true){caller.check();try{PrimeApi.Reply value=entry.future.get(100,TimeUnit.MILLISECONDS);log.event("public_catalog_reuse","catalog_read", "success",caller,Diagnostics.object("owner",owner,"shared_or_cached",!owner,"age_ms",SystemClock.elapsedRealtime()-entry.at,"wait_ms",SystemClock.elapsedRealtime()-began,"route",Diagnostics.route(address)));return value;}catch(TimeoutException waiting){}catch(ExecutionException error){if(error.getCause() instanceof Exception cause)throw cause;throw new IOException("Shared public read failed",error.getCause());}}
    }
    ProviderDocuments parsed(PrimeApi.Reply reply)throws org.json.JSONException{
        Entry entry=null;synchronized(this){for(Entry e:entries.values())if(e.reply==reply){entry=e;break;}}
        if(entry==null)return new ProviderDocuments(reply.text());
        // Parsing may be expensive. Account cleanup never waits for the parser lock.
        synchronized(entry){if(entry.document==null)entry.document=new ProviderDocuments(reply.text());return entry.document;}
    }
    private void trim(){int bytes=0;for(Entry e:entries.values())if(e.reply!=null)bytes+=e.reply.body().length;Iterator<Entry> iterator=entries.values().iterator();while((bytes>MAX_BYTES||entries.size()>16)&&iterator.hasNext()){Entry e=iterator.next();if(e.reply!=null){bytes-=e.reply.body().length;iterator.remove();}}}
    synchronized void clear(){for(Entry e:entries.values())if(!e.future.isDone()){e.op.cancel();e.future.completeExceptionally(new InterruptedIOException("Public catalog context changed"));}entries.clear();}
}
