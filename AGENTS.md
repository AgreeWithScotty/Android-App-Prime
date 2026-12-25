# Private Android TV milestone

- User authorized a separate private Android TV test app with real sign-in,
  one catalog screen, and playback, preserving SMooth Prime appearance.
- Target device: ONN 4K Pro. Do not ask for its installed software versions.
- User explicitly authorizes source and test APK uploads to
  AgreeWithScotty/Android-App-Prime main and testing, even while that repository is public.
- Never update a release branch, promote to PrimeScene release, or update
  ScottyWins. Main uploads do not authorize release-channel promotion.
- Never upload local signing keys, account data, or downloaded build tools.
- Keep the neighboring Kodi source and all its existing repairs unchanged.
- Read README.md, WORKING_STATUS.md and evidence/package-validation.json before
  resuming. Preserve the local private-signing key; never include it in archives.
- Follow root diagnostic/privacy/version policies. Emulator checks must be
  described accurately: real public catalog/renderer checks establish neither
  authenticated sign-in nor granted protected Amazon playback on the ONN.
- Keep original provider-selected titles/URLs and SMooth Prime font/art assets.
  Do not add silent source/title substitutions or invent media endpoints.
- Sign-in must use native app email/password and verification screens, as the
  user explicitly clarified. Never replace these with a WebView, website,
  browser handoff or automatic browser fallback. Read Native_SIGNIN.md first.
  Earlier SIGNIN_RESTORATION.md describes a superseded WebView rollback.
