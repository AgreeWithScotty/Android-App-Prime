# SMooth Prime Android TV 0.1.24-private

Documentation-first audit of Android TV playback: ANDROID_TV_PLAYBACK_AUDIT.md
maps relevant official requirements to code, fixes and observed native results.
MainActivity no longer sets a lifetime KEEP_SCREEN_ON flag. PrimePlayer holds
the screen only while user-started video is actually playing after first frame.
Pause/suppression/buffering/end/release clear it; browsing/previews do not hold it.
Feature enables Media3 noisy-output pause; audio-focus suppression/restoration
checkpoint progress with suppressed sessions represented as paused. Native
WHEN_PLAYING buffering indicator is enabled. Default controller trust is retained,
with item/playlist replacement commands removed; transport/Stop remain. Added
5% safe insets for the timebar/bottom controls, preserving full-screen video and
scrim. Native measured bounds and navigation were verified. Added
redacted power, suppression, session-command and selected-track diagnostics.

Actual public-provider/native checks passed: initial buffering indicator, active/
paused screen policy, OS audio-focus suppression/resume, blocked media replacement,
controller pause/15s seek/play, D-pad settings/subtitle popup focus and Back,
Home saves actual position and releases player/surface, return has no feature
autoplay. Full remote check: OK/held OK, dedicated play/pause/toggle, visible/hidden/
timeline15s seeks, held seeks, Up peek, Back/media Stop/session Stop restore focus.
Separate native4:3/16:9/wide decode/composition checks retain black bars/FIT;
separate actual public Widevine/resume/PES acknowledgment checks passed.
Generated clips and constructed resume inputs retain their explicit local scope.

Android denied protected audio-disconnect broadcast injection from shell.
Physical Bluetooth disconnect, ONN/HDMI/CEC, authenticated profile progress,
protected title grants and cross-device readback are unverified. No saved
credentials read/imported. No complete Android TV certification is claimed.

Only MainActivity/PrimePlayer production Java changed. Original report/view/Save
block and Diagnostics/ReportProvider exact. Provider requests/DRM wire, progress
services, profiles/Watchlists, catalog/watched/hero/previews/audio and92assets
retained. Same package/private signer, signed0.1.24/code25, nondebuggable.
Build/lint passed, zero errors/six existing warnings. Maintainer versions rechecked:
AGP9.5.3, Media3/session1.11.1, Gradle9.9.4; no dependency change. Main/testing only;
no release/ScottyWins/distribution workflow changes. No keys/private reports/
responses/account data/downloaded tools in source archive.

Original Save exported765344B/1333 valid JSONL records to a
separate UID, original diagnostic-report.jsonl/read grant and no logging failure.
Signed0.1.23->0.1.24 install-r retained report history/viewer/Save
(46765B/106 JSONL). See per-check safe evidence for exact scope.
