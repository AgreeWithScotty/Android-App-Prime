package com.smoothprime.privateapp;

import org.json.*;
import java.io.IOException;
import java.util.*;

/** Main browser Browse/Search contract, verified against Amazon's current client (2026-12-12).
 * sitewide-alexa.primeVideoCapability belongs to Alexa and must never paginate these grids. */
final class BrowseProtocol {
    private static final String[][] WIDGETS={
        {"PV_WEB_EXPLORE_WIDGET_SCHEME_V51_UPGRADE_1506319","web-explore-v51"},
        {"PV_WEB_ALEXA_WIDGET_SCHEME_1495491","web-explore-v49"},
        {"DV_WEB_SPORTS_FAVORITES_WIDGET_SCHEME_1489118","web-explore-v48"},
        {"DV_WEB_UPVERSION_TAPS_DATUMS_1482034","web-explore-v47"},
        {"DV_WEB_LINEAR_SEARCH_EXPLORE_SCHEME_1459604","web-explore-v46"},
        {"DV_WEB_MULTI_HVM_SUPPORTED_1454411","web-explore-v45"},
        {"DV_WEB_LINEAR_AGE_RESTRICTION_SIGN_IN_EXPLORE_SCHEME_1445266","web-explore-v44"},
        {"isCrwRedesignEnabled","web-explore-v42"},
        {"PV_WEB_STERLING_SPONSORED_LABEL_1438224","web-explore-v41"},
        {"PV_WEB_COMMON_SENSE_MEDIA_KIDS_PROFILE_1422829","web-explore-v40"},
        {"DV_WEB_LINEAR_VMVPD_EXPLORE_SCHEME_1407946","web-explore-v39"}};
    static JSONObject body(ProviderDocuments doc){for(ProviderDocuments.Located entry:doc.locations)if(entry.path().equals(List.of("body")))return entry.value();return null;}
    static JSONObject store(ProviderDocuments doc){for(ProviderDocuments.Located entry:doc.locations)if(entry.path().equals(List.of("globalStore")))return entry.value();return null;}
    static boolean applies(ProviderDocuments doc){JSONObject body=body(doc),page=body==null?null:body.optJSONObject("swiftPageParameters");return page!=null&&Arrays.asList("browse","search").contains(page.optString("pageType"));}
    static JSONObject parameters(ProviderDocuments doc)throws IOException{
        JSONObject store=store(doc),body=body(doc),flags=store==null?null:store.optJSONObject("FeaturePivots"),context=store==null?null:store.optJSONObject("RequestContext");
        if(flags==null||context==null||body==null)throw new IOException("Main browser pagination context is missing");
        String site=store.optString("SiteVariant","").toLowerCase(Locale.ROOT),ua=context.optString("userAgent","").toLowerCase(Locale.ROOT),variant;
        if(site.contains("tablet"))variant="tabletDefault";
        else if(site.contains("mobile")||site.contains("phone"))variant=ua.contains("android")?"mobileAndroid":"mobileDefault";
        else variant=ua.contains("windows")?"desktopWindows":ua.contains("macintosh")?"desktopOSX":ua.contains("linux")?"desktopLinux":"desktopDefault";
        String widget="web-explore-v38";for(String[] flag:WIDGETS)if(Boolean.TRUE.equals(flags.opt(flag[0]))){widget=flag[1];break;}
        if(Arrays.asList("T1","T2").contains(flags.optString("PV_WEB_LIGHTHOUSE_1438707")))widget="web-explore-v49";
        JSONArray dynamic=new JSONArray();for(String flag:new String[]{"integration","CLIENT_DECORATION_ENABLE_DAAPI","CleanSlate","EpgContainerPagination","ENABLE_GPCI","SupportsImageTextLinkTextInStandardHero","Remaster","SupportsChannelWidget","PromotionalBannerSupported","RemoveFromContinueWatching","SearchChannelBundles","SupportChannelItemDecoration","TvodMovieBundles"})dynamic.put(flag);
        if(!variant.equals("tabletDefault"))dynamic.put("ENABLE_DRAPER_CONTENT");
        if(variant.startsWith("mobile")||variant.equals("tabletDefault"))dynamic.put("MobileDynamicOverlaySupported");
        JSONObject switches=body.optJSONObject("requestFeatureSwitches");if(switches!=null){if(switches.optBoolean("HorizontalPagination"))dynamic.put("HorizontalPagination");if(switches.optBoolean("isSportsHeroImageryEnabled"))dynamic.put("HERO_IMAGE_OPTIONAL");}
        if(flags.optBoolean("DV_WEB_LINEAR_STATION_FAVORITING_1356611"))dynamic.put("LinearFavoritesSupported");
        if(flags.optBoolean("DV_WEB_LINEAR_VMVPD_RECORDING_CARD_1405557"))dynamic.put("RecordingCardSupported");
        if(Arrays.asList("T1","T2").contains(flags.optString("PV_WEB_LIGHTHOUSE_1438707")))for(String feature:new String[]{"ReturnCarouselActions","EnablePromptRibbon","LighthouseEnabled"})dynamic.put(feature);
        JSONObject page=body.optJSONObject("swiftPageParameters");if(page!=null&&page.optString("pageType").equals("search")&&flags.optBoolean("DV_WEB_LINEAR_SEARCH_1434133")){dynamic.put("LinearAirings");dynamic.put("LinearAiringsOnNow");}
        return Diagnostics.object("widgetScheme",widget,"decorationScheme",context.optString("domain").equals("Retail")?"web-liveFDP-decoration-asins-v2":"web-search-decoration-tournaments-v2","featureScheme","web-search-v4","dynamicFeatures",dynamic,"variant",variant);
    }
    /** Only the page-owned shelf can establish a genre's Movies/TV destination. */
    static String section(ProviderDocuments doc,String base,int menu)throws Exception{
        JSONObject body=body(doc);JSONArray containers=body==null?null:body.optJSONArray("containers");String expected=menu==0?"movies":"tvshows";LinkedHashSet<String> primary=new LinkedHashSet<>(),typed=new LinkedHashSet<>(),mixed=new LinkedHashSet<>();
        for(int i=0;containers!=null&&i<containers.length();i++){
            JSONObject row=containers.optJSONObject(i),see=row==null?null:row.optJSONObject("seeMore");if(see==null)continue;
            String url=MenuDocuments.link(see,base);if(url.isEmpty())continue;
            JSONObject link=see.optJSONObject("link"),metadata=link==null?null:link.optJSONObject("metadata");String type=metadata==null?"":MenuDocuments.kind(metadata.optString("contentType"));
            String label=MenuDocuments.normalized(ProviderDocuments.first(row,"title","heading","displayTitle"));
            if(label.equals(expected)||menu==1&&label.equals("tv")||menu==0&&type.equals("movie")||menu==1&&Arrays.asList("tvshow","season").contains(type))primary.add(url);
            JSONArray entities=row.optJSONArray("entities");boolean matches=entities!=null&&entities.length()>0;int included=0;
            for(int e=0;entities!=null&&e<entities.length();e++){JSONObject card=entities.optJSONObject(e);String kind=card==null?"":MenuDocuments.kind(ProviderDocuments.first(card,"entityType","titleType"));matches&=card!=null&&(menu==0?kind.equals("movie"):Arrays.asList("tvshow","season","episode").contains(kind));if(card!=null&&MenuDocuments.prime(card))included++;}
            if(matches&&included==entities.length())typed.add(url);else if(matches&&included>0)mixed.add(url);
        }
        if(primary.size()==1)return primary.iterator().next();
        if(primary.isEmpty()&&!typed.isEmpty())return typed.iterator().next();
        if(primary.isEmpty()&&MenuDocuments.path(base).equals("/kids")&&!mixed.isEmpty())return mixed.iterator().next();
        throw new MenuBrowser.Unavailable("Amazon did not identify a unique movie/TV collection for this genre. Save the diagnostic report.");
    }
    /** Grid and collection responses own direct entities; nested actions/recommendations do not. */
    static List<JSONObject> directCards(ProviderDocuments doc){
        List<JSONObject> result=new ArrayList<>();boolean found=false;
        for(ProviderDocuments.Located entry:doc.locations){JSONObject n=entry.value();boolean owner=entry.path().isEmpty()||entry.path().size()==1&&entry.path().get(0) instanceof Integer;
            JSONArray rows=owner?n.optJSONArray("entities"):null;if(rows==null)continue;found=true;for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null)result.add(row);}}
        return found?result:null;
    }
}
