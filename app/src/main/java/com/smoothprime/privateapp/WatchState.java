package com.smoothprime.privateapp;

import org.json.*;
import java.util.*;
import java.util.regex.*;

/** Kodi card-presentation semantics. Unknown is distinct from explicitly unwatched. */
record WatchState(String status,long positionMs,long durationMs,double percentage,boolean estimated) {
    static final WatchState UNKNOWN=new WatchState("",-1,0,-1,false);
    private static final String[] WRAPPERS={"watchProgress","playbackProgress","viewingProgress","progress","playbackAction","playbackActions","primaryActions","payload","playback","main","children","modal","sections","actions"};
    boolean known(){return !status.isEmpty()||positionMs>=0||percentage>=0;}
    double percent(){return status.equals("watched")?100:durationMs>0&&positionMs>=0?Math.min(100,100d*positionMs/durationMs):percentage;}
    String label(){
        if(status.equals("watched")||percent()>=100)return "Watched";
        if(status.equals("unwatched")&&positionMs<=0&&percentage<=0)return "Unwatched";
        long total=durationMs,position=positionMs;boolean approx=estimated;
        if(total==0&&position>0&&percentage>0&&percentage<=100){total=Math.round(position*100d/percentage);approx=true;}
        if(position<0&&total>0&&percentage>0)position=Math.round(total*percentage/100d);
        if(position>0)return (estimated?"~":"")+ResumeService.time(position)+" played"+(total>0?"  ·  "+(approx?"~":"")+ResumeService.time(Math.max(0,total-position))+" left":"");
        if(percentage>0&&total>0)return (approx?"~":"")+(long)Math.ceil(total*(1-percentage/100d)/60000d)+" min left";
        if(percentage>0)return (int)percentage+"% watched";
        return status.equals("in_progress")?"In Progress":"";
    }
    WatchState local(ResumeStore.Bookmark bookmark){
        if(bookmark==null||status.equals("watched")||bookmark.positionMs()<=positionMs)return this;
        return new WatchState("in_progress",bookmark.positionMs(),bookmark.durationMs(),-1,false);
    }
    WatchState fill(WatchState other){
        if(!known())return new WatchState(other.status,other.positionMs,other.durationMs>0?other.durationMs:durationMs,other.percentage,other.estimated);
        // An own card timeline wins; unrelated/default actions cannot move it.
        long duration=durationMs>0?durationMs:other.durationMs;
        if(positionMs>=0&&other.positionMs>=0&&positionMs!=other.positionMs)duration=durationMs;
        return new WatchState(status.isEmpty()?other.status:status,positionMs>=0?positionMs:other.positionMs,duration,percentage>=0?percentage:other.percentage,estimated);
    }
    static WatchState parse(JSONObject node){return parse(node,0,new int[]{1024});}
    private static WatchState parse(Object raw,int depth,int[] budget){
        if(depth>16||--budget[0]<0)return UNKNOWN;
        if(raw instanceof JSONArray rows){for(int i=0;i<Math.min(rows.length(),64);i++){WatchState state=parse(rows.opt(i),depth+1,budget);if(state.known())return state;}return UNKNOWN;}
        if(!(raw instanceof JSONObject node)||Boolean.TRUE.equals(node.opt("isTrailer")))return UNKNOWN;
        String material=node.optString("videoMaterialType","");if(!material.isEmpty()&&!material.equalsIgnoreCase("Feature"))return UNKNOWN;
        String status=switch(node.optString("playbackStatus")){case "FeatureFinished"->"watched";case "FeatureNotStarted"->"unwatched";case "FeatureInProgress"->"in_progress";default->"";};
        for(String key:new String[]{"isWatched","watched","completed","isCompleted"}){if(Boolean.TRUE.equals(node.opt(key)))status="watched";else if(status.isEmpty()&&Boolean.FALSE.equals(node.opt(key)))status="unwatched";}
        long total=0;for(String key:new String[]{"runTime","runtimeSeconds","durationSeconds","duration","runtime"}){total=duration(node.opt(key));if(total>0)break;}
        if(total==0)total=number(node,new String[]{"runtimeMillis","durationMillis"},1,0);
        long position=number(node,new String[]{"resumeTime","resumePositionSeconds","playbackPositionSeconds","positionSeconds"},1000,-1);
        if(position<0)position=number(node,new String[]{"positionMillis","resumePositionMillis"},1,-1);
        double pct=-1;for(String key:new String[]{"percentplayed","percentWatched","percentageWatched","progressPercentage","percentage"}){double value=numeric(node.opt(key));if(value>=0&&value<=100){pct=value;break;}}
        if(pct>=0&&(Arrays.asList("fraction","ratio").contains(node.optString("unit"))||Arrays.asList("fraction","ratio").contains(node.optString("scale"))||numeric(node.opt("maximum"))==1))pct*=100;
        else if(pct>0&&pct<=1&&position>0&&total>0&&Math.abs(pct-position/(double)total)<Math.abs(pct/100-position/(double)total))pct*=100;
        if(pct>100)pct=-1;
        long remaining=number(node,new String[]{"remainingSeconds","secondsRemaining","remainingTimeSeconds"},1000,-1);
        if(remaining<0)remaining=number(node,new String[]{"remainingTimeMillis"},1,-1);
        boolean estimate=false,remainingEstimated=false;if(remaining<0){remaining=number(node,new String[]{"minutesRemaining"},60000,-1);remainingEstimated=remaining>=0;}
        if(position<0&&remaining>=0&&total>0&&remaining<=total){position=total-remaining;estimate=remainingEstimated;}
        if(Boolean.TRUE.equals(node.opt("isContinueWatching"))&&status.isEmpty())status="in_progress";
        if((position>0||pct>0)&&!status.equals("watched"))status="in_progress";
        if(status.equals("watched"))pct=100;
        if(status.equals("unwatched")&&position<0)position=0;
        if(total>0&&position>total)position=-1;
        WatchState value=new WatchState(status,position,total,pct,estimate);
        for(String key:WRAPPERS){WatchState child=parse(node.opt(key),depth+1,budget);if(child.known())value=value.fill(child);}
        return value;
    }
    /** Only the selected record and feature actions declaring that record's own aliases. */
    static WatchState selected(ProviderDocuments doc,ProviderDocuments.Title title){
        WatchState result=title.watch();
        if(doc.truncated)return result;
        for(ProviderDocuments.Located located:doc.locations){
            if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value(),selves=state.optJSONObject("self"),own=null;String canonical="";
            for(Iterator<String> keys=selves==null?Collections.emptyIterator():selves.keys();keys.hasNext();){String id=keys.next();JSONObject record=selves.optJSONObject(id);
                if(record!=null&&(title.id().equals(id)||title.id().equals(record.optString("compactGTI")))){if(own!=null&&!canonical.equals(id))return result;own=record;canonical=id;}}
            if(own==null)return result;
            Set<String> aliases=new HashSet<>(Arrays.asList(title.id(),canonical));aliases(own,aliases);
            JSONObject detail=state.optJSONObject("detail"),merged=new JSONObject();
            for(JSONObject map:new JSONObject[]{selves,detail==null?null:detail.optJSONObject("detail"),detail==null?null:detail.optJSONObject("headerDetail")}){
                JSONObject record=map==null?null:map.optJSONObject(canonical);if(record!=null)for(Iterator<String> keys=record.keys();keys.hasNext();){String key=keys.next();Diagnostics.put(merged,key,record.opt(key));}}
            WatchState ownState=parse(merged);WatchState fresh=ownState;
            JSONObject actions=state.optJSONObject("action");if(actions==null)actions=state.optJSONObject("actions");
            for(String area:new String[]{"atf","btf",""}){JSONObject table=actions==null?null:area.isEmpty()?actions:actions.optJSONObject(area);if(table==null)continue;
                for(String alias:aliases){JSONObject record=table.optJSONObject(alias);if(record!=null)fresh=fresh.fill(bound(record,aliases,0,new int[]{1024}));}
                // A season's primary action may point to this selected episode, but never its sibling.
                JSONObject page=table.optJSONObject(state.optString("pageTitleId"));if(page!=null)fresh=fresh.fill(bound(page,aliases,0,new int[]{1024}));
            }
            if(fresh.known())return fresh;
            result=result.fill(fresh);
        }
        return result;
    }
    private static WatchState bound(Object raw,Set<String> aliases,int depth,int[] budget){
        if(depth>16||--budget[0]<0)return UNKNOWN;
        if(raw instanceof JSONArray rows){for(int i=0;i<Math.min(rows.length(),64);i++){WatchState value=bound(rows.opt(i),aliases,depth+1,budget);if(value.known())return value;}return UNKNOWN;}
        if(!(raw instanceof JSONObject node)||Boolean.TRUE.equals(node.opt("isTrailer")))return UNKNOWN;
        if(node.has("playbackID"))return aliases.contains(node.optString("playbackID"))&&"Feature".equalsIgnoreCase(node.optString("videoMaterialType"))?parse(node):UNKNOWN;
        for(String key:WRAPPERS){WatchState value=bound(node.opt(key),aliases,depth+1,budget);if(value.known())return value;}return UNKNOWN;
    }
    private static void aliases(JSONObject node,Set<String> values){for(String key:new String[]{"gti","compactGTI","asin","titleID","titleId","playbackID"}){String value=node.optString(key);if(!value.isEmpty())values.add(value);}JSONArray asins=node.optJSONArray("asins");for(int i=0;asins!=null&&i<Math.min(16,asins.length());i++){String value=asins.optString(i);if(!value.isEmpty())values.add(value);}}
    private static double numeric(Object value){if(value instanceof Number number){double d=number.doubleValue();return Double.isFinite(d)&&d>=0?d:-1;}return -1;}
    private static long number(JSONObject node,String[] keys,long multiplier,long fallback){for(String key:keys){double value=numeric(node.opt(key));if(value>=0&&value<=Long.MAX_VALUE/(double)multiplier)return Math.round(value*multiplier);}return fallback;}
    static long duration(Object raw){
        double number=numeric(raw);if(number>=0)return number<=Long.MAX_VALUE/1000d?Math.round(number*1000):0;
        if(!(raw instanceof String text)||text.length()>100)return 0;
        try{if(text.startsWith("PT"))return Math.max(0,java.time.Duration.parse(text).toMillis());
            if(text.matches("\\d+(?::\\d{1,2}){1,2}")){long seconds=0;for(String part:text.split(":"))seconds=Math.addExact(Math.multiplyExact(seconds,60),Long.parseLong(part));return Math.multiplyExact(seconds,1000);}
            Matcher m=Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\\b").matcher(text);double seconds=0;while(m.find())seconds+=Double.parseDouble(m.group(1))*(m.group(2).toLowerCase(Locale.ROOT).startsWith("h")?3600:m.group(2).toLowerCase(Locale.ROOT).startsWith("m")?60:1);return seconds>0&&seconds<=Long.MAX_VALUE/1000d?Math.round(seconds*1000):0;
        }catch(Exception ignored){return 0;}
    }
}
