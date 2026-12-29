# SMooth Prime — private Android TV test

Sideload Android TV app for the ONN 4K Pro, using the original SMooth Prime
fonts and artwork. Source and signed test APKs are authorized on
`AgreeWithScotty/Android-App-Prime` **main and testing only**. No release branch,
distribution workflow, PrimeScene release or ScottyWins update is authorized.
Local signing keys, account data and downloaded tools are excluded.

## Current update: 0.1.29-private

Native sign-in's final keyboard action now says Continue, Sign in or Verify and
invokes Submit directly. Next moves to the following field in a multi-field form.
Back from the keyboard selects Submit on Android30+, and each selected button
has a solid white background, black text and cyan outline. D-pad Up returns to
the input. Repeated actions cannot submit while a request is already pending.

Actual TV-emulator checks verified keyboard Enter reaches required-field
validation without Back, the keyboard action label, Back-to-Submit focus, D-pad
focus movement and actual white/black button states. The signed update and
original Save passed, with editor/focus/validation diagnostics included. No
account credentials were submitted; completed login on the Hisense remains
unverified. Only NativeSignIn changes in production; all138 other production
files, including transport/parser/playback/resume/original exporter, are exact.
See [sign-in details](Native_SIGNIN.md), [control check](evidence/signin-actions-check.json)
and [signed update/Save check](evidence/signin-actions-release-check.json).

## Retained email entry correction: 0.1.28-private

Fixed native email/phone entry. Sign-in starts at the same Prime Video account
page as Kodi; it no longer appends a Prime-only settings path to Amazon's shopping
site. The asynchronously added native input now clears AlertDialog's no-editor
keyboard flag, so remote OK opens the TV keyboard.

The actual Amazon email form passed visible-field bounds, remote OK, text entry
and clearing, keyboard Back, and dialog Cancel/Back checks on the task-owned TV
emulator. The signed 0.1.27-to-0.1.28 update and original diagnostic Save passed.
No account credentials were submitted; completed account login and physical ONN
behavior remain unverified. Only NativeSignIn changes in production; playback,
resume, diagnostics, catalog and profiles are exact baseline code.
See [native sign-in details and Android references](Native_SIGNIN.md),
[entry check](evidence/email-entry-check.json), and
[signed update and Save](evidence/email-entry-release-check.json).

## Retained native sign-in: 0.1.27-private

Amazon sign-in now uses **native Android TV app screens**, with no WebView,
website display or external browser handoff. Native fields represent Amazon's
declared email/password, verification-code, verification-choice, security-image
and approval steps. Credentials go only to the same trusted Amazon account form
that requested them; hidden/submit values and cookie/redirect scope are retained.
Unsupported challenges stay on a native error screen with Retry/Cancel/Save.
See [native sign-in implementation and verification](Native_SIGNIN.md).

The actual anonymous Amazon email form was rendered using native EditText,
with native focus, Back/Cancel cleanup, secure windows and no saved input state.
No credentials were submitted, so password/MFA completion, authenticated login
and physical ONN behavior remain unverified. Actual public playback/remote,
resume, original report Save and signed upgrade passed. Existing playback,
DRM, catalog, artwork, profiles and Watchlist actions are retained.

## Retained catalog updates: 0.1.25-private

Adapted the relevant Kodi0.2.82–87 changes to Android; see
[the source-to-Android mapping and observed checks](KODI_PARITY.md).

- Recently Added is available within Movies and TV. It uses Amazon's declared
  Prime shelves, original order and continuations, with separate movie/TV scope.
- Shared public GET responses and decoded documents are reused. Loaded public
  categories retain appended pages, selection and continuations on reentry.
  The collection cache expires after15min; existing independent tab-position
  restoration remains. Profile/account changes clear the context.
- Verified original genre artwork starts loading at launch. Visible images and
  the focused collection take priority; nearby collections warm in the background.
  Bounded original-image disk storage avoids duplicate transfers. The displayed
  image stays until its replacement is decoded, without resetting the row.
