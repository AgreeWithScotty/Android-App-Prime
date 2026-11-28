# SMooth Prime Android TV 0.1.6-private

The user confirmed that 0.1.5 played a stream on the ONN, then reported missing
controls and inability to stop. Quality/resolution and the new controls on the
ONN have not been instrumented or certified.

0.1.6 forwards Activity remote events to Media3 PlayerView and establishes focus.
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
used. The first public-fixture attempt lacked a bindable primary feature;
a subsequent real provider response allowed the complete controls check.

Provider request, license, capability, catalog link and startup-session code are
preserved from the now-working 0.1.5. All report view/save/share code and provider,
diagnostic persistence and original UI assets remain byte-exact. No raw fixture,
user report, signing key or downloaded tool is distributed. Build/lint/signature
and signed-update checks are in the adjacent evidence.

Only Android-App-Prime main/testing uploads are authorized. Never update release,
ScottyWins or dispatch the release distribution workflow.
