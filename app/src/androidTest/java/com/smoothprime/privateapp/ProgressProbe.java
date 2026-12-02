package com.smoothprime.privateapp;

import android.app.Instrumentation;
import android.webkit.CookieManager;
import org.json.JSONObject;
import java.lang.reflect.Field;
import java.time.Instant;

/** Real public-session PES requests after actual native frames. Never claims account sync. */
final class ProgressProbe {
    final JSONObject facts=Diagnostics.object("credentials_used",false,"authenticated_profile_progress_verified",false,"source","actual public feature session after native video rendered");
    private final Diagnostics.Operation op=new Diagnostics.Operation("public_pes_contract_check");
    private final PrimeApi api;
    private ProgressTransport transport;
    private String token="";
    ProgressProbe(Instrumentation instrument,PrimeApi api,WebPlayback.ProgressContext binding,long position){
        this.api=api;
        try{
            // Actual CookieManager binding with a non-authentication marker. It
            // is removed before any network request and is never an account.
            instrument.runOnMainSync(()->CookieManager.getInstance().setCookie(binding.endpoint(),"smooth-prime-sync-check=original; Path=/"));
            ProgressTransport isolated=new ProgressTransport(api,binding);
            instrument.runOnMainSync(()->CookieManager.getInstance().setCookie(binding.endpoint(),"smooth-prime-sync-check=changed; Path=/"));
            Field cookie=ProgressTransport.class.getDeclaredField("mediaCookie");cookie.setAccessible(true);
            if(!((String)cookie.get(isolated)).contains("smooth-prime-sync-check=original")||!CookieManager.getInstance().getCookie(binding.endpoint()).contains("smooth-prime-sync-check=changed"))throw new IllegalStateException("Session cookies were rebound");
            isolated.clear();instrument.runOnMainSync(()->CookieManager.getInstance().setCookie(binding.endpoint(),"smooth-prime-sync-check=; Path=/; Max-Age=0"));
            Diagnostics.put(facts,"actual_cookie_manager_snapshot_isolated_from_later_change",true);
            transport=new ProgressTransport(api,binding);ProgressTransport.Ack start=transport.send("StartSession","",position,"START",Instant.now().toString(),op);token=start.token();
            Diagnostics.put(facts,"start_session_acknowledged",true);Diagnostics.put(facts,"server_callback_interval_ms",start.intervalMs());
            ProgressTransport.Ack pause=transport.send("UpdateSession",token,position,"PAUSE",Instant.now().toString(),op);token=pause.token();
            Diagnostics.put(facts,"pause_update_acknowledged",true);Diagnostics.put(facts,"returned_session_token_consumed",true);
        }catch(Exception error){failure("start_or_pause",error);}
    }
    void stop(long position){
        try{if(token.isEmpty())return;transport.send("StopSession",token,position,"STOP",Instant.now().toString(),op);Diagnostics.put(facts,"stop_after_native_player_release_acknowledged",true);
            try{ResumeService.Cloud value=transport.readBack(op);Diagnostics.put(facts,"public_detail_readback_status",value.status());Diagnostics.put(facts,"public_detail_readback_position_ms",value.positionMs());}catch(Exception error){Diagnostics.put(facts,"readback_exception",Diagnostics.exception(error));}
        }catch(Exception error){failure("stop",error);}
        finally{if(transport!=null)transport.clear();token="";op.finish(api.log,facts.optBoolean("stop_after_native_player_release_acknowledged")?"success":"failure",facts);}
    }
    private void failure(String stage,Exception error){Diagnostics.put(facts,"failed_stage",stage);Diagnostics.put(facts,"exception",Diagnostics.exception(error));if(error instanceof ProgressTransport.Refused refusal){Diagnostics.put(facts,"http_status",refusal.status);Diagnostics.put(facts,"server_error_codes",new org.json.JSONArray(refusal.codes));}api.log.event("public_pes_probe","cloud_progress","failure",op,facts);}
}