- Android's own low-RAM report sets background budgets. Original provider image
  URLs/bytes and native adaptive playback quality are preserved.
- Sign-in uses native controls in 0.1.27; earlier WebView flows are superseded.
  The direct Watchlist route has a bounded My Stuff rediscovery; personal
  membership still refreshes on each visit and is never stored in the public cache.

Real public-provider/native checks passed for the new collections, image cache,
category positions, playback/remote controls, resume, preview sound, anonymous
sign-in destination, original report Save and signed upgrade. Authenticated Watchlist,
cross-device account state and the physical ONN/TV Downloader remain unverified.
APK links below use the raw host directly to avoid GitHub's redirect.

## Existing playback audit: 0.1.24-private

Reviewed playback against current Android TV and Media3 documentation. See
[the audit](ANDROID_TV_PLAYBACK_AUDIT.md) for sources, findings and test limits.

- Only active user-started feature video keeps the TV awake. Browsing, previews,
  pause, suppression, buffering, completion and release allow Ambient Mode.
- Feature playback now enables Media3's audio-output-disconnect pause, matching
  previews. Audio-focus suppression/restoration also saves progress correctly.
- Media3's buffering indicator appears while playback is waiting for data.
- Timeline, time labels and bottom buttons sit inside the5% overscan-safe area;
  the video and background scrim still fill the screen.
- Connected controllers retain transport/Stop but cannot replace or clear the
  selected provider stream. Untrusted controllers retain their default read-only
  access. Selected-track and playback-power diagnostics are recorded.

Native public-provider checks verified screen/audio-focus transitions, buffering,
D-pad settings/subtitle popups, media-session permissions, Home cleanup, resume
and all remote Stop routes. Android blocked protected disconnect-event injection;
physical Bluetooth/HDMI/ONN and authenticated account checks remain unverified.
The original diagnostic viewer/Save/share implementation and92assets are exact.

## Existing full-screen containment: 0.1.23-private

Full-screen playback now covers the underlying seasons/catalog screen with an
opaque black background. Video retains its original aspect ratio: 4:3 has black
side bars, widescreen has black top/bottom bars, and 16:9 fits normally. The
Media3 shutter is inside the resized video frame, so setting only its color
cannot cover the surrounding screen. See ANDROID_PLAYBACK_DECISION.md for the
maintainer references and the containment rule.

Real native decoding/compositor checks cover 4:3, 16:9 and 2.4:1 local clips,
including a negative control reproducing the former transparency leak. A
separate public-provider run verifies native Widevine playback, resume, OK
pause, 15-second skips, Back stop and progress acknowledgments. Local layout
checks do not establish authenticated Ghost Stories playback on the ONN.

Only PrimePlayer changes in production Java. Stream requests, DRM protocol,
catalog, profiles, progress, previews and the original diagnostic viewer/Save
code are preserved. Diagnostic events now include viewport/video/surface sizes
and whether the opaque player fully covers the catalog.

## Existing catalog repair: 0.1.22-private

Fixed the catalog's premature cutoff. Browse/Search grids now use Amazon's
actual browser capability, not the unrelated Alexa capability found elsewhere
in the page. The old requests stopped at roughly 60 raw results; the corrected
requests retain the real continuation and keep loading until Amazon ends it.

Genre selection is bound to that genre page's own Movies/TV section. Cards come
from the selected grid's direct entries; nested related-title and action records
cannot become catalog entries. Legitimate overlap between genres remains.

All movies and All TV shows now combine the provider's genre catalogs, deduplicate
program IDs, and retain each collection's continuation. They no longer flatten
a few storefront recommendation shelves. Existing Prime eligibility filtering
is retained. More pages load as focus approaches the final five cards, preserving
the currently selected card and the Back path. Duplicate/filtered pages advance
without falsely declaring the catalog finished.

Actual Android TV checks loaded 339 unique Prime movie entries and 305 TV entries
after eight All batches, both with more available. Individual movie/TV genres
were checked across multiple real provider pages. These are observed loaded
counts, not totals for Amazon's regional/account-dependent library. Real search,
native playback, resume, remote controls and report export have separate evidence.

