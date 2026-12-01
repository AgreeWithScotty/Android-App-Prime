# SMooth Prime — private Android TV test

Sideload-only Android TV test app for the ONN 4K Pro. The user authorizes its
source and signed test APK on `AgreeWithScotty/Android-App-Prime/main` and `testing`, including
when that repository is public. This does not authorize a release-branch upload,
public release-channel promotion, or a ScottyWins update. The Kodi application
and its existing repairs are unchanged. Local signing keys remain excluded.

## Current update: 0.1.16-private

Hero artwork and browsing previews occupy a **1280 x 720 panel on the right** of
the 1920 x 1080 scene. The left 640 pixels are a black text column. A narrow
96-pixel fade blends only the picture's left edge into that column. The image is
fitted into the panel, and the native video surface matches the source's display
aspect ratio with no cropped zoom. Other aspect ratios receive black bars.
The shallow top and bottom fades stay at the panel's edges.

Program titles without a logo use smaller original SMooth Prime glyphs: primary
cap height **56**, continuation **28**, previously 100/50. Wrapping is confined
to the left column, with a 176-pixel title block. Logos also fit this column and
keep their original proportions. Metadata and synopsis stay beside the picture.
The compact style shares the existing glyph bitmap; it does not load a second
copy or change genre cards, navigation or card text sizes.

Amazon's optional transparent Title Art is still used when supplied. The
previous limited public sample found logos on 9 of 16 selected detail pages;
this is not whole-catalog or regional/account coverage. Text remains during
loading or when a logo is absent or fails. The original hero artwork stays until
the first native preview frame. Previews retain sound and stop on navigation,
dialogs, feature playback or backgrounding.

Real provider images/PNG logos, native screenshot pixels, actual decoded video
dimensions and the physical SurfaceView bounds verified this layout. Native
fallback glyph ink measured 57 pixels versus 101 in 0.1.15. Original diagnostic
viewer/Save/share was checked separately. The full movie player and resume code
remain exact versus 0.1.15; the historical public movie fixture did not expose
its previously accepted feature envelope, so their runtime checks could not be
repeated. See `feature-regression-limitation.json`; no replacement stream was used.
These are emulator checks; no physical ONN certification is claimed.

## Existing catalog behavior

Movies and TV keep independent browsing positions while the app is open. Switch
to Watchlist or another menu, then return: the same genre, selected program,
loaded cards and Back path are restored. Season/episode screens also retain their
place. Signing out, starting sign-in or switching profiles clears these memories;
they do not persist across closing the app.

**Hold OK on a program for Watchlist options.** A short OK still plays or browses.
The dialog offers Add to Watchlist or Remove from Watchlist using Amazon's own
selected-title action. The app checks the active profile, reads fresh action
metadata, posts its declared form once and confirms the resulting provider state
before reporting success. Watchlist refreshes without resetting Movies/TV.
The remote Menu key retains the original account and diagnostic actions.

Season cards now resolve their own season's images and hero artwork, rather
than reusing the show card. Missing artwork does not substitute a parent image.
All 26 Movies/TV genre cards use distinct verified provider images, checked by
asset identity, downloaded content hash and a visual comparison.

The native position/season/artwork/Watchlist-options tests passed on the TV
emulator. Signed-in Watchlist Add/Remove has not yet been exercised in this build;
no saved credentials were used for these checks. See the evidence below.


Browsing a movie or TV title now starts its Amazon-declared preview **with sound**
after a brief pause on the card. The original hero artwork stays visible until
the first video frame is rendered. The title, navigation and cards stay in place.
Leaving the card, opening a dialog, starting the movie, changing profiles or
backgrounding the app stops the preview and its audio. When a clip ends, the
artwork returns. Missing or refused previews leave the artwork on screen.

Previews use the selected page's autoplay hero clip when Amazon declares one,
otherwise its own explicit Trailer action. A full feature is never used as a
browsing preview. Previews have no resume/history writes or media session;
movie playback retains the existing controls, profile resume and diagnostic
saving. Availability depends on the title, region, account and provider response.

