package com.smoothprime.privateapp;

import android.app.*;
import android.content.*;
import android.os.*;
import android.webkit.WebSettings;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Real emulator + real public provider responses. No credentials, fake HTTP, or playback-success assertions. */
public final class DeviceCheck extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();Diagnostics log=new Diagnostics(getTargetContext());Diagnostics.Operation op=new Diagnostics.Operation("public_provider_device_check");
        try{
            Intent intent=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            MainActivity activity=(MainActivity)startActivitySync(intent);
            String[] ua={""};runOnMainSync(()->ua[0]=WebSettings.getDefaultUserAgent(activity));
            PrimeApi api=new PrimeApi(getTargetContext(),log,ua[0]);
            PrimeApi.Account account=api.discover(op);
            PrimeApi.Catalog catalog=api.catalog("",op,false);
            JSONObject facts=Diagnostics.object("android_api",Build.VERSION.SDK_INT,"live_public_catalog_cards",catalog.titles().size(),
                "account_sign_in_verified",false,"amazon_playback_verified",false,"website",Diagnostics.route(account.base()),"first_public_title",catalog.titles().get(0).name());
            log.event("real_public_provider_check","catalog_parse","success",op,facts);
            java.lang.reflect.Field sceneField=MainActivity.class.getDeclaredField("scene");sceneField.setAccessible(true);PrimeView scene=(PrimeView)sceneField.get(activity);
            runOnMainSync(()->{scene.catalog(catalog.titles(),!catalog.next().isEmpty());scene.section="PUBLIC CATALOG RENDER CHECK";scene.top=false;scene.requestFocus();});
            waitForIdleSync();
            getUiAutomation().waitForIdle(2000,15000);
            try(FileOutputStream png=new FileOutputStream(new File(getTargetContext().getFilesDir(),"catalog-render.png"))){
                android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();
                if(screenshot==null)throw new IOException("Emulator screenshot unavailable");
                screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,png);screenshot.recycle();
            }
            op.finish(log,"success",facts);
            try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getFilesDir(),"device-check.json"))){out.write(facts.toString(2).getBytes(StandardCharsets.UTF_8));}
            result.putString("facts",facts.toString());finish(Activity.RESULT_OK,result);
        }catch(Exception e){log.event("real_public_provider_check","catalog_parse","failure",op,Diagnostics.exception(e));op.finish(log,"failure",Diagnostics.exception(e));result.putString("failure",Diagnostics.exception(e).toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
