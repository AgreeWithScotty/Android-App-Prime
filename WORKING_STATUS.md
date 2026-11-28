# SMooth Prime Android TV 0.1.8-private

The user reported that the ONN remote was not behaving as expected and specified
15-second forward/back skips and OK to pause. The old custom handler applied
only while controls were hidden. It then focused the native timeline, where OK
could commit scrubbing instead of toggling playback. Visible controls also used
native focus navigation for Left/Right rather than the requested direct skips.

0.1.8 routes OK and Left/Right consistently while video, timeline or Play/Pause
has focus, regardless of controller visibility. Each Left/Right press skips
15000 ms and preserves the paused/playing state. Held direction repeats the same
increment; a held OK press toggles once. After a skip, Play/Pause receives focus
so OK reliably pauses/resumes. The Media3 player and timebar both use 15000 ms.
An explicitly selected Stop, subtitle or settings button retains its action;
Up/Down navigation and the existing four stop/release routes remain available.

New playback_remote_button events report safe key names, repeat counts, focus
role, controller visibility, requested increment, actual before/after position,
play state, attempt/operation IDs, timing and outcome. No title identifier,
account value, URL, token or cookie is introduced into these events.

Actual public-provider DRM video on the isolated Android TV emulator verified:
- Visible and hidden controls: Right +15000 ms and Left -15000 ms exactly.
- Dedicated forward/back keys: +15000/-15000 ms.
- OK pause/resume at startup, with controls shown/hidden, with timeline focus,
  and immediately after skipping while playing or paused.
- Held OK toggled once; held Right repeated fifteen-second skips.
- Seeking retained play/pause state; Up revealed controls without pausing.
- Stop button, Back, media Stop and MediaController Stop released playback and
  returned focus to the same catalog card.

No ONN hardware key capture or new ONN confirmation is claimed. The user's
previous 0.1.5 stream-playback success remains recorded separately. The public
catalog initially returned HTTP 503; retrying the same real provider succeeded.
No mocked HTTP/player, alternative title or fabricated stream was used.

Resume was checked again with actual video: a stopped position of 45013 ms was
confirmed on disk, survived force-stop and rendered at 45013 ms after reopening.
Another title did not inherit it. Natural stream completion cleared it, and the
next playback began at 0 ms. The resume implementation and storage are unchanged.

The original Settings Save diagnostic report action exported a complete
469698-byte/775-line JSONL attachment, including resume and remote events, read
and saved by a separate Android app with the original content-URI permission.
logging_failure was false. MainActivity, Diagnostics, ReportProvider, provider
requests/envelope/license/capabilities, catalog renderer and original assets
remain unchanged from 0.1.7. No diagnostic navigation/export changes were made.

The signed 0.1.8 APK installed over signed 0.1.7 without uninstalling, launched,
retained the earlier diagnostic history, opened the complete report and exported
it using the same original Save action. See release-smoke.json.

Build, lint, signing, private-source packaging and signed-update evidence are
adjacent. No private reports, local check helpers, signing keys or build tools
are included. Only Android-App-Prime main/testing uploads are authorized. Never
update release or ScottyWins, or dispatch the distribution workflow.
