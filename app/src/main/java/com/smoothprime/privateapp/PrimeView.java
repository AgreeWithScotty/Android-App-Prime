package com.smoothprime.privateapp;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import java.io.IOException;
import java.util.*;
import org.json.JSONObject;

/** A native 1920x1080 scene using the current Kodi screen's exact measurements/assets. */
final class PrimeView extends View {
    interface Actions {void nav(int index);void play(ProviderDocuments.Title title);void more();void account();void focus(ProviderDocuments.Title title);default void menuFocus(int index){} default void profiles(){account();} default void titleOptions(ProviderDocuments.Title title){account();}}
    private final Actions actions;
    private final Artwork artwork;
    private final TitleArt titleArt;
    private final TitleArt compactTitle;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint heroFade=new Paint();
    private final Paint navigationFade=new Paint();
    private final Paint bottomFade=new Paint();
    private final RectF logoBounds=new RectF();
    TitleLogos logos;
    CatalogProgress progress;
    Diagnostics diagnostics;
    private String reportedHero="";
    private final Map<String,Bitmap> assets=new HashMap<>();
    private final Map<String,Typeface> fonts=new HashMap<>();
    private final JSONObject genreType;
    List<ProviderDocuments.Title> titles=new ArrayList<>();
    int selected,nav=0;boolean top=true,signedIn,busy,hasNext,preloading;
    boolean profileFocus;
    private boolean previewVisible;
    private int selectKey=KeyEvent.KEYCODE_UNKNOWN;
    private boolean selectHeld;
    private Runnable selectLongPress;
    void previewVisible(boolean visible){previewVisible=visible;invalidate();}
    String profileName="";
    String message="Sign in to your Amazon account to begin.",section="",layout="titles";
    private float scale=1,offsetX,offsetY;
    private static final String[] NAV={"MOVIES","TV","IN PROGRESS","EXTRAS","WATCHLIST","SEARCH","SETTINGS"};
    private static final float[] NAV_X={470,610,690,900,1010,1185,1315},NAV_W={130,70,200,100,165,120,140};
    PrimeView(Context context,Artwork artwork,Actions actions){
        super(context);this.artwork=artwork;this.actions=actions;setFocusable(true);setFocusableInTouchMode(true);setContentDescription("SMooth Prime catalog. Use direction keys to browse, select to play, and Menu for account and diagnostics.");
        heroFade.setShader(new LinearGradient(HeroLayout.LEFT,0,HeroLayout.LEFT+HeroLayout.EDGE,0,Color.BLACK,Color.TRANSPARENT,Shader.TileMode.CLAMP));
        navigationFade.setShader(new LinearGradient(0,0,0,150,0xDD000000,0x00000000,Shader.TileMode.CLAMP));
        bottomFade.setShader(new LinearGradient(0,624,0,720,Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP));
        try{titleArt=new TitleArt(context);compactTitle=new TitleArt(titleArt,HeroLayout.TITLE_CAP,HeroLayout.SECONDARY_CAP,HeroLayout.TEXT_WIDTH,HeroLayout.TITLE_HEIGHT);}catch(Exception e){throw new IllegalStateException("Bundled title artwork is invalid",e);}
        try{genreType=MenuBrowser.asset(context,"genre-type.json").getJSONObject("titles");}catch(Exception e){throw new IllegalStateException("Bundled genre artwork is invalid",e);}
        for(String file:new String[]{"Inter-Regular.ttf","Inter-Medium.ttf","Inter-Bold.ttf","BebasNeue-Regular.ttf"})fonts.put(file,Typeface.createFromAsset(context.getAssets(),"fonts/"+file));
    }
    void catalog(List<ProviderDocuments.Title> value,boolean next){titles=new ArrayList<>(value);hasNext=next;selected=Math.min(selected,Math.max(0,titles.size()-1));top=titles.isEmpty();busy=false;message="";section="CATALOG";layout="titles";invalidate();announceForAccessibility(titles.size()+" titles loaded");}
    private Typeface font(String kind){return fonts.get(switch(kind){case "hero"->"BebasNeue-Regular.ttf";case "medium"->"Inter-Medium.ttf";case "bold"->"Inter-Bold.ttf";default->"Inter-Regular.ttf";});}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);scale=Math.min(getWidth()/1920f,getHeight()/1080f);offsetX=(getWidth()-1920*scale)/2;offsetY=(getHeight()-1080*scale)/2;
        boolean video=previewVisible&&!titles.isEmpty()&&!top&&!layout.equals("genres")&&!layout.equals("services");
        if(!video)canvas.drawColor(Color.BLACK);
        else {paint.setColor(Color.BLACK);canvas.drawRect(0,0,offsetX,getHeight(),paint);canvas.drawRect(getWidth()-offsetX,0,getWidth(),getHeight(),paint);canvas.drawRect(0,0,getWidth(),offsetY,paint);canvas.drawRect(0,offsetY+720*scale,getWidth(),getHeight(),paint);}
        canvas.save();canvas.translate(offsetX,offsetY);canvas.scale(scale,scale);
        if(titles.isEmpty()){if(!section.isEmpty())titleArt.draw(canvas,section,72,148);}
        else if(layout.equals("genres"))drawGenres(canvas);
        else if(layout.equals("services"))drawServices(canvas);
        else{
            ProviderDocuments.Title item=titles.get(selected);
            Bitmap hero=artwork.get("hero:"+nav+":"+item.id(),item.hero().isEmpty()?item.image():item.hero(),1280,720,this::invalidate);
            if(hero!=null&&!video)bitmap(canvas,hero,HeroLayout.LEFT,0,HeroLayout.WIDTH,HeroLayout.HEIGHT,255,false);
            rect(canvas,0,0,HeroLayout.LEFT,HeroLayout.HEIGHT,Color.BLACK);
            canvas.drawRect(HeroLayout.LEFT,0,HeroLayout.LEFT+HeroLayout.EDGE,HeroLayout.HEIGHT,heroFade);canvas.drawRect(HeroLayout.LEFT,0,1920,150,navigationFade);canvas.drawRect(HeroLayout.LEFT,624,1920,720,bottomFade);rect(canvas,0,720,1920,360,Color.BLACK);
            TitleLogos.Graphic logo=logos==null?null:logos.graphic(item);
            if(logo!=null){Rect ink=logo.ink();float ratio=Math.min(HeroLayout.TEXT_WIDTH/(float)ink.width(),HeroLayout.TITLE_HEIGHT/(float)ink.height()),w=ink.width()*ratio,h=ink.height()*ratio;logoBounds.set(76,148+(HeroLayout.TITLE_HEIGHT-h)/2,76+w,148+(HeroLayout.TITLE_HEIGHT+h)/2);paint.setColor(Color.WHITE);paint.setAlpha(255);canvas.drawBitmap(logo.bitmap(),ink,logoBounds,paint);}
            else {compactTitle.draw(canvas,item.name(),72,148);if(compactTitle.animated())postInvalidateDelayed(200);}
            if(logos!=null)logos.rendered(item,logos.url(item),logo!=null);
            reportHero(video,logo!=null);
            String meta=String.join("   ",nonempty(item.year(),readableType(item.type()),logo!=null&&Arrays.asList("season","episode").contains(item.type())?item.name():""));
            text(canvas,meta,76,364,HeroLayout.TEXT_WIDTH,52,"medium",0xFFD5DAE0,2,22);
            text(canvas,item.plot(),76,426,HeroLayout.TEXT_WIDTH,178,"regular",0xFFE6E8EB,6,24);
            text(canvas,watch(item).label(),76,608,HeroLayout.TEXT_WIDTH,30,"medium",0xFFD5DAE0,1,18);
            text(canvas,section,76,648,1160,28,"medium",0xFFB7BEC6,1,15);
            int first=selected; // Kodi fixedlist(200): focused item stays at its original left pivot.
            for(int i=first;i<Math.min(titles.size(),first+5);i++)drawCard(canvas,titles.get(i),64+(i-first)*420,688,i==selected);
            text(canvas,(selected+1)+" / "+titles.size()+(hasNext?"   ·   MORE AVAILABLE":""),1504,620,340,32,"regular",0xFFB7BEC6,1,16);
            if(!top)text(canvas,"Hold OK · Watchlist",1504,580,340,28,"regular",0xFFB7BEC6,1,15);
        }
        text(canvas,"S M O O T H   P R I M E",72,34,380,28,"medium",0xFFE6E8EB,1,18);
        for(int i=0;i<NAV.length;i++){
            if(top&&!profileFocus&&nav==i){String glow=switch(i){case 0->"nav-glow-movies.png";case 1->"nav-glow-tv.png";case 2->"nav-glow-in-progress.png";case 3->"nav-glow-sports.png";case 4->"nav-glow-watchlist.png";case 5->"nav-glow-search.png";default->"nav-glow-settings.png";};asset(canvas,glow,NAV_X[i]+NAV_W[i]/2-227.5f,-82,455,260,255,false);}
            centered(canvas,NAV[i],NAV_X[i],26,NAV_W[i],44,16,top&&!profileFocus&&nav==i?Color.WHITE:0xFFB7BEC6);
        }
        if(top&&profileFocus)asset(canvas,"nav-glow-settings.png",1517.5f,-82,455,260,255,false);
        text(canvas,signedIn?(profileName.isEmpty()?"ACCOUNT":profileName+"  ▾"):"SIGN IN",1640,34,210,32,"medium",0xFFE6E8EB,1,16);
        if(!message.isEmpty()){
            rect(canvas,64,446,1260,154,0xDF000000);
            text(canvas,message,80,460,1220,130,"regular",Color.WHITE,4,24);
        }
        if(busy||preloading)text(canvas,preloading?"Loading menus…":"Loading…",80,1020,1100,34,"medium",0xFFE6E8EB,1,18);
        canvas.restore();
    }
    private void reportHero(boolean video,boolean logo){
        if(diagnostics==null)return;String state=getWidth()+":"+getHeight()+":"+video+":"+logo;if(state.equals(reportedHero))return;reportedHero=state;
        Diagnostics.Operation op=new Diagnostics.Operation("hero_layout");JSONObject facts=HeroLayout.facts();Diagnostics.put(facts,"display_width",getWidth());Diagnostics.put(facts,"display_height",getHeight());Diagnostics.put(facts,"preview_visible",video);Diagnostics.put(facts,"provider_logo_visible",logo);op.finish(diagnostics,"success",facts);
    }
    private void drawGenres(Canvas canvas){
        int first=Math.max(0,selected-1);float x=0;
        for(int i=first;i<Math.min(titles.size(),selected+2);i++){
            ProviderDocuments.Title item=titles.get(i);boolean active=i==selected;float width=active?(selected==0||selected==titles.size()-1?1760:1600):160;
            Bitmap cover=artwork.get("genre:"+nav+":"+item.id(),item.image(),1920,1080,this::invalidate);if(cover!=null)bitmap(canvas,cover,x,120,width,880,active?172:86,true);rect(canvas,x,120,width,880,active?0x3F000000:0xC9000000);
            JSONObject glyph=genreType.optJSONObject(item.name());String file=glyph==null?"":glyph.optString(active?"title":"spine");
            if(!file.isEmpty())asset(canvas,"genre-type/"+file,x+(active?80:25),active?400:148,width-(active?160:50),active?280:824,255,false);
            else if(active)centered(canvas,item.name().toUpperCase(Locale.ROOT),x+80,420,width-160,120,54,Color.WHITE);
            if(active&&!top)rect(canvas,x+48,973,width-96,4,Color.WHITE);else if(!active)rect(canvas,x,120,1,880,0x4DFFFFFF);x+=width;
        }
    }
    private void drawServices(Canvas canvas){
        text(canvas,"EXTRAS",84,112,1700,50,"medium",Color.WHITE,1,28);int first=selected/3*3;
        for(int i=first;i<Math.min(titles.size(),first+6);i++){
            ProviderDocuments.Title item=titles.get(i);float x=80+(i%3)*560,y=180+(i-first)/3*374;rect(canvas,x,y,536,310,Color.BLACK);
            Bitmap logo=artwork.get("service:"+item.id(),item.image(),600,340,this::invalidate);if(logo!=null)bitmap(canvas,logo,x+8,y+8,520,292,255,false);
            if(i==selected&&!top){rect(canvas,x,y,536,4,Color.WHITE);rect(canvas,x,y+306,536,4,Color.WHITE);rect(canvas,x,y,4,310,Color.WHITE);rect(canvas,x+532,y,4,310,Color.WHITE);}
            text(canvas,item.name(),x+10,y+316,516,40,"bold",Color.WHITE,1,24);
        }
        text(canvas,(selected+1)+" / "+titles.size(),1560,1020,300,32,"regular",0xFFB7BEC6,1,16);
    }
    private void drawCard(Canvas c,ProviderDocuments.Title item,float x,float y,boolean selected){
        rect(c,x+8,y+16,392,220,Color.BLACK);Bitmap thumb=artwork.get("card:"+nav+":"+item.id(),item.image(),420,240,this::invalidate);
        if(thumb!=null)bitmap(c,thumb,x+8,y+16,392,220,selected?255:196,false);
        else if(item.image().isEmpty())text(c,item.name(),x+20,y+76,360,100,"regular",0xFF969EA6,3,24);
        if(selected&&!top){rect(c,x+3,y+11,402,6,Color.WHITE);rect(c,x+3,y+235,402,6,Color.WHITE);rect(c,x+3,y+11,6,230,Color.WHITE);rect(c,x+399,y+11,6,230,Color.WHITE);}
        WatchState watching=watch(item);double percent=watching.percent();
        if(percent>0){rect(c,x+12,y+225,384,6,0xAA414A55);rect(c,x+12,y+225,(float)(384*Math.min(100,percent)/100),6,0xFFF2F4F7);}
        text(c,watching.label(),x+10,y+310,388,30,"medium",0xFFD5DAE0,1,16);
        text(c,item.name(),x+10,y+246,388,32,"bold",selected?Color.WHITE:0xFFB7BEC6,1,20);
        text(c,String.join("   ",nonempty(item.year(),readableType(item.type()))),x+10,y+278,388,28,"regular",0xFFD5DAE0,1,16);
    }
    private WatchState watch(ProviderDocuments.Title item){return signedIn&&progress!=null?progress.state(item):WatchState.UNKNOWN;}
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
        if(key!=KeyEvent.KEYCODE_DPAD_CENTER&&key!=KeyEvent.KEYCODE_ENTER)cancelSelect();
        if(key==KeyEvent.KEYCODE_MENU){actions.account();return true;}
        if(top&&profileFocus&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_DOWN)){if(event.getRepeatCount()==0)actions.profiles();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_UP){if(layout.equals("services")&&!top&&selected>=3){selected-=3;focus();}else {top=true;actions.focus(null);}invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN){if(!titles.isEmpty()){if(layout.equals("services")&&!top){if(selected+3>=titles.size()&&hasNext&&!busy)actions.more();else selected=Math.min(titles.size()-1,selected+3);}top=false;focus();}invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){int delta=key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
            if(top){if(profileFocus){if(delta<0){profileFocus=false;nav=NAV.length-1;}}else if(nav==NAV.length-1&&delta>0){profileFocus=true;setContentDescription("Amazon profiles. Press OK to choose a profile.");announceForAccessibility("Amazon profiles");}else{int previous=nav;nav=Math.max(0,Math.min(NAV.length-1,nav+delta));if(previous!=nav)actions.menuFocus(nav);}}
            else {int next=selected+delta;if(next>=titles.size()){if(hasNext&&!busy)actions.more();}else{selected=Math.max(0,next);focus();}}
            invalidate();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){
            if(event.getRepeatCount()>0)return true;cancelSelect();selectKey=key;selectHeld=false;
            if(!top&&!titles.isEmpty()&&!busy&&!Arrays.asList("genre","service").contains(titles.get(selected).type())){
                ProviderDocuments.Title target=titles.get(selected);selectLongPress=()->{if(selectKey==key&&!top&&!busy&&!titles.isEmpty()&&titles.get(selected).id().equals(target.id())){selectHeld=true;actions.titleOptions(target);}};postDelayed(selectLongPress,ViewConfiguration.getLongPressTimeout());
            }return true;
        }
        return super.onKeyDown(key,event);
    }
    @Override public boolean onKeyUp(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){boolean activate=selectKey==key&&!selectHeld&&!event.isCanceled();cancelSelect();if(activate){performClick();if(top)actions.nav(nav);else if(!titles.isEmpty()&&!busy)actions.play(titles.get(selected));}return true;}return super.onKeyUp(key,event);
    }
    private void cancelSelect(){if(selectLongPress!=null)removeCallbacks(selectLongPress);selectLongPress=null;selectKey=KeyEvent.KEYCODE_UNKNOWN;selectHeld=false;}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused)cancelSelect();}
    @Override protected void onDetachedFromWindow(){cancelSelect();super.onDetachedFromWindow();}
    private void focus(){if(!titles.isEmpty()){String type=titles.get(selected).type();boolean browse=Arrays.asList("genre","service","tvshow","season").contains(type);setContentDescription(titles.get(selected).name()+". "+watch(titles.get(selected)).label()+(browse?". Select to browse.":". Select to play."));announceForAccessibility(titles.get(selected).name());actions.focus(titles.get(selected));}}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        if(e.getAction()!=MotionEvent.ACTION_UP)return true;float x=(e.getX()-offsetX)/scale,y=(e.getY()-offsetY)/scale;
        if(y<90){if(x>1580){top=true;profileFocus=true;actions.profiles();}else for(int i=0;i<NAV.length;i++)if(x>=NAV_X[i]&&x<=NAV_X[i]+NAV_W[i]){top=true;profileFocus=false;nav=i;actions.nav(i);break;}}
        else if(layout.equals("genres")&&y>=120&&!titles.isEmpty()){float left=selected==0?0:160,width=selected==0||selected==titles.size()-1?1760:1600;if(x>=left&&x<left+width){top=false;actions.play(titles.get(selected));}else{selected=Math.max(0,Math.min(titles.size()-1,selected+(x<left?-1:1)));top=false;focus();}}
        else if(layout.equals("services")&&y>=180&&!titles.isEmpty()){int index=selected/3*3+(int)((y-180)/374)*3+(int)((x-80)/560);if(index>=0&&index<titles.size()){if(index==selected&&!top)actions.play(titles.get(index));else{selected=index;top=false;focus();}}}
        else if(y>=688&&!titles.isEmpty()){int index=selected+(int)((x-64)/420);if(index>=0&&index<titles.size()){if(index==selected&&!top)actions.play(titles.get(index));else{selected=index;top=false;focus();}}}
        else if(titles.isEmpty())actions.account();performClick();invalidate();return true;
    }
}
