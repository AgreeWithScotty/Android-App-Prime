package com.smoothprime.privateapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Amazon-declared profile actions, confirmed through the real cookie-bound profile response. */
final class ProfileService {
    record Action(String address,JSONObject query) {}
    record Challenge(String title,Action action) {}
    record Profile(String id,String name,boolean selected,boolean primary,boolean kids,Action action,Challenge challenge,boolean allowed) {}
    record Snapshot(List<Profile> profiles,String activeId,String ownerId,String source) {
        Profile active(){return find(activeId);}
        Profile find(String id){for(Profile profile:profiles)if(profile.id().equals(id))return profile;return null;}
        String scope()throws Exception{return active()==null?"":hash("amazon-profile-v1\n"+ownerId+"\n"+activeId);}
    }
    static final class SelectionRequired extends IOException {SelectionRequired(){super("Amazon profile selection required");}}
    static final class Unavailable extends IOException {Unavailable(){super("Amazon profile response could not be verified");}}
    static final class PinRequired extends IOException {final Profile profile;PinRequired(Profile profile){super("Amazon profile PIN required");this.profile=profile;}}
    private final PrimeApi api;
    private final Context context;
    private final SharedPreferences preferences;
    private final Object stateLock=new Object();
    private final AtomicLong generation=new AtomicLong();
    private volatile Snapshot current;
    ProfileService(Context context,PrimeApi api){this.api=api;this.context=context.getApplicationContext();preferences=context.getSharedPreferences("amazon_profile",Context.MODE_PRIVATE);}
    static String resumeScope(Context context){return context.getSharedPreferences("amazon_profile",Context.MODE_PRIVATE).getString("confirmed_resume_scope","");}
    String confirmedScope(){return resumeScope(context);}
    String label(){Snapshot value=current;return value!=null&&value.active()!=null?value.active().name():api.hasVerifiedAccount()?preferences.getString("display_name",""):"";}
    void invalidate(boolean forgetLabel){synchronized(stateLock){generation.incrementAndGet();current=null;SharedPreferences.Editor edit=preferences.edit().remove("confirmed_resume_scope");if(forgetLabel)edit.remove("display_name");edit.apply();}}
    synchronized Snapshot ensure(Diagnostics.Operation op)throws Exception{
        op.check();Snapshot value=current;
        if(value==null)value=refresh(op);
        if(value.active()==null)throw new SelectionRequired();return value;
    }
    synchronized Snapshot refresh(Diagnostics.Operation op)throws Exception{
        long expected=generation.get();Snapshot value=read(op,expected);publish(value,op,expected);return value;
    }
    synchronized Snapshot select(String id,String pin,Diagnostics.Operation op)throws Exception{
        long expected=generation.get();Snapshot value=read(op,expected);Profile target=value.find(id);
        if(target==null)throw new Unavailable();
        if(id.equals(value.activeId())){publish(value,op,expected);return value;}
        if(!target.allowed()&&target.challenge()==null)throw new Unavailable();
        String proof="";
        if(target.challenge()!=null){
            if(pin==null||pin.isEmpty())throw new PinRequired(target);
            api.log.secret(pin);JSONObject fields=new JSONObject(target.challenge().action().query().toString());Diagnostics.put(fields,"pin",pin);
            PrimeApi.Reply reply=post(target.challenge().action(),fields,value.source(),op,"profile_pin_challenge");
            ProviderDocuments document=new ProviderDocuments(reply.text());
            for(JSONObject node:document.nodes)if(node.opt("pinProof") instanceof String text&&!text.isEmpty()){proof=text;break;}
            api.log.secret(proof);api.log.event("profile_pin_result","profile_pin_challenge",proof.isEmpty()?"failure":"success",op,Diagnostics.object("proof_present",!proof.isEmpty(),"protocol",document.facts()));
            if(proof.isEmpty())throw new Unavailable();
        }
        for(int attempt=0;attempt<(target.primary()&&!proof.isEmpty()?2:1);attempt++){
            check(op,expected);if(target.action()==null)throw new Unavailable();JSONObject fields=new JSONObject(target.action().query().toString());if(!proof.isEmpty())Diagnostics.put(fields,"pinProof",proof);
            post(target.action(),fields,value.source(),op,"profile_switch");CookieManager.getInstance().flush();
            value=read(op,expected);
            boolean matched=id.equals(value.activeId());api.log.event("profile_switch_verified","profile_switch_verification",matched?"success":"failure",op,Diagnostics.object("attempt",attempt+1,"requested_profile_selected",matched,"profiles",value.profiles().size(),"pin_challenge_used",!proof.isEmpty()));
            if(matched){publish(value,op,expected);return value;}
            target=value.find(id);if(target==null)throw new Unavailable();
        }throw new Unavailable();
    }
    private Snapshot read(Diagnostics.Operation op,long expected)throws Exception{
        check(op,expected);if(!api.hasVerifiedAccount())throw new PrimeApi.SignInRequired();
        if(api.account==null)api.discover(op);
        String origin=api.account.base();String address=origin+"/gp/video/profiles";
        PrimeApi.Reply reply=api.request(address,null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"profile_discovery",op,8*1024*1024);
        check(op,expected);if(!api.cookiePresent(reply.address()))throw new PrimeApi.SignInRequired();
        return parse(reply.text(),reply.address(),api.log,op);
    }
    private PrimeApi.Reply post(Action action,JSONObject values,String source,Diagnostics.Operation op,String stage)throws Exception{
        List<String> fields=new ArrayList<>();for(Iterator<String> keys=values.keys();keys.hasNext();){String key=keys.next();Object value=values.get(key);if(value instanceof JSONObject||value instanceof JSONArray)throw new Unavailable();String text=String.valueOf(value);api.log.secret(text);fields.add(URLEncoder.encode(key,"UTF-8")+"="+URLEncoder.encode(text,"UTF-8"));}
        return api.request(action.address(),String.join("&",fields).getBytes(StandardCharsets.UTF_8),PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest","Content-Type","application/x-www-form-urlencoded","Origin","https://"+URI.create(action.address()).getHost(),"Referer",source),stage,op,8*1024*1024);
    }
    private void check(Diagnostics.Operation op,long expected)throws IOException{op.check();if(expected!=generation.get())throw new InterruptedIOException("Profile generation changed");}
    private void publish(Snapshot value,Diagnostics.Operation op,long expected)throws Exception{
        check(op,expected);if(value.active()!=null)ResumeStore.bindLegacyOwner(context,value.scope(),api.log,op);
        synchronized(stateLock){check(op,expected);String scope=value.scope();SharedPreferences.Editor edit=preferences.edit();if(scope.isEmpty())edit.remove("confirmed_resume_scope").remove("display_name");else edit.putString("confirmed_resume_scope",scope).putString("display_name",value.active().name());
            boolean saved=edit.commit();api.log.event("profile_context_store","profile_context",saved?"success":"failure",op,Diagnostics.object("active_profile_verified",value.active()!=null,"profile_scoped_resume",!scope.isEmpty(),"generation",expected));if(!saved)throw new IOException("Profile context could not be saved");current=value;}
    }
    static Snapshot parse(String body,String source,Diagnostics log,Diagnostics.Operation op)throws Exception{
        if(!PrimeApi.website(source))throw new Unavailable();ProviderDocuments document=new ProviderDocuments(body);if(document.signInForm)throw new PrimeApi.SignInRequired();if(document.truncated)throw new Unavailable();
        Map<String,JSONObject> records=new LinkedHashMap<>();JSONObject permissions=null;
        for(JSONObject node:document.nodes){if(node.optJSONObject("editAndEnterPermissions")!=null)permissions=node.optJSONObject("editAndEnterPermissions");
            if(node.opt("id") instanceof String id&&!id.isBlank()&&node.opt("name") instanceof String&&node.optJSONObject("switchLink")!=null){if(records.size()>=12&&!records.containsKey(id))throw new Unavailable();JSONObject previous=records.putIfAbsent(id,node);if(previous!=null&&(!Objects.equals(previous.opt("isSelected"),node.opt("isSelected"))||!Objects.equals(previous.opt("isDefault"),node.opt("isDefault"))))throw new Unavailable();}}
        List<Profile> profiles=new ArrayList<>();String active="",owner="";int challenges=0;
        for(var row:records.entrySet()){
            JSONObject node=row.getValue();String id=row.getKey(),name=node.getString("name").strip();log.secret(id);log.secret(name);if(name.isEmpty()||id.length()>1024)throw new Unavailable();
            boolean selected=node.optBoolean("isSelected"),primary=node.optBoolean("isDefault");if(selected){if(!active.isEmpty())throw new Unavailable();active=id;}if(primary){if(!owner.isEmpty())throw new Unavailable();owner=id;}
            JSONObject permission=permissions==null?null:permissions.optJSONObject(id);JSONObject enter=permission==null?null:permission.optJSONObject("enterPermission");String decision=enter==null?permissions==null?"ALLOWED":"UNKNOWN":enter.optString("action");
            Challenge challenge=null;JSONObject challengeNode=enter==null?null:enter.optJSONObject("challenge");
            if(!"ALLOWED".equals(decision)&&challengeNode!=null){JSONObject next=challengeNode.optJSONObject("continueAction");Action action=action(next==null?null:next.optJSONObject("destructuredUrl"),source,log);if(action!=null){String title=challengeNode.optString("title","Enter Amazon profile PIN");log.secret(title);challenge=new Challenge(title,action);challenges++;}}
            Action action=action(node.optJSONObject("switchLink"),source,log);if(action==null||!id.equals(action.query().optString("pid")))throw new Unavailable();
            String age=node.optString("ageGroup").toLowerCase(Locale.ROOT);boolean kids=age.contains("kid")||age.contains("child")||node.optBoolean("isKidsProfile");
            profiles.add(new Profile(id,name,selected,primary,kids,action,challenge,"ALLOWED".equals(decision)));
        }
        log.event("profile_document","profile_parse",!profiles.isEmpty()&&!owner.isEmpty()?"success":"failure",op,Diagnostics.object("profiles",profiles.size(),"active_profile_present",!active.isEmpty(),"primary_profile_present",!owner.isEmpty(),"pin_challenges",challenges,"permissions_present",permissions!=null,"protocol",document.facts()));
        if(profiles.isEmpty()||owner.isEmpty())throw new Unavailable();return new Snapshot(List.copyOf(profiles),active,owner,source);
    }
    private static Action action(JSONObject value,String source,Diagnostics log)throws Exception{
        if(value==null||!(value.opt("partialURL") instanceof String path)||value.optJSONObject("query")==null)return null;
        URI original=URI.create(source),resolved=original.resolve(path);String address=resolved.toString();if(!PrimeApi.website(address)||!Objects.equals(original.getHost(),resolved.getHost()))throw new Unavailable();
        JSONObject query=new JSONObject(value.getJSONObject("query").toString());for(Iterator<String> keys=query.keys();keys.hasNext();){Object item=query.get(keys.next());if(item instanceof String text)log.secret(text);}
        return new Action(address,query);
    }
    static String hash(String value)throws Exception{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder result=new StringBuilder();for(byte b:bytes)result.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return result.toString();}
}