## Existing watched status and resume support

Browsing cards and the selected hero now show Kodi-style watched status and
played/time-left labels, plus a progress bar. Completed programs say **Watched**;
explicitly unstarted programs say **Unwatched**. Unknown account data stays blank.
Estimated time is marked with `~`. Small provider percentages keep their 0–100
scale rather than being mistaken for fractions.

Visible titles refresh in the background for the confirmed Amazon profile.
Only the selected program's own record and identity-matching Feature actions
supply progress. Trailers, sibling episodes and related recommendations cannot
provide it. For a movie or episode, the farther positive saved position from
Amazon and this TV supplies played/time-left. A fresh completed state wins over
an older in-progress card. Browsing data is cleared on profile/account changes,
backgrounding, page visits and after playback's final progress request settles.
These read-only lookups do not change playback, stream selection or reporting.
The original diagnostic viewer, Save filename, share action and read grant remain
unchanged. Current hero geometry, title size, previews with sound, Watchlists,
navigation positions and single farthest Resume choice are retained.

Validation distinguishes constructed watched/positive-progress presentation cases
from a real public unstarted episode schema. Signed-in account collections,
cross-device readback and physical ONN behavior still require a real account run.

## Previous update: shared playlist selection


The shared playback parser now accepts one provider Main feature with optional
startup Card entries, matching the Kodi Neagley fix. It preserves that Main's
original URLs, quality metadata and the existing CDN ordering. Unknown segments,
missing/multiple Main entries, malformed entries and oversized playlists remain
explicit errors. This applies to every selected title; there is no show-name or
title-ID exception. DRM, source selection, cloud progress and diagnostic saving
retain their existing behavior.

The original Neagley failure was established by a real Kodi HTTP200 resource
response containing Card + Main. Its sensitive raw response was removed after
retaining redacted evidence. Android regression checks use fresh public Main
resources and explicitly constructed mixed-shape cases; these do not certify
authenticated Neagley playback on the ONN.

Opening a movie or episode checks Amazon's saved progress for the selected
profile, then offers **Resume from [time]** and **Start over**. Resume receives
the initial remote focus. Only the farthest saved position is shown. For example,
three minutes on one device and six on another produces one **Resume from 6:00**
choice. Start over and cancellation remain available.

The Amazon lookup is a fresh request to that program's existing detail URL.
Its primary Feature action must identify the exact selected movie or episode
through Amazon's own compact-to-canonical title mapping. A season page may
contain the selected episode's own record; another episode's position, trailer,
secondary action or live program cannot supply its progress. Amazon's seconds
are converted to Media3 milliseconds using the conversion verified in Amazon's
current player adapter. The active profile is checked again before playback.

If progress cannot be checked, the app offers Retry, Start over and any position
already saved on this TV. It does not treat a failed lookup as no progress.
Cancel or Back closes the choice without starting playback. Start over selects
zero explicitly and leaves the old bookmark intact until actual playback starts
and the existing player checkpoints it. Preparing a stream never erases progress.

Local bookmarks remain separate by account/profile and exact title ID. The same
ID now matches across Amazon.com and PrimeVideo.com catalog URLs; existing
bookmarks migrate with their timestamps and profile ownership intact. Completed
playback clears the local bookmark. Local checkpoints survive closing the app.
The app now **uploads playback progress to Amazon**, using the original selected
profile and feature session. Reporting begins only after native video renders.
It sends Start, periodic Play/paused heartbeats at Amazon's returned interval,
immediate pause/resume and seek checkpoints, and Stop on Back, backgrounding,
playback failure or natural completion. Completion reports the actual end position;
it does not invent a watched flag. Browsing previews never send progress.

