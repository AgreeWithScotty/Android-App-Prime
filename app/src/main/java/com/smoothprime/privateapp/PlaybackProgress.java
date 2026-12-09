package com.smoothprime.privateapp;

import android.content.Context;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Serial in-memory PES reporting. Local playback/save never waits for its network. */
final class PlaybackProgress {
    private record Point(long position,long duration,boolean paused,boolean stop,boolean completed,String trigger,String observedAt) {}
    private final Diagnostics log;
    private final Diagnostics.Operation op=new Diagnostics.Operation("cloud_progress_session");
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context context;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(task,"SmoothPrime-cloud-progress");thread.setDaemon(true);return thread;});
    private ProgressTransport transport;
    private Point pending,last;
    private final Consumer<Throwable> providerDenied;
    private final Runnable settled;
    private boolean draining,stopping,finished,warned;
    private String token="";
    private long intervalMs=20000,nextAt;
    private long lastAcknowledgedPosition=-1;
    private int acknowledgedEvents;
    private boolean readbackConfirmed;
    PlaybackProgress(Context context,PrimeApi api,WebPlayback.ProgressContext binding,Diagnostics.Operation playback,Consumer<Throwable> providerDenied,Runnable settled){
        this.context=context.getApplicationContext();this.log=api.log;this.providerDenied=providerDenied;this.settled=settled;
        String scope;boolean eligible;
        synchronized(api.profiles){scope=ProfileService.resumeScope(context);
            eligible=binding!=null&&api.hasVerifiedAccount()&&!scope.isEmpty()&&scope.equals(binding.profileScope())&&api.cookiePresent(binding.origin());
            if(eligible){transport=new ProgressTransport(api,binding);if(!scope.equals(ProfileService.resumeScope(context))||!api.hasVerifiedAccount()){transport.clear();transport=null;eligible=false;}}
        }
        log.event("cloud_progress_binding","cloud_progress",eligible?"success":"cancelled",op,Diagnostics.object("playback_operation_id",playback.id,"verified_profile",!scope.isEmpty(),"feature_session",binding!=null,"eligible",eligible,"reason",eligible?"selected_profile_feature_session":"no_verified_profile_feature_session","credentials_persisted",false));
        if(!eligible)finish("cancelled","not_eligible");
    }
    synchronized void offer(long position,long duration,boolean paused,boolean stop,boolean completed,String trigger){
        if(finished||stopping)return;if(position<0||duration<=0||position>duration)return;
        long now=SystemClock.elapsedRealtime();last=new Point(position,duration,paused,stop,completed,trigger,Instant.now().toString());if(trigger.equals("periodic")&&now<nextAt)return;
        pending=last;if(stop)stopping=true;
        if(!draining){draining=true;worker.submit(this::drain);}
    }
    private void drain(){
        while(true){Point point;synchronized(this){point=pending;pending=null;if(point==null){draining=false;return;}}
            try{
                boolean starting=token.isEmpty();if(starting)start(point,false);
                if(point.stop()){
                    transport.send("StopSession",token,point.position(),"STOP",point.observedAt(),op);record(point,"STOP","success");readBack(point);finish("success","stop_acknowledged");return;
                }
                if(!starting||point.paused()){
                    try{update(point);}catch(ProgressTransport.Refused error){if(!error.codes.contains("pes.session_token.expired"))throw error;log.event("cloud_progress_token_renewal","cloud_progress","started",op,Diagnostics.object("server_error_codes",new org.json.JSONArray(error.codes)));token="";start(point,false);if(point.paused())update(point);}
                }
                synchronized(this){nextAt=SystemClock.elapsedRealtime()+intervalMs;}warned=false;
            }catch(Exception error){
                log.event("cloud_progress_checkpoint","cloud_progress","failure",op,Diagnostics.object("trigger",point.trigger(),"position_ms",point.position(),"content_duration_ms",point.duration(),"stop",point.stop(),"local_bookmark_retained",true,"server_error_codes",error instanceof ProgressTransport.Refused refused?new org.json.JSONArray(refused.codes):null,"exception",Diagnostics.exception(error)));
                if(error instanceof ProgressTransport.Refused refused&&(refused.codes.contains("pes.concurrency.limit_breached")||refused.codes.contains("envelope.refresh.error.vppa")||refused.codes.contains("pes.session_handoff.mismatch"))){
                    finish("failure","provider_denied_session");main.post(()->providerDenied.accept(error));return;
                }
                if(!warned){warned=true;main.post(()->Toast.makeText(context,"Couldn't save progress to Amazon. Playback can continue.",Toast.LENGTH_LONG).show());}
                synchronized(this){nextAt=SystemClock.elapsedRealtime()+intervalMs;}
                if(point.stop()){finish("failure","stop_not_confirmed");return;}
            }
        }
    }
    private void start(Point point,boolean refreshed)throws Exception{
        try{ProgressTransport.Ack ack=transport.send("StartSession","",point.position(),"START",point.observedAt(),op);token=ack.token();intervalMs=ack.intervalMs();record(point,"START","success");}
        catch(ProgressTransport.Refused error){if(refreshed||!error.codes.contains("pes.playback_envelope.expired"))throw error;transport.refreshEnvelope(op);start(point,true);}
    }
    private void update(Point point)throws Exception{String event=point.paused()?"PAUSE":"PLAY";ProgressTransport.Ack ack=transport.send("UpdateSession",token,point.position(),event,point.observedAt(),op);token=ack.token();intervalMs=ack.intervalMs();record(point,event,"success");}
    private void record(Point point,String event,String outcome){lastAcknowledgedPosition=point.position();acknowledgedEvents++;log.event("cloud_progress_checkpoint","cloud_progress",outcome,op,Diagnostics.object("event_type",event,"position_ms",point.position(),"content_duration_ms",point.duration(),"trigger",point.trigger(),"completed",point.completed(),"server_callback_interval_ms",intervalMs,"original_session_profile_binding",true,"current_profile_cookie_jar_used",false));}
    private void readBack(Point point){
        try{ResumeService.Cloud cloud=transport.readBack(op);boolean matched=point.completed()?cloud.status().equals("FeatureFinished"):Math.abs(cloud.positionMs()-point.position())<=3000;
            readbackConfirmed=matched;
            log.event("cloud_progress_readback","cloud_progress",matched?"success":"unconfirmed",op,Diagnostics.object("requested_position_ms",point.position(),"provider_position_ms",cloud.positionMs(),"provider_status",cloud.status(),"same_profile_cookie_binding",true,"stop_acknowledged",true,"readback_confirmed",matched));
        }catch(Exception error){log.event("cloud_progress_readback","cloud_progress","failure",op,Diagnostics.object("stop_acknowledged",true,"readback_confirmed",false,"exception",Diagnostics.exception(error)));}
    }
    private synchronized void finish(String outcome,String reason){if(finished)return;finished=true;pending=null;last=null;token="";if(transport!=null){transport.clear();transport=null;}worker.shutdown();op.finish(log,outcome,Diagnostics.object("reason",reason,"acknowledged_events",acknowledgedEvents,"last_acknowledged_position_ms",lastAcknowledgedPosition,"readback_confirmed",readbackConfirmed,"credentials_persisted",false));if(stopping)main.post(settled);}
    synchronized void closeWithoutFrame(){if(finished||stopping)return;if(last!=null){offer(last.position(),last.duration(),last.paused(),true,last.completed(),"close_last_content_position");return;}if(!draining)finish("cancelled","no_feature_frame");}
}
