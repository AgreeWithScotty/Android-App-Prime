package com.smoothprime.privateapp;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Real provider navigation; original title playback and license protocol stay in PrimeApi. */
final class MenuBrowser {
    static final String HOME="https://www.primevideo.com/storefront";
    static final class Unavailable extends IOException {final String display;Unavailable(String display){super("Menu collection unavailable");this.display=display;}}
    record AllCursor(List<ProviderDocuments.Title> genres,List<Request> pages) {AllCursor{genres=List.copyOf(genres);pages=List.copyOf(pages);}}
    record Request(String address,JSONObject form,String source,boolean collection,AllCursor all) {
        Request(String address,JSONObject form,String source,boolean collection){this(address,form,source,collection,null);}
        static Request get(String address){return new Request(address,null,address,false);}
        static Request all(AllCursor cursor){return new Request("",null,"",false,cursor);}
    }
    record Page(List<ProviderDocuments.Title> titles,Request next,Request source,int menu,String kind,String heading,String notice,boolean primeOnly) {}
    private final PrimeApi api;
    private final SeasonArtwork seasonArtwork;
    private final JSONObject seeds;
    private final JSONObject originals;
    private final PublicBrowseReads publicReads;
    private final Map<String,String> refreshedArt=new HashMap<>(),artOwners=new HashMap<>();
    private volatile String watchlistEntry="";
    private record PreparedSearch(MenuDocuments.SearchForm form,String source,long preparedAt) {}
    private volatile PreparedSearch preparedSearch;
    private long searchGeneration;
    MenuBrowser(Context context,PrimeApi api){
        this.api=api;this.seasonArtwork=new SeasonArtwork(api);this.publicReads=new PublicBrowseReads(api.log);
        try{seeds=asset(context,"menu-genres.json");originals=asset(context,"genre-artwork.json").getJSONObject("images");}
        catch(Exception error){throw new IllegalStateException("Bundled menu metadata unavailable",error);}
    }
    static JSONObject asset(Context context,String name)throws Exception{
        try(var stream=context.getAssets().open(name);var out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int count;while((count=stream.read(buffer))!=-1){if(out.size()+count>2*1024*1024)throw new IOException("Menu asset exceeds limit");out.write(buffer,0,count);}return new JSONObject(out.toString("UTF-8"));}
    }
    static Page landing(int menu,String heading,String notice){return new Page(List.of(),null,null,menu,"landing",heading,notice,false);}
    private ProviderDocuments document(PrimeApi.Reply reply,Diagnostics.Operation op,String stage)throws Exception{
        ProviderDocuments doc=publicReads.parsed(reply);
        api.log.event("menu_document",stage,"observed",op,MenuDocuments.inventory(doc));
        if(doc.truncated)throw new IOException("Menu document exceeded parser bounds");
        if(doc.signInForm)throw new PrimeApi.SignInRequired();
        return doc;
    }
    private PrimeApi.Reply fetch(Request request,Diagnostics.Operation op,String stage)throws Exception{
        if(request.form()==null&&Arrays.asList("menu_genre_navigation","menu_genre_section","menu_titles","menu_seasons","menu_episodes","menu_recent_page").contains(stage))return publicReads.get(request.address(),op,shared->fetchUncached(request,shared,stage));
        return fetchUncached(request,op,stage);
    }
    private PrimeApi.Reply fetchUncached(Request request,Diagnostics.Operation op,String stage)throws Exception{
        op.check();Map<String,String> headers=PrimeApi.headers("Accept",stage.equals("menu_search_form")?"text/html":"application/json");if(!stage.equals("menu_search_form"))headers.put("X-Requested-With","XMLHttpRequest");byte[] data=null;
        if(request.form()!=null){data=formData(request.form());headers.put("Accept","application/json");headers.put("Content-Type","application/x-www-form-urlencoded");headers.put("Origin","https://"+URI.create(request.address()).getHost());headers.put("Referer",request.source());}
        for(int attempt=0;attempt<2;attempt++){
            try{return api.request(request.address(),data,headers,stage,op,8*1024*1024);}
            catch(PrimeApi.ServiceFailure error){if(attempt!=0||!Arrays.asList(502,503,504).contains(error.status))throw error;
                api.log.event("menu_read_retry",stage,"observed",op,Diagnostics.object("http_status",error.status,"retry",1,"same_route_and_payload",true));op.check();android.os.SystemClock.sleep(300);op.check();
            }
        }throw new IOException("Menu request attempts exhausted");
    }
    private static byte[] formData(JSONObject form)throws Exception{
        List<String> pairs=new ArrayList<>();for(Iterator<String> keys=form.keys();keys.hasNext();){String key=keys.next();Object value=form.get(key);
            if(value instanceof JSONArray array){for(int i=0;i<array.length();i++)pairs.add(encode(key)+"="+encode(String.valueOf(array.get(i))));}
            else pairs.add(encode(key)+"="+encode(String.valueOf(value)));
        }return String.join("&",pairs).getBytes(StandardCharsets.UTF_8);
    }
    private static String encode(String value){try{return URLEncoder.encode(value,"UTF-8");}catch(UnsupportedEncodingException error){throw new IllegalStateException(error);}}
    Page genres(int menu,Diagnostics.Operation op)throws Exception{
        PrimeApi.Reply reply=fetch(Request.get(seeds.getString("categories")),op,"menu_genre_navigation");ProviderDocuments doc=document(reply,op,"genre_parse");
        LinkedHashMap<String,ProviderDocuments.Title> rows=new LinkedHashMap<>();
        String all=menu==0?"All movies":"All TV shows";String allImage=genreImage(menu==0?"__prime_movies__":"__prime_tv__",menu,seeds.optString(menu==0?"movies_image":"tv_image"));
        rows.put("all",new ProviderDocuments.Title("menu:all",all,seeds.getString("prime_catalog"),allImage,allImage,"Browse titles included with Prime.","genre",""));
        String recent=genreImage("__recent__/"+(menu==0?"movies":"tv"),menu,"");rows.put("recent",new ProviderDocuments.Title("menu:recent","Recently Added",RecentCatalog.ENTRY,recent,recent,"Recently added to Prime, in Amazon's order.","genre",""));
        JSONArray known=seeds.getJSONArray("genres");
        for(JSONObject node:doc.nodes){
            String address=MenuDocuments.link(node,reply.address());if(address.isEmpty())continue;
            String path=MenuDocuments.path(address);if(!path.matches("/(?:genre/[a-z-]+|kids)/?"))continue;
            JSONObject seed=null;for(int i=0;i<known.length();i++){JSONObject candidate=known.getJSONObject(i);if(MenuDocuments.path(candidate.getString("address")).equals(path)){seed=candidate;break;}}
            String name=ProviderDocuments.first(node,"displayTitle","label","text","title","heading","displayName");
            if(seed!=null)name=seed.getString("title");if(name.isEmpty())continue;
            String image=genreImage(address,menu,seed==null?"":seed.optString(menu==0?"movies_image":"tv_image"));
            rows.putIfAbsent(path,new ProviderDocuments.Title("menu:"+path,name,address,image,image,"Choose a genre to browse Prime "+(menu==0?"movies.":"TV shows."),"genre",""));
        }
        if(rows.size()<2)throw new Unavailable("Amazon did not return genre choices. Save the diagnostic report.");
        Page page=new Page(new ArrayList<>(rows.values()),null,Request.get(reply.address()),menu,"genres",menu==0?"MOVIES":"TV","",true);ready(page,op,doc);return page;
    }
    Page tvGenres(Page movies){
        List<ProviderDocuments.Title> titles=new ArrayList<>();JSONArray known=seeds.optJSONArray("genres");
        for(ProviderDocuments.Title original:movies.titles()){
            String name=original.id().equals("menu:all")?"All TV shows":original.name(),image=original.id().equals("menu:all")?genreImage("__prime_tv__",1,seeds.optString("tv_image")):original.id().equals("menu:recent")?genreImage("__recent__/tv",1,""):"";
            if(known!=null&&!original.id().equals("menu:all"))for(int i=0;i<known.length();i++){JSONObject row=known.optJSONObject(i);if(row!=null&&MenuDocuments.path(row.optString("address")).equals(MenuDocuments.path(original.detail()))){image=row.optString("tv_image");break;}}
            if(!original.id().equals("menu:all")&&!original.id().equals("menu:recent"))image=genreImage(original.detail(),1,image);titles.add(new ProviderDocuments.Title(original.id(),name,original.detail(),image,image,"Choose a genre to browse Prime TV shows.","genre",""));
        }return new Page(titles,null,movies.source(),1,"genres","TV","",true);
    }
    Page open(ProviderDocuments.Title card,Page parent,Diagnostics.Operation op)throws Exception{
        if(card.type().equals("genre")){
            if(card.id().equals("menu:recent"))return recent(parent.menu(),op);
            if(card.id().equals("menu:all")){List<ProviderDocuments.Title> genres=new ArrayList<>();for(ProviderDocuments.Title genre:parent.titles())if(genre.type().equals("genre")&&!genre.id().equals("menu:all")&&!genre.id().equals("menu:recent"))genres.add(genre);if(genres.isEmpty())throw new Unavailable("Amazon did not provide genre catalogs. Save the diagnostic report.");return all(Request.all(new AllCursor(genres,List.of())),parent.menu(),card.name(),op);}
            return genre(card,parent.menu(),op);
        }
        if(card.type().equals("service"))return titles(Request.get(card.detail()),3,false,"titles",card.name(),op);
        return tv(card,parent.menu(),card.type().equals("season"),op);
    }
    private Page genre(ProviderDocuments.Title card,int menu,Diagnostics.Operation op)throws Exception{
        PrimeApi.Reply reply=fetch(Request.get(card.detail()),op,"menu_genre_section");ProviderDocuments doc=document(reply,op,"genre_section_parse");String target=BrowseProtocol.section(doc,reply.address(),menu);
        api.log.event("genre_collection_selected","genre_scope","success",op,Diagnostics.object("genre_route",Diagnostics.route(reply.address()),"collection_route",Diagnostics.route(target),"menu",menu,"page_owned_section",true,"structure",MenuDocuments.inventory(doc)));
        return titles(Request.get(target),menu,true,"titles",card.name(),op);
    }
    private static String artKey(ProviderDocuments.Title card,int menu){return card.id().equals("menu:all")?menu==0?"__prime_movies__":"__prime_tv__":card.id().equals("menu:recent")?"__recent__/"+(menu==0?"movies":"tv"):"https://www.primevideo.com"+MenuDocuments.path(card.detail());}
    private synchronized String genreImage(String address,int menu,String fallback){String key=address;if(address.startsWith("https://"))key="https://www.primevideo.com"+MenuDocuments.path(address);String current=refreshedArt.get(menu+"\n"+key);if(current!=null)return current;JSONObject row=originals.optJSONObject(key);String image=row==null?"":row.optString(menu==0?"movies":"tv");return PrimeApi.imageUrl(image)?image:fallback;}
    synchronized void refreshGenreArt(ProviderDocuments.Title card,int menu,Page content,Diagnostics.Operation op){
        if(!card.type().equals("genre"))return;String slot=menu+"\n"+artKey(card,menu);Set<String> used=new HashSet<>();for(Iterator<String> keys=originals.keys();keys.hasNext();){String key=keys.next();for(int scope=0;scope<2;scope++)if(!(scope+"\n"+key).equals(slot))used.add(genreImage(key,scope,""));}for(Map.Entry<String,String> owner:artOwners.entrySet())if(!owner.getKey().equals(slot))used.add(owner.getValue());
        for(ProviderDocuments.Title candidate:content.titles()){String image=candidate.hero().isEmpty()?candidate.image():candidate.hero();if(!PrimeApi.imageUrl(image)||used.contains(image)||used.contains(candidate.id()))continue;String previous=genreImage(artKey(card,menu),menu,"");refreshedArt.put(slot,image);artOwners.put(slot,candidate.id());api.log.event("genre_artwork_metadata","artwork_refresh","success",op,Diagnostics.object("menu",menu,"source_changed",!image.equals(previous),"provider_title_original",true,"distinct_source_reserved",true));return;}
    }
    Page genreArtwork(Page root){List<ProviderDocuments.Title> rows=new ArrayList<>();for(ProviderDocuments.Title old:root.titles()){String image=genreImage(artKey(old,root.menu()),root.menu(),old.image());rows.add(new ProviderDocuments.Title(old.id(),old.name(),old.detail(),image,image,old.plot(),old.type(),old.year(),old.logo(),old.watch()));}return new Page(rows,root.next(),root.source(),root.menu(),root.kind(),root.heading(),root.notice(),root.primeOnly());}
    List<String> genreOriginals(){LinkedHashSet<String> result=new LinkedHashSet<>();for(Iterator<String> keys=originals.keys();keys.hasNext();){String key=keys.next();if(key.startsWith("__purchases__"))continue;JSONObject row=originals.optJSONObject(key);for(String field:new String[]{"movies","tv"})if(row!=null&&PrimeApi.imageUrl(row.optString(field)))result.add(row.optString(field));}return new ArrayList<>(result);}
    private Page recent(int menu,Diagnostics.Operation op)throws Exception{
        String address=RecentCatalog.ENTRY;Set<String> seen=new HashSet<>();List<RecentCatalog.Shelf> candidates=new ArrayList<>();
        for(int page=0;page<6&&!address.isEmpty();page++){
            op.check();if(!seen.add(address))throw new Unavailable("Amazon repeated a Recently Added page. Save the diagnostic report.");PrimeApi.Reply reply=fetch(Request.get(address),op,"menu_recent_page");ProviderDocuments doc=document(reply,op,"recent_parse");RecentCatalog.Page found=RecentCatalog.parse(doc,reply.address(),menu);candidates.addAll(found.shelves());List<RecentCatalog.Shelf> explicit=new ArrayList<>();for(RecentCatalog.Shelf shelf:candidates)if(shelf.explicit())explicit.add(shelf);
            api.log.event("recent_collection_discovery","recent_selection","observed",op,Diagnostics.object("menu",menu,"pages_read",page+1,"candidates",candidates.size(),"explicit_candidates",explicit.size(),"has_next_page",!found.next().isEmpty(),"release_year_filter",false));
            if(explicit.size()>1)throw new Unavailable("Amazon returned multiple Recently Added collections. Save the diagnostic report.");if(explicit.size()==1||found.next().isEmpty()&&candidates.size()==1){RecentCatalog.Shelf selected=explicit.isEmpty()?candidates.get(0):explicit.get(0);api.log.event("recent_collection_selected","recent_selection","success",op,Diagnostics.object("menu",menu,"provider_owned_link",true,"prime_scope",true,"explicit_label",selected.explicit()));ProviderDocuments scoped=new ProviderDocuments(selected.container().toString());List<ProviderDocuments.Title> cards=MenuDocuments.cards(scoped,selected.address(),menu,true);Request next=continuation(selected.document(),scoped,selected.address(),"recent");Page result=new Page(cards,next,Request.get(RecentCatalog.ENTRY),menu,"recent","Recently Added","",true);ready(result,op,scoped);return result;}
            address=found.next();
        }
        throw new Unavailable("Amazon did not expose a unique Recently Added Prime collection for this region. Save the diagnostic report.");
    }
    private Page all(Request request,int menu,String heading,Diagnostics.Operation op)throws Exception{
        ArrayDeque<ProviderDocuments.Title> genres=new ArrayDeque<>(request.all().genres());ArrayDeque<Request> pages=new ArrayDeque<>(request.all().pages());LinkedHashMap<String,ProviderDocuments.Title> rows=new LinkedHashMap<>();int reads=0;
        while(reads<3&&(!genres.isEmpty()||!pages.isEmpty())){
            op.check();Page result=!genres.isEmpty()?genre(genres.removeFirst(),menu,op):titles(pages.removeFirst(),menu,true,"titles",heading,op);reads++;
            for(ProviderDocuments.Title title:result.titles())rows.putIfAbsent(title.id(),title);if(result.next()!=null)pages.addLast(result.next());
        }
        Request next=genres.isEmpty()&&pages.isEmpty()?null:Request.all(new AllCursor(new ArrayList<>(genres),new ArrayList<>(pages)));
        api.log.event("all_catalog_frontier","menu_parse","success",op,Diagnostics.object("menu",menu,"provider_collections_read",reads,"unopened_genres",genres.size(),"continuing_collections",pages.size(),"unique_cards",rows.size(),"has_more",next!=null,"recommendation_shelves_used",false));
        return new Page(new ArrayList<>(rows.values()),next,request,menu,"titles",heading,"",true);
    }
    private Page tv(ProviderDocuments.Title owner,int menu,boolean episodes,Diagnostics.Operation op)throws Exception{
        Request request=Request.get(owner.detail());PrimeApi.Reply reply=fetch(request,op,episodes?"menu_episodes":"menu_seasons");ProviderDocuments doc=document(reply,op,"tv_hierarchy_parse");
        api.log.event("tv_hierarchy_inventory","tv_hierarchy_parse","observed",op,MenuDocuments.tvInventory(doc,owner.id()));
        List<ProviderDocuments.Title> rows=episodes?MenuDocuments.episodes(doc,reply.address()):MenuDocuments.seasons(doc,reply.address(),owner);
        if(rows.isEmpty())throw new Unavailable(episodes?"Amazon did not return episodes for this season. Save the diagnostic report.":"Amazon did not return seasons for this show. Save the diagnostic report.");
        if(!episodes)rows=seasonArtwork.resolve(rows,doc,op);
        Page page=new Page(rows,episodes?episodeNext(doc,reply.address()):null,request,menu,episodes?"episodes":"seasons",owner.name(),"",false);ready(page,op,doc);return page;
    }
    Page extras(Diagnostics.Operation op)throws Exception{
        PrimeApi.Reply landing=fetch(Request.get(HOME),op,"menu_extras_navigation");ProviderDocuments nav=document(landing,op,"extras_navigation_parse");String address="";
        for(JSONObject node:nav.nodes){String candidate=MenuDocuments.link(node,landing.address());if(!candidate.isEmpty()&&MenuDocuments.path(candidate).equals("/addons")){address=candidate;break;}}
        if(address.isEmpty())throw new Unavailable("Amazon did not provide the subscriptions directory. Save the diagnostic report.");
        PrimeApi.Reply reply=fetch(Request.get(address),op,"menu_service_directory");ProviderDocuments doc=document(reply,op,"service_directory_parse");String directory="";
        for(JSONObject node:doc.nodes){String candidate=MenuDocuments.link(node,reply.address());if(!candidate.isEmpty()&&MenuDocuments.path(candidate).equals("/storefront/subscription/default")){directory=candidate;break;}}
        if(!directory.isEmpty()){reply=fetch(Request.get(directory),op,"menu_all_services");doc=document(reply,op,"service_directory_parse");}
        List<ProviderDocuments.Title> rows=services(doc,reply.address());if(rows.isEmpty())throw new Unavailable("Amazon did not return service catalogs. Save the diagnostic report.");
        Page page=new Page(rows,continuation(doc,reply.address(),""),Request.get(reply.address()),3,"services","EXTRAS","",false);ready(page,op,doc);return page;
    }
    private static List<ProviderDocuments.Title> services(ProviderDocuments doc,String base){
        LinkedHashMap<String,ProviderDocuments.Title> rows=new LinkedHashMap<>();
        for(JSONObject node:doc.nodes){
            if(!Arrays.asList("Nodes","Grid").contains(node.optString("containerType"))&&!node.has("hasMoreItems"))continue;
            JSONArray entities=node.optJSONArray("entities");if(entities==null)continue;
            for(int i=0;i<entities.length();i++){
                JSONObject entity=entities.optJSONObject(i);if(entity==null)continue;JSONObject link=entity.optJSONObject("link"),metadata=link==null?null:link.optJSONObject("metadata");
                if(metadata==null||!Arrays.asList("subscription","channel").contains(metadata.optString("pageType")))continue;
                String target=MenuDocuments.link(entity,base);if(target.isEmpty())continue;String path=MenuDocuments.path(target);
                if(!(path.startsWith("/channel/")||path.startsWith("/storefront/subscription/"))||path.endsWith("/default")||path.endsWith("/prime"))continue;
                String name=ProviderDocuments.first(entity,"displayTitle","title");if(name.isEmpty())continue;String image=MenuDocuments.image(entity,false);
                rows.putIfAbsent(path,new ProviderDocuments.Title("service:"+path,name,target,image,image,"Browse this serviceâ€™s catalog. Access depends on your subscription or the titleâ€™s offer.","service",""));
            }
        }
        List<ProviderDocuments.Title> result=new ArrayList<>(rows.values());result.sort(Comparator.comparing(ProviderDocuments.Title::name,String.CASE_INSENSITIVE_ORDER));return result;
    }
    Page personal(int menu,Diagnostics.Operation op)throws Exception{
        if(!api.hasVerifiedAccount())throw new PrimeApi.SignInRequired();
        api.profiles.ensure(op);
        if(menu==2)return titles(Request.get(HOME),menu,false,"progress","IN PROGRESS",op);
        try{Page direct=titles(Request.get(watchlistEntry.isEmpty()?"https://www.primevideo.com/mystuff/watchlist":watchlistEntry),menu,false,"watchlist","WATCHLIST",op);watchlistEntry=direct.source().address();api.log.event("watchlist_direct_entry","menu_watchlist","success",op,Diagnostics.object("membership_fresh",true,"confirmed_collection",true));return direct;}
        catch(PrimeApi.SignInRequired error){throw error;}catch(Exception error){op.check();watchlistEntry="";api.log.event("watchlist_direct_entry","menu_watchlist","failure",op,Diagnostics.object("bounded_rediscovery",true,"exception",Diagnostics.exception(error)));}
        PrimeApi.Reply landing=fetch(Request.get(HOME),op,"menu_watchlist_navigation");ProviderDocuments nav=document(landing,op,"watchlist_navigation_parse");
        String address="";for(JSONObject node:nav.nodes){String target=MenuDocuments.link(node,landing.address());if(target.isEmpty())continue;String path=MenuDocuments.path(target);if(path.equals("/mystuff")||path.equals("/mystuff/watchlist")||path.equals("/watchlist")){address=target;if(!path.equals("/mystuff"))break;}}
        if(address.isEmpty())throw new Unavailable("Amazon did not provide Watchlist navigation for this session. Save the diagnostic report.");
        PrimeApi.Reply reply=fetch(Request.get(address),op,"menu_watchlist");ProviderDocuments doc=document(reply,op,"watchlist_parse");
        for(JSONObject node:doc.nodes){String label=MenuDocuments.normalized(ProviderDocuments.first(node,"title","displayTitle","label","text"));String target=MenuDocuments.link(node,reply.address());
            if(Arrays.asList("watchlist","yourwatchlist","mywatchlist").contains(label)&&!target.isEmpty()&&!samePage(target,reply.address()))return titles(Request.get(target),4,false,"watchlist","WATCHLIST",op);
        }
        return parsed(Request.get(reply.address()),reply,doc,4,false,"watchlist","WATCHLIST",op);
    }
    private static boolean samePage(String a,String b){return URI.create(a).getHost().equals(URI.create(b).getHost())&&URI.create(a).getPath().equals(URI.create(b).getPath());}
    Page search(String phrase,Diagnostics.Operation op)throws Exception{
        if(phrase.isBlank()||phrase.length()>200)throw new IllegalArgumentException("Invalid search phrase");api.log.secret(phrase);
        PreparedSearch stored=preparedSearch;
        boolean prepared=stored!=null&&android.os.SystemClock.elapsedRealtime()-stored.preparedAt()<=300000;
        if(!prepared){prepareSearch(op);stored=preparedSearch;}
        op.check();if(stored==null)throw new InterruptedIOException("Search preparation cancelled");MenuDocuments.SearchForm form=stored.form();
        api.log.event("menu_search_form_ready","menu_search_form","success",op,Diagnostics.object("used_prepared_form",prepared,"form_age_ms",android.os.SystemClock.elapsedRealtime()-stored.preparedAt()));
        JSONObject values=new JSONObject(form.fields());Diagnostics.put(values,form.query(),phrase);Request request;
        if(form.method().equals("get"))request=Request.get(form.address()+(form.address().contains("?")?"&":"?")+new String(formData(values),StandardCharsets.UTF_8));
        else request=new Request(form.address(),values,stored.source(),false);
        return titles(request,5,false,"search","SEARCH RESULTS",op);
    }
    Page prepareSearch(Diagnostics.Operation op)throws Exception{
        long generation;synchronized(this){generation=searchGeneration;}
        PrimeApi.Reply home=fetch(Request.get(HOME),op,"menu_search_form");MenuDocuments.SearchForm form=MenuDocuments.search(home.text(),home.address());op.check();
        synchronized(this){if(generation!=searchGeneration)throw new InterruptedIOException("Search preparation superseded");preparedSearch=new PreparedSearch(form,home.address(),android.os.SystemClock.elapsedRealtime());}
        return landing(5,"SEARCH","Search the Prime Video catalog. Press OK to enter a title, actor, or keyword.");
    }
    synchronized void clearPrepared(){searchGeneration++;preparedSearch=null;seasonArtwork.clear();publicReads.clear();watchlistEntry="";refreshedArt.clear();artOwners.clear();}
    void close(){seasonArtwork.close();}
    Page more(Page page,Diagnostics.Operation op)throws Exception{
        if(page.next()==null)throw new IOException("No declared next page");
        Set<String> seen=new HashSet<>();for(ProviderDocuments.Title title:page.titles())seen.add(title.id());Page result=null;Request next=page.next();int duplicatePages=0;
        while(next!=null){op.check();result=next.all()!=null?all(next,page.menu(),page.heading(),op):titles(next,page.menu(),page.primeOnly(),page.kind(),page.heading(),op);boolean fresh=false;for(ProviderDocuments.Title title:result.titles())fresh|=!seen.contains(title.id());if(fresh||result.next()==null)return result;next=result.next();duplicatePages++;api.log.event("catalog_duplicate_page_skipped","menu_pagination","observed",op,Diagnostics.object("pages_skipped",duplicatePages,"cards",result.titles().size(),"continuation_retained",true));if(duplicatePages>=12)throw new Unavailable("Amazon repeatedly returned titles already loaded. Retry or save the diagnostic report.");}
        if(result==null)throw new IOException("Catalog continuation is missing");return result;
    }
    Page reload(Page page,Diagnostics.Operation op)throws Exception{
        if(page.kind().equals("recent"))return recent(page.menu(),op);if(page.kind().equals("genres"))return genres(page.menu(),op);if(page.kind().equals("services"))return extras(op);
        if(page.kind().equals("progress")||page.kind().equals("watchlist"))return personal(page.menu(),op);
        if(page.source()==null)return page;
        if(page.source().all()!=null)return all(page.source(),page.menu(),page.heading(),op);
        if(page.kind().equals("seasons")||page.kind().equals("episodes")){
            PrimeApi.Reply reply=fetch(page.source(),op,"menu_tv_reload");ProviderDocuments doc=document(reply,op,"tv_hierarchy_parse");
            List<ProviderDocuments.Title> rows=page.kind().equals("episodes")?MenuDocuments.episodes(doc,reply.address()):MenuDocuments.seasons(doc,reply.address(),page.titles().get(0));
            if(rows.isEmpty())throw new Unavailable("Amazon did not return this TV list. Save the diagnostic report.");
            Page result=new Page(rows,page.kind().equals("episodes")?episodeNext(doc,reply.address()):null,page.source(),page.menu(),page.kind(),page.heading(),"",false);ready(result,op,doc);return result;
        }
        return titles(page.source(),page.menu(),page.primeOnly(),page.kind(),page.heading(),op);
    }
    private Page titles(Request request,int menu,boolean primeOnly,String kind,String heading,Diagnostics.Operation op)throws Exception{
        Request current=request;int skipped=0;
        while(true){PrimeApi.Reply reply=fetch(current,op,current.collection()?"menu_collection_page":"menu_"+kind);ProviderDocuments doc=document(reply,op,"menu_title_parse");Page page=parsed(current,reply,doc,menu,primeOnly,kind,heading,op);
            if(!Arrays.asList("titles","search","recent").contains(kind)||!page.titles().isEmpty()||page.next()==null)return new Page(page.titles(),page.next(),request,menu,kind,heading,page.notice(),primeOnly);
            skipped++;api.log.event("catalog_filtered_page_advanced","menu_pagination","observed",op,Diagnostics.object("skipped_pages",skipped,"provider_continuation_present",true,"prime_filter",primeOnly));if(skipped>=12)throw new Unavailable("Amazon returned repeated pages without matching titles. Retry or save the diagnostic report.");current=page.next();
        }
    }
    private Page parsed(Request request,PrimeApi.Reply reply,ProviderDocuments doc,int menu,boolean primeOnly,String kind,String heading,Diagnostics.Operation op)throws Exception{
        boolean empty=false;String evidence="provider_catalog";ProviderDocuments scoped=doc;
        if(!request.collection()&&(kind.equals("progress")||kind.equals("watchlist"))){MenuDocuments.Scope scope=MenuDocuments.personal(doc,kind);scoped=scope.document();empty=scope.empty();evidence=scope.evidence();}
        else if(!request.collection()&&!kind.equals("services")){scoped=MenuDocuments.grid(doc,kind.equals("search"),menu==0||menu==1||menu==5||BrowseProtocol.applies(doc));evidence=scoped==doc?"provider_catalog":kind.equals("search")?"search_results_grid":"page_owned_grid";}
        List<ProviderDocuments.Title> cards=kind.equals("services")?services(scoped,reply.address()):kind.equals("episodes")?MenuDocuments.episodes(doc,reply.address()):MenuDocuments.cards(scoped,reply.address(),primeOnly?menu:-1,primeOnly);
        if(MenuDocuments.personalPage(doc,kind)!=null)api.log.event("menu_personal_page_context","menu_collection_discovery","observed",op,Diagnostics.object("scope",kind,"context_source","provider_watchlist_view","declared_native_page",true));
        Request next;String pagingNotice="";
        try{next=kind.equals("episodes")?episodeNext(doc,reply.address()):request.collection()?advance(request,doc,op):continuation(doc,scoped,reply.address(),kind);}
        catch(Unavailable error){if(cards.isEmpty()||!Arrays.asList("progress","watchlist").contains(kind))throw error;next=null;pagingNotice="More titles could not be loaded. Save the diagnostic report.";api.log.event("menu_pagination_unavailable","menu_collection_discovery","failure",op,Diagnostics.object("scope",kind,"readable_cards_retained",cards.size(),"structure",MenuDocuments.inventory(doc),"exception",Diagnostics.exception(error)));}
        if(next!=null&&next.collection())api.log.event("catalog_pagination_context","menu_collection_discovery","success",op,Diagnostics.object("scope",kind,"main_browser_protocol",BrowseProtocol.applies(doc),"widget_scheme",next.form().optString("widgetScheme"),"feature_scheme",next.form().optString("featureScheme"),"decoration_scheme",next.form().optString("decorationScheme"),"start_index",next.form().optInt("startIndex"),"page_type",next.form().optString("pageType"),"page_owned_grid",true));
        if(next==null&&!kind.equals("progress")&&!kind.equals("watchlist"))next=directNext(scoped,reply.address());
        if(cards.isEmpty()&&!empty&&!kind.equals("search")&&next==null)throw new Unavailable("Amazon returned no readable titles for this section. Save the diagnostic report.");
        String notice=cards.isEmpty()?(empty?kind.equals("watchlist")?"Your Watchlist is empty.":"No titles are currently in progress.":"No matching titles were returned."):pagingNotice;
        Page page=new Page(cards,next,request,menu,kind,heading,notice,primeOnly);api.log.event("menu_scope","menu_title_parse","success",op,Diagnostics.object("scope",evidence,"empty_confirmed",empty,"fresh_provider_request",true,"prime_filter",primeOnly));ready(page,op,scoped);return page;
    }
    private void ready(Page page,Diagnostics.Operation op,ProviderDocuments doc){api.log.event("menu_ready","menu_parse","success",op,Diagnostics.object("menu",page.menu(),"kind",page.kind(),"cards",page.titles().size(),"next_page",page.next()!=null,"prime_filter",page.primeOnly(),"structure",doc.facts()));}
    private static Request directNext(ProviderDocuments doc,String base){String next=doc.nextPage(base);return next.isEmpty()?null:Request.get(next);}
    private static Request episodeNext(ProviderDocuments doc,String base)throws Exception{
        LinkedHashSet<String> links=new LinkedHashSet<>();
        for(JSONObject state:doc.nodes){JSONObject list=state.optJSONObject("episodeList"),actions=list==null?null:list.optJSONObject("actions");if(actions==null)continue;
            String direct=new ProviderDocuments(actions.toString()).nextPage(base);if(!direct.isEmpty())links.add(direct);
            JSONArray pagination=actions.optJSONArray("pagination");if(pagination!=null)for(int i=0;i<pagination.length();i++){JSONObject item=pagination.optJSONObject(i);if(item==null||!"nextpage".equals(MenuDocuments.normalized(item.optString("tokenType"))))continue;String target=MenuDocuments.link(item,base);if(!target.isEmpty())links.add(target);}
        }
        if(links.size()>1)throw new Unavailable("Amazon returned conflicting episode pages. Save the diagnostic report.");return links.isEmpty()?null:Request.get(links.iterator().next());
    }
    private static final Set<String> CAPABILITY=Set.of("widgetScheme","decorationScheme","featureScheme","dynamicFeatures","variant");
    private static Request continuation(ProviderDocuments doc,String base,String scope)throws Exception{return continuation(doc,doc,base,scope);}
    private static Request continuation(ProviderDocuments doc,ProviderDocuments scoped,String base,String scope)throws Exception{
        JSONObject page=null,capability=null;List<JSONObject> grids=new ArrayList<>();
        for(JSONObject node:doc.nodes){if(node.optJSONObject("swiftPageParameters")!=null)page=node.optJSONObject("swiftPageParameters");if(node.optJSONObject("primeVideoCapability")!=null)capability=node.optJSONObject("primeVideoCapability");}
        if(!Arrays.asList("progress","watchlist","services").contains(scope)&&BrowseProtocol.applies(doc)){page=BrowseProtocol.body(doc).optJSONObject("swiftPageParameters");capability=BrowseProtocol.parameters(doc);}
        JSONObject nativePage=MenuDocuments.personalPage(doc,scope);if(nativePage!=null)page=nativePage;
        for(JSONObject node:scoped.nodes){
            boolean collection=scope.equals("progress")?Boolean.TRUE.equals(node.opt("isContinueWatching")):"Grid".equals(node.optString("containerType"));
            if(scope.equals("recent"))collection=Arrays.asList("Grid","StandardCarousel").contains(node.optString("containerType"));
            if(collection&&!node.optString("paginationServiceToken").isEmpty()&&!Boolean.FALSE.equals(node.opt("hasMoreItems")))grids.add(node);
        }
        if(grids.isEmpty())return null;if(grids.size()!=1||page==null||capability==null)throw new Unavailable("Amazon did not provide an unambiguous next page. Save the diagnostic report.");
        JSONObject grid=grids.get(0),form=new JSONObject();for(String key:CAPABILITY)if(capability.has(key))Diagnostics.put(form,key,capability.get(key));for(String key:new String[]{"pageType","pageId"})Diagnostics.put(form,key,page.opt(key));
        if(scope.equals("watchlist")){Diagnostics.put(form,"pageType","home");Diagnostics.put(form,"pageId","Watchlist");}
        if(scope.equals("watchlist"))Diagnostics.put(form,"myStuffViewType","watchlist");
        Diagnostics.put(form,"collectionType","Container");Diagnostics.put(form,"paginationTargetId",grid.opt("paginationTargetId"));Diagnostics.put(form,"serviceToken",grid.opt("paginationServiceToken"));Diagnostics.put(form,"startIndex",grid.opt("paginationStartIndex"));Diagnostics.put(form,"actionScheme","default");Diagnostics.put(form,"payloadScheme","default");if(grid.has("journeyIngressContext"))Diagnostics.put(form,"journeyIngressContext",grid.get("journeyIngressContext"));
        for(String key:new String[]{"pageType","pageId","paginationTargetId","serviceToken","widgetScheme","decorationScheme","featureScheme"})if(!(form.opt(key) instanceof String value)||value.isEmpty()||value.length()>32768)throw new Unavailable("Amazon returned incomplete pagination metadata. Save the diagnostic report.");
        if(!(form.opt("startIndex") instanceof Number)||form.optInt("startIndex",-1)<0)throw new IOException("Invalid collection start index");
        URI uri=URI.create(base);java.util.regex.Matcher region=java.util.regex.Pattern.compile("^(/region/[a-z]{2,4})(?:/|$)").matcher(uri.getPath());String prefix=region.find()?region.group(1):"";
        return new Request("https://"+uri.getHost()+prefix+"/api/paginateCollection",form,base,true);
    }
    private Request advance(Request request,ProviderDocuments doc,Diagnostics.Operation op)throws Exception{
        JSONObject root=doc.nodes.isEmpty()?new JSONObject():doc.nodes.get(0);Object more=root.opt("hasMoreItems");
        api.log.event("menu_pagination","menu_collection_parse","observed",op,Diagnostics.object("provider_has_more",more instanceof Boolean?more:null,"has_more_boolean",more instanceof Boolean,"entities",root.optJSONArray("entities")==null?0:root.optJSONArray("entities").length()));
        if(Boolean.FALSE.equals(more))return null;JSONObject pagination=root.optJSONObject("pagination");int index=root.optInt("startIndex",-1);
        if(!Boolean.TRUE.equals(more)||pagination==null||pagination.optString("serviceToken").isEmpty()||index<=request.form().getInt("startIndex"))throw new IOException("Unrecognized collection continuation");
        JSONObject form=new JSONObject(request.form().toString());Diagnostics.put(form,"startIndex",index);Diagnostics.put(form,"serviceToken",pagination.getString("serviceToken"));return new Request(request.address(),form,request.source(),true);
    }
}
