package com.smoothprime.privateapp;

import org.json.*;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

/** Bounded JSON traversal ported from the current Smooth Prime provider reader. */
final class ProviderDocuments {
    record Located(JSONObject value,List<Object> path) {}
    record Feature(String title,String envelope,boolean canonicalAlias,String identityBinding,int ordinal,int candidates) {}
    record Preview(String title,String envelope,String binding) {}
    record Title(String id,String name,String detail,String image,String hero,String plot,String type,String year,String logo,WatchState watch) {
        Title withWatch(WatchState value){return new Title(id,name,detail,image,hero,plot,type,year,logo,value);}
        Title(String id,String name,String detail,String image,String hero,String plot,String type,String year,String logo){this(id,name,detail,image,hero,plot,type,year,logo,WatchState.UNKNOWN);}
        Title(String id,String name,String detail,String image,String hero,String plot,String type,String year){this(id,name,detail,image,hero,plot,type,year,"");}
    }
    final List<JSONObject> nodes=new ArrayList<>();
    final List<Located> locations=new ArrayList<>();
    int scripts,parseFailures; boolean truncated, signedIn, signInForm;
    int catalogBareHostLinks,catalogHtmlAmpersandLinks;
    private static final Pattern SCRIPTS=Pattern.compile("<script\\b([^>]*)>(.*?)</script\\s*>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL);
    private static final Pattern DETAIL=Pattern.compile("/(?:detail|dp)/([A-Za-z0-9][A-Za-z0-9_.:-]{0,127})(?:/|$)");
    ProviderDocuments(String body) throws JSONException {
        String trim=body.trim();
        if(trim.startsWith("{")||trim.startsWith("["))add(new JSONTokener(trim).nextValue());
        else {
            Matcher m=SCRIPTS.matcher(body);
            while(m.find()){
                String attrs=m.group(1).toLowerCase(Locale.ROOT);
                if(!attrs.contains("application/json")&&!attrs.contains("application/ld+json")&&!attrs.contains("text/template")&&!attrs.contains("a-state"))continue;
                scripts++;try{add(new JSONTokener(m.group(2)).nextValue());}catch(JSONException e){parseFailures++;}
            }
        }
        signInForm=Pattern.compile("<input[^>]+type\\s*=\\s*['\"]password",Pattern.CASE_INSENSITIVE).matcher(body).find();
        signedIn=Pattern.compile("href\\s*=\\s*['\"][^'\"]*(?:/ap/signout|/gp/flex/sign-out|signout=1|signin=0)",Pattern.CASE_INSENSITIVE).matcher(body).find()
            ||Pattern.compile("data-automation-id\\s*=\\s*['\"]nav-active-profile-name['\"]",Pattern.CASE_INSENSITIVE).matcher(body).find();
        for(JSONObject n:nodes){
            for(String key:new String[]{"isAuthenticated","isSignedIn","isLoggedIn"})if(Boolean.TRUE.equals(n.opt(key)))signedIn=true;
            JSONObject request=n.optJSONObject("RequestContext");String customer=request==null?"":request.optString("customerID","");
            if(!customer.isEmpty()&&!Arrays.asList("0","null","undefined").contains(customer.toLowerCase(Locale.ROOT)))signedIn=true;
        }
    }
    private void add(Object root){
        ArrayDeque<Object[]> stack=new ArrayDeque<>();stack.push(new Object[]{root,0,Collections.emptyList()});int visited=0;
        while(!stack.isEmpty()){
            Object[] entry=stack.pop();Object value=entry[0];int depth=(int)entry[1];
            @SuppressWarnings("unchecked") List<Object> path=(List<Object>)entry[2];
            if(++visited>100000||nodes.size()>60000){truncated=true;break;}
            if(depth>40){truncated=true;continue;}
            if(value instanceof JSONObject o){
                nodes.add(o);locations.add(new Located(o,path));List<String> keys=new ArrayList<>();o.keys().forEachRemaining(keys::add);
                for(int i=keys.size()-1;i>=0;i--){String key=keys.get(i);Object v=o.opt(key);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,depth+1,child(path,key)});}
            }else if(value instanceof JSONArray a)for(int i=a.length()-1;i>=0;i--){Object v=a.opt(i);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,depth+1,child(path,i)});}
        }
    }
    private static List<Object> child(List<Object> path,Object key){List<Object> result=new ArrayList<>(path);result.add(key);return result;}
    Feature feature(String identifier)throws java.io.IOException{
        record Candidate(String title,String envelope,boolean alias,String binding,int score,int ordinal) {}
        List<Candidate> candidates=new ArrayList<>();
        for(Located located:locations){JSONObject node=located.value();List<Object> path=located.path();
            Object opaque=node.opt("playbackEnvelope");if(opaque instanceof JSONObject wrapper)opaque=first(wrapper,"envelope","playbackEnvelope","value");
            String title=first(node,"playbackID","titleID");
            boolean feature="Feature".equals(node.optString("videoMaterialType"))||Boolean.FALSE.equals(node.opt("isTrailer"));
            boolean mainPrimary=path.size()>6&&path.subList(0,5).equals(Arrays.asList("body","atf","state","action","atf"))&&"primaryActions".equals(path.get(6));
            boolean alias=title.startsWith("amzn1.dv.gti.")&&mainPrimary&&title.equals(path.get(5));
            String declaredUrl=resolve("https://www.primevideo.com",node.optString("playbackURL",""));
            boolean declaredLink=mainPrimary&&PrimeApi.website(declaredUrl)&&Objects.equals(id(declaredUrl),identifier);
            if(!feature||Boolean.TRUE.equals(node.opt("isTrailer"))||"Trailer".equals(node.optString("videoMaterialType"))||!(opaque instanceof String envelope)||envelope.isEmpty()||envelope.length()>1024*1024||title.isEmpty()
                ||!(title.equals(identifier)||path.contains(identifier)||alias||declaredLink)||path.contains("secondaryActions")||path.contains("autoplayTrailerHero")||(!title.equals(identifier)&&!title.startsWith("amzn1.dv.gti.")))continue;
            String entitlement=node.optString("entitlementType");
            int score=(path.contains("primaryActions")?0:4)+(title.equals(identifier)?0:2)+(Arrays.asList("PRIME","PURCHASE","RENTAL","SUBSCRIPTION","FREE").contains(entitlement)?0:1);
            String binding=title.equals(identifier)?"exact_playback_id":path.contains(identifier)?"selected_path_identity":alias?"canonical_main_page_alias":"provider_primary_playback_link";
            candidates.add(new Candidate(title,envelope,alias,binding,score,candidates.size()));
        }
        candidates.sort(Comparator.comparingInt(Candidate::score));
        if(candidates.isEmpty())throw new java.io.IOException("The selected title has no provider feature playback envelope");
        Candidate best=candidates.get(0);
        for(Candidate c:candidates)if(c.score()==best.score()&&!c.title().equals(best.title()))throw new java.io.IOException("The selected page has conflicting feature identities");
        return new Feature(best.title(),best.envelope(),best.alias(),best.binding(),best.ordinal(),candidates.size());
    }
    /** Only the selected page's own hero/action can supply a browsing preview. */
    Preview preview(){
        for(Located located:locations){
            if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value();String page=state.optString("pageTitleId","");if(page.isEmpty())return null;
            JSONObject heroes=state.optJSONObject("autoplayTrailerHero"),hero=heroes==null?null:heroes.optJSONObject(page);
            if(hero!=null){
                if(!Boolean.TRUE.equals(hero.opt("isTrailerAutoplayEnabled")))return null;
                return previewEnvelope(hero,"playbackId","selected_page_autoplay_hero");
            }
            JSONObject action=state.optJSONObject("action"),above=action==null?null:action.optJSONObject("atf"),own=above==null?null:above.optJSONObject(page);
            JSONArray secondary=own==null?null:own.optJSONArray("secondaryActions");if(secondary==null)return null;
            for(int i=0;i<secondary.length();i++){
                JSONObject item=secondary.optJSONObject(i),payload=item==null?null:item.optJSONObject("payload"),playback=payload==null?null:payload.optJSONObject("playback");
                if(playback!=null&&"Trailer".equals(playback.optString("videoMaterialType"))&&Boolean.TRUE.equals(playback.opt("isTrailer"))){
                    Preview preview=previewEnvelope(playback,"playbackID","selected_page_trailer_action");if(preview!=null)return preview;
                }
            }
            return null;
        }
        return null;
    }
    JSONObject previewFacts(){
        for(Located located:locations){if(!located.path().equals(Arrays.asList("body","atf","state")))continue;
            JSONObject state=located.value();String page=state.optString("pageTitleId","");JSONObject heroes=state.optJSONObject("autoplayTrailerHero"),hero=heroes==null?null:heroes.optJSONObject(page);
            JSONObject action=state.optJSONObject("action"),above=action==null?null:action.optJSONObject("atf"),own=above==null?null:above.optJSONObject(page);JSONArray secondary=own==null?null:own.optJSONArray("secondaryActions");int trailers=0;
            if(secondary!=null)for(int i=0;i<secondary.length();i++){JSONObject item=secondary.optJSONObject(i),payload=item==null?null:item.optJSONObject("payload"),play=payload==null?null:payload.optJSONObject("playback");if(play!=null&&"Trailer".equals(play.optString("videoMaterialType"))&&Boolean.TRUE.equals(play.opt("isTrailer")))trailers++;}
            return Diagnostics.object("main_state_present",true,"page_identity_present",!page.isEmpty(),"own_hero_present",hero!=null,"autoplay_enabled",hero==null?null:hero.opt("isTrailerAutoplayEnabled"),"own_trailer_actions",trailers,"bounded_traversal_truncated",truncated);
        }return Diagnostics.object("main_state_present",false,"bounded_traversal_truncated",truncated);
    }
    private static Preview previewEnvelope(JSONObject node,String idKey,String binding){
        Object opaque=node.opt("playbackEnvelope");if(opaque instanceof JSONObject wrapper)opaque=first(wrapper,"envelope","playbackEnvelope","value");
        String id=node.optString(idKey,"");
        return id.isEmpty()||id.length()>256||!(opaque instanceof String envelope)||envelope.isEmpty()||envelope.length()>1024*1024?null:new Preview(id,envelope,binding);
    }
    JSONObject featureFacts(String identifier){
        int envelopes=0,features=0,primary=0,exact=0,mainAliases=0;
        for(Located located:locations){JSONObject node=located.value();if(!node.has("playbackEnvelope"))continue;envelopes++;
            String title=first(node,"playbackID","titleID");List<Object> path=located.path();
            if(Boolean.FALSE.equals(node.opt("isTrailer"))||"Feature".equals(node.optString("videoMaterialType")))features++;
            if(path.contains("primaryActions"))primary++;if(title.equals(identifier))exact++;
            if(title.startsWith("amzn1.dv.gti.")&&path.size()>6&&path.subList(0,5).equals(Arrays.asList("body","atf","state","action","atf"))&&title.equals(path.get(5))&&"primaryActions".equals(path.get(6)))mainAliases++;
        }
        return Diagnostics.object("envelope_nodes",envelopes,"feature_nodes",features,"primary_action_nodes",primary,"exact_playback_ids",exact,"canonical_main_page_aliases",mainAliases);
    }
    List<Title> catalog(String base){
        catalogBareHostLinks=0;catalogHtmlAmpersandLinks=0;
        LinkedHashMap<String,Title> found=new LinkedHashMap<>();
        for(JSONObject n:nodes){
            String detail="";
            for(String key:new String[]{"detailUrl","detailURL","detailPageUrl","href","url","link","titleLink"}){
                String v=text(n.opt(key));if(n.opt(key) instanceof JSONObject o)v=first(o,"href","url");
                String resolved=resolve(base,v);if(id(resolved)!=null&&PrimeApi.website(resolved)){
                    detail=resolved;String decoded=urlText(v);
                    if(!decoded.equals(v))catalogHtmlAmpersandLinks++;
                    if(resolved.equals("https://"+decoded))catalogBareHostLinks++;
                    break;
                }
            }
            if(detail.isEmpty())continue;
            String name=first(n,"title","displayTitle","heading","name","label");if(name.isEmpty())continue;
            String image=image(n.opt("images"),new String[]{"landscape","packshot","thumbnail","thumb","wide"},0);
            if(image.isEmpty())for(String k:new String[]{"image","imageUrl","imageURL","imageUrls","packshot","artwork","artmeta"}){image=image(n.opt(k),new String[]{},0);if(!image.isEmpty())break;}
            String type=first(n,"titleType","entityType","contentType","catalogType","mediaType").toLowerCase(Locale.ROOT);
            if(image.isEmpty() && !n.has("titleID")&&!n.has("titleId"))continue;
            String hero=image(n.opt("images"),new String[]{"heroshot","hero","fanart","background","backdrop"},0);
            Title title=new Title(id(detail),name,detail,image,hero,first(n,"synopsis","plot","description","shortSynopsis"),type,first(n,"releaseYear","year"),"",WatchState.parse(n));
            Title old=found.get(title.id());found.put(title.id(),old==null?title:(old.plot().length()<title.plot().length()?title:old).withWatch(old.watch().fill(title.watch())));
        }
        return new ArrayList<>(found.values());
    }
    JSONObject catalogLinkFacts(){return Diagnostics.object("schemeless_website_links",catalogBareHostLinks,"html_ampersand_links",catalogHtmlAmpersandLinks,"resolution","provider_declared_https_host_and_html_ampersands");}
    String nextPage(String base){
        for(JSONObject n:nodes){
            if(Boolean.FALSE.equals(n.opt("hasMoreItems")))continue;
            for(String key:new String[]{"nextPageUrl","nextPageURL","nextPage","paginationTargetUrl"}){
                String raw=text(n.opt(key));if(n.opt(key) instanceof JSONObject o)raw=first(o,"href","url");
                if(!(raw.startsWith("/")||raw.startsWith("https://")||raw.startsWith("?")))continue;
                String url=resolve(base,raw);if(PrimeApi.website(url))return url;
            }
        }
        return "";
    }
    String moviesLink(String base){
        for(JSONObject n:nodes){
            String href=first(n,"href","url");String resolved=resolve(base,href);
            try{String path=new URI(resolved).getPath();if(PrimeApi.website(resolved)&&path.contains("/storefront/subscription/prime"))return resolved;}catch(Exception ignored){}
        }
        return "";
    }
    String field(String... keys){for(JSONObject n:nodes){String result=first(n,keys);if(!result.isEmpty())return result;}return "";}
    JSONObject facts(){return Diagnostics.object("json_nodes",nodes.size(),"scripts",scripts,"script_decode_failures",parseFailures,
        "traversal_limited",truncated,"signed_in_navigation",signedIn,"password_form",signInForm);}
    static String text(Object value){
        if(value instanceof String s)return s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").trim();
        if(value instanceof Number)return value.toString();
        if(value instanceof JSONObject o)for(String k:new String[]{"text","value","title","label"})if(o.opt(k) instanceof String s)return s.trim();
        return "";
    }
    static String first(JSONObject node,String... keys){for(String k:keys){String v=text(node.opt(k));if(!v.isEmpty())return v;}return "";}
    static String id(String url){try{Matcher m=DETAIL.matcher(new URI(url).getPath());return m.find()?m.group(1):null;}catch(Exception e){return null;}}
    private static String urlText(String link){return link.replace("&amp;","&").replace("&AMP;","&").replace("&#38;","&").replace("&#x26;","&").replace("&#X26;","&");}
    static String resolve(String base,String link){
        if(link==null||link.isEmpty()||link.contains("\\"))return "";
        try{
            String decoded=urlText(link);URI target=new URI(decoded);
            // The catalog also emits www.primevideo.com/detail/... without a
            // scheme. Its declared website is the authority, not a path segment.
            if(target.getScheme()==null&&target.getRawAuthority()==null&&PrimeApi.website("https://"+decoded))return "https://"+decoded;
            return new URI(base).resolve(target).toString();
        }catch(Exception e){return "";}
    }
    static String image(Object value,String[] preferred,int depth){
        if(depth>7)return "";
        if(value instanceof String s)return PrimeApi.imageUrl(s)?s:"";
        if(value instanceof JSONObject o){
            for(String key:preferred){String v=image(o.opt(key),new String[]{},depth+1);if(!v.isEmpty())return v;}
            // A hero request must not quietly use an unrelated packshot.
            if(preferred.length>0 && Arrays.asList(preferred).contains("heroshot"))return "";
            for(String key:new String[]{"url","imageUrl","src","imageURL"}){String v=image(o.opt(key),new String[]{},depth+1);if(!v.isEmpty())return v;}
            Iterator<String> keys=o.keys();while(keys.hasNext()){String v=image(o.opt(keys.next()),new String[]{},depth+1);if(!v.isEmpty())return v;}
        }else if(value instanceof JSONArray a)for(int i=0;i<a.length();i++){String v=image(a.opt(i),new String[]{},depth+1);if(!v.isEmpty())return v;}
        return "";
    }
}
