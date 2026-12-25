# Kodi updates adapted to Android TV

**Superseded for sign-in by 0.1.27:** the user requires native app controls.
Read [Native_SIGNIN.md](Native_SIGNIN.md). Historical WebView observations below
are not the current sign-in implementation.

**Sign-in correction in 0.1.26:** the Kodi-style sign-in change described below
has been withdrawn after the user's regression report. Android uses its original
0.1.24 sign-in flow again. Read [SIGNIN_RESTORATION.md](SIGNIN_RESTORATION.md).
The following 0.1.25 sign-in observations are historical, not current behavior.

Baseline reviewed: Kodi0.2.87 main e0cd1c480b34fbc5230e1b271df5f1bdb851d313,
Android0.1.24 main17d6437d09ca7e1ff2ba233c696f18d05617070b.
Read Kodi HANDOFF,0.2.82–87 implementation notes and current production modules
before making these changes. Kodi sources and distribution channels are read-only.

| Kodi update | Android action |
| --- | --- |
|0.2.82 Recently Added | Add a collection card within Movies and TV, using the exact provider New and Upcoming entry, Prime/media scope, declared shelf tokens/pagination and original order. No release-year guessing or recommendation substitution. |
|0.2.83 fullscreen replay | Retain Android's native full-screen opaque PlayerView and already-tested resume/Stop/Back lifecycle; do not import Kodi window12005 or Windows CDM changes. |
|0.2.84–86 originals/preload/refresh | Start verified public genre originals early, retain encoded originals on bounded disk storage, prioritize visible content, and keep the old image while a replacement prepares. No all-images gate, frozen art policy or row reset. Android BitmapFactory already reads the complete image; do not port Kodi's prefix JPEG parser. |
|0.2.85 sign-in | Follow up to3 distinct provider-declared trusted sign-in links before the Amazon web form; reject logout, registration and unsafe returns. Passwords/codes remain inside Amazon's WebView. |
|0.2.85 constrained resources | Use Android's reported low-RAM policy for background artwork budgets; no Raspberry Pi model detection, image-source quality cap or Windows helper. |
|0.2.87 content reuse | Coalesce/cache exact public GET responses, keep Movies/TV scope separate, restore loaded public rows/selection/paging for15min in the current account epoch. Personal lists still refresh on each visit. No persisted continuation reuse across process restart. |
|0.2.87 Watchlist | Use the provider's existing direct My Stuff Watchlist route with one bounded navigation rediscovery; preserve strict collection/empty proof and fresh membership. |

Android references reviewed: [bitmap memory](https://developer.android.com/topic/performance/memory/bitmaps),
[bitmap loading](https://developer.android.com/topic/performance/graphics/load-bitmap),
[low-RAM reporting](https://developer.android.com/reference/android/app/ActivityManager#isLowRamDevice()).
Native Canvas rendering retains its bounded background decoder and existing
fonts/assets. Fetch original bytes once, decode for the display size, and keep
input independent of image/network completion. No new runtime dependency.

The former APK redirect link and the direct raw-host URL both returned HTTP200
and the exact signed0.1.24 bytes without authentication on2026-12-18. The reported
client message was not reproduced. New download links use the raw host directly;
the final APK's live bytes will be checked after main/testing upload. No GitHub
release or public/stable channel is created to provide a download.

Keep playback, remote handling, progress, profiles and the original diagnostic
viewer/Save/share block working. Validate actual provider/native behavior;
constructed cache/security checks are not account-login or protected-playback proof.


## Observed Android results — 0.1.25-private

The actual anonymous provider returned20movie and17TV Prime records on the
selected Recent shelves. Following their declared continuations yielded59and53
unique included records respectively and an explicit provider end. These are
observed counts for this region/time, not application limits. Movie/TV scope and
the initial ordering prefix were retained. The TV shelf required the provider's
next merchandising page. Recently Added reload rediscoveries use the same entry.

Concurrent actual public GET readers issued1HTTP request and shared the same
decoded document. Native category opening/paging/back/reentry retained52cards,
selection17and continuation; switching Movies/TV preserved the position. A
separately focused Horror collection loaded from the provider before activation.
The collection reentry cache expires after15min; existing tab snapshots retain
their prior independent behavior. No personal memberships enter this cache.

Two readers and a reopened image cache issued1actual image HTTP transfer, with
the original3,791,835bytes unchanged. Android decoded1920x1080correctly even
with the JPEG dimension header at offset2,274,806. A real second CDN image
replaced the first only after decoding; the previous bitmap remained meanwhile.
This is refresh-in-place, not the withdrawn frozen/all-images-ready design.

Actual public native playback/remote controls, OS focus/power/session behavior,
resume choice and explicit resume playback, preview sound/first-frame/cleanup,
were checked again. Declared anonymous sign-in navigation reached Amazon's /ap/signin after1hop; Amazon displayed its Continue shopping verification page. No challenge was bypassed, and the email/phone form and authenticated login remain unverified on this run. Original diagnostic
viewer/Save/share code, Diagnostics/ReportProvider and92existing assets compare
exactly with0.1.24. PrimePlayer, provider/DRM requests, profiles/Watchlist actions,
local/cloud progress and hero/preview production code remain unchanged.

No authenticated account login, current protected-title grant, Watchlist readback,
cross-device progress readback, physical ONN/HDMI/Bluetooth or TV Downloader run
is claimed. The URI rejection cases are policy-only checks. Public native stream
and PES acknowledgments are not proof of signed-in account synchronization.

Safe evidence: kodi-parity-check.json, kodi-parity-preservation-check.json,
kodi-parity-playback-check.json, kodi-parity-feature-check.json,
kodi-parity-preview-check.json, kodi-parity-signin-check.json,
kodi-parity-report-export-check.json and release-smoke.json. Maintainer releases
reverified: AGP9.5.3, Media3/session1.11.1, Gradle9.9.4. No dependency added.

Original Save exported1519679B/3170 valid JSONL lines to a separate UID using diagnostic-report.jsonl and its read grant, with no logging failure. Signed0.1.24->0.1.25 install-r retained report history/viewer/Save (84595B/183 lines).
