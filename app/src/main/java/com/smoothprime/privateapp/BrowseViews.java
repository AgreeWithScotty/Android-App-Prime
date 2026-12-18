package com.smoothprime.privateapp;

import android.os.SystemClock;
import java.util.*;

/** Current-epoch public views only. Never cache Watchlist/In Progress membership. */
final class BrowseViews {
    record Saved(MenuBrowser.Page page,int selected,boolean top,long readAt) {}
    private final LinkedHashMap<String,Saved> views=new LinkedHashMap<>(16,.75f,true);
    static String key(ProviderDocuments.Title title,MenuBrowser.Page parent){return parent.menu()+"\n"+title.type()+"\n"+title.detail();}
    static boolean eligible(MenuBrowser.Page page){return (page.menu()==0||page.menu()==1)&&Arrays.asList("titles","recent","seasons","episodes").contains(page.kind());}
    synchronized void put(String key,MenuBrowser.Page page){if(!eligible(page)||get(key)!=null)return;views.put(key,new Saved(page,0,false,SystemClock.elapsedRealtime()));while(views.size()>24)views.remove(views.keySet().iterator().next());}
    synchronized Saved get(String key){Saved value=views.get(key);if(value!=null&&SystemClock.elapsedRealtime()-value.readAt()>=15*60*1000){views.remove(key);value=null;}return value;}
    synchronized void capture(MenuBrowser.Page page,int selected,boolean top){if(page==null||!eligible(page))return;for(Map.Entry<String,Saved> entry:views.entrySet())if(entry.getValue().page().source()==page.source()){Saved old=entry.getValue();entry.setValue(new Saved(page,selected,top,old.readAt()));}}
    synchronized void clear(){views.clear();}
}
