package com.smoothprime.privateapp;

import org.json.*;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

/** Bounded JSON traversal ported from the current Smooth Prime provider reader. */
final class ProviderDocuments {
    record Node(JSONObject value,int depth) {}
    record Title(String id,String name,String detail,String image,String hero,String plot,String type,String year) {}
    final List<JSONObject> nodes=new ArrayList<>();
    int scripts,parseFailures; boolean truncated, signedIn, signInForm;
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
        ArrayDeque<Object[]> stack=new ArrayDeque<>();stack.push(new Object[]{root,0});int visited=0;
        while(!stack.isEmpty()){
            Object[] entry=stack.pop();Object value=entry[0];int depth=(int)entry[1];
            if(++visited>100000||nodes.size()>60000){truncated=true;break;}
            if(depth>40){truncated=true;continue;}
            if(value instanceof JSONObject o){
                nodes.add(o);List<String> keys=new ArrayList<>();o.keys().forEachRemaining(keys::add);
                for(int i=keys.size()-1;i>=0;i--){Object v=o.opt(keys.get(i));if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,depth+1});}
            }else if(value instanceof JSONArray a)for(int i=a.length()-1;i>=0;i--){Object v=a.opt(i);if(v instanceof JSONObject||v instanceof JSONArray)stack.push(new Object[]{v,depth+1});}
        }
    }
    List<Title> catalog(String base){
        LinkedHashMap<String,Title> found=new LinkedHashMap<>();
        for(JSONObject n:nodes){
            String detail="";
            for(String key:new String[]{"detailUrl","detailURL","detailPageUrl","href","url","link","titleLink"}){
                String v=text(n.opt(key));if(n.opt(key) instanceof JSONObject o)v=first(o,"href","url");
                String resolved=resolve(base,v);if(id(resolved)!=null&&PrimeApi.website(resolved)){detail=resolved;break;}
            }
            if(detail.isEmpty())continue;
            String name=first(n,"title","displayTitle","heading","name","label");if(name.isEmpty())continue;
            String image=image(n.opt("images"),new String[]{"landscape","packshot","thumbnail","thumb","wide"},0);
            if(image.isEmpty())for(String k:new String[]{"image","imageUrl","imageURL","imageUrls","packshot","artwork","artmeta"}){image=image(n.opt(k),new String[]{},0);if(!image.isEmpty())break;}
            String type=first(n,"titleType","entityType","contentType","catalogType","mediaType").toLowerCase(Locale.ROOT);
            if(image.isEmpty() && !n.has("titleID")&&!n.has("titleId"))continue;
            String hero=image(n.opt("images"),new String[]{"heroshot","hero","fanart","background","backdrop"},0);
            Title title=new Title(id(detail),name,detail,image,hero,first(n,"synopsis","plot","description","shortSynopsis"),type,first(n,"releaseYear","year"));
            Title old=found.get(title.id());if(old==null||old.plot().length()<title.plot().length())found.put(title.id(),title);
        }
        return new ArrayList<>(found.values());
    }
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
    static String resolve(String base,String link){if(link==null||link.isEmpty()||link.contains("\\"))return "";try{return new URI(base).resolve(link).toString();}catch(Exception e){return "";}}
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
