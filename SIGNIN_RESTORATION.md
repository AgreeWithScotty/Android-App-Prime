# Restore the working Android sign-in flow

**Superseded for sign-in by 0.1.27:** the user requires native app controls.
Read [Native_SIGNIN.md](Native_SIGNIN.md). Historical WebView observations below
are not the current sign-in implementation.

Version 0.1.25 replaced Android's existing sign-in navigation while adapting
Kodi changes. The user reports that this broke a previously working sign-in.
Its anonymous emulator navigation check never established a successful account
login and was insufficient justification for replacing the working flow.

Version 0.1.26 restores the sign-in method from Android 0.1.24, commit
17d6437d09ca7e1ff2ba233c696f18d05617070b. It removes SignInNavigation.java and
restores loginLinkFollowed and the original declared-link selection/callback.
The original WebView, trusted-host checks, TLS rejection, cookie settings,
secure window, Done verification, Cancel and Back cleanup are retained.

The only extra statement inside the restored method is loadedViews.clear(),
beside the pre-existing menuPositions.clear(). It discards the newer public
catalog cache when account context changes. It does not alter sign-in navigation.
After normalizing that cache reset and line endings, the restored method is
byte-for-byte equal to 0.1.24. All MainActivity code outside that method and its
state field remains equal to 0.1.25. All other retained production Java and all
93 existing assets remain unchanged. The obsolete helper's policy-only test is
removed because the helper is no longer part of the app.

Diagnostics, ReportProvider, the original report/view/Save/share method block,
native playback, remote controls, local/cloud resume, previews, profiles,
Watchlist actions, Recently Added and catalog/artwork changes are preserved.
Existing sign-in diagnostics still record operation, redacted routes, page
stages, HTTP/TLS/load failures, declared-link selection and cancellation.

Source restoration and native UI lifecycle checks are distinct from successful
Amazon account sign-in. No credentials are read/imported or entered, and no
provider challenge is bypassed. The ONN account login requires device verification.
No dependency version is changed for this restoration; existing toolchain
versions are retained. Earlier maintainer-version receipts remain dated evidence.

Only main and testing are authorized. No release branch, release workflow,
ScottyWins or neighboring Kodi project is changed.


## Observed checks

Debug/release builds and lint passed. The restored native toolbar opened; the
actual provider page completed, and Cancel and Back each destroyed the WebView,
cleared the secure-window flag and returned to the catalog without exiting.
Successful authenticated login was not tested and is not claimed.

The actual public native stream, remote controls, focus/session/Home behavior,
saved resume and explicit resume frame passed. The original Save flow exported
792012 bytes / 1489 valid JSONL records to a separate UID,
using diagnostic-report.jsonl and its read grant, with no logging failure.
Signed 0.1.25 -> 0.1.26 install-r retained report history/viewer/Save;
its export contained 100205 bytes / 231 lines.

Evidence: signin-restore-check.json, signin-restore-preservation-check.json,
signin-restore-playback-check.json, signin-restore-feature-check.json,
signin-restore-report-export-check.json and release-smoke.json.
