# SMooth Prime Android TV 0.1.23-private

Fixed seasons/catalog content showing behind videos with a different aspect
ratio. Reviewed project playback decisions and official Media3 PlayerView/FIT
documentation. The installed maintainer layout places its shutter inside the
resized content frame. PrimePlayer now sets the full-screen outer PlayerView
opaque black, retains FIT and sets the shutter black before attachment.
The original video proportions, native surface type, controls and stop/remove
lifecycle are retained. Viewport diagnostics record root/view/surface/video
dimensions, pixel ratio, opacity, resize mode, elapsed time and coverage outcome.

Native Android decoding/compositor checks passed with generated local AVC clips
at 4:3, 16:9 and 2.4:1. The real surface retained each aspect ratio; black bars
covered a visible sibling. Removing the outer background alone reproduced the
leak. Black before first frame and sibling return after removal also passed.
Local clips are layout evidence, never provider playback proof.

Separate actual public-provider Widevine playback passed: local and explicit
45-second resume, single farthest resume choice, Start over/Back/Retry, OK pause,
15-second skips, Back stop and actual PES Start/Update/Stop acknowledgments.
Authenticated Ghost Stories/physical ONN and cross-device account readback are
unverified. No saved credentials were read or imported.

Only PrimePlayer.java changes in production Java. MainActivity/report block,
Diagnostics/ReportProvider, requests/DRM protocol, catalog pagination, profiles,
Watchlists, watched state, progress/resume, previews/audio/hero and all92assets
match0.1.22. Signed0.1.23/code24 uses the same package and private signer.
Main/testing only; no release/ScottyWins or distribution workflow changes.
Signing material, account data, raw reports/responses and tools are excluded.
Maintainer verification retained current AGP9.5.3, Media3/session1.11.1 and
Gradle9.9.4. Build/lint passed with zero errors and six existing warnings.
Final original diagnostic export and signed upgrade results are recorded in
playback-layout-report-export-check.json and release-smoke.json.

Final checks: original diagnostic Save exported 165444 bytes / 320 valid
JSONL records, including actual playback/layout/progress events, to a separate
UID using diagnostic-report.jsonl and the original read grant; no logging
failure. Signed0.1.22 ->0.1.23 install-r retained report history/viewer and Save
(48722 bytes / 108 JSONL records). Actual public feature first-frame
diagnostics confirmed an opaque1920x1080 player covering the catalog. Layout
screenshots were visually inspected. No physical ONN/Ghost Stories claim.
