package com.smoothprime.privateapp;

import android.os.*;
import android.widget.FrameLayout;
import java.util.concurrent.*;

/** One cancellable, delayed request for the currently highlighted title. */
final class HeroPreview {
    private static final long DWELL_MS=1200,STARTUP_TIMEOUT_MS=40000;
    private final PrimeApi api;
    private final PrimeView scene;
    private final FrameLayout root;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Diagnostics.Operation operation;
    private ProviderDocuments.Title selected;
    private Future<?> request;
    private Runnable pending,timeout;
    private PreviewPlayer player;
    private boolean closed;
    HeroPreview(PrimeApi api,PrimeView scene,FrameLayout root){this.api=api;this.scene=scene;this.root=root;}
    void focus(ProviderDocuments.Title title){
        if(closed)return;
        if(title!=null&&selected!=null&&title.id().equals(selected.id())&&title.detail().equals(selected.detail()))return;
        stop("selection_changed");
        if(title==null||!PrimeApi.website(title.detail())||java.util.Arrays.asList("genre","service","season").contains(MenuDocuments.kind(title.type())))return;
        selected=title;Diagnostics.Operation op=new Diagnostics.Operation("hero_preview");operation=op;
        api.log.event("preview_scheduled","preview_dwell","started",op,Diagnostics.object("dwell_ms",DWELL_MS,"artwork_visible",true));
        pending=()->{
            if(!current(op))return;pending=null;
            timeout=()->finish(op,"failure","startup_timeout",null);main.postDelayed(timeout,STARTUP_TIMEOUT_MS);
            request=worker.submit(()->{
                PrimeApi.Playback clip=null;
                try{
                    op.check();clip=api.preview(title,op);op.check();PrimeApi.Playback ready=clip;
                    main.post(()->{
                        if(!current(op)){if(ready!=null)ready.session().close();return;}
                        if(ready==null){finish(op,"unavailable","no_declared_preview",null);return;}
                        try{
                            player=new PreviewPlayer(root.getContext(),api,ready,op,root,new PreviewPlayer.Callback(){
                                @Override public void firstFrame(){if(current(op)){main.removeCallbacks(timeout);timeout=null;scene.previewVisible(true);}}
                                @Override public void finished(){finish(op,"success","clip_ended",null);}
                                @Override public void failed(Throwable error){finish(op,"failure","player_error",error);}
                            });player.start();
                        }catch(Exception e){ready.session().close();finish(op,"failure","player_prepare",e);}
                    });
                }catch(Exception error){if(clip!=null)clip.session().close();main.post(()->{if(current(op))finish(op,op.cancelled.get()?"cancelled":"failure","metadata_or_resources",error);});}
            });
        };main.postDelayed(pending,DWELL_MS);
    }
    private boolean current(Diagnostics.Operation op){return !closed&&operation==op&&!op.cancelled.get();}
    private void finish(Diagnostics.Operation op,String outcome,String reason,Throwable error){
        if(operation!=op)return;
        scene.previewVisible(false);if(pending!=null)main.removeCallbacks(pending);if(timeout!=null)main.removeCallbacks(timeout);pending=null;timeout=null;
        if(error!=null)api.log.event("preview_error","hero_preview",outcome,op,Diagnostics.object("reason",reason,"exception",Diagnostics.exception(error),"artwork_restored",true));
        op.cancel();if(request!=null)request.cancel(true);request=null;
        if(player!=null){player.close();player=null;}
        operation=null;op.finish(api.log,outcome,Diagnostics.object("reason",reason,"duration_ms",SystemClock.elapsedRealtime()-op.started,"artwork_visible",true,"feature_started",false,"resume_written",false));
    }
    void stop(String reason){if(operation!=null)finish(operation,"cancelled",reason,null);else scene.previewVisible(false);selected=null;}
    void close(){stop("activity_destroyed");closed=true;worker.shutdownNow();}
}
