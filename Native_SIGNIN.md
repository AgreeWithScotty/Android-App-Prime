# Native Android TV sign-in

The user explicitly requires native app screens for email/password and Amazon
verification, with no WebView, website display, external browser, or browser handoff.
The unshipped WebView-presentation draft was discarded. This change replaces the
sign-in UI and its transport using the working Kodi native-flow contract as the
reference: resources/lib/prime_signin.py and signin-pi3-20261218/IMPLEMENTATION.md.

Native Android EditText, password masking, radio choices, security-image input
and approval/verification prompts represent Amazon's actual declared forms.
Form actions, hidden values, duplicate fields, submit values, return destinations
and redirects stay provider-owned. Credentials are submitted only to the same
trusted Amazon origin and /ap/ action from the current form. No guessed auth URL,
browser fallback, cookie import, challenge solving or stored password/code.
Unsupported interactive challenges produce a native diagnostic error.

The app cookie jar is shared with the existing playback/account code. Successful
native form navigation is followed by the existing server-side account check;
neither displaying a native form nor cookie presence alone is sign-in success.
Native request diagnostics include operation/attempt/stage/timing, status and
redacted routes, redirect policy, form structure and outcomes. Field values,
passwords, verification codes, cookie values and private identifiers are excluded.

HTML parser jsoup 1.24.1 was verified against its maintainer before selection:
[download](https://jsoup.org/download), [release](https://jsoup.org/news/release-1.24.1).
Android NIO desugaring uses the current stable 2.1.5 from Google's Maven metadata.
Existing playback dependencies are unchanged for this scoped sign-in change.

The original report viewer/Save/share, native player, DRM requests, resume,
catalog/artwork, profiles and Watchlist actions must remain intact. Main/testing
only; no release branch, workflow dispatch, ScottyWins or neighboring Kodi writes.
Real anonymous form/native UI tests are distinct from authenticated account login.


## Actual observations in 0.1.27

The actual anonymous Amazon account response produced native email entry in the
Android TV dialog. The native hierarchy contained zero WebViews; the Activity
remained the app, with no external browser. Input focus, disabled input-state
saving, secure windows, Cancel/Back and stale-callback cleanup passed. Actual
declared hidden/submit fields remained ordered and unchanged. External and
non-account form-action rejection checks are policy-only, not account-login proof.
The native check also passed after a fresh install with no previous WebView
session. The sign-in dialog's own Save button exported its complete native HTTP,
form and prompt diagnostics through the original exporter to a separate UID.

No credentials were entered/submitted. Password and verification screens follow
the provider form schema, but real password/MFA completion and authenticated ONN
login are unverified. Interactive browser-only challenges produce a native error;
there is no browser fallback or challenge bypass. Cookie updates are synchronized
with the app jar; rejected/deletion updates are logged and left to normal cookie
policy, with server-side session verification still required.

Debug/release builds and lint passed. Actual public native playback/remote,
focus/session/Home and resume checks passed. Original Save exported
884539 bytes / 1721 JSONL lines with diagnostic-report.jsonl
and its read grant to a separate UID, with no logging failure. Signed 0.1.26 ->
0.1.27 install-r retained report history/viewer/Save (97935
bytes / 228 lines). Source comparison preserves all93
assets, Diagnostics, ReportProvider, report/view/Save/share block, PrimeApi/native
player/DRM, resume, catalog/artwork, profile and Watchlist production code.

Evidence: native-signin-check.json, native-signin-preservation-check.json,
native-signin-playback-check.json, native-signin-feature-check.json,
native-signin-report-export-check.json, native-signin-dependencies.json,
native-signin-native-save-check.json and release-smoke.json. The earlier sign-in-restoration checks are historical.

## 0.1.28 email/phone entry correction

The real 0.1.27 attempt used a discovered www.amazon.com origin plus /settings/,
which reached shopping-site navigation and returned no usable account form.
PrimeVideo /settings/ is not a path to append to every Amazon origin. Entry now
uses the same https://www.primevideo.com/settings/ as Kodi, letting Amazon's own
redirects select the account form and regional destination.

With that correction the actual provider returned a native email field, but the
remote OK keyboard check failed. The dialog opened before its asynchronous
EditText existed, so AlertDialog automatically set FLAG_ALT_FOCUSABLE_IM. The
field could receive focus while the window blocked keyboard input. Render now
clears that flag and enables adjustResize after the actual native fields arrive.
No form parser, transport, credential submission, playback or exporter rewrite.

Android documents the automatic editor flag in [AlertDialog](https://developer.android.com/reference/android/app/AlertDialog),
keyboard resizing in [input visibility](https://developer.android.com/develop/ui/views/touch-and-input/keyboard-input/visibility),
and actual D-pad testing in [TV navigation](https://developer.android.com/training/tv/get-started/navigation).
The new real-provider check measures a fully visible 91px email field, presses
remote OK, observes the actual IME, enters/clears noncredential test text, then
uses Back to dismiss the keyboard while retaining sign-in. Cancel/Back and stale
callback cleanup pass. Signed release upgrade/keyboard/original Save are checked
separately. The earlier 0.1.27 field-existence/focus check did not test keyboard
opening, and must not be used as that proof.

No account credentials submitted, no authenticated completion or physical ONN
test. Playback is retained by exact production source comparison, not a new
playback run. All other 138 production Java/manifest/resource/asset files match
0.1.27. Main/testing only; no release branch, workflows or ScottyWins.

## 0.1.29 keyboard actions and clear remote focus

The final native input advertises DONE with the current Continue/Sign in/Verify
label and handles the editor action through the existing Submit path. Earlier
fields use NEXT and move focus/keyboard to the next input. Enter also reaches
the same path. Empty fields remain local validation failures; while a request
is pending, duplicate editor/Submit actions are ignored. No parser, transport,
provider route, credential POST or completion-policy change.

On Android30+, actual IME visibility changes move focus from an editor to Submit
when Back dismisses the keyboard. Explicit D-pad Up/Down links connect the field
and Submit. Native buttons use white fill/black text/cyan border when focused,
dark fill/white text otherwise, and a distinct disabled state. Focus and editor
actions plus required-field failures log operation/time/control/action structure
without field values. The original diagnostic Save and report UI remain exact.

References: [Android editor actions](https://developer.android.com/reference/android/widget/TextView.OnEditorActionListener),
[EditorInfo actionLabel](https://developer.android.com/reference/android/view/inputmethod/EditorInfo#actionLabel),
and [clear TV focus](https://developer.android.com/training/tv/get-started/navigation).
Actual anonymous provider form checks observed a visible email field, real TV
keyboard, Enter invoking empty-field validation without Back, keyboard action
label, Back selecting Submit, D-pad movement and actual button drawable/text
colors. The first reopening check ran before the real IME close animation ended;
waiting350ms for that animation made reopening/Enter pass. No production change
was added for that test timing. Signed update/Save is separately recorded.

No account credentials submitted or authenticated login claim. Actual password
or verification screens, multi-field provider forms and the physical Hisense
remain unverified. Existing reported password failure has no new device report.
Local discovery found only two ONN debugging connections with NEC/Samsung HDMI
identification; no Hisense connection was available. Do not control those boxes
as if they were the Hisense or claim its diagnostics were retrieved.

The missing explicit setDoOutput flag was investigated separately: an actual
anonymous fixed-field POST on unchanged0.1.28 returned HTTP200/provider error,
so the proposed pre-send failure did NOT reproduce. No speculative transport
patch was made. This release addresses keyboard/Submit navigation, not a proven
provider password failure. Main/testing only; no public release promotion.
