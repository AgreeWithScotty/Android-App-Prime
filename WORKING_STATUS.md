# SMooth Prime Android TV 0.1.15-private

The hero uses the selected provider header's optional transparent titleLogo.
Public sample: 0/140 catalog cards declared logos; 9/16 selected detail pages did.
Coverage varies. No titleLogo means the existing SMooth Prime title text; loading,
HTTP/parse/decode failure also retains text. Only actual declared image URLs are
used. The PNG keeps its original colors/aspect ratio, trims transparent padding
and fits a 1000x240 scene area. Card names and season/episode identity remain text.

Black on the left fades into the brighter right image or video, using the same
foreground Canvas layer over either source. The existing bottom vignette remains;
a shallow top fade preserves navigation/account readability. No card tint or
player/video bounds were changed. Artwork remains until the native first frame;
browsing previews retain volume 1, audio focus, cancellation and natural ending.

Selected-title enrichment starts after 500ms, with one cancellable worker and
background decode/alpha bounds. Cache limits: 12MiB decoded logos, 128 title URL/
absence entries with five-minute TTL. A five-second, one-title metadata handoff
avoids duplicate logo/preview title GETs; original and redirect identity must
match, cancellation/context generation is checked, and clear does not block UI.
Full feature metadata/PRS/DRM/HTTP remains byte exact and bypasses that cache.
Profile/sign-in/sign-out/expired-account boundaries clear logo/metadata state;
background stops requests and clears the short raw metadata handoff.

Diagnostics record selected-header structure, whether titleLogo exists, actual
HTTP status/redacted routes/timings, transparent image dimensions, rendering mode,
exceptions and explicit success/cancel/failure. Names/IDs and credential values
are excluded. Original Diagnostics/ReportProvider and complete report/view/save/
share block remain byte exact. No new picker or report scrolling requirement.

Real native public-provider checks passed transparent logo/text fallback, cache,
selection cancellation, context clearing, actual left-black/right-undimmed pixels,
audible preview decoding/artwork handoff/card pixels/end/cancel/background and
unchanged preview resume data. All seven preloaded menus/catalogs/pagination,
Movies/TV independent positions/Back, own season artwork, guest long-OK options,
full feature license/keys/frame/OK/held/15-second skips/Stop and force-stop resume
passed. Original two-Back exit and complete diagnostic export to a separate UID
passed with new hero events and logging_failure false. An initial shared-emulator
automation connection failed and that emulator closed during a later run; the
final checks passed on a separate read-only instance with isolated storage.
Earlier failure reports are retained. Native logo pixels also match the real
provider PNG. No synthetic provider/account success was substituted.

Physical ONN, new password login, authenticated Watchlist Add/Remove and two-real-
profile/PIN roundtrip remain unverified. The previous 0.1.12 profile evidence and
0.1.14 genre-image verification are historical; their production services and
all existing assets remain unchanged. No saved credentials were used this update.

Signed non-debuggable test APK/code16 retains the original package/signing key.
Main/testing only; no release branch, distribution workflow dispatch, ScottyWins,
private signing keys, raw private reports or downloaded toolchains are uploaded.

Signed 0.1.14 -> 0.1.15 install-r upgrade retained report history and the original
viewer/Save; build and lint passed with zero errors.
