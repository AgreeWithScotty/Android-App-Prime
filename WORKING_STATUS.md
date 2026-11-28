# SMooth Prime Android TV 0.1.11-private

Removed the custom upper-right on-screen Stop button, its focus links and unused
resources. Back during playback still stops/releases the player and restores the
selected catalog card. Native media Stop and MediaSession Stop remain available.
OK pause/resume and exact 15-second skips are preserved. At the root menu, Back
shows the exact message "push back again to exit"; a second distinct press within
three seconds finishes the Activity. Held repeats count once. Dialog/list/season
Back retains its normal action. Navigation, other keys, expiry and backgrounding
cancel confirmation. API 33+ uses the existing system Back dispatcher; the older
TV key path handles releases. New exit operations record explicit success/cancel,
operation IDs, timings and reason; player diagnostics record Stop UI removal.

Actual native Android key/Activity checks passed: dialog Back does not arm exit,
first root Back stays open, exact toast text observed by Android accessibility,
timeout requires a new first press, navigation clears confirmation, held Back
counts once, and the second distinct root Back exits. The actual toast screenshot
was inspected. Real public DRM video verified the absent Stop button, Back
returning to the app, all previous OK/15-second/held-key cases and native media
and media-session Stop. The actual controls screenshot shows no custom Stop UI.
Resume saved 45013 ms to disk and
rendered at 45058 ms
after force-stop; title isolation, natural-end clearing and fresh 0 ms passed.

All seven menu roots still preload before navigation, sharing one Movies/TV read.
Actual public-provider navigation passed: 13 genres,
9 initial Prime movies plus 30
new next-page cards, 66 TV cards, season/ordered episode
Back restoration, 102 services and
92 selected-service cards, native Search
and original Settings actions. Loading text only and the prior Watchlist typed
context repair remain unchanged. Signed-in ONN Watchlist success is unverified.

PrimeApi, ProviderDocuments, WebPlayback, AndroidPlaybackCapabilities, ResumeStore,
Diagnostics, ReportProvider, original report/view/save/share block, preloader/menu
parsers and all original graphic/font assets are unchanged. The player change
is confined to its custom Stop UI configuration; license, media, quality, remote
transport, bookmarks and release protocol are preserved. Original Save exported
the complete 1082180-byte / 1922-line
report via the original content-URI grant to a separate UID, which read and saved
it. Menu/preload, Back exit, controls and resume events were retained without a
logging failure. Signed 0.1.10 -> 0.1.11 install-r, retained report history, complete viewer
and original Save passed.

Build/lint: 0 errors, 6 existing warnings per variant. Original signing identity,
exact assets and sanitized source packaging verified. AGP 9.5.3, Media3/session
1.11.1 and Gradle 9.9.3 were reverified against maintainer metadata on November28;
no dependency changed. These native/emulator checks do not establish new signed-in
ONN playback, profile separation or device-specific remote/HD/UHD performance.
Amazon profiles are possible; profile selection and per-profile local resume are
not implemented by this update. Source/APK target main/testing only; never touch
release, ScottyWins or the manual distribution workflow. Private reports, raw
provider documents, signing keys, toolchain and local helpers stay excluded.
