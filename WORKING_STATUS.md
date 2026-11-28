# SMooth Prime Android TV 0.1.7-private

0.1.7 saves private local positions for each selected movie/episode, using a
hashed provider/title key and content position rather than an advertisement's
playhead. It resumes automatically when that title is selected again, including
after a process restart. Ten-second checkpoints, pause, seek and player-close
events save progress. Natural completion clears the bookmark. Live playback and
unseekable/unknown timelines do not save movie positions. No account progress
sync or new catalog/diagnostic UI is introduced.

Storage writes use a serial background worker with checked disk commits and a
bounded wait for pause/close durability. Failures log attempt IDs, operation,
stage, timing and sanitized exception locations without raw title identifiers.
The real run recorded 15 successful saves, no resume-storage errors, and a
maximum observed commit duration of 16 ms. First-frame gating preserves an old
position if a new playback attempt fails before video starts.

Actual public-provider DRM video on the TV emulator saved a stopped position
of 45013 ms in the private preference file. After an Android force-stop, a fresh
process rendered video at 45013 ms. Another catalog title had no inherited
position. Seeking near the end and allowing the real stream to finish cleared
the bookmark; reopening it rendered video from 0 ms. Periodic saves were also
observed during actual playback. See resume-playback-check.json.

The unchanged Settings Save diagnostic report action exported a complete
411799-byte, 681-line JSONL report through its original SEND/content-provider
permission flow. A separate Android app read the attachment and saved the file;
resume events were included and logging_failure was false. MainActivity,
Diagnostics and ReportProvider remain unchanged from 0.1.6. See
resume-report-export-check.json. This is an emulator check, not an ONN transfer.
The signed 0.1.7 APK also installed over signed 0.1.6 without uninstalling,
launched, retained the earlier diagnostic history, and exported the complete
report using the same original Save action. See release-smoke.json.

The user confirmed that 0.1.5 played a stream on the ONN, then reported missing
controls and inability to stop. Quality/resolution and the new controls on the
ONN have not been instrumented or certified.

The working controls forward Activity remote events to Media3 PlayerView and establish focus.
Controls appear on startup and first video frame. A focusable Stop button joins
native play/pause, ten-second seek, timeline scrubbing, subtitles and settings.
Center on video toggles play/pause; Up/Down reveals controls without pausing.
Back uses the platform callback and releases playback. Dedicated Stop and native
MediaSession Stop also release it and restore the original catalog selection.
New control/visibility/terminal events capture operation IDs, action/source,
position and play state without URLs, title IDs, credentials or private values.

Actual public-provider video/DRM plus Android key events on the TV emulator
verified initial visible controls, center pause/resume, dedicated Play/Pause,
ten-second Left/Right seeking, held-direction scrubbing, pause-state retention,
Up reveal, and all four stop routes: focused Stop button, Back, media Stop key,
and MediaController Stop. Each released the native player and returned focus to
the original selected catalog card. See tv-remote-controls.json and the real
player-controls.png screenshot. No synthetic HTTP/player or fake account was
used. These checks passed again on 0.1.7. The first public-fixture attempt lacked a bindable primary feature;
a subsequent real provider response allowed the complete controls check.

Provider request, license, capability, catalog link and startup-session code are
preserved from the now-working 0.1.6. All report view/save/share code and provider,
diagnostic persistence and original UI assets remain byte-exact. No raw fixture,
user report, signing key or downloaded tool is distributed. Build/lint/signature
and signed-update checks are in the adjacent evidence.

Only Android-App-Prime main/testing uploads are authorized. Never update release,
ScottyWins or dispatch the release distribution workflow.
