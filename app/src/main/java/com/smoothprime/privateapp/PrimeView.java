package com.smoothprime.privateapp;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import java.io.IOException;
import java.util.*;

/** A native 1920x1080 scene using the current Kodi screen's exact measurements/assets. */
final class PrimeView extends View {
    interface Actions {void nav(int index);void play(ProviderDocuments.Title title);void more();void account();void focus(ProviderDocuments.Title title);}
    private final Actions actions;
    private final Artwork artwork;
    private final TitleArt titleArt;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Map<String,Bitmap> assets=new HashMap<>();
    private final Map<String,Typeface> fonts=new HashMap<>();
    List<ProviderDocuments.Title> titles=new ArrayList<>();
    int selected,nav=0;boolean top=true,signedIn,busy,hasNext;
    String message="Sign in to your Amazon account to begin.",section="";
    private float scale=1,offsetX,offsetY;
    private static final String[] NAV={"MOVIES","TV","IN PROGRESS","EXTRAS","WATCHLIST","SEARCH","SETTINGS"};
    private static final float[] NAV_X={470,610,690,900,1010,1185,1315},NAV_W={130,70,200,100,165,120,140};
    PrimeView(Context context,Artwork artwork,Actions actions){
        super(context);this.artwork=artwork;this.actions=actions;setFocusable(true);setFocusableInTouchMode(true);setContentDescription("SMooth Prime catalog. Use direction keys to browse, select to play, and Menu for account and diagnostics.");
        try{titleArt=new TitleArt(context);}catch(Exception e){throw new IllegalStateException("Bundled title artwork is invalid",e);}
        for(String file:new String[]{"Inter-Regular.ttf","Inter-Medium.ttf","Inter-Bold.ttf","BebasNeue-Regular.ttf"})fonts.put(file,Typeface.createFromAsset(context.getAssets(),"fonts/"+file));
    }
    void catalog(List<ProviderDocuments.Title> value,boolean next){titles=new ArrayList<>(value);hasNext=next;selected=Math.min(selected,Math.max(0,titles.size()-1));top=titles.isEmpty();busy=false;message="";section="CATALOG";invalidate();announceForAccessibility(titles.size()+" titles loaded");}
    private Typeface font(String kind){return fonts.get(switch(kind){case "hero"->"BebasNeue-Regular.ttf";case "medium"->"Inter-Medium.ttf";case "bold"->"Inter-Bold.ttf";default->"Inter-Regular.ttf";});}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);scale=Math.min(getWidth()/1920f,getHeight()/1080f);offsetX=(getWidth()-1920*scale)/2;offsetY=(getHeight()-1080*scale)/2;
        canvas.drawColor(Color.BLACK);canvas.save();canvas.translate(offsetX,offsetY);canvas.scale(scale,scale);
        if(titles.isEmpty())asset(canvas,"splash.png",0,0,1920,1080,255,false);
        else{
            ProviderDocuments.Title item=titles.get(selected);
            Bitmap hero=artwork.get(item.hero().isEmpty()?item.image():item.hero(),this::invalidate);
            if(hero!=null)bitmap(canvas,hero,0,0,1920,720,255,true);
            rect(canvas,0,0,1920,720,0x99000000);asset(canvas,"vignette.png",0,420,1920,320,255,false);rect(canvas,0,680,1920,400,Color.BLACK);
            titleArt.draw(canvas,item.name(),72,148);if(titleArt.animated())postInvalidateDelayed(200);
            String meta=String.join("   ",nonempty(item.year(),readableType(item.type())));
            text(canvas,meta,76,424,1200,36,"medium",0xFFD5DAE0,1,22);
            text(canvas,item.plot(),76,468,1080,156,"regular",0xFFE6E8EB,4,24);
            text(canvas,section,76,648,1160,28,"medium",0xFFB7BEC6,1,15);
            int first=selected; // Kodi fixedlist(200): focused item stays at its original left pivot.
            for(int i=first;i<Math.min(titles.size(),first+5);i++)drawCard(canvas,titles.get(i),64+(i-first)*420,688,i==selected);
            text(canvas,(selected+1)+" / "+titles.size()+(hasNext?"   ·   MORE AVAILABLE":""),1504,620,340,32,"regular",0xFFB7BEC6,1,16);
        }
        text(canvas,"S M O O T H   P R I M E",72,34,380,28,"medium",0xFFE6E8EB,1,18);
        for(int i=0;i<NAV.length;i++){
            if(top&&nav==i){String glow=switch(i){case 0->"nav-glow-movies.png";case 1->"nav-glow-tv.png";case 2->"nav-glow-in-progress.png";case 3->"nav-glow-sports.png";case 4->"nav-glow-watchlist.png";case 5->"nav-glow-search.png";default->"nav-glow-settings.png";};asset(canvas,glow,NAV_X[i]+NAV_W[i]/2-227.5f,-82,455,260,255,false);}
            centered(canvas,NAV[i],NAV_X[i],26,NAV_W[i],44,16,top&&nav==i?Color.WHITE:0xFFB7BEC6);
        }
        text(canvas,signedIn?"ACCOUNT":"SIGN IN",1640,34,210,32,"medium",0xFFE6E8EB,1,16);
        if(!message.isEmpty()){
            rect(canvas,64,446,1260,154,0xDF000000);
            text(canvas,message,80,460,1220,130,"regular",Color.WHITE,4,24);
        }
        if(busy)text(canvas,"LOADING…",80,1020,1100,34,"medium",0xFFE6E8EB,1,18);
        canvas.restore();
    }
    private void drawCard(Canvas c,ProviderDocuments.Title item,float x,float y,boolean selected){
        rect(c,x+8,y+16,392,220,Color.BLACK);Bitmap thumb=artwork.get(item.image(),this::invalidate);
        if(thumb!=null)bitmap(c,thumb,x+8,y+16,392,220,selected?255:196,false);
        else if(item.image().isEmpty())text(c,item.name(),x+20,y+76,360,100,"regular",0xFF969EA6,3,24);
        if(selected&&!top){rect(c,x+3,y+11,402,6,Color.WHITE);rect(c,x+3,y+235,402,6,Color.WHITE);rect(c,x+3,y+11,6,230,Color.WHITE);rect(c,x+399,y+11,6,230,Color.WHITE);}
        text(c,item.name(),x+10,y+246,388,32,"bold",selected?Color.WHITE:0xFFB7BEC6,1,20);
        text(c,String.join("   ",nonempty(item.year(),readableType(item.type()))),x+10,y+278,388,28,"regular",0xFFD5DAE0,1,16);
    }
    private List<String> nonempty(String... values){List<String> found=new ArrayList<>();for(String s:values)if(!s.isEmpty())found.add(s);return found;}
    private String readableType(String type){return switch(type){case "movie","film"->"MOVIE";case "tvshow","show","series","season","seasons"->"TV";case "episode"->"EPISODE";default->"";};}
    private void rect(Canvas c,float x,float y,float w,float h,int color){paint.setColor(color);paint.setAlpha(Color.alpha(color));c.drawRect(x,y,x+w,y+h,paint);paint.setAlpha(255);}
    private void centered(Canvas c,String label,float x,float y,float w,float h,float size,int color){paint.setTypeface(font("medium"));paint.setTextSize(size);paint.setColor(color);paint.setAlpha(255);Paint.FontMetrics fm=paint.getFontMetrics();c.drawText(label,x+(w-paint.measureText(label))/2,y+(h-fm.bottom-fm.top)/2,paint);}
    private void text(Canvas c,String value,float x,float y,float w,float h,String kind,int color,int lines,float size){
        if(value==null||value.isEmpty())return;
        TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG);tp.setTypeface(font(kind));tp.setTextSize(size);tp.setColor(color);
        StaticLayout layout=StaticLayout.Builder.obtain(value,0,value.length(),tp,(int)w).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
        c.save();c.clipRect(x,y,x+w,y+h);c.translate(x,y);layout.draw(c);c.restore();
    }
    private void asset(Canvas c,String name,float x,float y,float w,float h,int alpha,boolean crop){
        if(!assets.containsKey(name))try(var input=getContext().getAssets().open("media/"+name)){assets.put(name,BitmapFactory.decodeStream(input));}catch(IOException e){assets.put(name,null);}
        Bitmap b=assets.get(name);if(b!=null)bitmap(c,b,x,y,w,h,alpha,crop);
    }
    private void bitmap(Canvas c,Bitmap b,float x,float y,float w,float h,int alpha,boolean crop){
        float ratio=crop?Math.max(w/b.getWidth(),h/b.getHeight()):Math.min(w/b.getWidth(),h/b.getHeight());float dw=b.getWidth()*ratio,dh=b.getHeight()*ratio;
        c.save();c.clipRect(x,y,x+w,y+h);paint.setColor(Color.WHITE);paint.setAlpha(alpha);c.drawBitmap(b,null,new RectF(x+(w-dw)/2,y+(h-dh)/2,x+(w+dw)/2,y+(h+dh)/2),paint);paint.setAlpha(255);c.restore();
    }
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_MENU){actions.account();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_UP){top=true;invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN){if(!titles.isEmpty()){top=false;focus();}else actions.account();invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){int delta=key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
            if(top)nav=Math.max(0,Math.min(NAV.length-1,nav+delta));
            else {int next=selected+delta;if(next>=titles.size()){if(hasNext&&!busy)actions.more();}else{selected=Math.max(0,next);focus();}}
            invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){performClick();if(top)actions.nav(nav);else if(!titles.isEmpty()&&!busy)actions.play(titles.get(selected));return true;}
        return super.onKeyDown(key,event);
    }
    private void focus(){if(!titles.isEmpty()){setContentDescription(titles.get(selected).name()+". Select to play.");announceForAccessibility(titles.get(selected).name());actions.focus(titles.get(selected));}}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        if(e.getAction()!=MotionEvent.ACTION_UP)return true;float x=(e.getX()-offsetX)/scale,y=(e.getY()-offsetY)/scale;
        if(y<90){if(x>1580)actions.account();else for(int i=0;i<NAV.length;i++)if(x>=NAV_X[i]&&x<=NAV_X[i]+NAV_W[i]){top=true;nav=i;actions.nav(i);break;}}
        else if(y>=688&&!titles.isEmpty()){int index=selected+(int)((x-64)/420);if(index>=0&&index<titles.size()){if(index==selected&&!top)actions.play(titles.get(index));else{selected=index;top=false;focus();}}}
        else if(titles.isEmpty())actions.account();performClick();invalidate();return true;
    }
}
