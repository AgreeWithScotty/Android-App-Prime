package com.smoothprime.privateapp;

import android.net.Uri;
import java.util.*;

/** Bounded declared GET navigation only; credentials/forms remain inside WebView. */
final class SignInNavigation {
    private final Set<String> visited=new HashSet<>();private int followed;
    static boolean allowed(String target){
        try{
            if(!PrimeApi.website(target))return false;Uri uri=Uri.parse(target);String path=uri.getPath();if(uri.getUserInfo()!=null||path==null)return false;
            path=path.replaceFirst("^/region/[a-z]{2,4}(?=/|$)","").replaceFirst("/$","");
            for(String name:new String[]{"signout","logout"})for(String value:uri.getQueryParameters(name))if(value.equals("1")||value.equalsIgnoreCase("true"))return false;
            boolean auth=path.equals("/auth-redirect")||path.startsWith("/auth-redirect/ref="),form=path.equals("/ap/signin")||path.startsWith("/ap/signin/ref=");
            if(!form&&!(auth&&uri.getQueryParameters("signin").equals(List.of("1"))))return false;
            for(String name:new String[]{"openid.return_to","return_to","returnUrl","redirect_uri"}){List<String> values=uri.getQueryParameters(name);if(values.size()>1)return false;if(!values.isEmpty()){String destination=java.net.URI.create(target).resolve(values.get(0)).toString();if(!PrimeApi.website(destination)||Uri.parse(destination).getUserInfo()!=null)return false;}}
            return true;
        }catch(RuntimeException invalid){return false;}
    }
    String next(String current,List<String> anchors){if(followed>=3)return "";visited.add(current);for(String target:anchors)if(allowed(target)&&visited.add(target)){followed++;return target;}return "";}
    int followed(){return followed;}
}