The upper-right on-screen Stop button is removed. Back during playback stops
the movie and returns to the selected catalog card. Back continues to return
through catalogs, seasons and menus. At the root menu, the first Back shows
**push back again to exit**; another distinct Back within three seconds closes
the application. A held Back counts once. Navigation, another remote action,
backgrounding or expiry clears the confirmation.

The top-right ACCOUNT button now opens **Amazon profiles** and displays the
active profile's name after verification. With the remote, move Right past
Settings, then press OK or Down. Choose an existing Amazon profile; the app
confirms Amazon's selected profile before reloading its Watchlist and In Progress.
PIN-protected profiles use Amazon's declared PIN challenge. Create additional
profiles in Prime Video first; this picker selects the profiles Amazon returns.

Local resume positions are separate for each Amazon account/profile and title.
Switching profiles stops playback, saves under the original profile, clears old
menus and pending requests, then preloads the selected profile's sections. Going
back to a profile restores its own positions. Positions from older app versions
belong to the first verified profile after upgrading; other profiles do not inherit
them. Profile names are display labels, never storage identities. Settings and
the remote's Menu key retain the original diagnostic view/save/share actions.

All seven main-menu entries begin preparing as soon as the app opens. Movies
and TV share the actual genre request; Extras loads its provider directory,
In Progress and Watchlist load for the saved signed-in account, Search prepares
the real provider form, and Settings is ready locally. Navigation shares pending
startup requests and uses completed pages immediately. The first visible artwork
is warmed in the existing image cache. Pages remain in memory for the current
account; personal sections refresh in the background on return. Sign-out clears
them, and returning to the app refreshes the menu data.

Loading uses one text message. The branded splash no longer appears on loading,
empty sections, or menu navigation. Android 12+ uses a black starting window with
a transparent icon instead of showing an additional branded launch screen.

The supplied ONN report showed authenticated Watchlist responses with HTTP 200,
but a typed native Watchlist view lacked the legacy page parameters required by
the continuation guard. This build derives the known Watchlist page context
from that typed view before validating continuation metadata. Readable cards
are retained if optional next-page metadata is unavailable. The old failure is
documented in `evidence/onn-report-watchlist-summary.json`; a post-fix signed-in
ONN Watchlist success has not yet been observed.

Each main menu keeps its own screen and provider-backed actions:

| Menu | Behavior |
| --- | --- |
| Movies | Original illustrated genre panels, then Prime movie cards and provider-declared next pages. |
| TV | Separate genre selection, Prime TV cards, seasons, then ordered episodes. Back restores each level. |
| In Progress | Preloaded Amazon Continue Watching collection, refreshed on return. Requires sign-in. |
| Extras | Amazon's Browse all subscriptions directory and each selected service's catalog. |
| Watchlist | Amazon Watchlist with background refresh. Hold OK on a program to add/remove; requires sign-in. |
| Search | Native TV text entry, Amazon's actual search form, and its Top results collection. |
| Settings | Existing account, reload, diagnostic view/save/share, and sign-out actions. |

Left/Right selects a top menu and opens its screen. Down or OK enters its choices.
Search and Settings open their dialogs on OK. Genres retain the original expanded
cover and narrow neighboring spines; Extras uses the original service-card layout.
The existing fonts, title graphics, menu glow and standard title row are retained.
Back returns to the selected genre, service or TV hierarchy level.

Left/Right now skip exactly **15 seconds**. OK pauses/resumes with the controls
visible or hidden, including immediately after a skip and with the timeline
focused. A held OK press toggles once. Skipping retains the paused/playing state.

Select the same movie or episode again to resume automatically where you stopped.
Each title has its own saved position on this TV. Progress is saved during
playback and when you pause, stop, or leave, and survives closing the app or
restarting it. A title that plays to the end starts from the beginning next time.
These positions are stored privately on the TV; account progress synchronization
is not implemented. Live playback does not receive an old movie position.

Playback now receives remote events through the production Activity, following
Google's Media3 TV guidance. Controls appear at startup and can be revealed with
Up/Down. Back releases playback and restores the selected catalog card. Dedicated
media Stop and native media-session Stop do the same.

