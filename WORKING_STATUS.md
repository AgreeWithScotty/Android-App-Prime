# SMooth Prime Android TV 0.1.27-private

Native email/password/verification app screens replace WebView sign-in as the
user explicitly requires. No website, external browser, custom tab or browser
fallback. Read Native_SIGNIN.md for provider-form contract and verification.
Reference: Kodi current prime_signin.py native prompts. Native Android controls
represent declared forms, hidden/submit values and choices. Same-origin Amazon
/ap/ POSTs only; redirects/cookies/TLS scoped; no guessed auth/stream URLs,
saved credentials, cookie import or challenge bypass. Native failure has
Retry/Cancel/original Save. Existing server session check remains mandatory.

Actual anonymous provider email prompt rendered natively; zero WebViews,
native focus, secure window, disabled state saving and Back/Cancel cleanup
observed. No credentials submitted. Password/MFA completion and authenticated
ONN login remain unverified. Actual public native playback/remote, resume,
original diagnostic export and signed0.26->27 upgrade passed. Player/DRM,
progress/catalog/artwork/profile/Watchlist code, original report/view/Save/share,
Diagnostics/ReportProvider and93assets exact. Same package/private signer,
code28, nondebuggable. Build/lint passed. Added maintainer-verified jsoup1.24.1
and Google NIO desugaring2.1.5; playback dependencies retained.

Main/testing only; no release, ScottyWins, workflow dispatch or Kodi changes.
Keys, account state, raw private responses/reports and tools excluded. Native
request/redirect/form/attempt/cookie outcomes logged without values/secrets.
