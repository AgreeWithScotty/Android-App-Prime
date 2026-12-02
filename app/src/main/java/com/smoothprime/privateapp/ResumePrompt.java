package com.smoothprime.privateapp;

import android.app.*;
import java.util.*;
import java.util.function.Consumer;

/** Remote-focusable choice; dismissing never starts playback or changes a bookmark. */
final class ResumePrompt {
    static AlertDialog show(Activity activity,String name,ResumeService.Plan plan,Diagnostics log,Diagnostics.Operation op,Consumer<ResumeService.Choice> play,Runnable retry,Runnable cancel){
        List<ResumeService.Choice> choices=plan.choices();List<String> rows=new ArrayList<>();for(var choice:choices)rows.add(choice.label());
        int retryIndex=plan.cloudAvailable()?-1:rows.size();if(retryIndex>=0)rows.add("Retry Prime Video progress");
        int startIndex=rows.size();rows.add("Start over");
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(name)
            .setItems(rows.toArray(new String[0]),(d,index)->{
                if(index==retryIndex){log.event("resume_choice","playback_resume","retry",op,Diagnostics.object("bookmarks_changed",false));retry.run();}
                else{ResumeService.Choice choice=index==startIndex?new ResumeService.Choice("Start over",0,"start_over"):choices.get(index);
                    log.event("resume_choice","playback_resume","success",op,Diagnostics.object("source",choice.source(),"position_ms",choice.positionMs(),"bookmarks_changed",false));play.accept(choice);}
            }).setNegativeButton("Cancel",(d,w)->cancel.run()).create();
        dialog.setOnCancelListener(d->cancel.run());dialog.show();
        // A message and list cannot share AlertDialog's standard content area on
        // every TV build. Put the failed lookup explanation in the title instead.
        if(!plan.cloudAvailable())dialog.setTitle(name+"\nPrime Video progress couldn’t be checked");
        dialog.getListView().requestFocus();dialog.getListView().setSelection(0);
        log.event("resume_prompt","playback_resume","shown",op,Diagnostics.object("cloud_available",plan.cloudAvailable(),"resume_choices",choices.size(),"start_over_offered",true,"default_focus",choices.isEmpty()?"retry":"resume","profile_scoped",!plan.scope().isEmpty()));
        return dialog;
    }
}
