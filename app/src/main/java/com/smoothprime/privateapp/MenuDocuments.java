package com.smoothprime.privateapp;

import android.text.Html;
import org.json.*;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

/** Scoped menu/catalog structures. Personal collections never borrow recommendation cards. */
final class MenuDocuments {
    record Scope(ProviderDocuments document,boolean empty,String evidence) {}
    record SearchForm(String address,String method,LinkedHashMap<String,String> fields,String query) {}
    static String normalized(String value){return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");}
    static JSONObject personalPage(ProviderDocuments doc,String collection){
        if(!collection.equals("watchlist"))return null;
        for(JSONObject node:doc.nodes)if(node.optString("__type").endsWith("#MyStuffWatchlistView")||"watchlist".equals(node.optString("myStuffViewType"))&&node.optJSONObject("baseOutput")!=null)
            return Diagnostics.object("pageType","home","pageId","Watchlist","myStuffViewType","watchlist");
        return null;
    }
    static String path(String address){return URI.create(address).getPath().replaceFirst("^/region/[a-z]{2,4}(?=/|$)","");}
    static JSONObject inventory(ProviderDocuments doc){
        int grids=0,history=0,watchlist=0,seasons=0,episodes=0;boolean capability=false,parameters=false;
        for(JSONObject node:doc.nodes){if("Grid".equals(node.optString("containerType")))grids++;if(Boolean.TRUE.equals(node.opt("isContinueWatching")))history++;if(node.optString("__type").endsWith("#MyStuffWatchlistView"))watchlist++;if(node.has("seasonLink"))seasons++;if(node.optJSONObject("episodeList")!=null)episodes++;capability|=node.optJSONObject("primeVideoCapability")!=null;parameters|=node.optJSONObject("swiftPageParameters")!=null;}
        return Diagnostics.object("parser",doc.facts(),"page_grids",grids,"continue_watching_markers",history,"typed_watchlist_views",watchlist,"season_links",seasons,"episode_lists",episodes,"pagination_capability",capability,"page_parameters",parameters);
    }
    static JSONObject tvInventory(ProviderDocuments doc,String identifier){
        Set<String> types=new LinkedHashSet<>();int ids=0,seasons=0,records=0;boolean alias=false;
        for(JSONObject node:doc.nodes){JSONObject list=node.optJSONObject("episodeList");if(list!=null&&list.optJSONArray("cardTitleIds")!=null)ids+=list.optJSONArray("cardTitleIds").length();JSONObject declared=node.optJSONObject("seasons");if(declared!=null)for(Iterator<String> keys=declared.keys();keys.hasNext();){JSONArray values=declared.optJSONArray(keys.next());if(values!=null)seasons+=values.length();}
            String page=node.optString("pageTitleId");if(!page.isEmpty()&&node.has("detail")){alias|=!page.equals(identifier);JSONObject self=node.optJSONObject("self"),detail=node.optJSONObject("detail");JSONObject mapping=detail==null?null:detail.optJSONObject("detail");for(JSONObject owner:new JSONObject[]{self,mapping}){JSONObject record=owner==null?null:owner.optJSONObject(page);if(record==null)continue;records++;String type=kind(ProviderDocuments.first(record,"titleType","entityType"));if(Arrays.asList("movie","season","tvshow","episode","live","video").contains(type))types.add(type);}}
        }return Diagnostics.object("selected_record_types",new JSONArray(types),"selected_records",records,"page_bound_alias",alias,"ordered_episode_ids",ids,"declared_season_entries",seasons);
    }
    static ProviderDocuments grid(ProviderDocuments doc,boolean search)throws Exception{return grid(doc,search,false);}
    static ProviderDocuments grid(ProviderDocuments doc,boolean search,boolean strict)throws Exception{
        LinkedHashMap<String,JSONObject> grids=new LinkedHashMap<>();
        List<JSONObject> owners=new ArrayList<>();JSONObject body=BrowseProtocol.body(doc);JSONArray containers=body==null?null:body.optJSONArray("containers");
        if(containers!=null){for(int i=0;i<containers.length();i++){JSONObject node=containers.optJSONObject(i);if(node!=null)owners.add(node);}}else for(ProviderDocuments.Located entry:doc.locations)if(entry.path().isEmpty()||entry.path().size()==1&&entry.path().get(0) instanceof Integer)owners.add(entry.value());
        for(JSONObject node:owners)if("Grid".equals(node.optString("containerType"))){
            String label=normalized(ProviderDocuments.first(node,"title","heading","displayTitle","id","widgetType"));if(search&&!Arrays.asList("topresults","searchresults","results","matchingresults").contains(label))continue;
            String identity=node.optString("paginationTargetId");if(identity.isEmpty())identity=node.toString();grids.putIfAbsent(identity,node);
        }
        if(grids.isEmpty()){if(search||strict)throw new MenuBrowser.Unavailable("Amazon did not return this page's catalog grid. Save the diagnostic report.");return doc;}
        if(grids.size()!=1)throw new MenuBrowser.Unavailable("Amazon returned multiple page collections. Save the diagnostic report.");return new ProviderDocuments(grids.values().iterator().next().toString());
    }
    static String kind(String value){return switch(normalized(value)){case "film","movie"->"movie";case "tvshow","tvseries","series","show"->"tvshow";case "tvseason","season"->"season";case "tvepisode","episode"->"episode";default->value.toLowerCase(Locale.ROOT);};}
    static String link(JSONObject node,String base){
        for(String key:new String[]{"link","href","url","detailUrl","detailURL","detailPageUrl","targetUrl","seasonLink"}){
            Object raw=node.opt(key);String value=raw instanceof JSONObject object?ProviderDocuments.first(object,"url","href"):ProviderDocuments.text(raw);
            String address=ProviderDocuments.resolve(base,value);if(PrimeApi.website(address))return address;
        }return "";
    }
    static String image(JSONObject node,boolean hero){
        String[] roles=hero?new String[]{"hero","heroshot","covershot","background","backdrop"}:new String[]{"landscape","packshot","covershot","hero","thumbnail","cover","logo"};
        String image=ProviderDocuments.image(node.opt("images"),roles,0);
        if(image.isEmpty())for(String key:new String[]{"image","imageUrl","artwork"}){image=ProviderDocuments.image(node.opt(key),new String[]{},0);if(!image.isEmpty())break;}
        return image;
    }
    static String logo(JSONObject node){JSONObject images=node.optJSONObject("images");return images==null?"":ProviderDocuments.image(images.opt("titleLogo"),new String[]{},0);}
    static boolean prime(JSONObject node){
        JSONObject cues=node.optJSONObject("entitlementCues");if(cues==null)cues=new JSONObject();
        boolean explicit=false;
        for(JSONObject owner:new JSONObject[]{node,cues}){
            for(String flag:new String[]{"isPrime","isIncludedWithPrime","includedWithPrime"})explicit|=Boolean.TRUE.equals(owner.opt(flag));
            explicit|="PRIME".equalsIgnoreCase(owner.optString("offerClassification"));
            for(String field:new String[]{"benefitId","benefitProgramId","subscriptionId"})explicit|="prime".equalsIgnoreCase(owner.optString(field));
        }
        boolean preview=false,message=false;
        for(String field:new String[]{"focusMessage","compactFocusMessage","buyboxMessage","glanceMessage"}){
            JSONObject value=cues.optJSONObject(field);String text=value==null?"":value.optString("message").toLowerCase(Locale.ROOT);
            preview|=text.equals("first episode free")||text.equals("watch first episode free");
            message|=text.matches(".*(?:included with|watch with|watch now with) (?:your )?prime.*");
        }
        JSONObject logo=cues.optJSONObject("providerLogo");String image=logo==null?"":logo.optString("imageUrl");
        boolean branded=PrimeApi.imageUrl(image)&&URI.create(image).getPath().toLowerCase(Locale.ROOT).matches(".*/benefit-id/[^/]+/prime/.*");
        return explicit||message||branded&&!preview;
    }
    static List<ProviderDocuments.Title> cards(ProviderDocuments doc,String base,int menu,boolean primeOnly){
        LinkedHashMap<String,ProviderDocuments.Title> result=new LinkedHashMap<>();
        List<JSONObject> direct=BrowseProtocol.directCards(doc);
        for(JSONObject node:direct==null?doc.nodes:direct){
            String address=link(node,base),id=ProviderDocuments.id(address);if(id==null)continue;
            String name=Html.fromHtml(ProviderDocuments.first(node,"title","displayTitle","heading","name"),Html.FROM_HTML_MODE_LEGACY).toString();
            String type=kind(ProviderDocuments.first(node,"titleType","entityType","contentType","catalogType","mediaType"));
            if(name.isEmpty()||!Arrays.asList("movie","tvshow","season","episode","video","live","shortfilm","short film","educational").contains(type)||primeOnly&&!prime(node)||menu==0&&!type.equals("movie")||menu==1&&!Arrays.asList("tvshow","season","episode").contains(type))continue;
            String image=image(node,false);if(image.isEmpty())continue;
            ProviderDocuments.Title card=new ProviderDocuments.Title(id,name,address,image,image(node,true),ProviderDocuments.first(node,"synopsis","plot","description","shortSynopsis"),type,ProviderDocuments.first(node,"releaseYear","year"),logo(node),WatchState.parse(node));
            ProviderDocuments.Title old=result.get(id);result.put(id,old==null?card:(card.plot().length()>old.plot().length()?card:old).withWatch(old.watch().fill(card.watch())));
        }return new ArrayList<>(result.values());
    }
    static String sectionLink(ProviderDocuments doc,String base,int menu){
        for(JSONObject node:doc.nodes){
            JSONArray entities=node.optJSONArray("entities");JSONObject see=node.optJSONObject("seeMore");
            if(entities==null||entities.length()==0||see==null)continue;
            boolean typed=true;
            for(int i=0;i<entities.length();i++){
                JSONObject item=entities.optJSONObject(i);String type=item==null?"":kind(ProviderDocuments.first(item,"entityType","titleType"));
                typed&=item!=null&&prime(item)&&(menu==0?type.equals("movie"):Arrays.asList("tvshow","season","episode").contains(type));
            }
            if(typed){String target=link(see,base);if(!target.isEmpty())return target;}
        }return "";
    }
    static List<ProviderDocuments.Title> seasons(ProviderDocuments doc,String base,ProviderDocuments.Title owner){
        LinkedHashMap<String,ProviderDocuments.Title> result=new LinkedHashMap<>();
        for(JSONObject node:doc.nodes){
            if(!node.has("seasonId")||!node.has("seasonLink"))continue;
            String address=link(node,base),id=ProviderDocuments.id(address);if(id==null)continue;
            String name=ProviderDocuments.first(node,"displayName","title");if(name.isEmpty())name="Season "+ProviderDocuments.first(node,"seasonNumber","sequenceNumber");
            result.putIfAbsent(id,new ProviderDocuments.Title(id,name,address,image(node,false),image(node,true),"","season",""));
        }
        if(result.isEmpty()&&!episodes(doc,base).isEmpty())for(JSONObject node:doc.nodes){String selectedId=node.optString("pageTitleId");if(selectedId.isEmpty()||!node.has("detail"))continue;JSONObject self=node.optJSONObject("self"),selected=self==null?null:self.optJSONObject(selectedId);if(selected!=null&&kind(ProviderDocuments.first(selected,"titleType","entityType")).equals("season")){
            String number=ProviderDocuments.first(selected,"seasonNumber","sequenceNumber");result.put(owner.id(),new ProviderDocuments.Title(owner.id(),number.isEmpty()?"Season":"Season "+number,owner.detail(),"","","","season",""));break;
        }}return new ArrayList<>(result.values());
    }
    static List<ProviderDocuments.Title> episodes(ProviderDocuments doc,String base){
        LinkedHashMap<String,ProviderDocuments.Title> result=new LinkedHashMap<>();
        for(JSONObject state:doc.nodes){
            JSONObject listing=state.optJSONObject("episodeList");JSONArray ids=listing==null?null:listing.optJSONArray("cardTitleIds");if(ids==null)continue;
            JSONObject detail=state.optJSONObject("detail");
            for(int i=0;i<ids.length();i++){
                String id=ids.optString(i);JSONObject record=new JSONObject();
                for(JSONObject map:new JSONObject[]{state.optJSONObject("self"),detail==null?null:detail.optJSONObject("detail"),detail==null?null:detail.optJSONObject("headerDetail")}){
                    JSONObject source=map==null?null:map.optJSONObject(id);if(source!=null)for(Iterator<String> keys=source.keys();keys.hasNext();){String key=keys.next();Diagnostics.put(record,key,source.opt(key));}
                }
                String address=link(record,base),linkedId=ProviderDocuments.id(address),name=ProviderDocuments.first(record,"title","displayTitle"),compact=record.optString("compactGTI");
                if(linkedId==null||!compact.isEmpty()&&!compact.equals(linkedId)||name.isEmpty()||!kind(ProviderDocuments.first(record,"titleType","entityType")).equals("episode"))continue;
                String number=ProviderDocuments.first(record,"episodeNumber","sequenceNumber");if(!number.isEmpty())name=number+". "+name;
                result.putIfAbsent(linkedId,new ProviderDocuments.Title(linkedId,name,address,image(record,false),image(record,true),ProviderDocuments.first(record,"synopsis","plot","description"),"episode",ProviderDocuments.first(record,"releaseYear","year"),logo(record),WatchState.selected(doc,new ProviderDocuments.Title(linkedId,name,address,"","","","episode","", "",WatchState.parse(record)))));
            }
        }return new ArrayList<>(result.values());
    }
    static Scope personal(ProviderDocuments doc,String collection)throws Exception{
        List<JSONObject> scopes=new ArrayList<>();
        for(JSONObject node:doc.nodes){
            if(collection.equals("progress")){
                if(Boolean.FALSE.equals(node.opt("isContinueWatching")))continue;
                boolean recognized=Boolean.TRUE.equals(node.opt("isContinueWatching"));
                for(String field:new String[]{"collectionType","widgetType","containerType","type","id","name","featureType","title","heading","displayTitle"})recognized|=Arrays.asList("continuewatching","watchnext","continuewatchingcarousel").contains(normalized(ProviderDocuments.text(node.opt(field))));
                if(recognized&&(node.has("entities")||node.has("items")||node.has("content")||node.has("emptyState")))scopes.add(node);
            }else{
                String type=node.optString("__type");boolean nativeView=type.endsWith("#MyStuffWatchlistView")||"watchlist".equals(node.optString("myStuffViewType"));
                JSONObject output=node.optJSONObject("baseOutput");
                if(nativeView&&output!=null){
                    JSONArray containers=output.optJSONArray("containers");if(containers!=null&&containers.length()==0)scopes.add(output);
                    if(containers!=null)for(int i=0;i<containers.length();i++){JSONObject grid=containers.optJSONObject(i);if(grid!=null&&"Grid".equals(grid.optString("containerType")))scopes.add(grid);}
                }
                String label=normalized(ProviderDocuments.first(node,"title","heading","displayTitle","label"));
                if(Arrays.asList("watchlist","yourwatchlist","mywatchlist").contains(label)&&(node.has("entities")||node.has("items")))scopes.add(node);
            }
        }
        if(scopes.isEmpty())throw new MenuBrowser.Unavailable(collection.equals("progress")?"Amazon did not return a readable In Progress collection. Save the diagnostic report.":"Amazon did not return a readable Watchlist collection. Save the diagnostic report.");
        JSONArray selected=new JSONArray();boolean empty=true,proof=false;
        Set<JSONObject> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        for(JSONObject node:scopes){if(!seen.add(node))continue;selected.put(node);
            if(node.optBoolean("hasFailed")||node.has("errorCode")||node.optBoolean("isLoading"))throw new IOException("Personal collection is not ready");
            if(node.optBoolean("hasMoreItems")||!node.optString("paginationServiceToken").isEmpty())empty=false;
            proof|=node.optBoolean("isEmpty")||node.has("emptyState")||node.optInt("estimatedTotal",-1)==0;
            for(String field:new String[]{"entities","items","containers"}){JSONArray items=node.optJSONArray(field);if(items!=null){proof|=items.length()==0;if(items.length()>0)empty=false;}}
        }
        return new Scope(new ProviderDocuments(selected.toString()),empty&&proof,collection.equals("progress")?"explicit_continue_watching":"typed_watchlist_grid");
    }
    private static final Pattern FORM=Pattern.compile("<form\\b([^>]*)>(.*?)</form\\s*>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL),INPUT=Pattern.compile("<input\\b([^>]*)>",Pattern.CASE_INSENSITIVE),ATTRIBUTE=Pattern.compile("([a-zA-Z_:][a-zA-Z0-9_:.-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static Map<String,String> attributes(String value){Map<String,String> result=new HashMap<>();Matcher matcher=ATTRIBUTE.matcher(value);while(matcher.find())result.put(matcher.group(1).toLowerCase(Locale.ROOT),Html.fromHtml(matcher.group(2)!=null?matcher.group(2):matcher.group(3)!=null?matcher.group(3):matcher.group(4),Html.FROM_HTML_MODE_LEGACY).toString());return result;}
    static SearchForm search(String body,String base)throws IOException{
        Matcher forms=FORM.matcher(body);while(forms.find()){
            Map<String,String> form=attributes(forms.group(1));String target=ProviderDocuments.resolve(base,form.getOrDefault("action",""));if(!PrimeApi.website(target))continue;
            LinkedHashMap<String,String> fields=new LinkedHashMap<>();String query="";Matcher inputs=INPUT.matcher(forms.group(2));
            while(inputs.find()){
                Map<String,String> input=attributes(inputs.group(1));String name=input.getOrDefault("name","");if(name.isEmpty())continue;
                if("hidden".equalsIgnoreCase(input.get("type"))&&fields.size()<32)fields.put(name,input.getOrDefault("value",""));
                if(Arrays.asList("phrase","k","query","searchText").contains(name)&&Arrays.asList("search","text").contains(input.getOrDefault("type","text").toLowerCase(Locale.ROOT)))query=name;
            }
            String method=form.getOrDefault("method","get").toLowerCase(Locale.ROOT);if(!query.isEmpty()&&Arrays.asList("get","post").contains(method))return new SearchForm(target,method,fields,query);
        }throw new MenuBrowser.Unavailable("Amazon did not provide a usable search form. Save the diagnostic report.");
    }
}
