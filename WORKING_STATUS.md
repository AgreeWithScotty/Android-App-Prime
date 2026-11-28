# SMooth Prime Android TV 0.1.10-private

All seven main-menu entries prepare at app startup, independently of navigation.
Movies and TV share one real categories request; Extras preloads its actual
provider directory, In Progress and Watchlist load for the saved account, Search
prepares the actual provider form, and Settings is local. Foreground navigation
shares pending requests instead of restarting them. Completed pages remain in
account-scoped memory, with first visible artwork warmed using the existing
cache. Personal pages refresh in the background on revisit and playback return;
foreground return refreshes menus. Account changes clear old work and pages.

Loading uses a single text message. No in-app branded splash is drawn during
startup, navigation or empty sections. Android 12+ has a black system starting
window with transparent icon; the operating system's launch window still exists.
Original menu/card fonts, images, genre panels and title graphics are preserved.

The supplied actual ONN 0.1.9 report had two authenticated HTTP 200 Watchlist
responses, typed MyStuffWatchlistView, one Grid, pagination capability and no
legacy swiftPageParameters. The continuation guard rejected missing page context
before assigning the existing native Watchlist context. This build derives it
from that typed view before the guard. Readable cards remain visible with an
explicit notice if optional paging is unavailable. The public-safe summary is
evidence/onn-report-watchlist-summary.json; the raw user report is excluded.
Post-fix signed-in ONN Watchlist contents have NOT been observed.

Actual production Activity and public-provider emulator checks passed: all seven
roots ready before navigation, one shared Movie/TV request, prepared Search form
reused, 13 genres, 9 Prime movie cards plus 30 new next-page cards retaining
selection, 70 TV cards, one season/two ordered episodes and Back restoration,
102 services/92 selected-service cards, 9 actual Search results, original Settings
actions. Credential-free personal entries establish their own sign-in state,
not account contents. Actual startup and Search landing screenshots were checked.

Actual DRM video regression passed all remote controls: exact +/-15000 ms skips,
OK with controls visible/hidden/timeline/after skip, held-key behavior, retained
play/pause state, and Stop button/Back/media Stop/MediaController Stop. Resume
saved 45000 ms to disk and rendered at
45013 ms after force-stop; title isolation, natural
completion clearing and fresh start at 0 ms passed.

PrimePlayer, ResumeStore, ProviderDocuments, PrimeApi, WebPlayback, capability
probes, Diagnostics, ReportProvider and the original report/view/save/share block
are unchanged from 0.1.9. No file picker or new report-saving flow was introduced.
The original Save action transferred the complete 639937-byte /
1117-line report to a separate Android UID, which read and
saved it using the original content-URI grant. It included menu/preload, remote
and resume events; logging_failure was false. Signed 0.1.9 -> 0.1.10 install-r, launch, retained report history, complete
viewer and original attachment Save passed.

Menu preload diagnostics capture operation IDs, account generation, stages,
timings, cache use, parser/protocol structure and explicit outcomes, with normal
HTTP/redirect/error diagnostics retained. Secrets and private account values are
excluded. Build/lint passed with 0 errors and 6 existing warnings per variant.
AGP 9.5.3, Media3/session 1.11.1 and Gradle 9.9.3 were reverified against
maintainer metadata on November 28, 2026. No dependency version changed.

No updated ONN playback, controls, resume, HD/UHD or full pixel parity claim is
made. The user's earlier successful ONN playback remains historical evidence.
Watchlist editing, cloud progress sync, purchases and exhaustive storefront
coverage are outside this update. Only main/testing are authorized; never update
release, ScottyWins or dispatch the distribution workflow. Signing keys, raw
provider responses, private reports, toolchains and local helpers stay excluded.
