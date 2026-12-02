# SMooth Prime Android TV 0.1.18-private

Added profile-bound playback progress uploads through Amazon's current published
PES StartSession/UpdateSession/StopSession protocol. Starts only after a real feature
frame; actual content positions, pause/play/seek updates, server-requested heartbeat,
final Stop on release/background/failure and real end position on completion.
Original session cookies and rotating token stay in memory, isolated from later
profile changes. No guessed endpoint, legacy UpdateStream fallback, preview
progress, fabricated watched flag or credential-bearing disk queue. Same selected
envelope/session can renew on explicit token/envelope expiry. Transient sync
failure preserves playback/local saves; explicit session refusal is honored.

Local/native player never waits for progress HTTP. Final requests survive player
operation cancellation and WebPlayback.close through an independent session copy.
An acknowledged Stop triggers a same-profile fresh selected-title readback and
records confirmation separately. Complete reports contain operation/attempt IDs,
HTTP/status/route/redirect refusal, response structure, token-presence flags,
callback interval, actual positions, acknowledgments and final outcome; no secrets.

Actual current native check rendered public Widevine feature frames at45.263s,
passed OK pause/15s skips/Back Stop, Resume/Start over/Back cancel/Retry, same-ID
host migration/local namespace isolation. Actual public PES Start/PAUSE-update/Stop
all returned HTTP200, consuming returned tokens; server requested180s callbacks.
Stop succeeded after native player release. A real CookieManager non-auth marker
proved a transport snapshot does not follow later jar changes; no account was
forged. Public selected detail remained FeatureNotStarted/0. This is protocol
acknowledgment evidence, NOT a real signed-in positive account checkpoint or
cross-device readback. Physical ONN/account write/readback remain unverified.

MainActivity, original diagnostic viewer/Save/share/Diagnostics/ReportProvider,
PrimeApi, local ResumeStore/ResumeService/ResumePrompt, preview/UI/menu/Watchlist
and92 original assets stay exact versus0.1.17. Original feature prepare/resources/
license methods and remote controls stay exact. ProfileService adds only a
read-only scope accessor. No dependencies added; maintainer versions reverified.
Complete original Save exported131314B/248JSONL to a separate UID, retaining
filename/read grant and logging_failure false, including actual PES/native events.

Signed non-debuggable0.1.18/code19 retains package and original signing identity.
Main/testing only; release, distribution workflow and ScottyWins untouched.
No keys, account data, private reports, downloaded SDKs or tools in source archive.

Signed0.1.17-to-0.1.18 install-r passed, retaining report history/viewer and
the original Save attachment (46425B/105JSONL). Debug/release lint:0errors,
6existing warnings. Current progress protocol/native check and original Save
export completed on task-owned SmoothPrimeResumeTV emulator5590 only.
