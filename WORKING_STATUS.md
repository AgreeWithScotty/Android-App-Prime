# SMooth Prime Android TV 0.1.3-private

Save diagnostic report and the failure dialog's Diagnostic report action invoke
the original shareReport function. The original function's filename is
diagnostic-report.jsonl. Report contents/storage/format, the original share
chooser/content provider/read grants, viewer and playback code are retained.

The first supplied report's filename matches that original share attachment.
The 0.1.2 file-picker routing produced the user's photographed no-handler toast;
that routing was incorrect and is superseded by this build.

Real signed original0.1.0 Share and corrected0.1.3 Save were exercised on our
isolated TV emulator with a separate-UID receiving app. Both attachments were
read through the actual content URI/grant and saved completely as JSONL. The
previous0.1.0 report history survived the in-place signed update. See
report-export-verification.json. This does not claim an observed ONN transfer.
No test receiver, private reports or signing keys are distributed.

Build/lint/signature checks passed. The historical0.1.1 native manifest/license/
video-frame check remains historical; protected ONN playback is unverified.
Authorized destinations: Android-App-Prime main/testing only. No release or
ScottyWins updates, and no release workflow dispatch.
