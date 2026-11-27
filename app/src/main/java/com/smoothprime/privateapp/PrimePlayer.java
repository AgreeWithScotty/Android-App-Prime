package com.smoothprime.privateapp;

import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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
import androidx.media3.session.MediaSession;
import java.io.IOException;
import java.util.*;

@OptIn(markerClass=UnstableApi.class)
final class PrimePlayer {
    interface Callback {void failed(Throwable error);void ended();default void firstFrame(){}}
    private final Context context;
    private final PrimeApi api;
    private final Diagnostics log;
    private final Diagnostics.Operation op;
    private final Callback callback;
    private final Handler main=new Handler(Looper.getMainLooper());
    ExoPlayer player;
    PlayerView view;
    private boolean closed,firstFrame,keysLoaded;
    private PrimeApi.Playback playbackSession;
    private MediaSession mediaSession;
    private long started=SystemClock.elapsedRealtime();
    private final Runnable sample=new Runnable(){@Override public void run(){
        if(closed||player==null)return;
        Format video=player.getVideoFormat();
        log.event("playback_sample","rendered_playback","observed",op,Diagnostics.object("position_ms",player.getCurrentPosition(),"buffered_ms",player.getBufferedPosition(),"is_playing",player.isPlaying(),"first_frame",firstFrame,"keys_loaded",keysLoaded,
            "width",video==null?0:video.width,"height",video==null?0:video.height,"video_decoder_counters",player.getVideoDecoderCounters()==null?0:player.getVideoDecoderCounters().renderedOutputBufferCount));
        main.postDelayed(this,10000);
    }};
    PrimePlayer(Context context,PrimeApi api,Diagnostics.Operation op,Callback callback){this.context=context;this.api=api;this.log=api.log;this.op=op;this.callback=callback;}
    void open(PrimeApi.Playback selected,ViewGroup root){
        playbackSession=selected;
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
        player=new ExoPlayer.Builder(context).setMediaSourceFactory(media).build();
        player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS);
        PendingIntent returnToApp=PendingIntent.getActivity(context,0,new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        mediaSession=new MediaSession.Builder(context,player).setId("smooth-prime-playback").setSessionActivity(returnToApp).build();
        view=new PlayerView(context);view.setPlayer(player);view.setUseController(true);view.setShowSubtitleButton(true);
        root.addView(view,new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));view.requestFocus();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
        player.addAnalyticsListener(new AnalyticsListener(){
            @Override public void onDrmKeysLoaded(EventTime eventTime){keysLoaded=true;log.event("drm_keys_loaded","drm_session","success",op,Diagnostics.object());}
            @Override public void onDrmSessionManagerError(EventTime time,Exception e){log.event("drm_session_error","drm_session","failure",op,Diagnostics.exception(e));}
            @Override public void onRenderedFirstFrame(EventTime eventTime,Object output,long renderTimeMs){
                firstFrame=true;log.event("first_video_frame","rendered_playback","success",op,Diagnostics.object("startup_ms",SystemClock.elapsedRealtime()-started,"position_ms",player==null?0:player.getCurrentPosition(),"keys_loaded",keysLoaded));
                callback.firstFrame();
            }
            @Override public void onLoadError(EventTime time,LoadEventInfo info,MediaLoadData data,IOException error,boolean canceled){
                Integer status=error instanceof HttpDataSource.InvalidResponseCodeException h?h.responseCode:null;
                log.event("media_load_error","media_transport",canceled?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(info.uri.toString()),"duration_ms",info.loadDurationMs,"bytes",info.bytesLoaded,"http_status",status,"data_type",data.dataType,"exception",Diagnostics.exception(error)));
            }
            @Override public void onVideoDecoderInitialized(EventTime time,String decoderName,long initializedTimestampMs,long initializationDurationMs){log.event("video_decoder","decoder","success",op,Diagnostics.object("decoder",decoderName,"duration_ms",initializationDurationMs));}
            @Override public void onDroppedVideoFrames(EventTime time,int droppedFrames,long elapsedMs){log.event("dropped_frames","rendered_playback","observed",op,Diagnostics.object("dropped_frames",droppedFrames,"duration_ms",elapsedMs));}
        });
        player.addListener(new Player.Listener(){
            @Override public void onPlayerError(PlaybackException error){if(closed)return;log.event("player_error","playback","failure",op,Diagnostics.object("error_code",error.getErrorCodeName(),"exception",Diagnostics.exception(error)));callback.failed(error);}
            @Override public void onPlaybackStateChanged(int state){if(closed)return;log.event("player_state","playback","observed",op,Diagnostics.object("state",state));if(state==Player.STATE_ENDED)callback.ended();}
        });
        List<MediaItem.SubtitleConfiguration> subtitles=new ArrayList<>();
        for(PrimeApi.Subtitle sub:selected.subtitles())subtitles.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url()))
            .setMimeType(MimeTypes.APPLICATION_TTML).setLanguage(sub.language()).setSelectionFlags(sub.forced()?C.SELECTION_FLAG_FORCED:0).build());
        MediaItem item=new MediaItem.Builder().setUri(selected.manifest()).setMimeType(MimeTypes.APPLICATION_MPD)
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(selected.title().name()).build())
            .setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).build())
            .setSubtitleConfigurations(subtitles).build();
        player.setMediaItem(item);player.prepare();player.play();main.postDelayed(sample,10000);
        log.event("player_prepared","playback","started",op,Diagnostics.object("drm_scheme","Widevine","requested_quality",selected.quality(),"security_level",selected.securityLevel()));
    }
    private static MediaDrmCallbackException drmFailure(String address,Exception error){
        Uri uri=Uri.parse(PrimeApi.validHttps(address)?address:"https://invalid.local/");DataSpec spec=new DataSpec(uri);
        return new MediaDrmCallbackException(spec,uri,Collections.emptyMap(),0,error);
    }
    private byte[] read(DataSource source,int limit)throws IOException{try(var out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[16384];int n;while((n=source.read(b,0,b.length))!=-1){op.check();if(out.size()+n>limit)throw new IOException("DRM provision response too large");out.write(b,0,n);}return out.toByteArray();}}
    void close(String outcome){
        if(closed)return;closed=true;main.removeCallbacks(sample);long begin=SystemClock.elapsedRealtime();
        long position=player==null?0:Math.max(0,player.getCurrentPosition());int frames=player==null||player.getVideoDecoderCounters()==null?0:player.getVideoDecoderCounters().renderedOutputBufferCount;
        op.cancel();
        try{if(view!=null){view.setPlayer(null);if(view.getParent() instanceof ViewGroup group)group.removeView(view);}if(mediaSession!=null){mediaSession.release();mediaSession=null;}if(player!=null)player.release();}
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
