package com.smoothprime.privateapp;

import org.json.*;
import java.net.URI;
import java.util.*;

/** Selects only page-owned Prime Recently Added shelves, never release-year guesses. */
final class RecentCatalog {
    static final String ENTRY="https://www.primevideo.com/collection/newandupcoming?jic=8%7CEgNhbGw%3D";
    record Shelf(JSONObject container,ProviderDocuments document,String address,boolean explicit) {}
    record Page(List<Shelf> shelves,String next) {}
    static Page parse(ProviderDocuments doc,String base,int menu)throws Exception{
        JSONObject body=BrowseProtocol.body(doc),parameters=body==null?null:body.optJSONObject("swiftPageParameters");
        if(parameters==null||!parameters.optString("pageId").equals("newandupcoming"))throw new MenuBrowser.Unavailable("Amazon did not return its Recently Added collection. Save the diagnostic report.");
        List<Shelf> found=new ArrayList<>();JSONArray rows=body.optJSONArray("containers");
        for(int i=0;rows!=null&&i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i),offer=row==null?null:row.optJSONObject("entitlementCues");if(row==null||!Arrays.asList("Grid","StandardCarousel").contains(row.optString("containerType"))||offer==null||!Arrays.asList("SVOD","Prime","PRIME").contains(offer.optString("offerType")))continue;
            JSONArray entities=row.optJSONArray("entities");if(entities==null||entities.length()==0)continue;boolean matches=true;int included=0;
            for(int n=0;n<entities.length();n++){JSONObject entity=entities.optJSONObject(n);String kind=entity==null?"":MenuDocuments.kind(ProviderDocuments.first(entity,"entityType","titleType"));matches&=menu==0?kind.equals("movie"):Arrays.asList("tvshow","season","episode").contains(kind);if(entity!=null&&MenuDocuments.prime(entity))included++;}
            if(!matches||included==0)continue;String label=MenuDocuments.normalized(ProviderDocuments.first(row,"title","displayTitle"));boolean explicit=label.contains("recent")&&label.contains("prime")&&!label.contains("free");if(!explicit&&included<=entities.length()/2)continue;
            found.add(new Shelf(row,doc,base,explicit));
        }
        JSONObject pagination=body.optJSONObject("pagination");String next=pagination==null?"":MenuDocuments.link(pagination,base);if(!next.isEmpty()&&!MenuDocuments.path(next).equals("/collection/newandupcoming"))throw new MenuBrowser.Unavailable("Amazon returned an unrelated Recently Added page. Save the diagnostic report.");
        return new Page(found,next);
    }
}
