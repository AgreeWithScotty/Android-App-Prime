package com.smoothprime.privateapp;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Original Smooth Prime RGBA glyphs and uniform-levels-v4 layout; no replacement font rendering. */
final class TitleArt {
    private final JSONObject glyphs;
    private final Bitmap atlas;
    private final Paint paint=new Paint();
    private final int capTop,capHeight,primaryTop;
    private final float big,small;
    private final int maxWidth,maxHeight,clipWidth,primaryStep,secondaryStep,lineGap;
    private final Set<String> joiners=new HashSet<>(Arrays.asList("A","AN","THE","OF","AND","OR","TO","FOR","IN","ON","AT","WITH","FROM","BY","AS","BUT","VS","VS."));
    private String current="";
    private long changed;
    private List<Box> boxes=new ArrayList<>();
    private int frameCount=1;
    record Box(String text,float scale,int top,int frame) {}
    TitleArt(Context context)throws Exception{this(context,100,50,1237,266);}
    TitleArt(Context context,float primary,float secondary,int width,int height)throws Exception{
        maxWidth=width;maxHeight=height;clipWidth=width+Math.round(43*primary/100);primaryStep=Math.round(primary*1.14f);secondaryStep=Math.round(secondary*1.16f);lineGap=Math.max(4,Math.round(8*primary/100));
        try(InputStream in=context.getAssets().open("title-glyphs.json")){glyphs=new JSONObject(new String(read(in),StandardCharsets.UTF_8)).getJSONObject("glyphs");}
        try(InputStream in=context.getAssets().open("title-glyphs.png")){atlas=BitmapFactory.decodeStream(in);}
        JSONObject a=glyphs.getJSONObject("A");capTop=a.getInt("oy");capHeight=a.getInt("h");big=primary/capHeight;small=secondary/capHeight;
        int inkTop=0;Iterator<String> keys=glyphs.keys();while(keys.hasNext()){JSONObject g=glyphs.getJSONObject(keys.next());if(g.getInt("n")>0)inkTop=Math.min(inkTop,g.getInt("oy")-capTop);}
        primaryTop=(int)Math.ceil(-inkTop*big)+2;paint.setFilterBitmap(false);
    }
    TitleArt(TitleArt source,float primary,float secondary,int width,int height)throws Exception{
        glyphs=source.glyphs;atlas=source.atlas;capTop=source.capTop;capHeight=source.capHeight;
        maxWidth=width;maxHeight=height;clipWidth=width+Math.round(43*primary/100);primaryStep=Math.round(primary*1.14f);secondaryStep=Math.round(secondary*1.16f);lineGap=Math.max(4,Math.round(8*primary/100));big=primary/capHeight;small=secondary/capHeight;
        int inkTop=0;Iterator<String> keys=glyphs.keys();while(keys.hasNext()){JSONObject g=glyphs.getJSONObject(keys.next());if(g.getInt("n")>0)inkTop=Math.min(inkTop,g.getInt("oy")-capTop);}
        primaryTop=(int)Math.ceil(-inkTop*big)+2;paint.setFilterBitmap(false);
    }
    private byte[] read(InputStream input)throws IOException{try(ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[16384];int n;while((n=input.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}}
    private JSONObject glyph(char c){JSONObject g=glyphs.optJSONObject(String.valueOf(c));return g==null?glyphs.optJSONObject("?"):g;}
    private int r(float value){return (int)Math.rint(value);}
    private int[] span(String text,float scale){int cursor=0,left=0,right=0,top=0,bottom=0;
        for(char c:text.toCharArray()){JSONObject g=glyph(c);if(g.optInt("n")>0){int x=cursor+r(g.optInt("ox")*scale),y=r((g.optInt("oy")-capTop)*scale);left=Math.min(left,x);right=Math.max(right,x+Math.max(1,r(g.optInt("w")*scale)));top=Math.min(top,y);bottom=Math.max(bottom,y+Math.max(1,r(g.optInt("h")*scale)));}cursor+=r(g.optInt("adv")*scale);}return new int[]{left,Math.max(right,cursor),top,bottom};
    }
    private boolean fits(String text,float scale){int[] bounds=span(text,scale);return bounds[1]-Math.min(0,bounds[0])<=maxWidth;}
    private String normalize(String text){return text.replace('’','\'').replace('‘','\'').replace('‛','\'').replace('´','\'').replace('`','\'').replace('“','"').replace('”','"').replace('–','-').replace('—','-').replace("…","...").replaceAll("\\s+"," ").trim().toUpperCase(Locale.ROOT);}
    private List<String> wrap(String value,float scale){List<String> lines=new ArrayList<>();String line="";
        for(String word:value.split(" ")){if(!line.isEmpty()&&!fits(line+" "+word,scale)){lines.add(line);line="";}
            if(fits(word,scale)){line=(line+" "+word).trim();continue;}String part="";for(char c:word.toCharArray()){if(!part.isEmpty()&&!fits(part+c,scale)){lines.add(part);part="";}part+=c;}line=part;}
        if(!line.isEmpty())lines.add(line);return lines;
    }
    private void arrange(String text){
        String title=normalize(text);if(title.length()>4096)title=title.substring(0,4096);String first=title,continuation="";
        Matcher separator=Pattern.compile("(?<!\\d):|:(?!\\d)|\\s+-\\s+").matcher(title);
        boolean split=false;
        while(separator.find()){boolean colon=separator.group().equals(":");String a=title.substring(0,colon?separator.end():separator.start()).trim(),b=title.substring(colon?separator.end():separator.start()).trim();if(!a.isEmpty()&&!b.isEmpty()){first=a;continuation=b;split=true;break;}}
        if(!split&&!fits(title,big)){
            List<String> words=new ArrayList<>(Arrays.asList(title.split(" ")));int count=1;while(count<words.size()&&fits(String.join(" ",words.subList(0,count+1)),big))count++;
            while(count>1&&joiners.contains(words.get(count-1)))count--;first=String.join(" ",words.subList(0,count));continuation=String.join(" ",words.subList(count,words.size()));
        }
        if(!fits(first,big)){int count=0;while(count<first.length()&&fits(first.substring(0,count+1),big))count++;int boundary=first.lastIndexOf(' ',count);if(boundary>0)count=boundary;continuation=(first.substring(count).trim()+" "+continuation).trim();first=first.substring(0,count).trim();}
        boxes=new ArrayList<>();boxes.add(new Box(first,big,primaryTop,0));int bottom=primaryTop+span(first,big)[3],frame=0,top=primaryTop+primaryStep;
        if(!continuation.isEmpty())for(String line:wrap(continuation,small)){
            int[] bounds=span(line,small);int placed=Math.max(top,bottom+lineGap-bounds[2]);if(placed+bounds[3]>maxHeight){frame++;top=primaryTop+primaryStep;bottom=primaryTop+span(first,big)[3];placed=Math.max(top,bottom+lineGap-bounds[2]);}
            if(frame>=64)break;boxes.add(new Box(line,small,placed,frame));top=placed+secondaryStep;bottom=placed+bounds[3];
        }
        frameCount=frame+1;changed=SystemClock.uptimeMillis();current=text;
    }
    void draw(Canvas canvas,String text,float x,float y){
        if(!text.equals(current))arrange(text);int frame=(int)((SystemClock.uptimeMillis()-changed)/4500)%frameCount;
        canvas.save();canvas.clipRect(x,y,x+clipWidth,y+maxHeight+2);
        for(Box box:boxes){if(box.frame()!=0&&box.frame()!=frame)continue;
            // Primary remains visible on every continuation frame; frame-zero secondary only on frame zero.
            if(box!=boxes.get(0)&&box.frame()!=frame)continue;
            int cursor=0;for(char c:box.text().toCharArray()){JSONObject g=glyph(c);if(g.optInt("n")>0){int left=r(g.optInt("ox")*box.scale())+cursor,top=r((g.optInt("oy")-capTop)*box.scale())+box.top();
                Rect source=new Rect(g.optInt("atlas_x"),g.optInt("atlas_y"),g.optInt("atlas_x")+g.optInt("w"),g.optInt("atlas_y")+g.optInt("h"));
                RectF dest=new RectF(x+2+left,y+top,x+2+left+Math.max(1,r(g.optInt("w")*box.scale())),y+top+Math.max(1,r(g.optInt("h")*box.scale())));
                canvas.drawBitmap(atlas,source,dest,paint);}cursor+=r(g.optInt("adv")*box.scale());}
        }
        canvas.restore();
    }
    boolean animated(){return frameCount>1;}
}
