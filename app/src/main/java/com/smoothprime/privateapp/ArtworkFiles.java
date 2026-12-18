package com.smoothprime.privateapp;

import android.os.SystemClock;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

/** Bounded cache of unmodified CDN originals. No URL/account/catalog records on disk. */
final class ArtworkFiles {
    private static final class Lease {final ReentrantLock lock=new ReentrantLock();int users;}
    private static final Map<String,Lease> LEASES=new HashMap<>();
    private final File folder;private final PrimeApi api;private final long limit;
    ArtworkFiles(File cache,PrimeApi api,boolean constrained){folder=new File(cache,"artwork-originals");this.api=api;limit=(constrained?96L:192L)*1024*1024;}
    byte[] read(String url,Diagnostics.Operation op)throws Exception{
        StringBuilder name=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8)))name.append(String.format(Locale.ROOT,"%02x",b));File file=new File(folder,name+".img");String key=file.getAbsolutePath();Lease lease;synchronized(LEASES){lease=LEASES.computeIfAbsent(key,k->new Lease());lease.users++;}long began=SystemClock.elapsedRealtime();boolean locked=false;
        try{
            while(!(locked=lease.lock.tryLock(100,TimeUnit.MILLISECONDS)))op.check();
            op.check();if(file.isFile()&&file.length()>0&&file.length()<=16*1024*1024){byte[] bytes=java.nio.file.Files.readAllBytes(file.toPath());if(valid(bytes)){if(!file.setLastModified(System.currentTimeMillis()))api.log.event("artwork_cache_touch","artwork_cache","failure",op,Diagnostics.object());api.log.event("artwork_original_cache","artwork_cache","success",op,Diagnostics.object("cache_hit",true,"bytes",bytes.length,"lease_wait_ms",SystemClock.elapsedRealtime()-began));return bytes;}if(!file.delete())throw new IOException("Invalid cached artwork could not be removed");}
            byte[] bytes=api.image(url,op);op.check();if(!valid(bytes))throw new IOException("Invalid original artwork image");if(!folder.isDirectory()&&!folder.mkdirs()&&!folder.isDirectory())throw new IOException("Artwork cache directory unavailable");Path temporary=Files.createTempFile(folder.toPath(),"original-",".tmp");
            try{Files.write(temporary,bytes);synchronized(this){op.check();try{Files.move(temporary,file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(temporary,file.toPath(),StandardCopyOption.REPLACE_EXISTING);}trim();}}
            finally{Files.deleteIfExists(temporary);}
            api.log.event("artwork_original_cache","artwork_cache","success",op,Diagnostics.object("cache_hit",false,"bytes",bytes.length,"duration_ms",SystemClock.elapsedRealtime()-began,"original_bytes_unchanged",true));return bytes;
        }finally{if(locked)lease.lock.unlock();synchronized(LEASES){if(--lease.users==0)LEASES.remove(key,lease);}}
    }
    private static boolean valid(byte[] data){android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(data,0,data.length,bounds);return bounds.outWidth>0&&bounds.outHeight>0&&(long)bounds.outWidth*bounds.outHeight<=60000000;}
    private synchronized void trim(){File[] files=folder.listFiles((dir,name)->name.matches("[a-f0-9]{64}\\.img"));if(files==null)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified));long bytes=0;for(File file:files)bytes+=file.length();for(File file:files){if(bytes<=limit)break;long size=file.length();if(file.delete())bytes-=size;}}
    synchronized void clear(){File[] files=folder.listFiles((dir,name)->name.endsWith(".img")||name.endsWith(".tmp"));if(files!=null)for(File file:files)if(!file.delete()&&file.exists())api.log.event("artwork_cache_clear","account_cleanup","failure",null,Diagnostics.object("cache_file_delete_failed",true));}
}
