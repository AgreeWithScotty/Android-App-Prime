# SMooth Prime Android TV 0.1.20-private

Ported the shared Kodi0.2.81 playlist repair. Android now selects one exact Main
feature with optional startup Cards, preserving the original Main object, URLs,
quality metadata and existing CDN ranking. Unknown segments, malformed/oversized
arrays and missing/multiple Main entries remain explicit errors. No title-name
or ID special case. This addresses the same single-entry guard that rejected
Neagley's actual HTTP200 Card/Main episode response in Kodi.

Actual Kodi evidence is redacted, from resource attempt8d8dc507cb47a17f; sensitive
raw account response was removed after validation. Current Android checks read
fresh public resources, retain their exact Main, and construct Card/Main shape
regressions plus four malformed/ambiguous cases. Constructed mixed shapes are NOT
actual Neagley account responses. Authenticated Neagley/ONN playback remains
unverified. No saved credentials or replacement title/source used.

Native real public Widevine playback/local+explicit resume, farthest-only choice,
Start over/Back cancel/Retry, OK pause/15s skips/Back Stop and real PES Start/
Update/Stop acknowledgments passed. A first run was interrupted by an emulator
WebView package update (exit-info PACKAGE UPDATED); its report was retained and
the rerun passed. No production workaround for the emulator interruption.

Only production delta: shared WebPlaylist selector and its call replacing the
one-entry guard. All other WebPlayback request/license/quality/progress methods,
native player, profile/cloud/local resume, UI/previews/menus and92assets exact.
Original MainActivity/Diagnostics/ReportProvider/view/Save/share exact. Complete
Save exported131256B/251JSONL to a separate UID including playlist/PES/native
events, original filename/read grant, logging_failure false.

Signed non-debuggable0.1.20/code21 retains package/signing identity. Build/lint
0errors/6existing warnings. No new dependency; maintainer versions reverified.
Main/testing artifacts only; release/ScottyWins/workflow untouched. No signing
keys/account files/private reports/downloaded tools shipped. Signed-in account
progress write/readback, physical ONN and new login remain separately unverified.
