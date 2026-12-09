# SMooth Prime Android TV 0.1.21-private

Added Kodi-style Watched/Unwatched/In Progress and played/time-left labels to
catalog cards and the hero, with a card progress bar. Unknown state remains blank;
estimated durations carry ~. A bounded parser reads explicit feature statuses,
flags, seconds/milliseconds, remaining minutes and percentage units. Detail
enrichment joins only the selected identity and its own feature actions. Visible
cards refresh asynchronously for the confirmed Amazon profile; private local
positions can supply the farther positive position. Account/profile/page/stop
changes invalidate the read cache. The final progress observer refreshes cards
after the existing PES request settles; reporting itself remains unchanged.

Original report/view/Save/share block, Diagnostics and ReportProvider are exact.
Playback request, manifest/license/DRM, native controls, resume choice and storage,
preview playback/audio, hero/video geometry and all92 bundled assets preserved.
Native player and PES implementation add only catalog invalidation observers.
No dependencies added; published maintainer releases reverified.

Parser/labels/profile guard/native UI checks use explicitly constructed positive
states and a saved real public unstarted episode response. These do not verify
signed-in watched collections, two real profiles, cross-device readback or ONN.
See watched-check, watched-playback-check, release-smoke and resume-report-export
evidence for observed check outcomes. Main/testing test artifacts only; no release,
ScottyWins, workflow dispatch, signing keys, credentials or private reports.

Observed validation: native UI screenshot visually confirmed the hero/card
6:00 played /24:00 left, partial/full bars, Watched and Unwatched; unknown and
changed/unconfirmed profile guards passed. Parser tests cover provider percentage
scale, exact versus estimated timing, duration formats, sibling/trailer rejection,
fresh completed data replacing an older card and farthest positive local/cloud
position. Positive/account scopes in these tests are explicitly constructed.
Fresh public Main resources, native Widevine frames, local/explicit45.141s resume,
single farthest choice, Start over/Back cancel/Retry, OK pause/15s/Back Stop and
real PES Start/Update/Stop acknowledgments passed. First public preparation was
temporarily missing its matching feature action; a fresh rerun passed using the
same selected provider title and unchanged playback parser, without substitution.
Original Save exported220034B/445 valid JSONL to a separate UID with native/PES/
resume/new presentation evidence, original filename/read grant and no logging
failure. Signed0.1.20 ->21 install-r retained diagnostic history/viewer/Save;
46428B/105 valid JSONL exported. Build/lint passed,0 errors/6 existing warnings.
Same signing identity/package, versionCode22, non-debuggable APK.
