package com.smoothprime.privateapp;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity implements PrimeView.Actions {
    private FrameLayout root;
    private PrimeView scene;
    private Diagnostics log;
    private PrimeApi api;
    private Artwork artwork;
    private MenuBrowser browser;
    private MenuPreloader preloader;
    private boolean backgrounded;
    private boolean profileBusy,profileNeedsRestore;
    private MenuBrowser.Page page;
    private record BrowseSnapshot(MenuBrowser.Page page,int selected,boolean top) {}
    private record MenuPosition(BrowseSnapshot current,List<BrowseSnapshot> parents) {}
    private final Map<Integer,MenuPosition> menuPositions=new HashMap<>();
    private final BrowseViews loadedViews=new BrowseViews();
    private final ExecutorService browseWarmer=Executors.newSingleThreadExecutor();
    private Diagnostics.Operation warming;
    private String warmingKey="";
    private final Deque<BrowseSnapshot> browseBack=new ArrayDeque<>();
    private BrowseSnapshot pendingReturn,lastBrowse;
    private int wantedMenu,pendingMenu=-1;
    private boolean focusAfterBrowse;
    private static final String[] MENU_NAMES={"MOVIES","TV","IN PROGRESS","EXTRAS","WATCHLIST","SEARCH","SETTINGS"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private Diagnostics.Operation active,login;
    private WebView portal;
    private LinearLayout loginLayout;
    private PrimePlayer playback;
    private HeroPreview previews;
    private TitleLogos logos;
    private CatalogProgress progress;
    private WatchlistService watchlists;
    private AlertDialog titleDialog;
    private ResumeService resumes;
    private AlertDialog resumeDialog;
    private String next="",catalogEntry="https://www.primevideo.com/storefront";
    private String exportedReport="";
    private int epoch;
    private boolean destroyed;
    private SignInNavigation signInLinks;
    private static final int SAVE_REPORT=301;
    private static final long EXIT_CONFIRM_MS=3000;
    private Diagnostics.Operation exitAttempt;
    private long exitPromptAt;
    private Toast exitToast;
    private final Runnable expireExitPrompt=()->clearExitPrompt("cancelled","timeout");

    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        // Media3 failures are captured by our redacted analytics sink. Its stock
        // log messages may contain signed media addresses, so disable that sink.
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);setContentView(root);
        log=new Diagnostics(this);
        log.event("playback_screen_policy","playback_power","success",null,Diagnostics.object("global_keep_screen_on",false,"preview_keeps_screen_on",false,"policy","active_user_feature_video_only"));
        String agent=WebSettings.getDefaultUserAgent(this);
        api=new PrimeApi(this,log,agent);browser=new MenuBrowser(this,api);artwork=new Artwork(this,api);scene=new PrimeView(this,artwork,this);root.addView(scene,match());scene.requestFocus();artwork.prefetch(browser.genreOriginals());
        previews=new HeroPreview(api,scene,root);
        logos=new TitleLogos(api,scene::invalidate);scene.logos=logos;scene.diagnostics=log;
        progress=new CatalogProgress(this,api,scene::invalidate);scene.progress=progress;
        api.catalogProgressChanged=()->{if(!destroyed&&playback==null){progress.clear("feature_progress_changed");refreshPreview();}};
        watchlists=new WatchlistService(api);
        resumes=new ResumeService(this,api);
        preloader=new MenuPreloader(browser,log,this::preloadChanged);scene.section="MOVIES";scene.message="";scene.preloading=true;scene.profileName=api.profiles.label();
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{log.event("uncaught_exception","runtime","failure",active,Diagnostics.exception(error));if(previous!=null)previous.uncaughtException(thread,error);});
        CookieManager.getInstance().setAcceptCookie(true);
        preloader.reset(api.hasVerifiedAccount());
        if(api.hasVerifiedAccount()){
            scene.signedIn=true;loadCatalog(true,false);
        }
        else showMenu(0,false);
    }
    private FrameLayout.LayoutParams match(){return new FrameLayout.LayoutParams(-1,-1);}
    private Diagnostics.Operation begin(String kind){cancel("superseded");Diagnostics.Operation op=new Diagnostics.Operation(kind);active=op;scene.busy=true;scene.invalidate();log.event("operation_started",kind,"started",op,Diagnostics.object());return op;}
    private void cancel(String reason){stopWarming(reason);closeResumePrompt(reason);if(previews!=null)previews.stop(reason);if(logos!=null)logos.stop(reason);if(active!=null){active.cancel();active.finish(log,"cancelled",Diagnostics.object("reason",reason));active=null;}scene.busy=false;}
    private boolean current(Diagnostics.Operation op,int generation){return !destroyed&&op==active&&!op.cancelled.get()&&generation==epoch;}
    private void fail(Diagnostics.Operation op,Throwable error,int generation){
        log.event("operation_error",op.kind,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.exception(error));
        op.finish(log,op.cancelled.get()?"cancelled":"failure",Diagnostics.object("exception",Diagnostics.exception(error)));
        main.post(()->{if(!current(op,generation))return;active=null;scene.busy=false;
            if(error instanceof PrimeApi.SignInRequired){logos.clear();progress.clear("account_context_changed");menuPositions.clear();loadedViews.clear();scene.signedIn=false;api.markVerified(false);api.profiles.invalidate(true);scene.profileName="";preloader.reset(false);}
            scene.message=message(error);scene.invalidate();showError(error);});
    }
    private String message(Throwable error){
        if(error instanceof ProfileService.SelectionRequired)return "Choose your Amazon profile using ACCOUNT at the top right.";
        if(error instanceof ProfileService.Unavailable)return "Amazon did not confirm the selected profile. Open ACCOUNT to retry, or save the diagnostic report.";
        if(error instanceof ProfileService.PinRequired)return "This Amazon profile requires its profile PIN. Choose it again using ACCOUNT.";
        if(error instanceof MenuBrowser.Unavailable unavailable)return unavailable.display;
        if(error instanceof PrimeApi.SignInRequired)return "Sign-in is incomplete or has expired. Open SETTINGS → Sign in, complete Amazon’s page, then choose Done.";
        if(error instanceof PrimeApi.ServiceFailure failure){
            if(failure.codes.contains("PRS.NoRights.InvalidGeoIP"))return "Amazon refused playback for this network location. Check the account’s normal region and network.";
            return "Amazon refused "+failure.stage+" (HTTP "+failure.status+"). "+String.join(", ",failure.codes)+" Save the diagnostic report.";
        }
        // Never display provider URLs or arbitrary exception messages.
        if(error instanceof android.media.UnsupportedSchemeException)return "This device does not provide Widevine DRM.";
        return "Could not complete this step. Open SETTINGS → View diagnostic report for the stage and error details.";
    }
    private void showError(Throwable error){new AlertDialog.Builder(this).setTitle("SMooth Prime").setMessage(message(error)).setPositiveButton("OK",null).setNeutralButton("Diagnostic report",(d,w)->saveReport()).show();}
    private void loadCatalog(boolean verify,boolean append){
        if(!verify){if(append)more();else reloadMenu();return;}
        if(!scene.signedIn&&!verify){signIn();return;}
        Diagnostics.Operation op=begin(verify?"sign_in_verification":"catalog");int generation=epoch;
        String target=append?next:catalogEntry;if(target.isEmpty()){scene.busy=false;return;}
        worker.submit(()->{
            try{
                if(api.account==null||verify)api.discover(op);
                PrimeApi.Catalog result=api.catalog(target,op,verify);op.check();
                main.post(()->{
                    if(!current(op,generation))return;
                    if(verify){scene.signedIn=result.verified();api.markVerified(scene.signedIn);CookieManager.getInstance().flush();}
                    List<ProviderDocuments.Title> cards=new ArrayList<>(append?scene.titles:Collections.emptyList());Set<String> ids=new HashSet<>();for(var t:cards)ids.add(t.id());for(var t:result.titles())if(ids.add(t.id()))cards.add(t);
                    next=result.next();active=null;scene.busy=false;
                    op.finish(log,"success",Diagnostics.object("cards",cards.size(),"appended",append,"session_verified",scene.signedIn));
                    if(login!=null){login.finish(log,"success",Diagnostics.object("session_verified",true));login=null;preloader.reset(scene.signedIn);}
                    showMenu(wantedMenu,false);scene.requestFocus();
                });
            }catch(Exception e){if(login!=null){login.finish(log,op.cancelled.get()?"cancelled":"failure",Diagnostics.object("verification_failed",true));login=null;}fail(op,e,generation);}
        });
    }
    @Override public void nav(int index){
        showMenu(index,true);
    }
    @Override public void menuFocus(int index){showMenu(index,false);}
    @Override public void more(){if(page!=null&&page.next()!=null&&!scene.busy){MenuBrowser.Page previous=page;readMenu("next_page",op->browser.more(previous,op),false,true,true,true);}}
    private BrowseSnapshot snapshot(){loadedViews.capture(page,scene.selected,scene.top);return page==null?null:new BrowseSnapshot(page,scene.selected,scene.top);}
    private void rememberMenu(){
        BrowseSnapshot current=active!=null&&pendingReturn!=null?pendingReturn:snapshot();
        if(current==null||current.page().kind().equals("landing"))return;
        if((current.page().menu()==2||current.page().menu()==4)&&!scene.signedIn)return;
        menuPositions.put(current.page().menu(),new MenuPosition(current,List.copyOf(browseBack)));
        log.event("menu_position_saved","menu_navigation","success",null,Diagnostics.object("menu",current.page().menu(),"kind",current.page().kind(),"selected_index",current.selected(),"back_depth",browseBack.size()));
    }
    private boolean recallMenu(int menu,boolean activate){
        MenuPosition position=menuPositions.get(menu);if(position==null)return false;
        cancel("menu_restored");pendingMenu=-1;pendingReturn=null;browseBack.clear();browseBack.addAll(position.parents());
        present(position.current().page(),position.current().selected(),!activate);scene.preloading=preloader.pending()>0;preloader.refreshPersonal(menu);
        log.event("menu_position_restored","menu_navigation","success",null,Diagnostics.object("menu",menu,"kind",page.kind(),"selected_index",scene.selected,"back_depth",browseBack.size(),"cards",scene.titles.size()));return true;
    }
    private void present(MenuBrowser.Page value,int selected,boolean top){
        previews.stop("page_changed");progress.clear("page_changed");
        page=value;scene.catalog(value.titles(),value.next()!=null);scene.layout=value.kind();scene.section=value.heading();scene.message=value.notice();scene.nav=value.menu();scene.profileFocus=false;scene.selected=Math.max(0,Math.min(selected,Math.max(0,value.titles().size()-1)));scene.top=top||value.titles().isEmpty();scene.invalidate();scene.requestFocus();
        refreshPreview();
        main.post(()->{if(!destroyed&&active==null)warmVisibleContent();});
    }
    private void restore(BrowseSnapshot value){if(value!=null)present(value.page(),value.selected(),value.top());}
    private static boolean rootPage(MenuBrowser.Page value){return value!=null&&Arrays.asList("genres","services","progress","watchlist","landing").contains(value.kind());}
    private void preloadChanged(int menu,MenuBrowser.Page value){
        if(destroyed||profileBusy)return;scene.profileName=api.profiles.label();boolean wasLoading=scene.preloading;scene.preloading=preloader.pending()>0;
        if(wasLoading&&!scene.preloading)log.event("menu_preload_batch_finished","startup_preload",preloader.failures()==0?"success":"partial",null,Diagnostics.object("menus",preloader.entries(),"failed_menus",preloader.failures(),"splash_visible",false));
        if(value!=null){
            Set<String> warmed=new HashSet<>();int count=Math.min(value.titles().size(),value.kind().equals("services")?3:2);
            for(int i=0;i<count;i++){ProviderDocuments.Title title=value.titles().get(i);for(String address:new String[]{title.image(),i==0?title.hero():""})if(!address.isEmpty())warmed.add(address);}artwork.prefetch(warmed);
            log.event("menu_artwork_warm","startup_preload","observed",null,Diagnostics.object("menu",menu,"images_queued",warmed.size()));
        }
        if(page!=null&&page.menu()==menu&&rootPage(page)&&active==null&&portal==null&&playback==null){
            if(value!=null){if(page.kind().equals("genres")&&!scene.titles.isEmpty()){Map<String,ProviderDocuments.Title> updates=new HashMap<>();for(ProviderDocuments.Title title:value.titles())updates.put(title.id(),title);int changed=0;for(int i=0;i<scene.titles.size();i++){ProviderDocuments.Title replacement=updates.get(scene.titles.get(i).id());if(replacement!=null&&!replacement.equals(scene.titles.get(i))){scene.titles.set(i,replacement);changed++;}}page=new MenuBrowser.Page(List.copyOf(scene.titles),page.next(),value.source(),page.menu(),page.kind(),page.heading(),page.notice(),page.primeOnly());scene.invalidate();log.event("genre_row_refreshed","menu_presentation","success",null,Diagnostics.object("matched_items_updated",changed,"row_reset",false,"selection_retained",true,"structural_changes_deferred",value.titles().size()!=scene.titles.size()));}
                else{boolean profileFocused=scene.profileFocus;int selected=scene.selected;if(!page.titles().isEmpty()){String id=page.titles().get(Math.min(selected,page.titles().size()-1)).id();for(int i=0;i<value.titles().size();i++)if(id.equals(value.titles().get(i).id())){selected=i;break;}}present(value,selected,scene.top);scene.profileFocus=profileFocused;}}
            else {Throwable error=preloader.failure(menu);if(error!=null)scene.message=message(error);}
        }
        scene.invalidate();
    }
    private void showMenu(int index,boolean activate){
        previews.stop("menu_navigation");
        if(profileBusy||index<0||index>=MENU_NAMES.length)return;clearExitPrompt("cancelled","menu_navigation");scene.profileFocus=false;wantedMenu=index;
        if(page!=null&&page.menu()!=index)rememberMenu();
        if(index==5||index==6){
            if(page!=null&&!page.kind().equals("landing"))lastBrowse=snapshot();cancel("menu_changed");pendingMenu=-1;pendingReturn=null;browseBack.clear();
            present(MenuBrowser.landing(index,MENU_NAMES[index],index==5?"Search the Prime Video catalog. Press OK to enter a title, actor, or keyword.":"Press OK for account and diagnostic options."),0,true);
            if(activate){if(index==5)searchPrompt();else account();}return;
        }
        if((index==2||index==4)&&!scene.signedIn){cancel("sign_in_required");pendingMenu=-1;browseBack.clear();present(MenuBrowser.landing(index,MENU_NAMES[index],"Sign in to your Amazon account to see "+(index==2?"In Progress.":"your Watchlist.")),0,true);if(activate)signIn();return;}
        if(index<5&&(page==null||page.menu()!=index)&&recallMenu(index,activate))return;
        if(index<5&&page!=null&&page.menu()==index&&!page.kind().equals("landing")&&!scene.busy){if(activate){scene.top=false;scene.invalidate();refreshPreview();}return;}
        if(active!=null&&pendingMenu==index){focusAfterBrowse|=activate;return;}
        if(page!=null&&page.menu()==index&&rootPage(page)&&!page.kind().equals("landing")&&!scene.busy){if(activate){scene.top=false;scene.invalidate();refreshPreview();}return;}
        MenuBrowser.Page cached=preloader.peek(index);
        if(cached!=null){cancel("menu_changed");pendingMenu=-1;pendingReturn=null;browseBack.clear();present(cached,0,!activate);scene.preloading=preloader.pending()>0;preloader.get(index);preloader.refreshPersonal(index);return;}
        browseBack.clear();page=MenuBrowser.landing(index,MENU_NAMES[index],index<2?"Choose a genre.":"");scene.catalog(List.of(),false);scene.section=MENU_NAMES[index];scene.message=page.notice();scene.nav=index;scene.top=true;
        pendingMenu=index;focusAfterBrowse=activate;Diagnostics.Operation op=begin("menu_"+index);int generation=epoch;
        log.event("menu_preload_join","menu_navigation","observed",op,Diagnostics.object("menu",index,"shared_startup_work",true));
        preloader.get(index).whenComplete((received,error)->main.post(()->{
            if(!current(op,generation))return;pendingMenu=-1;
            if(error!=null){fail(op,MenuPreloader.unwrap(error),generation);return;}
            present(received,0,!focusAfterBrowse);active=null;scene.preloading=preloader.pending()>0;op.finish(log,"success",Diagnostics.object("menu",index,"cards",received.titles().size(),"from_preload",true));
        }));
    }
    private interface BrowseRead {MenuBrowser.Page read(Diagnostics.Operation op)throws Exception;}
    private void readMenu(String operation,BrowseRead read,boolean push,boolean append,boolean focusCards,boolean retain){
        BrowseSnapshot previous=snapshot();Diagnostics.Operation op=begin(operation);int generation=epoch;focusAfterBrowse=focusCards;pendingReturn=previous;
        if(!retain&&page!=null){scene.catalog(List.of(),false);scene.section=page.heading();scene.message=page.notice();scene.top=true;scene.busy=true;scene.invalidate();}
        worker.submit(()->{try{MenuBrowser.Page received=read.read(op);op.check();main.post(()->{
            if(!current(op,generation))return;
            MenuBrowser.Page result=received;
            int selected=retain&&previous!=null?previous.selected():0;boolean top=retain&&previous!=null?previous.top():!focusAfterBrowse;
            if(retain&&!append&&previous!=null&&!previous.page().titles().isEmpty()){
                String identity=previous.page().titles().get(Math.min(previous.selected(),previous.page().titles().size()-1)).id();for(int i=0;i<result.titles().size();i++)if(result.titles().get(i).id().equals(identity)){selected=i;break;}
            }
            if(push&&previous!=null)browseBack.push(previous);
            if(append&&previous!=null){if(page==previous.page()){selected=scene.selected;top=scene.top;}List<ProviderDocuments.Title> cards=new ArrayList<>(previous.page().titles());Set<String> ids=new HashSet<>();for(var title:cards)ids.add(title.id());for(var title:result.titles())if(ids.add(title.id()))cards.add(title);
                result=new MenuBrowser.Page(cards,result.next(),previous.page().source(),result.menu(),result.kind(),result.heading(),result.notice(),result.primeOnly());
            }
            present(result,selected,top);active=null;pendingReturn=null;pendingMenu=-1;
            op.finish(log,"success",Diagnostics.object("menu",result.menu(),"kind",result.kind(),"cards",result.titles().size(),"appended",append,"back_depth",browseBack.size()));
        });}catch(Exception error){main.post(()->{if(current(op,generation)){pendingMenu=-1;pendingReturn=null;if(push&&previous!=null)restore(previous);}});fail(op,error,generation);}});
    }
    private void reloadMenu(){
        if(profileBusy)return;
        if(page==null||page.kind().equals("landing")){if(lastBrowse!=null)restore(lastBrowse);else{showMenu(wantedMenu==6?0:wantedMenu,false);return;}}
        if(rootPage(page)){preloader.refresh(page.menu());scene.preloading=preloader.pending()>0;scene.invalidate();return;}
        MenuBrowser.Page previous=page;readMenu("menu_refresh",op->browser.reload(previous,op),false,false,false,true);
    }
    private void searchPrompt(){
        Diagnostics.Operation prompt=new Diagnostics.Operation("menu_search_input");EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Title, actor, or keyword");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Search Prime Video").setView(input).setPositiveButton("Search",null).setNegativeButton("Cancel",(d,w)->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_cancel"))).create();
        dialog.setOnCancelListener(d->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_back")));
        Runnable submit=()->{String phrase=input.getText().toString().trim();if(phrase.isEmpty()){input.setError("Enter a title, actor, or keyword");return;}log.secret(phrase);prompt.finish(log,"success",Diagnostics.object("query_characters",phrase.length()));dialog.dismiss();readMenu("menu_search",op->{CompletableFuture<MenuBrowser.Page> form=preloader.get(5);while(true){op.check();try{form.get(100,TimeUnit.MILLISECONDS);break;}catch(TimeoutException pending){}catch(ExecutionException error){Throwable cause=MenuPreloader.unwrap(error);if(cause instanceof Exception exception)throw exception;throw new IOException("Search preparation failed",cause);}}op.check();return browser.search(phrase,op);},true,false,true,false);};
        dialog.setOnShowListener(d->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->submit.run());input.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);});
        input.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){submit.run();return true;}return false;});dialog.show();
    }
    @Override public void focus(ProviderDocuments.Title title){refreshPreview();if(!scene.top&&!scene.busy&&active==null&&page!=null&&page.next()!=null&&!scene.layout.equals("genres")&&!scene.layout.equals("services")&&scene.selected>=scene.titles.size()-5)more();}
    @Override public void titleOptions(ProviderDocuments.Title title){
        previews.stop("title_options");clearExitPrompt("cancelled","title_options");
        log.event("title_options_opened","watchlist_options","started",null,Diagnostics.object("menu",scene.nav,"selected_index",scene.selected));
        if(!scene.signedIn){new AlertDialog.Builder(this).setTitle("Watchlist").setMessage("Sign in to add programs to your Amazon Watchlist.").setPositiveButton("Sign in",(d,w)->signIn()).setNegativeButton("Cancel",null).show();return;}
        closeTitleOptions();Diagnostics.Operation op=begin("watchlist_status");int generation=epoch;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title.name()).setMessage("Checking Watchlist…").setPositiveButton("Add to Watchlist",null).setNegativeButton("Cancel",null).create();titleDialog=dialog;
        dialog.setOnDismissListener(d->{if(titleDialog==dialog){titleDialog=null;if(active!=null&&active.kind.startsWith("watchlist_"))cancel("watchlist_dialog_closed");}});dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        worker.submit(()->{try{WatchlistService.Status status=watchlists.read(title,op);op.check();main.post(()->{
            if(!current(op,generation)||titleDialog!=dialog)return;active=null;scene.busy=false;scene.invalidate();op.finish(log,"success",Diagnostics.object("in_watchlist",status.inWatchlist()));
            dialog.setMessage(status.inWatchlist()?"This program is in your Amazon Watchlist.":"Add this program to your Amazon Watchlist.");Button action=dialog.getButton(AlertDialog.BUTTON_POSITIVE);action.setText(status.inWatchlist()?"Remove from Watchlist":"Add to Watchlist");action.setEnabled(true);action.setOnClickListener(v->changeWatchlist(title,status,dialog));
        });}catch(Exception error){watchlistFailure(dialog,op,error,generation);}});
    }
    private void changeWatchlist(ProviderDocuments.Title title,WatchlistService.Status status,AlertDialog dialog){
        if(titleDialog!=dialog)return;boolean add=!status.inWatchlist();Diagnostics.Operation op=begin("watchlist_update");int generation=epoch;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.setMessage(add?"Adding to Watchlist…":"Removing from Watchlist…");
        worker.submit(()->{try{WatchlistService.Status result=watchlists.set(title,status,add,op);op.check();main.post(()->{
            if(!current(op,generation)||titleDialog!=dialog)return;active=null;scene.busy=false;scene.invalidate();op.finish(log,"success",Diagnostics.object("action",add?"Add":"Remove","provider_state_confirmed",result.inWatchlist()==add));
            menuPositions.remove(4);preloader.invalidatePersonal(4,"watchlist_changed");preloader.refreshPersonal(4);scene.preloading=preloader.pending()>0;dialog.dismiss();Toast.makeText(this,add?"Added to Watchlist":"Removed from Watchlist",Toast.LENGTH_SHORT).show();
        });}catch(Exception error){watchlistFailure(dialog,op,error,generation);}});
    }
    private void watchlistFailure(AlertDialog dialog,Diagnostics.Operation op,Exception error,int generation){main.post(()->{if(current(op,generation)&&titleDialog==dialog){titleDialog=null;dialog.setOnDismissListener(null);dialog.dismiss();}fail(op,error,generation);});}
    private void closeTitleOptions(){if(titleDialog!=null){AlertDialog dialog=titleDialog;titleDialog=null;dialog.dismiss();if(active!=null&&active.kind.startsWith("watchlist_"))cancel("watchlist_options_closed");}}
    private void refreshPreview(){
        if(previews==null)return;
        artwork.visible(scene.titles,scene.selected,scene.layout,scene::invalidate);
        if(scene.layout.equals("genres")&&!scene.busy)warmVisibleContent();
        if(destroyed||backgrounded||profileBusy||portal!=null||playback!=null||resumeDialog!=null||active!=null||scene.busy||!hasWindowFocus()||scene.titles.isEmpty()||scene.layout.equals("genres")||scene.layout.equals("services")){logos.stop("browse_inactive");previews.stop("browse_inactive");return;}
        progress.focus(scene.titles,scene.selected,scene.signedIn);
        ProviderDocuments.Title title=scene.titles.get(scene.selected);logos.focus(title);
        if(scene.top)previews.stop("menu_focused");else previews.focus(title);
    }
    private void stopWarming(String reason){if(warming!=null){warming.cancel();warming.finish(log,"cancelled",Diagnostics.object("reason",reason));warming=null;}warmingKey="";}
    private void warmVisibleContent(){
        if(destroyed||backgrounded||profileBusy||portal!=null||playback!=null||active!=null||page==null||!page.kind().equals("genres")||scene.titles.isEmpty())return;
        String focus=BrowseViews.key(scene.titles.get(scene.selected),page);if(focus.equals(warmingKey))return;stopWarming("genre_focus_changed");warmingKey=focus;Diagnostics.Operation op=new Diagnostics.Operation("genre_content_preload");warming=op;int generation=epoch,selected=scene.selected;MenuBrowser.Page owner=page;boolean low=getSystemService(ActivityManager.class).isLowRamDevice();
        List<ProviderDocuments.Title> targets=new ArrayList<>();targets.add(scene.titles.get(selected));if(!low){if(selected+1<scene.titles.size())targets.add(scene.titles.get(selected+1));if(selected>0)targets.add(scene.titles.get(selected-1));}
        browseWarmer.submit(()->{try{int warmed=0;for(ProviderDocuments.Title target:targets){op.check();String key=BrowseViews.key(target,owner);if(loadedViews.get(key)!=null)continue;MenuBrowser.Page prepared=browser.open(target,owner,op);op.check();if(generation!=epoch)return;loadedViews.put(key,prepared);browser.refreshGenreArt(target,owner.menu(),prepared,op);main.post(()->{if(!destroyed&&generation==epoch)preloadChanged(owner.menu(),browser.genreArtwork(owner));});List<String> images=new ArrayList<>();for(int i=0;i<Math.min(4,prepared.titles().size());i++)images.add(prepared.titles().get(i).image());artwork.prefetch(images);warmed++;}op.finish(log,"success",Diagnostics.object("collections",warmed,"android_low_ram",low,"foreground_worker_shared",false));}catch(Exception error){op.finish(log,op.cancelled.get()?"cancelled":"failure",Diagnostics.exception(error));}});
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(previews!=null&&logos!=null){if(focused)refreshPreview();else{previews.stop("window_unfocused");logos.stop("window_unfocused");}}}
    private void clearProfileViews(){
        closeTitleOptions();
        menuPositions.clear();loadedViews.clear();
        epoch++;clearExitPrompt("cancelled","profile_change");stopPlayer("cancelled");cancel("profile_change");preloader.clear();artwork.clear();logos.clear();progress.clear("account_context_changed");
        page=null;lastBrowse=null;pendingReturn=null;pendingMenu=-1;browseBack.clear();scene.catalog(List.of(),false);scene.section="PROFILES";scene.message="";scene.preloading=false;scene.profileFocus=false;scene.profileName="";scene.top=true;next="";
        api.profiles.invalidate(true);
    }
    @Override public void profiles(){
        if(profileBusy)return;if(!scene.signedIn){signIn();return;}
        clearProfileViews();profileBusy=true;Diagnostics.Operation op=begin("profile_list");int generation=epoch;
        worker.submit(()->{try{ProfileService.Snapshot result=api.profiles.refresh(op);op.check();main.post(()->{if(!current(op,generation))return;active=null;profileBusy=false;scene.busy=false;scene.profileName=api.profiles.label();op.finish(log,"success",Diagnostics.object("profiles",result.profiles().size(),"active_profile_present",result.active()!=null));preloader.reset(true);showMenu(wantedMenu,false);profilePicker(result);});}catch(Exception error){profileFailure(op,error,generation);}});
    }
    private void profilePicker(ProfileService.Snapshot value){
        Diagnostics.Operation prompt=new Diagnostics.Operation("profile_picker");String[] names=new String[value.profiles().size()];int selected=-1;
        for(int i=0;i<names.length;i++){ProfileService.Profile item=value.profiles().get(i);names[i]=item.name()+(item.kids()?" · Kids":"")+(item.challenge()!=null?" · PIN":"");if(item.selected())selected=i;}
        log.event("profile_picker_shown","profile_picker","started",prompt,Diagnostics.object("profiles",names.length,"active_profile_present",selected>=0));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Amazon profiles").setSingleChoiceItems(names,selected,(d,which)->{ProfileService.Profile chosen=value.profiles().get(which);prompt.finish(log,"success",Diagnostics.object("already_selected",chosen.selected(),"pin_required",chosen.challenge()!=null));d.dismiss();if(chosen.selected())return;if(!chosen.allowed()&&chosen.challenge()==null){showError(new ProfileService.Unavailable());return;}if(chosen.challenge()!=null)profilePin(chosen);else selectProfile(chosen,"");})
            .setNegativeButton("Cancel",(d,w)->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_cancel"))).setNeutralButton("Account settings",(d,w)->{prompt.finish(log,"cancelled",Diagnostics.object("reason","account_settings"));account();}).create();
        dialog.setOnCancelListener(d->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_back")));dialog.setOnDismissListener(d->{if(!profileBusy&&!destroyed){scene.profileFocus=true;scene.top=true;scene.invalidate();}});dialog.show();
    }
    private void profilePin(ProfileService.Profile target){
        Diagnostics.Operation prompt=new Diagnostics.Operation("profile_pin_input");EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(16)});
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Amazon profile PIN").setMessage(target.challenge().title()).setView(input).setPositiveButton("Continue",null).setNegativeButton("Cancel",(d,w)->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_cancel"))).create();
        dialog.setOnCancelListener(d->prompt.finish(log,"cancelled",Diagnostics.object("reason","user_back")));dialog.setOnDismissListener(d->{input.setText("");if(portal==null)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);});
        dialog.setOnShowListener(d->{if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String pin=input.getText().toString();if(pin.isEmpty()){input.setError("Enter the Amazon profile PIN");return;}log.secret(pin);prompt.finish(log,"success",Diagnostics.object("pin_submitted",true));dialog.dismiss();selectProfile(target,pin);});});dialog.show();
    }
    private void selectProfile(ProfileService.Profile target,String pin){
        clearProfileViews();profileBusy=true;Diagnostics.Operation op=begin("profile_switch");int generation=epoch;
        worker.submit(()->{try{ProfileService.Snapshot result=api.profiles.select(target.id(),pin,op);op.check();main.post(()->{if(!current(op,generation))return;active=null;profileBusy=false;scene.busy=false;scene.profileName=api.profiles.label();op.finish(log,"success",Diagnostics.object("requested_profile_verified",true,"old_navigation_cleared",true));preloader.reset(true);showMenu(wantedMenu,false);});}catch(Exception error){profileFailure(op,error,generation);}});
    }
    private void profileFailure(Diagnostics.Operation op,Throwable error,int generation){
        log.event("profile_operation_error",op.kind,op.cancelled.get()?"cancelled":"failure",op,Diagnostics.exception(error));op.finish(log,op.cancelled.get()?"cancelled":"failure",Diagnostics.object("exception",Diagnostics.exception(error)));
        main.post(()->{if(!current(op,generation))return;active=null;profileBusy=false;scene.busy=false;scene.profileName="";api.profiles.invalidate(true);if(error instanceof PrimeApi.SignInRequired){scene.signedIn=false;api.markVerified(false);}preloader.reset(scene.signedIn);showMenu(0,false);if(error instanceof ProfileService.PinRequired required)profilePin(required.profile);else showError(error);});
    }
    @Override public void account(){
        List<String> entries=new ArrayList<>();entries.add(scene.signedIn?"Sign in again":"Sign in");entries.add("Reload catalog");entries.add("View diagnostic report");entries.add("Save diagnostic report");entries.add("Share diagnostic report");entries.add("Sign out");
        new AlertDialog.Builder(this).setTitle("SMooth Prime · Private test").setItems(entries.toArray(new String[0]),(dialog,index)->{
            switch(index){case 0->signIn();case 1->loadCatalog(!scene.signedIn,false);case 2->report();case 3->saveReport();case 4->shareReport();case 5->signOut();default->{} }
        }).setNegativeButton("Close",null).show();
    }
    @SuppressLint("SetJavaScriptEnabled")
    private void signIn(){
        epoch++;profileBusy=false;api.profiles.invalidate(true);scene.profileName="";
        preloader.clear();logos.clear();progress.clear("account_context_changed");scene.preloading=false;
        menuPositions.clear();loadedViews.clear();browseBack.clear();page=null;lastBrowse=null;pendingReturn=null;scene.catalog(List.of(),false);
        stopPlayer("cancelled");cancel("sign_in_started");
        if(portal!=null)return;
        signInLinks=new SignInNavigation();login=new Diagnostics.Operation("sign_in");log.event("operation_started","sign_in","started",login,Diagnostics.object("credential_entry","Amazon WebView only","passwords_read_by_app",false));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        loginLayout=new LinearLayout(this);loginLayout.setOrientation(LinearLayout.VERTICAL);loginLayout.setBackgroundColor(Color.BLACK);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setPadding(16,8,16,8);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this);title.setText("SMOOTH PRIME  ·  Amazon sign-in");title.setTextColor(Color.WHITE);title.setTextSize(18);toolbar.addView(title,new LinearLayout.LayoutParams(0,64,1));
        Button done=new Button(this);done.setText("Done");done.setContentDescription("Finish Amazon sign-in and verify session");toolbar.addView(done);
        Button cancel=new Button(this);cancel.setText("Cancel");toolbar.addView(cancel);
        loginLayout.addView(toolbar);portal=new WebView(this);WebSettings settings=portal.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setSaveFormData(false);settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setUseWideViewPort(true);settings.setLoadWithOverviewMode(true);settings.setSupportMultipleWindows(false);settings.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(portal,false);WebView.setWebContentsDebuggingEnabled(false);
        // No Javascript interface, credential extraction, cookies-in-JS, or remote debugging.
        portal.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                boolean allowed=PrimeApi.website(request.getUrl().toString());
                if(request.isForMainFrame())log.event("signin_navigation","sign_in",allowed?"observed":"failure",login,Diagnostics.object("route",Diagnostics.route(request.getUrl().toString()),"method",request.getMethod(),"allowed",allowed));
                return !allowed;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){
                log.event("signin_page_started","sign_in","started",login,Diagnostics.object("route",Diagnostics.route(url)));
            }
            @Override public void onPageFinished(WebView view,String url){
                log.event("signin_page_finished","sign_in","observed",login,Diagnostics.object("route",Diagnostics.route(url),"authentication_cookie_present",api.cookiePresent(url)));
                // Follow an actual provider-declared sign-in link. Never synthesize an auth callback.
                if(signInLinks!=null&&signInLinks.followed()<3&&PrimeApi.website(url)&&!Uri.parse(url).getPath().startsWith("/ap/")){
                    view.evaluateJavascript("JSON.stringify(Array.from(document.querySelectorAll('a[href]')).map(a=>a.href).filter(u=>u.includes('/ap/signin')||u.includes('/auth-redirect')).slice(0,16))",encoded->{
                        if(portal!=view||login==null)return;
                        try{Object outer=new JSONTokener(encoded).nextValue();JSONArray values=new JSONArray(outer instanceof String text?text:"[]");List<String> anchors=new ArrayList<>();for(int i=0;i<values.length();i++)anchors.add(values.optString(i));String target=signInLinks.next(url,anchors);
                            log.event("provider_signin_navigation","sign_in",target.isEmpty()?"unavailable":"success",login,Diagnostics.object("declared_anchors",anchors.size(),"followed",signInLinks.followed(),"hop_limit",3,"credentials_read",false));
                            if(!target.isEmpty()){log.event("provider_signin_link","sign_in","observed",login,Diagnostics.object("route",Diagnostics.route(target),"source","declared_page_anchor"));view.loadUrl(target);}
                        }catch(JSONException error){log.event("signin_link_decode","sign_in","failure",login,Diagnostics.exception(error));}
                    });
                }
            }
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error){handler.cancel();log.event("signin_tls_error","sign_in","failure",login,Diagnostics.object("tls_error",error.getPrimaryError(),"route",Diagnostics.route(error.getUrl())));}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame())log.event("signin_load_error","sign_in","failure",login,Diagnostics.object("error_code",error.getErrorCode(),"route",Diagnostics.route(request.getUrl().toString())));}
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response){if(request.isForMainFrame())log.event("signin_http_error","sign_in","failure",login,Diagnostics.object("http_status",response.getStatusCode(),"route",Diagnostics.route(request.getUrl().toString())));}
        });
        portal.setDownloadListener((url,agent,disposition,mime,length)->log.event("signin_download_blocked","sign_in","failure",login,Diagnostics.object("route",Diagnostics.route(url))));
        loginLayout.addView(portal,new LinearLayout.LayoutParams(-1,0,1));root.addView(loginLayout,match());
        done.setOnClickListener(v->{if(portal==null)return;String url=portal.getUrl();
            if(url==null||!PrimeApi.website(url)||!api.cookiePresent(url)){new AlertDialog.Builder(this).setMessage("Complete Amazon sign-in in the page below, then choose Done.").setPositiveButton("OK",null).show();return;}
            // Catalog always starts at the provider storefront, never an authentication callback or a selected trailer.
            catalogEntry="https://www.primevideo.com/storefront";CookieManager.getInstance().flush();closePortal(false);loadCatalog(true,false);
        });
        cancel.setOnClickListener(v->{closePortal(true);preloader.reset(scene.signedIn);showMenu(wantedMenu,false);});portal.loadUrl(catalogEntry);portal.requestFocus();
    }
    private void closePortal(boolean cancelled){
        if(portal!=null){portal.stopLoading();portal.setWebViewClient(new WebViewClient());portal.loadUrl("about:blank");portal.clearHistory();portal.removeAllViews();portal.destroy();portal=null;}
        if(loginLayout!=null){root.removeView(loginLayout);loginLayout=null;}
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(cancelled&&login!=null){login.cancel();login.finish(log,"cancelled",Diagnostics.object("reason","user_cancel"));login=null;}
        scene.requestFocus();
    }
    private void signOut(){
        closeTitleOptions();
        menuPositions.clear();loadedViews.clear();
        profileBusy=false;api.profiles.invalidate(true);scene.profileName="";
        epoch++;stopPlayer("cancelled");cancel("sign_out");closePortal(true);artwork.clear();logos.clear();progress.clear("account_context_changed");api.account=null;api.markVerified(false);scene.signedIn=false;next="";scene.titles.clear();scene.selected=0;
        preloader.clear();scene.preloading=false;WebStorage.getInstance().deleteAllData();CookieManager.getInstance().removeAllCookies(value->{CookieManager.getInstance().flush();preloader.reset(false);scene.message="Signed out. Open SETTINGS to sign in.";scene.invalidate();});
        getCacheDir().listFiles(file->{if(file.getName().equals("diagnostic-report.jsonl")&&!file.delete())log.event("shared_report_cleanup","sign_out","failure",null,Diagnostics.object());return false;});
        log.event("account_cleared","sign_out","success",null,Diagnostics.object("catalog_cleared",true,"cookie_removal_requested",true));
        page=null;pendingReturn=null;lastBrowse=null;pendingMenu=-1;browseBack.clear();wantedMenu=0;
    }
    @Override public void play(ProviderDocuments.Title title){
        previews.stop("title_activated");
        logos.stop("title_activated");
        if(profileBusy)return;
        String menuType=MenuDocuments.kind(title.type());
        if(Arrays.asList("genre","service","season","tvshow").contains(menuType)){
            if(page==null)return;MenuBrowser.Page owner=page;String key=BrowseViews.key(title,owner);BrowseViews.Saved saved=loadedViews.get(key);
            if(saved!=null){BrowseSnapshot previous=snapshot();cancel("public_view_restored");if(previous!=null)browseBack.push(previous);present(saved.page(),saved.selected(),false);log.event("public_view_restored","menu_navigation","success",null,Diagnostics.object("menu",owner.menu(),"cards",saved.page().titles().size(),"selected_index",saved.selected(),"continuation_retained",saved.page().next()!=null,"freshness_ms",SystemClock.elapsedRealtime()-saved.readAt(),"provider_requests_added",0));return;}
            int generation=epoch;readMenu("menu_open_"+menuType,op->{MenuBrowser.Page value=browser.open(title,owner,op);op.check();if(generation==epoch){loadedViews.put(key,value);browser.refreshGenreArt(title,owner.menu(),value,op);}return value;},true,false,true,false);return;
        }
        if(!scene.signedIn){signIn();return;}
        preloader.invalidatePersonal(2);
        String kind=title.type();
        if(Arrays.asList("season","series","show","tvshow").contains(kind)){
            new AlertDialog.Builder(this).setTitle(title.name()).setMessage("This first playback test supports directly playable titles. Select a movie or an individual episode.").setPositiveButton("OK",null).show();return;
        }
        Diagnostics.Operation op=begin("playback");readResume(title,op,epoch);
    }
    private void readResume(ProviderDocuments.Title title,Diagnostics.Operation op,int generation){
        scene.busy=true;scene.message="Checking saved progress…";scene.invalidate();
        worker.submit(()->{try{ResumeService.Plan plan=resumes.read(title,op);op.check();main.post(()->{
            if(!current(op,generation))return;
            if(plan.cloudAvailable()&&plan.choices().isEmpty()){preparePlayback(title,plan.scope(),0,"beginning",op,generation);return;}
            scene.busy=false;scene.message="";scene.invalidate();
            resumeDialog=ResumePrompt.show(this,title.name(),plan,log,op,choice->{resumeDialog=null;if(current(op,generation))preparePlayback(title,plan.scope(),choice.positionMs(),choice.source(),op,generation);},
                ()->{resumeDialog=null;if(current(op,generation))readResume(title,op,generation);},()->{resumeDialog=null;if(current(op,generation)){log.event("resume_choice","playback_resume","cancelled",op,Diagnostics.object("bookmarks_changed",false));cancel("resume_choice_cancelled");scene.message="";scene.invalidate();scene.requestFocus();}});
        });}catch(Exception error){fail(op,error,generation);}});
    }
    private void preparePlayback(ProviderDocuments.Title title,String scope,long position,String source,Diagnostics.Operation op,int generation){
        scene.busy=true;scene.message="Preparing playback…";scene.invalidate();
        worker.submit(()->{PrimeApi.Playback selected=null;try{
            resumes.checkScope(scope,op);selected=api.prepare(title,op);resumes.checkScope(scope,op);PrimeApi.Playback ready=selected;
            main.post(()->{
                if(!current(op,generation)){ready.session().close();return;}
                try{resumes.checkScope(scope,op);log.event("resume_handoff","playback_resume","success",op,Diagnostics.object("source",source,"position_ms",position,"profile_unchanged",true));openPlayback(ready,op,position);}
                catch(Exception error){ready.session().close();stopPlayer("failure");fail(op,error,generation);}
            });
        }catch(Exception error){if(selected!=null)selected.session().close();fail(op,error,generation);}});
    }
    private void closeResumePrompt(String reason){
        if(resumeDialog==null)return;AlertDialog dialog=resumeDialog;resumeDialog=null;dialog.setOnCancelListener(null);dialog.dismiss();
        log.event("resume_choice","playback_resume","cancelled",active,Diagnostics.object("reason",reason,"bookmarks_changed",false));
    }
    void openPlayback(PrimeApi.Playback selected,Diagnostics.Operation op){
        openPlayback(selected,op,null);
    }
    private void openPlayback(PrimeApi.Playback selected,Diagnostics.Operation op,Long position){
        previews.stop("feature_playback");
        logos.stop("feature_playback");
        if(active!=null&&active!=op)cancel("playback_started");active=op;pendingMenu=-1;pendingReturn=null;
        playback=new PrimePlayer(this,api,op,new PrimePlayer.Callback(){
            @Override public void failed(Throwable error){stopPlayer("failure");scene.message=message(error);scene.invalidate();showError(error);}
            @Override public void ended(){stopPlayer("success");}
            @Override public void stopped(){stopPlayer("cancelled");}
        });if(position==null)playback.open(selected,root);else playback.open(selected,root,position);scene.busy=false;scene.message="";
    }
    private void stopPlayer(String outcome){if(playback!=null){playback.close(outcome);playback=null;active=null;scene.busy=false;scene.message="";scene.invalidate();scene.requestFocus();if(page!=null&&page.kind().equals("progress"))main.post(()->{if(!destroyed&&!isFinishing()&&hasWindowFocus()&&playback==null&&portal==null&&page!=null&&page.kind().equals("progress"))reloadMenu();});}}
    // API 33+ Back stays with the registered system dispatcher. Older TV key
    // releases share its handler, so held repeats cannot confirm an exit.
    @SuppressLint("GestureBackNavigation")
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){
            if(Build.VERSION.SDK_INT>=33)return super.dispatchKeyEvent(event);
            if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())back();
            return true;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN)clearExitPrompt("cancelled","other_remote_action");
        if(playback!=null){
            if(playback.dispatchKeyEvent(event))return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private void report(){
        TextView text=new TextView(this);text.setText(log.report());text.setTextIsSelectable(true);text.setTextSize(12);text.setTextColor(Color.WHITE);text.setPadding(24,24,24,24);
        ScrollView scroll=new ScrollView(this);scroll.addView(text);new AlertDialog.Builder(this).setTitle("Complete diagnostic report"+(log.loggingFailed()?" · FILE WRITE FAILED":"")).setView(scroll).setPositiveButton("Close",null).setNeutralButton("Save",(d,w)->saveReport()).show();
    }
    private void saveReport(){
        shareReport();
    }
    private void shareReport(){
        try{File file=new File(getCacheDir(),"diagnostic-report.jsonl");try(FileOutputStream out=new FileOutputStream(file)){out.write(log.report().getBytes(StandardCharsets.UTF_8));}
            Uri uri=Uri.parse("content://com.smoothprime.privateapp.reports/diagnostic-report.jsonl");Intent intent=new Intent(Intent.ACTION_SEND).setType("application/x-ndjson").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("Diagnostic report",uri));startActivity(Intent.createChooser(intent,"Share private diagnostic report"));
        }catch(Exception e){log.event("report_share","diagnostics","failure",null,Diagnostics.exception(e));new AlertDialog.Builder(this).setMessage("No compatible sharing app is available. The full report remains under View diagnostic report.").setPositiveButton("OK",null).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request!=SAVE_REPORT)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){log.event("report_export","diagnostics","cancelled",null,Diagnostics.object());return;}
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){if(out==null)throw new IOException("No report destination");out.write(exportedReport.getBytes(StandardCharsets.UTF_8));log.event("report_export","diagnostics","success",null,Diagnostics.object());Toast.makeText(this,"Diagnostic report saved",Toast.LENGTH_LONG).show();}
        catch(Exception e){log.event("report_export","diagnostics","failure",null,Diagnostics.exception(e));new AlertDialog.Builder(this).setMessage("Could not save the report. The on-screen report is still available.").setPositiveButton("OK",null).show();}
        finally{exportedReport="";}
    }
    private void back(){
        previews.stop("back_navigation");
        if(resumeDialog!=null){resumeDialog.cancel();return;}
        if(profileBusy){profileBusy=false;epoch++;cancel("profile_user_back");api.profiles.invalidate(true);scene.profileName="";preloader.reset(scene.signedIn);showMenu(wantedMenu,false);return;}
        if(portal!=null||playback!=null||active!=null||!browseBack.isEmpty()||!scene.top)clearExitPrompt("cancelled","back_navigation");
        if(portal!=null){closePortal(true);preloader.reset(scene.signedIn);showMenu(wantedMenu,false);return;}
        if(playback!=null){playback.requestStop("back");return;}
        if(active!=null){BrowseSnapshot previous=pendingReturn;cancel("user_back");pendingMenu=-1;pendingReturn=null;if(previous!=null)restore(previous);else{scene.message="Cancelled.";scene.invalidate();}return;}
        if(!browseBack.isEmpty()){snapshot();BrowseSnapshot previous=browseBack.pop();restore(previous);if(page.kind().equals("progress")||page.kind().equals("watchlist"))reloadMenu();return;}
        if(!scene.top){scene.top=true;scene.invalidate();return;}
        confirmExit();
    }
    private void confirmExit(){
        long now=SystemClock.elapsedRealtime();
        if(exitAttempt!=null&&now-exitPromptAt<=EXIT_CONFIRM_MS){clearExitPrompt("success","second_back");finish();return;}
        clearExitPrompt("cancelled","expired");exitAttempt=new Diagnostics.Operation("application_exit");exitPromptAt=now;
        log.event("application_exit_prompt","application_exit","started",exitAttempt,Diagnostics.object("confirmation_window_ms",EXIT_CONFIRM_MS,"source","root_back"));
        exitToast=Toast.makeText(this,R.string.back_again_to_exit,Toast.LENGTH_LONG);exitToast.show();main.postDelayed(expireExitPrompt,EXIT_CONFIRM_MS);
    }
    private void clearExitPrompt(String outcome,String reason){
        main.removeCallbacks(expireExitPrompt);
        if(exitToast!=null){exitToast.cancel();exitToast=null;}
        if(exitAttempt!=null){exitAttempt.finish(log,outcome,Diagnostics.object("reason",reason,"confirmation_window_ms",EXIT_CONFIRM_MS));exitAttempt=null;}
    }
    // API 33+ is explicitly registered above; pre-33 TV remotes use this callback.
    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    @Override protected void onResume(){super.onResume();if(profileNeedsRestore){profileNeedsRestore=false;backgrounded=false;preloader.reset(scene.signedIn);showMenu(wantedMenu,false);}else if(backgrounded&&portal==null&&preloader!=null){backgrounded=false;preloader.refreshAll();scene.preloading=preloader.pending()>0;}else if(page!=null&&(page.kind().equals("progress")||page.kind().equals("watchlist"))&&scene.signedIn&&playback==null&&!scene.busy)reloadMenu();}
    @Override protected void onStop(){super.onStop();closeTitleOptions();previews.stop("app_backgrounded");logos.stop("app_backgrounded");progress.clear("app_backgrounded");api.selectedMetadata.clear();clearExitPrompt("cancelled","app_backgrounded");backgrounded=true;if(profileBusy){profileBusy=false;profileNeedsRestore=true;epoch++;api.profiles.invalidate(true);preloader.clear();}if(playback!=null)stopPlayer("cancelled");else if(active!=null&&portal==null)cancel("app_backgrounded");}
    @Override protected void onDestroy(){destroyed=true;epoch++;clearExitPrompt("cancelled","activity_destroyed");closeTitleOptions();previews.close();logos.close();progress.close();stopPlayer("cancelled");cancel("activity_destroyed");closePortal(true);preloader.close();browser.close();artwork.close();browseWarmer.shutdownNow();worker.shutdownNow();super.onDestroy();}
}
