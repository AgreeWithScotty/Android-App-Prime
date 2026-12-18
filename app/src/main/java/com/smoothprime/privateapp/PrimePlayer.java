package com.smoothprime.privateapp;

import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.OptIn;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.drm.*;
import androidx.media3.exoplayer.source.*;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.session.MediaSession;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.IOException;
import java.util.*;

@OptIn(markerClass=UnstableApi.class)
final class PrimePlayer {
    private static final int SEEK_MS=15000;
    private static final float CONTROL_SAFE_FRACTION=.05f;
    interface Callback {void failed(Throwable error);void ended();void stopped();default void firstFrame(){}}
    private final Context context;
    private final PrimeApi api;
    private final Diagnostics log;
    private final Diagnostics.Operation op;
    private final Callback callback;
    private final ResumeStore resumes;
    private final Handler main=new Handler(Looper.getMainLooper());
    ExoPlayer player;
    PlayerView view;
    private int revealKey=KeyEvent.KEYCODE_UNKNOWN;
    private boolean closed,firstFrame,keysLoaded;
    private boolean resumeValidated,completed,completionStored;
    private long resumePositionMs,lastCheckpointMs=-1;
    private PrimeApi.Playback playbackSession;
    private PlaybackProgress cloudProgress;
    private MediaSession mediaSession;
    private long started=SystemClock.elapsedRealtime();
    private final Runnable sample=new Runnable(){@Override public void run(){
        if(closed||player==null)return;
        checkpoint("periodic",false);
        Format video=player.getVideoFormat();
        log.event("playback_sample","rendered_playback","observed",op,Diagnostics.object("position_ms",player.getCurrentPosition(),"buffered_ms",player.getBufferedPosition(),"is_playing",player.isPlaying(),"first_frame",firstFrame,"keys_loaded",keysLoaded,
            "width",video==null?0:video.width,"height",video==null?0:video.height,"video_decoder_counters",player.getVideoDecoderCounters()==null?0:player.getVideoDecoderCounters().renderedOutputBufferCount));
        main.postDelayed(this,10000);
    }};
    PrimePlayer(Context context,PrimeApi api,Diagnostics.Operation op,Callback callback){this.context=context;this.api=api;this.log=api.log;this.op=op;this.callback=callback;this.resumes=new ResumeStore(context,log);}
    void open(PrimeApi.Playback selected,ViewGroup root){
        ResumeStore.Bookmark bookmark=resumes.load(selected.title(),op);open(selected,root,bookmark==null?0:bookmark.positionMs());
    }
    void open(PrimeApi.Playback selected,ViewGroup root,long startPositionMs){
        if(startPositionMs<0)throw new IllegalArgumentException("Invalid playback start position");
        playbackSession=selected;resumePositionMs=startPositionMs;
        cloudProgress=new PlaybackProgress(context,api,selected.session().progressContext(),op,error->{if(!closed)callback.failed(error);},api.catalogProgressChanged);
        MediaDrmCallback license=new MediaDrmCallback(){
            @Override public MediaDrmCallback.Response executeProvisionRequest(UUID uuid,ExoMediaDrm.ProvisionRequest request)throws MediaDrmCallbackException{
                // Provision only through the exact default URL declared by Android's installed Widevine CDM.
                String url=request.getDefaultUrl();
                if(!PrimeApi.validHttps(url))throw drmFailure(url,new IOException("The installed CDM returned an untrusted provisioning URL"));
                String address=url+(url.contains("?")?"&":"?")+"signedRequest="+android.net.Uri.encode(new String(request.getData(),java.nio.charset.StandardCharsets.UTF_8));
                DefaultHttpDataSource http=new DefaultHttpDataSource.Factory().setConnectTimeoutMs(15000).setReadTimeoutMs(20000).setAllowCrossProtocolRedirects(false).createDataSource();
                DataSpec spec=new DataSpec.Builder().setUri(address).setHttpMethod(DataSpec.HTTP_METHOD_POST).build();
                long before=SystemClock.elapsedRealtime();
                try{op.check();http.open(spec);byte[] data=read(http,2*1024*1024);log.event("drm_provision","drm_provision","success",op,Diagnostics.object("http_status",http.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-before,"response_bytes",data.length,"route",Diagnostics.route(url)));return new MediaDrmCallback.Response(data);}
                catch(Exception e){log.event("drm_provision","drm_provision","failure",op,Diagnostics.object("http_status",http.getResponseCode(),"route",Diagnostics.route(url),"exception",Diagnostics.exception(e)));throw drmFailure(url,e);}
                finally{try{http.close();}catch(IOException e){log.event("provision_close","drm_provision","failure",op,Diagnostics.exception(e));}}
            }
            @Override public MediaDrmCallback.Response executeKeyRequest(UUID uuid,ExoMediaDrm.KeyRequest request)throws MediaDrmCallbackException{
                try{op.check();return new MediaDrmCallback.Response(api.license(selected,request.getData(),op));}catch(Exception e){throw drmFailure(selected.manifest(),e);}
            }
        };
        DefaultDrmSessionManager drm=new DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID,FrameworkMediaDrm.DEFAULT_PROVIDER).setMultiSession(false).build(license);
        DefaultMediaSourceFactory media=new DefaultMediaSourceFactory(new DefaultDataSource.Factory(context,new LoggingSourceFactory()))
            .setDrmSessionManagerProvider(item->drm);
        player=new ExoPlayer.Builder(context).setMediaSourceFactory(media).setHandleAudioBecomingNoisy(true).setSeekBackIncrementMs(SEEK_MS).setSeekForwardIncrementMs(SEEK_MS).build();
        player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS);
        PendingIntent returnToApp=PendingIntent.getActivity(context,0,new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        mediaSession=new MediaSession.Builder(context,player).setId("smooth-prime-playback").setSessionActivity(returnToApp).setCallback(new MediaSession.Callback(){
            @Override public ListenableFuture<MediaSession.ConnectionResult> onConnectAsync(MediaSession session,MediaSession.ControllerInfo controller){
                MediaSession.ConnectionResult.AcceptedResultBuilder result=new MediaSession.ConnectionResult.AcceptedResultBuilder(session,controller);
                if(controller.isTrusted())result.setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().remove(Player.COMMAND_SET_MEDIA_ITEM).remove(Player.COMMAND_CHANGE_MEDIA_ITEMS).build());
                log.event("playback_session_connection","playback_session","success",op,Diagnostics.object("trusted",controller.isTrusted(),"external_media_replacement",false,"default_read_only_for_untrusted",true));
                return Futures.immediateFuture(result.build());
            }
            @Override public void onPlayerInteractionFinished(MediaSession session,MediaSession.ControllerInfo controller,Player.Commands commands){
                if(commands.contains(Player.COMMAND_STOP))main.post(()->requestStop("media_session"));
            }
        }).build();
        view=createVideoView(context);view.setPlayer(player);view.setUseController(true);view.setShowSubtitleButton(true);
        view.setFocusable(true);view.setFocusableInTouchMode(true);view.setControllerAutoShow(true);view.setControllerShowTimeoutMs(5000);view.setControllerHideDuringAds(false);
        view.setShowPreviousButton(false);view.setShowNextButton(false);
        configureControls();
        root.addView(view,new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));view.requestFocus();
        view.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->logLayout("viewport_layout",root));
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
        player.addAnalyticsListener(new AnalyticsListener(){
            @Override public void onDrmKeysLoaded(EventTime eventTime){keysLoaded=true;log.event("drm_keys_loaded","drm_session","success",op,Diagnostics.object());}
            @Override public void onDrmSessionManagerError(EventTime time,Exception e){log.event("drm_session_error","drm_session","failure",op,Diagnostics.exception(e));}
            @Override public void onRenderedFirstFrame(EventTime eventTime,Object output,long renderTimeMs){
                if(!firstFrame&&resumePositionMs>0)log.event("resume_applied","playback_resume","success",op,Diagnostics.object("requested_position_ms",resumePositionMs,"content_position_ms",player.getContentPosition()));
                if(!firstFrame&&!closed&&view!=null)view.showController();
                firstFrame=true;log.event("first_video_frame","rendered_playback","success",op,Diagnostics.object("startup_ms",SystemClock.elapsedRealtime()-started,"position_ms",player==null?0:player.getCurrentPosition(),"keys_loaded",keysLoaded));
                logLayout("first_frame",root);
                updateScreen("first_frame");
                checkpoint("first_frame",false);callback.firstFrame();
            }
            @Override public void onLoadError(EventTime time,LoadEventInfo info,MediaLoadData data,IOException error,boolean canceled){
                Integer status=error instanceof HttpDataSource.InvalidResponseCodeException h?h.responseCode:null;
                log.event("media_load_error","media_transport",canceled?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(info.uri.toString()),"duration_ms",info.loadDurationMs,"bytes",info.bytesLoaded,"http_status",status,"data_type",data.dataType,"exception",Diagnostics.exception(error)));
            }
            @Override public void onVideoDecoderInitialized(EventTime time,String decoderName,long initializedTimestampMs,long initializationDurationMs){log.event("video_decoder","decoder","success",op,Diagnostics.object("decoder",decoderName,"duration_ms",initializationDurationMs));}
            @Override public void onDroppedVideoFrames(EventTime time,int droppedFrames,long elapsedMs){log.event("dropped_frames","rendered_playback","observed",op,Diagnostics.object("dropped_frames",droppedFrames,"duration_ms",elapsedMs));}
        });
        player.addListener(new Player.Listener(){
            @Override public void onEvents(Player value,Player.Events events){if(!closed&&events.containsAny(Player.EVENT_IS_PLAYING_CHANGED,Player.EVENT_PLAYBACK_STATE_CHANGED,Player.EVENT_PLAY_WHEN_READY_CHANGED,Player.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED,Player.EVENT_TRACKS_CHANGED))updateScreen("player_events");}
            @Override public void onPlaybackSuppressionReasonChanged(int reason){if(!closed){log.event("playback_suppression","playback_audio","observed",op,Diagnostics.object("reason",reason,"position_ms",player.getContentPosition(),"elapsed_ms",SystemClock.elapsedRealtime()-started));checkpoint(reason==Player.PLAYBACK_SUPPRESSION_REASON_NONE?"audio_focus_restored":"audio_focus_suppressed",true);}}
            @Override public void onTracksChanged(Tracks tracks){if(!closed){org.json.JSONArray selected=new org.json.JSONArray();int count=0;for(Tracks.Group group:tracks.getGroups()){count+=group.length;for(int i=0;i<group.length;i++)if(group.isTrackSelected(i)){Format f=group.getTrackFormat(i);selected.put(Diagnostics.object("type",group.getType(),"supported",group.isTrackSupported(i),"mime_type",f.sampleMimeType,"language",f.language,"width",f.width,"height",f.height,"channels",f.channelCount,"sample_rate",f.sampleRate));}}log.event("playback_tracks","playback_tracks","observed",op,Diagnostics.object("group_count",tracks.getGroups().size(),"track_count",count,"selected",selected));}}
            @Override public void onVideoSizeChanged(VideoSize size){if(!closed&&view!=null)view.post(()->logLayout("video_size_changed",root));}
            @Override public void onPlayerError(PlaybackException error){if(closed)return;log.event("player_error","playback","failure",op,Diagnostics.object("error_code",error.getErrorCodeName(),"exception",Diagnostics.exception(error)));callback.failed(error);}
            @Override public void onPlaybackStateChanged(int state){if(closed)return;log.event("player_state","playback","observed",op,Diagnostics.object("state",state));validateResume();if(state==Player.STATE_ENDED&&player.getPlaybackState()==Player.STATE_ENDED){completed=true;checkpoint("completed",true);callback.ended();}}
            @Override public void onTimelineChanged(Timeline timeline,int reason){if(!closed)validateResume();}
            @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason){if(!closed&&reason==Player.DISCONTINUITY_REASON_SEEK)checkpoint("seek",false);}
            @Override public void onPlayWhenReadyChanged(boolean ready,int reason){if(!closed){log.event("player_play_when_ready","playback_controls","observed",op,Diagnostics.object("play_when_ready",ready,"reason",reason));if(!ready)checkpoint("pause",true);else if(firstFrame)checkpoint("play",false);}}
        });
        List<MediaItem.SubtitleConfiguration> subtitles=new ArrayList<>();
        for(PrimeApi.Subtitle sub:selected.subtitles())subtitles.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url()))
            .setMimeType(MimeTypes.APPLICATION_TTML).setLanguage(sub.language()).setSelectionFlags(sub.forced()?C.SELECTION_FLAG_FORCED:0).build());
        MediaItem item=new MediaItem.Builder().setUri(selected.manifest()).setMimeType(MimeTypes.APPLICATION_MPD)
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(selected.title().name()).build())
            .setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).build())
            .setSubtitleConfigurations(subtitles).build();
        if(resumePositionMs>0)player.setMediaItem(item,resumePositionMs);else player.setMediaItem(item);
        player.prepare();player.play();main.postDelayed(sample,10000);
        view.showController();
        log.event("player_prepared","playback","started",op,Diagnostics.object("drm_scheme","Widevine","requested_quality",selected.quality(),"security_level",selected.securityLevel(),"resume_position_ms",resumePositionMs));
    }
    static PlayerView createVideoView(Context context){
        PlayerView result=new PlayerView(context);
        // FIT resizes the inner content frame. Its shutter cannot cover the outer
        // letterbox/pillarbox area, so the full-screen parent must also be opaque.
        result.setBackgroundColor(Color.BLACK);
        result.setShutterBackgroundColor(Color.BLACK);
        result.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        result.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        insetTvControls(result);
        return result;
    }
    private static void insetTvControls(PlayerView owner){
        View bar=owner.findViewById(androidx.media3.ui.R.id.exo_bottom_bar),timeline=owner.findViewById(androidx.media3.ui.R.id.exo_progress);
        int height=bar.getLayoutParams().height,left=bar.getPaddingLeft(),top=bar.getPaddingTop(),right=bar.getPaddingRight(),bottom=bar.getPaddingBottom();
        ViewGroup.MarginLayoutParams original=(ViewGroup.MarginLayoutParams)timeline.getLayoutParams();int start=original.leftMargin,end=original.rightMargin,below=original.bottomMargin;
        owner.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int x=(int)Math.ceil(owner.getWidth()*CONTROL_SAFE_FRACTION),y=(int)Math.ceil(owner.getHeight()*CONTROL_SAFE_FRACTION);
            if(bar.getPaddingLeft()!=left+x||bar.getPaddingRight()!=right+x||bar.getPaddingBottom()!=bottom+y){bar.setPadding(left+x,top,right+x,bottom+y);ViewGroup.LayoutParams size=bar.getLayoutParams();size.height=height+y;bar.setLayoutParams(size);}
            ViewGroup.MarginLayoutParams line=(ViewGroup.MarginLayoutParams)timeline.getLayoutParams();if(line.leftMargin!=start+x||line.rightMargin!=end+x||line.bottomMargin!=below+y){line.leftMargin=start+x;line.rightMargin=end+x;line.bottomMargin=below+y;timeline.setLayoutParams(line);}
        });
    }
    private void updateScreen(String trigger){
        if(closed||view==null||player==null)return;
        boolean keep=firstFrame&&player.isPlaying()&&player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO);
        if(view.getKeepScreenOn()==keep)return;
        view.setKeepScreenOn(keep);
        log.event("playback_screen_on","playback_power","success",op,Diagnostics.object("trigger",trigger,"keep_screen_on",keep,"is_playing",player.isPlaying(),"state",player.getPlaybackState(),"suppression_reason",player.getPlaybackSuppressionReason(),"first_frame",firstFrame,"elapsed_ms",SystemClock.elapsedRealtime()-started));
    }
    private void logLayout(String trigger,ViewGroup root){
        if(closed||view==null||player==null)return;
        VideoSize size=player.getVideoSize();View surface=view.getVideoSurfaceView();View bar=view.findViewById(androidx.media3.ui.R.id.exo_bottom_bar);
        boolean covered=view.getLeft()==0&&view.getTop()==0&&view.getWidth()==root.getWidth()&&view.getHeight()==root.getHeight()&&view.isOpaque();
        log.event("playback_viewport","playback_layout",covered?"success":"failure",op,Diagnostics.object("trigger",trigger,"elapsed_ms",SystemClock.elapsedRealtime()-started,"viewport_width",view.getWidth(),"viewport_height",view.getHeight(),"root_width",root.getWidth(),"root_height",root.getHeight(),"opaque",view.isOpaque(),"resize_mode",view.getResizeMode(),"covers_catalog",covered,"video_width",size.width,"video_height",size.height,"pixel_ratio",size.pixelWidthHeightRatio,"surface_width",surface==null?0:surface.getWidth(),"surface_height",surface==null?0:surface.getHeight(),"controls_safe_fraction",CONTROL_SAFE_FRACTION,"controls_horizontal_padding",bar.getPaddingLeft(),"controls_bottom_padding",bar.getPaddingBottom()));
    }
    private void validateResume(){
        if(player==null||resumeValidated||resumePositionMs<=0)return;
        long duration=player.getContentDuration();if(duration<=0)return;resumeValidated=true;
        if(player.isCurrentMediaItemLive()||resumePositionMs>=duration){
            resumes.clear(playbackSession.title(),"outside_current_timeline",true,op);resumePositionMs=0;
            if(player.isCurrentMediaItemLive())player.seekToDefaultPosition();else player.seekTo(0);
            log.event("resume_reset","playback_resume","success",op,Diagnostics.object("reason","outside_current_timeline","content_duration_ms",duration));
        }
    }
    private void checkpoint(String trigger,boolean durable){
        if(closed||player==null||playbackSession==null)return;
        if(completed){if(!completionStored)completionStored=resumes.clear(playbackSession.title(),"completed",true,op);if(firstFrame&&cloudProgress!=null){long duration=player.getContentDuration();if(duration>0)cloudProgress.offer(duration,duration,false,true,true,"completed");}return;}
        if(!firstFrame||player.isPlayingAd()||player.isCurrentMediaItemLive()||!player.isCurrentMediaItemSeekable())return;
        long duration=player.getContentDuration(),position=Math.max(0,player.getContentPosition());
        if(duration<=0||position>=duration)return;
        if(cloudProgress!=null)cloudProgress.offer(position,duration,!player.getPlayWhenReady()||player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE,trigger.equals("close"),false,trigger);
        if(trigger.equals("first_frame")||trigger.equals("play"))return;
        if("periodic".equals(trigger)&&(!player.getPlayWhenReady()||position==lastCheckpointMs))return;
        if(resumes.save(playbackSession.title(),position,duration,trigger,durable,op))lastCheckpointMs=position;
    }
    private void configureControls(){
        View progress=view.findViewById(androidx.media3.ui.R.id.exo_progress);
        if(progress instanceof DefaultTimeBar timeBar)timeBar.setKeyTimeIncrement(SEEK_MS);
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->{
            if(!closed)log.event("playback_controls_visibility","playback_controls","observed",op,Diagnostics.object("visible",visibility==View.VISIBLE));
        });
        log.event("playback_controls_configured","playback_controls","success",op,Diagnostics.object("on_screen_stop_button",false,"back_action","stop_and_return","seek_increment_ms",SEEK_MS,"buffering_indicator","when_playing","audio_focus_managed_by_media3",true,"pause_on_audio_disconnect",true));
    }
    void requestStop(String source){
        if(closed)return;
        control("stop",source,"requested");callback.stopped();
    }
    boolean dispatchKeyEvent(KeyEvent event){
        if(closed||view==null||player==null)return false;
        int key=event.getKeyCode();boolean down=event.getAction()==KeyEvent.ACTION_DOWN;
        if(key==KeyEvent.KEYCODE_MEDIA_STOP){if(down&&event.getRepeatCount()==0)requestStop("media_stop_key");return true;}
        if(key==KeyEvent.KEYCODE_MENU){if(down){view.showController();control("show","menu_key","success");}return true;}
        if(key==revealKey&&event.getAction()==KeyEvent.ACTION_UP){revealKey=KeyEvent.KEYCODE_UNKNOWN;return true;}
        if(key==revealKey&&down&&event.getRepeatCount()>0&&confirmKey(key))return true;
        boolean visible=view.isControllerFullyVisible();View focused=view.findFocus();
        boolean transport=!visible||focused==null||focused==view||focused.getId()==androidx.media3.ui.R.id.exo_progress||focused.getId()==androidx.media3.ui.R.id.exo_play_pause;
        if(down&&transport){
            if(confirmKey(key)){
                revealKey=key;
                if(event.getRepeatCount()==0){long began=SystemClock.elapsedRealtime(),before=player.getContentPosition();
                    if(player.getPlayWhenReady())player.pause();else player.play();
                    showTransportControls();remoteControl(event,"play_pause","success",before,began,visible,focused);
                }return true;
            }
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
                revealKey=key;boolean forward=key==KeyEvent.KEYCODE_DPAD_RIGHT;long began=SystemClock.elapsedRealtime(),before=player.getContentPosition();
                boolean available=player.isCommandAvailable(forward?Player.COMMAND_SEEK_FORWARD:Player.COMMAND_SEEK_BACK);
                if(available){if(forward)player.seekForward();else player.seekBack();}
                showTransportControls();remoteControl(event,forward?"seek_forward":"seek_back",available?"success":"unavailable",before,began,visible,focused);return true;
            }
        }
        if(down&&!visible&&(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){
            revealKey=key;showTransportControls();control("show","dpad","success");return true;
        }
        if(view.dispatchMediaKeyEvent(event)){view.showController();if(down)control("media_key",KeyEvent.keyCodeToString(key),"handled");return true;}
        return view.dispatchKeyEvent(event);
    }
    private static boolean confirmKey(int key){return key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_BUTTON_A;}
    private void showTransportControls(){view.showController();View playPause=view.findViewById(androidx.media3.ui.R.id.exo_play_pause);if(playPause!=null)playPause.requestFocus();}
    private void remoteControl(KeyEvent event,String action,String outcome,long before,long began,boolean visible,View focused){
        String focus=focused==null||focused==view?"video":focused.getId()==androidx.media3.ui.R.id.exo_progress?"timeline":"play_pause";
        log.event("playback_remote_button","playback_controls",outcome,op,Diagnostics.object("attempt_id",UUID.randomUUID().toString(),"key",KeyEvent.keyCodeToString(event.getKeyCode()),"repeat_count",event.getRepeatCount(),"action",action,"seek_increment_ms",SEEK_MS,"position_before_ms",before,"position_after_ms",player.getContentPosition(),"play_when_ready",player.getPlayWhenReady(),"controls_visible_before",visible,"focus_before",focus,"duration_ms",SystemClock.elapsedRealtime()-began));
    }
    private void control(String action,String source,String outcome){log.event("playback_control","playback_controls",outcome,op,Diagnostics.object("action",action,"source",source,"position_ms",player==null?0:player.getCurrentPosition(),"play_when_ready",player!=null&&player.getPlayWhenReady()));}
    private static MediaDrmCallbackException drmFailure(String address,Exception error){
        Uri uri=Uri.parse(PrimeApi.validHttps(address)?address:"https://invalid.local/");DataSpec spec=new DataSpec(uri);
        return new MediaDrmCallbackException(spec,uri,Collections.emptyMap(),0,error);
    }
    private byte[] read(DataSource source,int limit)throws IOException{try(var out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[16384];int n;while((n=source.read(b,0,b.length))!=-1){op.check();if(out.size()+n>limit)throw new IOException("DRM provision response too large");out.write(b,0,n);}return out.toByteArray();}}
    void close(String outcome){
        if(closed)return;checkpoint("close",true);if(cloudProgress!=null)cloudProgress.closeWithoutFrame();closed=true;main.post(api.catalogProgressChanged);main.removeCallbacks(sample);long begin=SystemClock.elapsedRealtime();
        long position=player==null?0:Math.max(0,player.getCurrentPosition());int frames=player==null||player.getVideoDecoderCounters()==null?0:player.getVideoDecoderCounters().renderedOutputBufferCount;
        op.cancel();
        try{if(view!=null){view.setKeepScreenOn(false);view.setPlayer(null);if(view.getParent() instanceof ViewGroup group)group.removeView(view);}if(mediaSession!=null){mediaSession.release();mediaSession=null;}if(player!=null)player.release();}
        catch(Exception e){log.event("player_release","shutdown","failure",op,Diagnostics.exception(e));}
        finally{player=null;view=null;if(playbackSession!=null){playbackSession.session().close();playbackSession=null;}op.finish(log,outcome,Diagnostics.object("position_ms",position,"rendered_frames",frames,"first_frame",firstFrame,"keys_loaded",keysLoaded,"shutdown_ms",SystemClock.elapsedRealtime()-begin));}
    }
    private final class LoggingSourceFactory implements DataSource.Factory {
        @Override public DataSource createDataSource(){
            DefaultHttpDataSource delegate=new DefaultHttpDataSource.Factory().setUserAgent(api.userAgent).setConnectTimeoutMs(15000).setReadTimeoutMs(20000).setAllowCrossProtocolRedirects(false).createDataSource();
            return new DataSource(){String address="";long began,bytes;boolean opened;String attempt;
                @Override public long open(DataSpec spec)throws IOException{
                    op.check();address=spec.uri.toString();attempt=UUID.randomUUID().toString();began=SystemClock.elapsedRealtime();bytes=0;
                    if(!PrimeApi.validHttps(address))throw new IOException("Cleartext or untrusted media destination");
                    try{long length=delegate.open(spec);opened=true;
                        log.event("media_http_open","media_transport","success",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"final_route",delegate.getUri()==null?null:Diagnostics.route(delegate.getUri().toString()),"http_status",delegate.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"range_start",spec.position));return length;}
                    catch(IOException e){log.event("media_http_open","media_transport",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"http_status",e instanceof HttpDataSource.InvalidResponseCodeException h?h.responseCode:delegate.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"exception",Diagnostics.exception(e)));throw e;}
                }
                @Override public int read(byte[] buffer,int offset,int length)throws IOException{op.check();int n=delegate.read(buffer,offset,length);if(n>0)bytes+=n;return n;}
                @Override public Uri getUri(){return delegate.getUri();}
                @Override public Map<String,List<String>> getResponseHeaders(){return delegate.getResponseHeaders();}
                @Override public void addTransferListener(TransferListener listener){delegate.addTransferListener(listener);}
                @Override public void close()throws IOException{try{delegate.close();}finally{if(opened)log.event("media_http_close","media_transport",op.cancelled.get()?"cancelled":"success",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"bytes",bytes,"duration_ms",SystemClock.elapsedRealtime()-began));opened=false;}}
            };
        }
    }
}