| Remote action | Playback behavior |
| --- | --- |
| OK/Center on the video, timeline or Play/Pause | Pause/resume and show controls. An explicitly focused subtitle or settings button keeps its selection action. |
| Left/Right on the video, timeline or Play/Pause | Skip 15 seconds. Holding repeats 15-second skips. The paused/playing choice is retained. |
| Up/Down | Reveal controls without pausing. |
| Back during playback | Stop playback and return to the selected catalog card. |
| Back at the root menu | Show the exit message; press Back again within three seconds to close the app. |
| Dedicated Play/Pause/seek keys | Native Media3 transport actions. |

![Actual TV-emulator controls without the on-screen Stop button](evidence/player-controls.png)

The user confirmed stream playback on the ONN with 0.1.5. These controls were
exercised in 0.1.15 using real public-provider DRM playback and actual Android
keys on the emulator. Their production code is unchanged in 0.1.16; the old
public feature fixture is currently unavailable. ONN control testing is separate.

Catalog title links that start with a provider hostname without a scheme now
resolve to that hostname over HTTPS. HTML-escaped ampersands in those links are
decoded. This fixes duplicated-host paths that returned 404 before playback
could start. The original selected title and query are preserved.

A saved verified account keeps its signed-in header while Amazon refreshes the
session and the menu sections preload. It shows a sign-in request if Amazon confirms the session
is no longer authenticated. Playback selects the service domain from the actual
selected-title website, following the provider SDK's current-domain rule. A
Prime Video session therefore uses the Prime Video playback service, preserving
Android cookie-domain scope. Provider `globalError` responses are logged as failures.

The failure dialog's **Diagnostic report** button and **Save diagnostic report**
now invoke the original share/export function. It sends the complete
`diagnostic-report.jsonl` attachment through the original private share chooser.
The original exporter, report format, storage and sharing permissions are retained.

The selected title now supplies its own feature playback envelope. The app sends
Amazon's current VOD JSON request, retains the session handoff, and binds the
native Android license challenge to that exact session. It reports Android
capabilities directly and uses native Media3/MediaSession controls. See
[Android playback decision](ANDROID_PLAYBACK_DECISION.md) for the platform choices.

Install this APK **over the existing app**. The package ID and signing key are
unchanged, and the version code increases to 17. Keep the working sign-in data.

