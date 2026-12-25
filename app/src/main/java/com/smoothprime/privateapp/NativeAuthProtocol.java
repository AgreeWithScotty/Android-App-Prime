package com.smoothprime.privateapp;

import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Native form model adapted from Kodi prime_signin.py. Contains no rendered HTML. */
final class NativeAuthProtocol {
    record Prompt(String name,String label,String kind,boolean masked) {}
    record Choice(String name,String value,String label) {}
    record Form(String source,String target,String identity,List<Map.Entry<String,String>> fixed,List<Prompt> prompts,List<Choice> choices,boolean approval) {}
    record Page(String address,List<Form> forms,List<String> links,boolean signedIn,String image,String error,int httpStatus,String approvalStatus) {}
    private static final Set<String> CODES=Set.of("otpcode","otppin","verificationcode","cvf_otp_input","mfa_otp_code");
    private static final Set<String> CAPTCHA=Set.of("guess","cvf_captcha_input","field-keywords");
    private static Map.Entry<String,String> field(String name,String value){return new AbstractMap.SimpleImmutableEntry<>(name,value);}
    static boolean signInLink(String value){try{if(!PrimeApi.website(value))return false;URI uri=URI.create(value);String p=uri.getPath();Map<String,List<String>> q=new HashMap<>();for(String pair:Objects.toString(uri.getRawQuery(),"").split("&")){String[] parts=pair.split("=",2);String k=URLDecoder.decode(parts[0],StandardCharsets.UTF_8),v=parts.length==2?URLDecoder.decode(parts[1],StandardCharsets.UTF_8):"";q.computeIfAbsent(k,x->new ArrayList<>()).add(v);}for(String key:List.of("signout","logout"))for(String v:q.getOrDefault(key,List.of()))if(v.equals("1")||v.equalsIgnoreCase("true"))return false;for(String key:List.of("openid.return_to","returnUrl")){List<String> values=q.getOrDefault(key,List.of());if(values.size()>1||!values.isEmpty()&&!PrimeApi.website(uri.resolve(values.get(0)).toString()))return false;}return p.startsWith("/ap/signin")||p.startsWith("/auth-redirect")&&q.getOrDefault("signin",List.of()).equals(List.of("1"));}catch(Exception error){return false;}}
    static Page parse(NativeAuthTransport.Reply reply,PrimeApi api,Diagnostics.Operation op)throws Exception{
        String address=reply.address();Document doc=Jsoup.parse(new String(reply.body(),StandardCharsets.UTF_8),address);List<Form> forms=new ArrayList<>();List<String> links=new ArrayList<>();boolean signed=false;
        for(Element a:doc.select("a[href]")){String url=a.absUrl("href");if(links.size()<16&&signInLink(url)&&!links.contains(url))links.add(url);if(PrimeApi.website(url)&&(url.contains("signout=1")||url.contains("signin=0")||URI.create(url).getPath().startsWith("/ap/signout")))signed=true;}
        if(!doc.select("[data-automation-id=nav-active-profile-name]").isEmpty())signed=true;
        if(!signed){ProviderDocuments structure=new ProviderDocuments(new String(reply.body(),StandardCharsets.UTF_8));signed=structure.signedIn;}
        Element security=doc.selectFirst("img#auth-captcha-image,img[id*=captcha],img[alt*=captcha]");String image=security==null?"":security.absUrl("src");Element error=doc.selectFirst("#auth-error-message-box .a-alert-content,#auth-warning-message-box .a-alert-content,.cvf-widget-alert-message");String errorText=error==null?"":api.log.safeMessage(error.text());String approvalStatus="";Element status=doc.selectFirst("input[name=transactionApprovalStatus]");if(status!=null)approvalStatus=status.val();
        JSONArray inventory=new JSONArray();for(Element candidate:doc.select("form")){
            if(!(candidate instanceof FormElement form)||!form.attr("method").equalsIgnoreCase("post"))continue;String target=form.hasAttr("action")?form.absUrl("action"):address;String id=form.id().isEmpty()?form.attr("name"):form.id();boolean approval=id.equals("pollingForm"),supported=NativeAuthTransport.authAction(address,target);List<Map.Entry<String,String>> fixed=new ArrayList<>();List<Prompt> prompts=new ArrayList<>();List<Choice> choices=new ArrayList<>();Map.Entry<String,String> submit=null;
            for(Element input:form.elements()){
                String name=input.attr("name"),type=input.attr("type").toLowerCase(Locale.ROOT);if(name.isEmpty()||input.hasAttr("disabled"))continue;if(input.id().equals("ap-credential-autofill-hint"))continue;
                if(input.normalName().equals("select")){if(!name.equals("countryCode")){supported=false;continue;}Element option=input.selectFirst("option[selected]");if(option==null)option=input.selectFirst("option");if(option!=null)fixed.add(field(name,option.val()));continue;}
                if(input.normalName().equals("button")&&type.isEmpty())type="submit";if(type.isEmpty())type="text";
                if(type.equals("hidden")){fixed.add(field(name,input.val()));api.log.secret(input.val());}
                else if(type.equals("submit")){if(submit==null)submit=field(name,input.val());}
                else if(Set.of("button","reset","image").contains(type)){}
                else if(type.equals("checkbox")){if(input.hasAttr("checked"))fixed.add(field(name,input.val()));}
                else if(type.equals("radio")){String label=input.attr("aria-label");for(Element l:doc.select("label[for]"))if(l.attr("for").equals(input.id())){label=l.text();break;}if(label.isEmpty()&&input.parent()!=null)label=input.parent().text();choices.add(new Choice(name,input.val(),label.length()>180?label.substring(0,180):label));}
                else if(CAPTCHA.contains(name))prompts.add(new Prompt(name,"Security image characters","captcha",false));
                else if(CODES.contains(name.toLowerCase(Locale.ROOT))||input.attr("autocomplete").equals("one-time-code")||name.equals("code")&&(Set.of("fwcim-form","verification-code-form","auth-mfa-form").contains(id)||input.id().equals("cvf-input-code")))prompts.add(new Prompt(name,"Amazon verification code","code",true));
                else if(name.equals("email")&&Set.of("email","text","tel").contains(type))prompts.add(new Prompt(name,"Email or mobile number","email",false));
                else if(name.equals("password")&&type.equals("password"))prompts.add(new Prompt(name,"Password","password",true));
                else if(!input.hasAttr("hidden"))supported=false;
            }
            if(submit!=null)fixed.add(submit);inventory.put(Diagnostics.object("same_origin_account_action",NativeAuthTransport.authAction(address,target),"hidden_fields",fixed.size(),"prompts",new JSONArray(prompts.stream().map(Prompt::kind).toList()),"choices",choices.size(),"approval",approval,"supported",supported));
            if(supported&&(!prompts.isEmpty()||!choices.isEmpty()||approval))forms.add(new Form(address,target,id,List.copyOf(fixed),List.copyOf(prompts),List.copyOf(choices),approval));
        }
        api.log.event("native_signin_form_inventory","native_signin_parse","observed",op,Diagnostics.object("http_status",reply.status(),"route",Diagnostics.route(address),"document_bytes",reply.body().length,"forms",inventory,"usable_forms",forms.size(),"declared_signin_links",links.size(),"signed_navigation",signed,"security_image_present",!image.isEmpty(),"provider_error_present",!errorText.isEmpty(),"approval_status_present",!approvalStatus.isEmpty()));
        return new Page(address,List.copyOf(forms),List.copyOf(links),signed,image,errorText,reply.status(),approvalStatus);
    }
    static List<Map.Entry<String,String>> submission(Form form,Map<String,String> values){List<Map.Entry<String,String>> result=new ArrayList<>(form.fixed());for(var entry:values.entrySet()){result.removeIf(f->f.getKey().equals(entry.getKey()));result.add(field(entry.getKey(),entry.getValue()));}return result;}
}
