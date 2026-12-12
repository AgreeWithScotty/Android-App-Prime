package com.smoothprime.privateapp;

import android.app.*;
import android.content.Context;
import android.os.Bundle;
import android.webkit.WebSettings;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Real HTML form, actual search response and any declared result continuation. */
final class CatalogSearchCheck {
    static void run(Instrumentation instrument){
        Context context=instrument.getTargetContext();Diagnostics log=new Diagnostics(context);Diagnostics.Operation op=new Diagnostics.Operation("catalog_search_check");Bundle output=new Bundle();JSONObject facts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"credentials_used",false,"authenticated_account_verified",false,"physical_onn_tested",false);
        try{
            String[] agent={""};instrument.runOnMainSync(()->agent[0]=WebSettings.getDefaultUserAgent(context));PrimeApi api=new PrimeApi(context,log,agent[0]);MenuBrowser browser=new MenuBrowser(context,api);
            browser.prepareSearch(op);MenuBrowser.Page page=browser.search("The Hobbit",op);if(page.titles().isEmpty()||page.titles().stream().noneMatch(t->t.name().toLowerCase(Locale.ROOT).contains("hobbit")))throw new IOException("Actual search did not return the requested program");
            Diagnostics.put(facts,"provider_html_form_prepared",true);Diagnostics.put(facts,"actual_matching_results",page.titles().size());Diagnostics.put(facts,"owned_results_grid",true);
            if(page.next()!=null){if(!page.next().form().optString("featureScheme").equals("web-search-v4"))throw new IOException("Search used unrelated pagination capability");MenuBrowser.Page more=browser.more(page,op);Diagnostics.put(facts,"actual_next_page_read",true);Diagnostics.put(facts,"next_page_cards",more.titles().size());}else Diagnostics.put(facts,"provider_result_end_reached",true);
            browser.close();op.finish(log,"success",facts);try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"catalog-search-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}output.putString("facts",facts.toString());instrument.finish(Activity.RESULT_OK,output);
        }catch(Exception error){op.finish(log,"failure",Diagnostics.exception(error));output.putString("failure",error.toString());instrument.finish(Activity.RESULT_CANCELED,output);}
    }
}
