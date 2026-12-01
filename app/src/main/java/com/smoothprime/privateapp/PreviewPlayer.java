package com.smoothprime.privateapp;

import android.content.Context;
import android.net.Uri;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import androidx.annotation.OptIn;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.drm.*;
import androidx.media3.exoplayer.source.*;
import java.io.*;
import java.util.*;

/** Hero video with sound: no controls, media session, or resume/history writes. */
@OptIn(markerClass=UnstableApi.class)
final class PreviewPlayer {
    interface Callback {void firstFrame();void finished();void failed(Throwable error);}
    private final PrimeApi api;
    private final Diagnostics log;
    private final Diagnostics.Operation op;
    private final PrimeApi.Playback selected;
    private final Callback callback;
    private final FrameLayout root;
    private final FrameLayout viewport;
    private final SurfaceView surface;
    private float videoAspect=16f/9;
    final ExoPlayer player;
    private boolean closed,rendered;
    private final View.OnLayoutChangeListener layout=(v,l,t,r,b,ol,ot,or,ob)->place();
    PreviewPlayer(Context context,PrimeApi api,PrimeApi.Playback selected,Diagnostics.Operation op,FrameLayout root,Callback callback){
        this.api=api;this.log=api.log;this.selected=selected;this.op=op;this.root=root;this.callback=callback;
        MediaDrmCallback license=new MediaDrmCallback(){
            @Override public Response executeProvisionRequest(UUID uuid,ExoMediaDrm.ProvisionRequest request)throws MediaDrmCallbackException{
                String url=request.getDefaultUrl();long began=SystemClock.elapsedRealtime();DefaultHttpDataSource http=null;
                try{
                    op.check();if(!PrimeApi.validHttps(url))throw new IOException("Untrusted CDM provisioning address");
                    String address=url+(url.contains("?")?"&":"?")+"signedRequest="+Uri.encode(new String(request.getData(),java.nio.charset.StandardCharsets.UTF_8));
                    http=new DefaultHttpDataSource.Factory().setConnectTimeoutMs(10000).setReadTimeoutMs(15000).setAllowCrossProtocolRedirects(false).createDataSource();
                    http.open(new DataSpec.Builder().setUri(address).setHttpMethod(DataSpec.HTTP_METHOD_POST).build());
                    ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[16384];int n;
                    while((n=http.read(buffer,0,buffer.length))!=-1){op.check();if(out.size()+n>2*1024*1024)throw new IOException("CDM response exceeds limit");out.write(buffer,0,n);}
                    log.event("preview_provision","preview_drm","success",op,Diagnostics.object("route",Diagnostics.route(url),"http_status",http.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"response_bytes",out.size()));
                    return new Response(out.toByteArray());
                }catch(Exception e){log.event("preview_provision","preview_drm",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(url),"http_status",http==null?null:http.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"exception",Diagnostics.exception(e)));throw drmFailure(url,e);}
                finally{if(http!=null)try{http.close();}catch(IOException e){log.event("preview_provision_close","preview_drm","failure",op,Diagnostics.exception(e));}}
            }
            @Override public Response executeKeyRequest(UUID uuid,ExoMediaDrm.KeyRequest request)throws MediaDrmCallbackException{
                try{op.check();return new Response(api.license(selected,request.getData(),op));}catch(Exception e){throw drmFailure(selected.manifest(),e);}
            }
        };
        DefaultDrmSessionManager drm=new DefaultDrmSessionManager.Builder().setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID,FrameworkMediaDrm.DEFAULT_PROVIDER).setMultiSession(false).build(license);
        DefaultMediaSourceFactory media=new DefaultMediaSourceFactory(new DefaultDataSource.Factory(context,new Transport())).setDrmSessionManagerProvider(item->drm);
        player=new ExoPlayer.Builder(context).setMediaSourceFactory(media).build();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).setMaxVideoSize(1280,720).build());
        // Sound starts with the first video frame; Android manages audio focus.
        player.setVolume(0);player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);player.setHandleAudioBecomingNoisy(true);player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF);
        viewport=new FrameLayout(context);viewport.setBackgroundColor(android.graphics.Color.BLACK);viewport.setClipChildren(true);viewport.setFocusable(false);viewport.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // Keep the native surface inside the hero bounds. Enlarging a SurfaceView
        // for zoom can punch through sibling cards on TV even with parent clipping.
        surface=new SurfaceView(context);surface.setFocusable(false);viewport.addView(surface,new FrameLayout.LayoutParams(1,1,Gravity.CENTER));root.addView(viewport,0,new FrameLayout.LayoutParams(1,1));root.addOnLayoutChangeListener(layout);place();player.setVideoSurfaceView(surface);player.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
        player.addListener(new Player.Listener(){
            @Override public void onRenderedFirstFrame(){if(closed||rendered)return;rendered=true;player.setVolume(1);log.event("preview_first_frame","preview_rendering","success",op,Diagnostics.object("startup_ms",SystemClock.elapsedRealtime()-op.started,"muted",player.getVolume()==0,"audio_track_disabled",false,"artwork_retained_until_frame",true));callback.firstFrame();}
            @Override public void onVideoSizeChanged(VideoSize size){float aspect=size.height>0?size.width*size.pixelWidthHeightRatio/size.height:0;if(Float.isFinite(aspect)&&aspect>0)videoAspect=aspect;place();log.event("preview_video_size","preview_rendering","observed",op,Diagnostics.object("width",size.width,"height",size.height,"pixel_aspect_ratio",size.pixelWidthHeightRatio,"hero_surface_bounded",true,"display_aspect_ratio",videoAspect,"scaling","aspect_fit_no_crop"));}
            @Override public void onPlaybackStateChanged(int state){if(!closed){log.event("preview_player_state","preview_rendering","observed",op,Diagnostics.object("state",state));if(state==Player.STATE_ENDED)callback.finished();}}
            @Override public void onPlayerError(PlaybackException error){if(!closed){log.event("preview_player_error","preview_rendering","failure",op,Diagnostics.object("error_code",error.getErrorCodeName(),"exception",Diagnostics.exception(error)));callback.failed(error);}}
        });
        player.addAnalyticsListener(new AnalyticsListener(){
            @Override public void onLoadError(EventTime time,LoadEventInfo info,MediaLoadData data,IOException error,boolean cancelled){log.event("preview_load_error","preview_transport",cancelled?"cancelled":"failure",op,Diagnostics.object("route",Diagnostics.route(info.uri.toString()),"duration_ms",info.loadDurationMs,"bytes",info.bytesLoaded,"http_status",error instanceof HttpDataSource.InvalidResponseCodeException h?h.responseCode:null,"data_type",data.dataType,"exception",Diagnostics.exception(error)));}
            @Override public void onDrmSessionManagerError(EventTime time,Exception error){log.event("preview_drm_error","preview_drm","failure",op,Diagnostics.exception(error));}
            @Override public void onVideoDecoderInitialized(EventTime time,String name,long stamp,long duration){log.event("preview_decoder","preview_rendering","success",op,Diagnostics.object("decoder",name,"duration_ms",duration));}
            @Override public void onAudioDecoderInitialized(EventTime time,String name,long stamp,long duration){log.event("preview_audio_decoder","preview_audio","success",op,Diagnostics.object("decoder",name,"duration_ms",duration,"sound_enabled",true));}
        });
    }
    void start(){player.setMediaItem(new MediaItem.Builder().setUri(selected.manifest()).setMimeType(MimeTypes.APPLICATION_MPD).setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).build()).build());player.prepare();player.play();log.event("preview_player_prepared","preview_rendering","started",op,Diagnostics.object("sound_enabled",true,"audio_starts_with_first_frame",true,"media_session",false,"resume_writes",false,"max_width",1280,"max_height",720));}
    private void place(){
        float scale=Math.min(root.getWidth()/1920f,root.getHeight()/1080f);int w=Math.max(1,Math.round(HeroLayout.WIDTH*scale)),h=Math.max(1,Math.round(HeroLayout.HEIGHT*scale)),x=Math.round((root.getWidth()-1920*scale)/2+HeroLayout.LEFT*scale),y=Math.round((root.getHeight()-1080*scale)/2);
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)viewport.getLayoutParams();boolean moved=p.width!=w||p.height!=h||p.leftMargin!=x||p.topMargin!=y;if(moved){p.width=w;p.height=h;p.leftMargin=x;p.topMargin=y;viewport.setLayoutParams(p);}
        int sw=w,sh=Math.max(1,Math.round(w/videoAspect));if(sh>h){sh=h;sw=Math.max(1,Math.round(h*videoAspect));}
        FrameLayout.LayoutParams content=(FrameLayout.LayoutParams)surface.getLayoutParams();boolean fitted=content.width!=sw||content.height!=sh;if(fitted){content.width=sw;content.height=sh;content.gravity=Gravity.CENTER;surface.setLayoutParams(content);}
        if(moved||fitted)log.event("preview_surface_layout","preview_rendering","success",op,Diagnostics.object("viewport_left",x,"viewport_top",y,"viewport_width",w,"viewport_height",h,"surface_width",sw,"surface_height",sh,"display_aspect_ratio",videoAspect,"scaling","aspect_fit_no_crop","surface_bounded",sw<=w&&sh<=h,"edge_fade_scene_pixels",HeroLayout.EDGE));
    }
    void close(){if(closed)return;closed=true;long begin=SystemClock.elapsedRealtime();root.removeOnLayoutChangeListener(layout);try{player.release();}catch(Exception e){log.event("preview_release","preview_shutdown","failure",op,Diagnostics.exception(e));}finally{root.removeView(viewport);selected.session().close();log.event("preview_released","preview_shutdown","success",op,Diagnostics.object("first_frame",rendered,"duration_ms",SystemClock.elapsedRealtime()-begin,"resume_written",false));}}
    private static MediaDrmCallbackException drmFailure(String address,Exception error){Uri uri=Uri.parse(PrimeApi.validHttps(address)?address:"https://invalid.local/");return new MediaDrmCallbackException(new DataSpec(uri),uri,Collections.emptyMap(),0,error);}
    private final class Transport implements DataSource.Factory {
        @Override public DataSource createDataSource(){
            DefaultHttpDataSource http=new DefaultHttpDataSource.Factory().setUserAgent(api.userAgent).setConnectTimeoutMs(10000).setReadTimeoutMs(15000).setAllowCrossProtocolRedirects(false).createDataSource();
            return new DataSource(){String address="",attempt="";long began,bytes;boolean opened;
                @Override public long open(DataSpec spec)throws IOException{
                    op.check();address=spec.uri.toString();attempt=UUID.randomUUID().toString();began=SystemClock.elapsedRealtime();bytes=0;
                    try{if(!PrimeApi.validHttps(address))throw new IOException("Untrusted preview media destination");long length=http.open(spec);opened=true;log.event("preview_http_open","preview_transport","success",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"final_route",http.getUri()==null?null:Diagnostics.route(http.getUri().toString()),"http_status",http.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"range_start",spec.position));return length;}
                    catch(IOException e){log.event("preview_http_open","preview_transport",op.cancelled.get()?"cancelled":"failure",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"http_status",e instanceof HttpDataSource.InvalidResponseCodeException h?h.responseCode:http.getResponseCode(),"duration_ms",SystemClock.elapsedRealtime()-began,"exception",Diagnostics.exception(e)));throw e;}
                }
                @Override public int read(byte[] b,int offset,int length)throws IOException{op.check();int n=http.read(b,offset,length);if(n>0)bytes+=n;return n;}
                @Override public Uri getUri(){return http.getUri();}
                @Override public Map<String,List<String>> getResponseHeaders(){return http.getResponseHeaders();}
                @Override public void addTransferListener(TransferListener l){http.addTransferListener(l);}
                @Override public void close()throws IOException{try{http.close();}finally{if(opened)log.event("preview_http_close","preview_transport",op.cancelled.get()?"cancelled":"success",op,Diagnostics.object("attempt_id",attempt,"route",Diagnostics.route(address),"bytes",bytes,"duration_ms",SystemClock.elapsedRealtime()-began));opened=false;}}
            };
        }
    }
}
