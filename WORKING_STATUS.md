# SMooth Prime Android TV 0.1.12-private

The original top-right ACCOUNT position opens Amazon's real profile picker.
Right past Settings, then OK/Down opens it; the active name appears after provider
verification. Settings and Menu retain original diagnostic/account actions.
Profile discovery uses the existing provider /gp/video/profiles route and actual
switchLink metadata. Returned IDs bind selection; names are labels. Declared PIN
challenges request proof from Amazon. No profile is fabricated or silently chosen.
Profile-switch POST redirects are not followed and no body is forwarded; a fresh
read on the original Amazon origin must confirm the requested profile. Other
HTTP/DRM/menu redirect rules remain unchanged.

Switching closes the old player before changing context, clears all navigation,
preload generations and prepared Search state, and fetches fresh selected-profile
Watchlist/In Progress and menu data. Old results cannot republish across epochs.
Canceled/failed switches remove the uncertain context and reverify before personal
data or playback. Account changes/sign-out discard selected context. Background
refresh preserves focus on the profile button. No repeated branded splash added.

Resume storage captures a private SHA-256 account/profile namespace at player
creation; late saves remain bound to that player. Per-title positions, clearing
and natural completion are isolated. Old unscoped positions migrate only to the
first verified profile, preserving existing positions without sharing them.
Names, IDs, PINs, proof/CSRF values, cookies and profile scope hashes are not logged.

Actual existing-session native Android check passed: 1
real profile, provider authentication, top-right D-pad/OK picker and active label,
Back dismissal without sign-out, real declared switch POST returning
302, fresh same-profile confirmation,
old menu generation invalidation and real selected-profile Watchlist/In Progress
reload. Native private screenshot inspected and excluded from uploads. Actual
Android files verified legacy migration, independent namespace positions, late
old-player saves retaining their owner, and profile-local completion clearing.
The second namespace is a storage check, not a fake Amazon profile. Only one
Amazon profile was available: two-profile server switching and PIN roundtrip
remain unverified, as do ONN-specific profile behavior and new password login.
Private test cookies/input were cleared; original local session was not modified.

Final actual public-provider regression passed all seven preloaded roots,
13 genres, 9 first-page Prime movies
plus 30 new next-page cards, 67
TV cards, season/episode Back restoration, 102
services and 92 selected-service cards,
native Search and original Settings. Real public DRM video verified OK/15-second
skips/held keys/Back/media and session Stop, with no on-screen Stop button.
Resume saved 45013 ms and rendered
at 45027 ms after
force-stop; title isolation/natural completion/fresh 0 ms passed. The exact
Back-again-to-exit prompt and distinct-press/timeout/cancel checks passed.

Original Save transferred the complete 815978-byte /
1511-line JSONL report to a separate Android UID
under the original content-URI grant. Profile/migration, menu/preload, controls,
resume and exit events were retained; logging_failure false. Diagnostics,
ReportProvider and the report/view/save/share block remain unchanged. Signed 0.1.11 -> 0.1.12 install-r, retained report history, original report viewer
and Save passed.

PrimePlayer, WebPlayback, provider document/pagination parsers, capability/quality
logic and original graphic/font assets are unchanged. Existing menu preload
protocol is preserved; personal reads and playback preparation require a confirmed
profile. Lint 0 errors / 6 existing warnings per variant; same signer and exact
assets verified. AGP 9.5.3, Media3/session 1.11.1 and Gradle 9.9.3 were reverified
against maintainer metadata on November28; no dependency changed. Native checks
do not establish ONN HD/UHD quality or full pixel parity. Profiles select existing
Amazon profiles; creation and cross-device progress writes are not added.

Only main/testing are authorized. Release/ScottyWins/manual distribution workflow
remain untouched. Private reports, profile screenshot, raw provider responses,
session fixtures, signing keys, build tools and local helpers remain excluded.
