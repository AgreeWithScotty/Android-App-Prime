# SMooth Prime 0.1.28-private

Native email/phone entry fix: Prime Video account entry route matches Kodi;
AlertDialog's no-editor IME flag is cleared after the real account fields arrive.
Actual provider/native TV checks verify visible email input, remote OK keyboard,
noncredential text entry/clearing, Back, Cancel and callback cleanup. Signed
0.1.27-to-0.1.28 upgrade, retained report history and original diagnostic Save
to a separate UID passed. No real credentials or authenticated account completion.
Physical ONN untested. Only NativeSignIn.java changes in production; all other
138 production files exact, including playback/resume/DRM/original exporter.
Dependencies unchanged. Same package and private signing identity, code29.
Main/testing only; no release/workflow/ScottyWins. Private reports/keys excluded.
See email-entry-*.json for current checks; other versioned evidence is historical.