[Download APK](https://github.com/AgreeWithScotty/Android-App-Prime/raw/refs/heads/main/dist/SmoothPrime-Android-Private-0.1.16.apk)
· [Source ZIP](https://github.com/AgreeWithScotty/Android-App-Prime/raw/refs/heads/main/dist/SmoothPrime-Android-Private-0.1.16-source.zip)

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

This update targets main/testing only. Release and ScottyWins are excluded.

The existing **Update repository** Actions workflow runs manually. Its stable download links are [public APK](https://github.com/AgreeWithScotty/Android-App-Prime/releases/latest/download/SmoothPrime.apk) and [testing APK](https://github.com/AgreeWithScotty/Android-App-Prime/releases/download/testing/SmoothPrime-testing.apk). This branch update does not run that workflow; these links reflect its most recent manual run.

## Install and try it

1. Copy `SmoothPrime-Android-Private-0.1.16.apk` to the ONN using your existing
   local file-transfer method. Open it with a file manager and allow that file
   manager to install unknown apps if Android requests it. Install the APK.
2. Open **SMooth Prime Private**. Movies starts with genre choices. Use
   **SETTINGS → Sign in** if the app is not already signed in.
3. Complete Amazon's own sign-in page with the TV remote. Amazon may require a
   verification step. Choose **Done** in the toolbar after signing in.
4. Choose a genre, then browse the returned catalog with Left/Right. For TV,
   choose a show, season, then episode. Back stops playback and restores the
   selected card. Select that title again to resume. Up returns to the top menu.
5. If any step fails, open **SETTINGS → Save diagnostic report** or **Share
   diagnostic report**. Choose a private destination. The complete report can
   also be read under **View diagnostic report**; a file/share app is optional.

Movies and TV filter explicit Prime inclusion and title type. Search and Extras
can return titles that need another subscription, rental or purchase. Lists use
the pages and continuations Amazon actually supplies; exhaustive storefront
coverage is not certified. Personal collections are scoped to their own provider
records, never recommendations or local resume history. Account progress
synchronization, purchases and collection bundles are outside
this update. This app has its own Android sign-in and does not import Kodi data.

## Appearance and playback

The app uses the existing SMooth Prime fonts, textures, original RGBA title
glyphs, title splitting rules, card dimensions, and 1920×1080 scene coordinates.
The renderer scales that scene to the display. The native catalog scene is the
visual reference; Amazon's sign-in page and the initial Media3 player controls
use their own interfaces. Full pixel equality on the ONN has not been certified.

Android's installed Widevine component handles DRM. The app measures its actual
security level, secure HEVC decoder, and current display mode before requesting
quality. An L1 device with a secure 2160p HEVC decoder and 2160p display requests
UHD; other L1 devices request HD, and L3 devices request SD. Amazon can grant a
lower quality or refuse playback. No DRM security level or HDCP state is changed
or fabricated. The existing Windows/Chrome CDM bridge is not included.

Only the selected provider title and a manifest actually returned by Amazon are
used. There is no fabricated stream URL, alternative-title selection, external
player substitution, or hidden quality retry.

## Evidence and limits

`evidence/hero-layout-check.json` records the actual right-panel image fit,
96-pixel edge blend, unchanged image pixels beyond that edge, real source-matched
native preview surface without cropped zoom, sound and smaller glyph pixels.
`evidence/hero-branding-check.json` records real selected PNG/absence, cache and
selection cancellation. `hero-title-logo.png`, `hero-title-text-fallback.png` and
`preview-video.png` are actual native renders. No simulated provider was used.
`evidence/hero-layout-preservation-check.json` compares the delivered 0.1.15
source: full feature player/request/DRM/controls/resume, profile/Watchlist,
original diagnostic block and all 92 existing assets remain exact. Preview
transport, DRM, audio, first-frame handoff and shutdown are unchanged; its
viewport/surface sizing and geometry diagnostics are the intended changes.
The older hero-preservation evidence is historical for 0.1.15.
`evidence/feature-regression-limitation.json` records the current HTTP 200 selected
metadata/feature-parser failure before movie resources. The previous successful
full movie/remote/resume checks are preserved at commit
`b70b6c3911baf1902c5f43ce73eff8f020de4951`. Current preview video/audio is verified;
this does not establish signed-in full movie playback on the ONN.

`evidence/hero-preview-check.json` records actual provider trailer video/audio
decoding, first-frame artwork handoff, unchanged card pixels, cancellation,
natural completion and unchanged resume storage on the private TV emulator.
These checks do not establish signed-in preview availability or ONN behavior.
The existing profile evidence below remains from 0.1.12.

`evidence/profiles-check.json` records actual native Android profile discovery,
top-right remote navigation, the real provider-declared switch POST/redirect,
fresh active-profile confirmation, personal collection reload, and actual Android
storage isolation. The private existing-session check cleared its test cookies
and input afterward. It did not test a new password login or the ONN. Only one
Amazon profile was available, so changing between two real profiles and a real
PIN challenge remain unverified. The second storage namespace check establishes
local file isolation, not a second Amazon profile. No synthetic profiles or fake
provider responses are used. Private names, IDs, tokens, cookie values and the
native private profile screenshot are excluded from uploaded artifacts.

The local checks use a real Android TV emulator, real Amazon HTTP responses,
and the compiled application. `evidence/live-provider-device-check.json` records
the returned card count and explicitly distinguishes public catalog access from
account sign-in and protected playback. `evidence/catalog-render.png` is an
actual emulator screenshot. `evidence/report-export-verification.json` records
actual attachment reads and saves by a separate Android app for both the original
and corrected APK on the emulator; it does not claim an observed ONN transfer.
`evidence/main-menu-check.json` records native remote navigation, real Prime movie
paging, TV seasons/episodes, 102 subscription services, a service catalog, native
Search submission/results, Back restoration and original Settings actions.
`evidence/startup-preload-check.json` records all seven entries ready before
navigation, the shared Movies/TV request and reuse of the prepared Search form.
`evidence/menu-startup-loading.png` and `evidence/menu-search-landing.png` show
the actual loading and empty-section screens without a branded splash.
The adjacent menu screenshots are actual emulator renders. In Progress and
Watchlist account contents still need a signed-in ONN run; the credential-free
check verifies their separate sign-in state without claiming account access.
`evidence/resume-playback-check.json` records the current verification limit and
points to the successful 0.1.15 streamed-video checkpoint, disk persistence,
force-stop resume, title isolation and natural-completion checks in Git history.
`evidence/resume-report-export-check.json` records the current build's original
complete attachment export read by a separate Android app. It includes the actual
preview/layout/navigation events and failures; movie/resume events were not
generated because that fixture was unavailable.
Compiler, Android lint, APK signature and contents
checks are recorded in `evidence/package-validation.json` when packaged.

The real 0.1.0 Android device report confirms successful sign-in and 72 catalog
cards; its two legacy resource requests failed before a manifest/license.
The user reports successful ONN playback with 0.1.5. HD/UHD quality and the
updated controls and resume behavior still require an ONN run. Public provider/emulator checks are identified separately and do not
establish protected playback on the user's account.

The 0.1.15 native path obtained an actual provider manifest and Widevine license,
loaded DRM keys and rendered a public feature on the credential-free L3 emulator.
That evidence is preserved at commit `b70b6c3911baf1902c5f43ce73eff8f020de4951`.
The current `evidence/public-playback-contract.json` records the unavailable
feature fixture; current preview decoding is recorded separately. Signed-in ONN
L1 playback and HD/UHD remain unverified.

Reports contain release/environment, run/operation/attempt IDs, stages, timings,
HTTP status, redacted destinations/redirects, parser structure, safe server error
codes, exception locations, rendered-frame counters, and explicit terminal
outcomes. Passwords, verification codes, tokens, cookie values and private account
identifiers are excluded. Reports survive process restarts. Sign-in is marked
verified only after both provider account evidence and an authentication cookie
are present; a visitor cookie alone is insufficient.

## Build privately

The maintainer version metadata is saved in `evidence/versions.json` and its
adjacent original metadata files. This build targets the newest published stable
AGP/Media3/Gradle and SDK platform found there on November 27, 2026. AGP, Media3 and Gradle were reverified against
maintainer metadata on November 30; see `evidence/updated-version-verification.json`. Java 17
source compatibility preserves older Android TV support; the available local
JDK 21 runs the build and is not represented as a newly verified JDK release.

On the current Windows development machine:

```powershell
python tools/bootstrap.py
python tools/install_sdk.py
python tools/prepare_assets.py
powershell -NoProfile -ExecutionPolicy Bypass -File tools/build.ps1
python tools/package.py
```

`prepare_assets.py` needs the neighboring existing SMooth Prime source and Pillow.
The copied assets are already in the source ZIP, so an independent build can
skip that step. `build.ps1` uses a local JDK path; adjust it to the available
compatible JDK on another development machine. If running bootstrap at a later
date, reconcile its newly verified versions with the Gradle files before building.

Keep `private-signing/` securely on this development machine. It contains the
local signing key required for future APK updates. It is excluded from the source
ZIP and is never uploaded. Do not uninstall the app between private test updates
unless account data should be erased. The deliverable is a signed, non-debuggable
release APK; the emulator uses a separate debug build and check APK.

Optional installation through an already authorized ADB connection:

```powershell
adb -s DEVICE_SERIAL install -r SmoothPrime-Android-Private-0.1.16.apk
```

No Android device is automatically paired or connected, and no remote device is
modified by the build scripts. Emulator scripts only target `emulator-5580`.

## Source and notices

See `NOTICE.md`, `LICENSE`, and the bundled font license files. Not affiliated
with Amazon. Android and Amazon retain their respective product names and marks.