Each upload retains the original session's cookies and consumes Amazon's rotating
session token. Queued final saves cannot switch to the cookies of a newly selected
profile. Reporting runs separately from native playback and local saves, so Stop
does not wait for a network request. Temporary reporting failures leave playback
and local bookmarks working and display a failure message. Explicit provider
concurrency/identity refusals are honored. Session-token expiry renews Start using
the same selected envelope/session; no legacy UpdateStream fallback is used.

After an acknowledged Stop, the app reads the same program with the same original
profile cookies and records whether Amazon's visible resume position matches.
The report distinguishes an accepted write from a confirmed readback. Failed
requests do not claim that another device has received progress. Tokens/cookies
remain in memory and are cleared after the final request; no credential-bearing
retry queue is persisted.

The original feature request, selected manifest, Widevine license flow, decoder
selection, remote control actions and local bookmark implementation are unchanged.
The native player supplies actual content positions to the separate reporting
worker. Original diagnostic viewer,
Save, sharing URI, filename and permissions are unchanged.

## Existing interface and catalog

Hero artwork and previews occupy a right-hand **1280 × 720** panel at x640 in
the 1920 × 1080 scene. The left column is black. A **96-pixel** blend covers the
media edge; pictures and video preserve source proportions without cropped zoom.
Titles without supplied logos use smaller original glyphs, primary56/secondary28,
in the 536-pixel text column. Supplied transparent title logos retain their colors
and proportions. The previous sample's 9-of-16 logo availability is not a claim
that all programs or regions provide them.

Browsing previews play **with sound** after a short pause on a title. Artwork
remains until the first native video frame. Navigation, dialogs, feature playback,
profile changes or backgrounding stop the preview. Missing/refused clips leave
artwork visible. Previews never write resume positions or substitute a feature.

All seven menu roots preload at startup. Movies and TV retain independent genre,
program selection and Back paths while the app is open. Watchlist or another
menu can be visited without losing those positions. Profile/sign-in changes
clear those browsing memories. Season cards use their own artwork; the 26 genre
cards have distinct verified provider images.

**Hold OK on a program for Watchlist options.** A short OK plays or browses.
Add/Remove uses the selected program's Amazon-declared action and verifies the
result before reporting success. ACCOUNT at the top right opens Amazon profiles.
The app verifies the chosen profile before loading its personal collections.
Separate local storage checks do not establish switching between two real
Amazon profiles or completing a real profile PIN challenge.

## Remote controls

| Remote action | Behavior |
| --- | --- |
| OK on a program | Open its resume choice, play, or browse its TV hierarchy. |
| OK during playback | Pause/resume; explicitly focused subtitle/settings buttons retain their action. |
| Left/Right during playback | Skip exactly 15 seconds and retain paused/playing state. |
| Up/Down during playback | Reveal controls. |
| Back during playback | Stop and return to the selected catalog card. |
| Back in the resume choice | Cancel without changing the saved position. |
| Back at the root menu | Show “push back again to exit”; another distinct Back within three seconds exits. |
| Dedicated media buttons | Native Media3 play/pause/seek/Stop actions. |

A held Back counts once. There is no upper-right on-screen Stop button.

## Install the signed test update

