package com.smoothprime.privateapp;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import androidx.annotation.OptIn;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.json.*;

/** Real native decoding/composition; generated clear clips never certify provider playback. */
@OptIn(markerClass=UnstableApi.class)
final class PlaybackLayoutCheck {
    private final Instrumentation instrument;
    private MainActivity activity;
    private Diagnostics log;
    private PlayerView view;
    private ExoPlayer player;
    private FrameLayout root;
    private String stage="startup";
    PlaybackLayoutCheck(Instrumentation instrument){this.instrument=instrument;}
    @SuppressWarnings("unchecked") private <T>T ui(Supplier<T> action){Object[] value={null};RuntimeException[] failure={null};instrument.runOnMainSync(()->{try{value[0]=action.get();}catch(RuntimeException e){failure[0]=e;}});if(failure[0]!=null)throw failure[0];return (T)value[0];}
    private void require(boolean ok,String label)throws IOException{if(!ok)throw new IOException(stage+": "+label);}
    private void await(Supplier<Boolean> ready)throws IOException{long end=SystemClock.elapsedRealtime()+15000;while(SystemClock.elapsedRealtime()<end){if(ui(ready))return;SystemClock.sleep(100);}throw new IOException(stage+": timeout");}
    // Android's own AVC encoder supplies real MP4 frames with exact 4:3/16:9/2.4:1 dimensions.
    private File clip(int width,int height)throws Exception{
        File file=new File(activity.getCacheDir(),"layout-"+width+"x"+height+".mp4");
        MediaCodec encoder=MediaCodec.createEncoderByType("video/avc");
        MediaFormat format=MediaFormat.createVideoFormat("video/avc",width,height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE,250000);format.setInteger(MediaFormat.KEY_FRAME_RATE,10);format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        MediaMuxer muxer=new MediaMuxer(file.toString(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean started=false;int track=-1,frame=0;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        try{
            encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);encoder.start();
            long end=SystemClock.elapsedRealtime()+15000;boolean finished=false;
            while(!finished&&SystemClock.elapsedRealtime()<end){
                if(frame<=20){int index=encoder.dequeueInputBuffer(10000);if(index>=0){ByteBuffer input=encoder.getInputBuffer(index);if(input==null)throw new IOException("AVC input unavailable");input.clear();if(frame==20)encoder.queueInputBuffer(index,0,0,frame*100000L,MediaCodec.BUFFER_FLAG_END_OF_STREAM);else{int pixels=width*height;for(int n=0;n<pixels;n++)input.put((byte)150);for(int n=0;n<pixels/2;n++)input.put((byte)128);encoder.queueInputBuffer(index,0,pixels*3/2,frame*100000L,0);}frame++;}}
                int output=encoder.dequeueOutputBuffer(info,10000);
                if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=muxer.addTrack(encoder.getOutputFormat());muxer.start();started=true;}
                else if(output>=0){ByteBuffer data=encoder.getOutputBuffer(output);if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){if(!started||data==null)throw new IOException("AVC muxer not ready");data.position(info.offset);data.limit(info.offset+info.size);muxer.writeSampleData(track,data,info);}finished=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;encoder.releaseOutputBuffer(output,false);}
            }
            require(finished&&started,"local clip encoding completed");
        }finally{try{encoder.stop();}finally{encoder.release();if(started)muxer.stop();muxer.release();}}
        return file;
    }
    private Bitmap shot(String name)throws Exception{instrument.waitForIdleSync();SystemClock.sleep(350);Bitmap image=instrument.getUiAutomation().takeScreenshot();require(image!=null,"screenshot available");try(FileOutputStream output=new FileOutputStream(new File(activity.getFilesDir(),name+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,output);}return image;}
    private boolean barPixels(Bitmap image,int width,int height,boolean black)throws Exception{
        int[] bounds=ui(()->{int[] location=new int[2];view.getLocationOnScreen(location);View surface=view.getVideoSurfaceView();return new int[]{location[0],location[1],view.getWidth(),view.getHeight(),surface.getLeft(),surface.getTop(),surface.getWidth(),surface.getHeight()};});
        // Sample safely inside the bars; the actual surface dimensions are checked separately.
        boolean side=(double)width/height<(double)bounds[2]/bounds[3];
        for(int n=1;n<=3;n++)for(int edge=0;edge<2;edge++){
            int x=side?(edge==0?bounds[2]/20:bounds[2]*19/20):bounds[2]*n/4;
            int y=side?bounds[3]*n/4:(edge==0?bounds[3]/20:bounds[3]*19/20);
            int pixel=image.getPixel(bounds[0]+x,bounds[1]+y);
            if(black?(Color.red(pixel)>3||Color.green(pixel)>3||Color.blue(pixel)>3):(Color.red(pixel)<220||Color.blue(pixel)<220||Color.green(pixel)>30))return false;
        }
        return true;
    }
    void run(){
        Bundle result=new Bundle();JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"scope","native decoder and Android compositor using production PlayerView factory with local generated AVC clips","credentials_used",false,"provider_playback_verified_by_this_check",false,"physical_onn_tested",false);Diagnostics.Operation op=new Diagnostics.Operation("playback_layout_check");
        try{
            activity=(MainActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));log=new Diagnostics(activity);
            root=ui(()->{FrameLayout group=new FrameLayout(activity);group.setBackgroundColor(Color.MAGENTA);activity.setContentView(group);return group;});
            ui(()->{view=PrimePlayer.createVideoView(activity);view.setUseController(false);root.addView(view,new FrameLayout.LayoutParams(-1,-1));return null;});await(()->view.getWidth()>0&&view.getHeight()>0);
            stage="before_first_frame";Bitmap initial=shot("layout-before-frame");require(initial.getPixel(initial.getWidth()/2,initial.getHeight()/2)==Color.BLACK,"opaque black before first frame");initial.recycle();Diagnostics.put(facts,"black_before_first_frame",true);
            JSONArray cases=new JSONArray();
            for(int[] dimensions:new int[][]{{320,240},{384,160},{320,180}}){
                int width=dimensions[0],height=dimensions[1];stage="encode_"+width+"x"+height;File local=clip(width,height);AtomicBoolean rendered=new AtomicBoolean();
                ui(()->{player=new ExoPlayer.Builder(activity).build();player.addListener(new Player.Listener(){@Override public void onRenderedFirstFrame(){rendered.set(true);}});view.setPlayer(player);player.setRepeatMode(Player.REPEAT_MODE_ONE);player.setMediaItem(MediaItem.fromUri(Uri.fromFile(local)));player.prepare();player.play();return null;});
                stage="render_"+width+"x"+height;await(()->rendered.get()&&player.isPlaying()&&player.getVideoSize().width==width&&player.getVideoSize().height==height);
                int[] measured=ui(()->new int[]{view.getWidth(),view.getHeight(),view.getVideoSurfaceView().getWidth(),view.getVideoSurfaceView().getHeight()});
                require(Math.abs((double)measured[2]/measured[3]-(double)width/height)<.01,"surface retains decoded aspect ratio");
                Bitmap image=shot("layout-"+width+"x"+height);boolean bars=width==320&&height==180||barPixels(image,width,height,true);require(bars,"all sampled bars are black");image.recycle();
                JSONObject item=Diagnostics.object("video_width",width,"video_height",height,"viewport_width",measured[0],"viewport_height",measured[1],"surface_width",measured[2],"surface_height",measured[3],"first_frame_rendered",true,"black_bars",bars,"aspect_ratio_retained",true);
                if(width==320&&height==240){
                    stage="negative_control_missing_outer_background";ui(()->{view.setBackground(null);return null;});Bitmap before=shot("layout-negative-control");require(barPixels(before,width,height,false),"baseline transparency exposes sibling through pillars");before.recycle();ui(()->{view.setBackgroundColor(Color.BLACK);return null;});Bitmap restored=shot("layout-restored");require(barPixels(restored,width,height,true),"restored background covers sibling");restored.recycle();Diagnostics.put(facts,"missing_outer_background_reproduces_sibling_bleed",true);
                }
                cases.put(item);log.event("native_layout_render","playback_layout_check","success",op,item);
                ui(()->{view.setPlayer(null);player.release();player=null;return null;});
            }
            stage="remove_playback_view";ui(()->{root.removeView(view);view=null;return null;});Bitmap after=shot("layout-after-stop");require(after.getPixel(after.getWidth()/2,after.getHeight()/2)==Color.MAGENTA,"underlying view returns only after player removal");after.recycle();
            Diagnostics.put(facts,"cases",cases);Diagnostics.put(facts,"underlying_screen_restored_after_removal",true);op.finish(log,"success",facts);
            try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"playback-layout-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}result.putString("facts",facts.toString());instrument.finish(Activity.RESULT_OK,result);
        }catch(Exception error){if(log!=null)op.finish(log,"failure",Diagnostics.object("stage",stage,"exception",Diagnostics.exception(error)));result.putString("failure",stage+": "+error);instrument.finish(Activity.RESULT_CANCELED,result);}
        finally{if(activity!=null)ui(()->{if(player!=null){view.setPlayer(null);player.release();}activity.finish();return null;});}
    }
}
