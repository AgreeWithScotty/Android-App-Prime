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
    private boolean playbackContract;
    @Override public void onCreate(Bundle args){super.onCreate(args);playbackContract=args!=null&&"true".equals(args.getString("playbackContract"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();Diagnostics log=new Diagnostics(getTargetContext());Diagnostics.Operation op=new Diagnostics.Operation("public_provider_device_check");
        try{
            Intent intent=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            MainActivity activity=(MainActivity)startActivitySync(intent);
            String[] ua={""};runOnMainSync(()->ua[0]=WebSettings.getDefaultUserAgent(activity));
            PrimeApi api=new PrimeApi(getTargetContext(),log,ua[0]);
            PrimeApi.Account account=api.discover(op);
            PrimeApi.Catalog catalog=api.catalog("",op,false);
            if(playbackContract){
                Diagnostics.Operation navigation=new Diagnostics.Operation("real_catalog_title_navigation_check");
                int repeatedHosts=0;
                for(ProviderDocuments.Title title:catalog.titles()){
                    java.net.URI uri=java.net.URI.create(title.detail());
                    if(uri.getPath().contains(uri.getHost()))repeatedHosts++;
                }
                if(repeatedHosts!=0)throw new IOException("Catalog title paths repeat the website host");
                JSONArray checks=new JSONArray();
                for(ProviderDocuments.Title title:catalog.titles().subList(0,Math.min(3,catalog.titles().size()))){
                    PrimeApi.Reply page=api.request(title.detail(),null,PrimeApi.headers("Accept","application/json","X-Requested-With","XMLHttpRequest"),"catalog_selected_title_page",navigation,8*1024*1024);
                    if(page.status()!=200||!title.id().equals(ProviderDocuments.id(page.address())))throw new IOException("Catalog-selected page changed its title identity");
                    ProviderDocuments document=new ProviderDocuments(page.text());
                    checks.put(Diagnostics.object("http_status",page.status(),"selected_title_identity_retained",true,"provider_document",document.facts()));
                }
                JSONObject navigationFacts=Diagnostics.object("release",BuildConfig.VERSION_NAME,"real_catalog_cards_checked",catalog.titles().size(),"paths_repeating_host",repeatedHosts,"catalog_selected_page_checks",checks,"credentials_used",false,"authenticated_playback_verified",false);
                navigation.finish(log,"success",navigationFacts);
                try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getFilesDir(),"catalog-title-navigation.json"))){out.write(navigationFacts.toString(2).getBytes(StandardCharsets.UTF_8));}
            }
            if(playbackContract){
                // This public detail link and its FREE feature action were observed
                // in the real provider response; no stream or HTTP result is mocked.
                Diagnostics.Operation playback=new Diagnostics.Operation("public_playback_contract_check");
                JSONObject contract=Diagnostics.object("credentials_used",false,"authenticated_playback_verified",false,"selected_title_source","previous_real_public_provider_link");
                try{
                    PrimeApi.Playback media=api.prepare(new ProviderDocuments.Title("0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","Public provider contract check","https://www.primevideo.com/detail/0H4ZVIGOQLCA0IGQUWZ7FZ5PG1","","","","episode",""),playback);
                    Diagnostics.put(contract,"resources_obtained",true);Diagnostics.put(contract,"manifest_is_exact_provider_url",PrimeApi.validHttps(media.manifest()));Diagnostics.put(contract,"measured_security_level",media.securityLevel());
                    java.util.concurrent.CountDownLatch completed=new java.util.concurrent.CountDownLatch(1);
                    java.util.concurrent.atomic.AtomicBoolean rendered=new java.util.concurrent.atomic.AtomicBoolean();
                    java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
                    PrimePlayer[] player={null};
                    java.lang.reflect.Field rootField=MainActivity.class.getDeclaredField("root");rootField.setAccessible(true);
                    android.view.ViewGroup root=(android.view.ViewGroup)rootField.get(activity);
                    runOnMainSync(()->{
                        player[0]=new PrimePlayer(activity,api,playback,new PrimePlayer.Callback(){
                            public void failed(Throwable failure){error.set(failure);completed.countDown();}
                            public void ended(){completed.countDown();}
                            public void firstFrame(){rendered.set(true);completed.countDown();}
                        });player[0].open(media,root);
                    });
                    boolean terminal=completed.await(40,java.util.concurrent.TimeUnit.SECONDS);
                    Diagnostics.put(contract,"native_first_frame_rendered",rendered.get());
                    Diagnostics.put(contract,"native_playback_check_timed_out",!terminal);
                    if(error.get()!=null)Diagnostics.put(contract,"native_player_failure",Diagnostics.exception(error.get()));
                    runOnMainSync(()->player[0].close(rendered.get()?"success":error.get()!=null?"failure":"cancelled"));
                }catch(PrimeApi.ServiceFailure failure){Diagnostics.put(contract,"resources_obtained",false);Diagnostics.put(contract,"server_error_codes",new JSONArray(failure.codes));Diagnostics.put(contract,"failure_stage",failure.stage);playback.finish(log,"failure",contract);}
                catch(Exception failure){Diagnostics.put(contract,"resources_obtained",false);Diagnostics.put(contract,"exception",Diagnostics.exception(failure));playback.finish(log,"failure",contract);}
                try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getFilesDir(),"public-playback-contract.json"))){out.write(contract.toString(2).getBytes(StandardCharsets.UTF_8));}
            }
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