[Download APK](https://raw.githubusercontent.com/AgreeWithScotty/Android-App-Prime/main/dist/SmoothPrime-Android-Private-0.1.29.apk)
· [Source ZIP](https://raw.githubusercontent.com/AgreeWithScotty/Android-App-Prime/main/dist/SmoothPrime-Android-Private-0.1.29-source.zip)

1. Transfer `SmoothPrime-Android-Private-0.1.29.apk` using the existing TV transfer
   method and install it over the previous test app. The package and signing
   identity are retained; do not uninstall to update.
2. Open SMooth Prime. A previously verified account retains its signed-in header
   while it refreshes. Sign in through Amazon's page only if needed, then use Done.
3. Choose the intended Amazon profile under ACCOUNT. Select a movie or individual
   episode that was started in another Prime app/device using that same profile.
4. Choose Resume or Start over. Back cancels the choice. Back during playback
   stops the stream and records the TV position.

With an already authorized Android debugging connection:

```text
adb -s DEVICE_SERIAL install -r SmoothPrime-Android-Private-0.1.29.apk
```

## Diagnostics and verification

The original Settings **Save diagnostic report** action shares the complete
`diagnostic-report.jsonl` attachment using its original content URI/read grant.
No document picker or scrolling requirement has been added. Existing View and
Share actions remain. If the TV has no compatible sharing app, the full report
remains available through View diagnostic report.

Reports record release/environment, operation/attempt IDs, stage, timings, HTTP
status, redacted routes/redirects, parser structure, safe server errors, exception
locations and explicit success/cancel/failure. Resume reports include lookup
outcome, source, position, identity binding, profile checks, selection, first
frame and storage results. Passwords, codes, tokens, cookie values and private
account identifiers are excluded. Saving failures are recorded.

Current evidence:

- `cloud-progress-protocol-provenance.json`: current first-party PES endpoints,
  request fields, ISO duration format, token rotation and heartbeat rules.
- `cloud-resume-protocol-provenance.json`: actual current Amazon metadata,
  first-party player-adapter conversion and source hashes.
- `cloud-progress-check.json`: actual Amazon Start/Pause-update/Stop acknowledgments
  after real video frames, cookie snapshot isolation using a non-auth marker,
  and native default Resume/Start over/Back/Retry controls (historical0.1.18).
- `farthest-resume-check.json`: current single farthest-time choice in either
  direction, native remote selection and playback regression,
  local profile isolation, legacy host-key migration, durable actual checkpoints,
  real public feature rendering, explicit start at45.14s, OK pause, 15s skips and
  Back Stop. Modified positive-position inputs verify parser/UI behavior only.
- `farthest-resume-preservation-check.json`: original report block, all92 assets,
  feature transport/DRM/controls/checkpoints, profiles, menus and previews retained.
- `resume-report-export-check.json`: actual complete attachment read and saved
  by a separate Android UID, including the new native resume and feature events.
- `release-smoke.json`: signed update, launch, report history and original Save.
- `package-validation.json`: build, lint, signature, package contents and hashes.

**A signed-in positive cloud checkpoint and physical ONN behavior have not been
verified in this build.** The provider schema was read without credentials.
Positive-position parser cases modify that response; they are not account or
cross-device synchronization evidence. Amazon acknowledged the actual Start, Pause-update and Stop requests for the
public native session, returning a 180-second callback interval. Its public detail
page remained unwatched, so this does not establish a signed-in account write or
cross-device synchronization. The player independently rendered a real
provider-granted public episode at the selected test position. No saved login
was used. New password login, authenticated Watchlist Add/Remove, two-real-profile
switching/PIN and HD/UHD on the ONN remain separate checks.

Earlier versioned evidence is retained as history. The old0.1.16 feature check
used a season URL as an episode fixture and could not select its feature. This
update's native check uses an episode link actually declared by Amazon, without
changing production title/source selection or relaxing the feature parser.
Hero/layout/menu/profile/Watchlist evidence retains its own recorded version;
it is not presented as newly repeated signed-in success.

## Native playback and build

Media3 handles DASH, Widevine, native decoding, audio, subtitles, transport and
media-session controls. The selected program's existing Amazon envelope/session
protocol obtains its manifest and license. No stream URL, account security level,
alternative title or quality fallback is fabricated. Android capabilities choose
the requested quality; the provider can grant less or refuse playback.

Existing AGP9.5.3, Media3/session1.11.1 and Gradle9.9.4 dependencies remain
unchanged for this input fix. Their earlier maintainer checks are dated historical
evidence in `updated-version-verification.json`, not a claim of current releases.
The local Windows build uses the retained Android SDK/JDK toolchain:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/build.ps1
python tools/package.py
```

Signing material stays in the excluded local `private-signing` directory. Source
archives use an explicit allowlist, exclude credentials/raw private reports/tools,
and substitute the public build status for private work notes. Existing test APKs
and source archives remain available for upgrade/rollback regression history.
The neighboring Kodi source and all its existing repairs are unchanged.
