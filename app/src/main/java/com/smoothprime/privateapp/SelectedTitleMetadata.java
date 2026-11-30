package com.smoothprime.privateapp;

import java.io.*;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import android.os.SystemClock;

/** A five-second, one-title handoff between logo lookup and browsing preview only. */
final class SelectedTitleMetadata {
    private record Entry(String address,long generation,long at,PrimeApi.Reply reply) {}
    private final PrimeApi api;
    private final Object lock=new Object();
    private final AtomicLong generation=new AtomicLong();
    private volatile Entry cached;
    SelectedTitleMetadata(PrimeApi api){this.api=api;}
    PrimeApi.Reply read(ProviderDocuments.Title title,Diagnostics.Operation op,String stage)throws Exception{
        if(!PrimeApi.website(title.detail())||!Objects.equals(ProviderDocuments.id(title.detail()),title.id()))throw new IOException("Selected metadata address does not match its title identity");
        long expected=generation.get();
        synchronized(lock){
            op.check();if(expected!=generation.get())throw new InterruptedIOException("Metadata context changed");
            Entry previous=cached;
            if(previous!=null&&previous.generation()==expected&&previous.address().equals(title.detail())&&SystemClock.elapsedRealtime()-previous.at()<5000){api.log.event("selected_metadata_shared",stage,"success",op,Diagnostics.object("age_ms",SystemClock.elapsedRealtime()-previous.at(),"same_selected_identity",true,"feature_playback_cache",false));return previous.reply();}
            PrimeApi.Reply reply=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),stage,op,8*1024*1024);
            op.check();if(expected!=generation.get())throw new InterruptedIOException("Metadata context changed");
            if(!Objects.equals(ProviderDocuments.id(reply.address()),title.id()))throw new IOException("Selected metadata redirected to a different title");
            cached=new Entry(title.detail(),expected,SystemClock.elapsedRealtime(),reply);return reply;
        }
    }
    // Clearing never waits for network I/O on the UI thread.
    void clear(){generation.incrementAndGet();cached=null;}
}
