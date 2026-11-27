# Private Android TV milestone — November 27, 2026

## GitHub main upload authorized

The user explicitly authorizes source and test APK upload to
AgreeWithScotty/Andoid-App-Prime main, even with public repository visibility.
Do not send anything to release or ScottyWins. This supersedes the initial
local-only upload limitation below. The APK remains the same tested binary;
only repository documentation and the corresponding source archive are prepared
for this upload. Local signing keys and build tools are excluded.

## Original implementation and validation

User authorized a separate private Android TV app: sign-in, one catalog screen,
and playback, keeping SMooth Prime's appearance. Device is **ONN 4K Pro**. The user
correctly emphasized that the device supports 4K; the unresolved question is
Amazon authorization/quality for this private client, not the device's branding.
Never upload or send this work to any public distribution channel.

Implemented a Java/native-Canvas Android app rather than a generic TV template.
It scales the existing 1920×1080 scene and retains the current Kodi UI assets,
font files, original title RGBA glyphs and uniform-levels-v4 title wrapping,
top menu coordinates and fixedlist card measurements. The original neighboring
Kodi source was read only; no Kodi fixes/packages or repositories were changed.

Actual Amazon WebView sign-in uses provider-declared navigation, no JS bridge
or password extraction. The initial provider storefront declares its sign-in
link; the app follows it once, then the user completes Amazon's form and chooses
Done. Website verification requires both account evidence and an auth cookie.
A real emulator run found anonymous visitor cookies can exist before sign-in;
therefore only a previously verified session triggers startup verification.
Saved account flag and cookies are app-private; backup/device transfer disabled.

The catalog is the first provider storefront page with explicit next-link
support, not a claim of Prime-only inclusion or completed Movies/TV/genre UI.
147 real public cards were retrieved/parsed/rendered in the final catalog check.
No fake HTTP, fake credentials, or substitute streams were used. The real render
is evidence/catalog-render.png. Other top-menu items explicitly report that
their functionality is outside this first private milestone.

Playback uses current Media3/Android Widevine, existing Smooth Prime CDP resource
and Widevine2License contracts, exact provider manifest, selected title only,
TTML subtitles, real security-level/secure HEVC/display capability probes, and
first-frame/decoder/transport reporting. L1 + secure 2160p HEVC + active 2160p
display requests UHD; other L1 requests HD; L3 requests SD. No security level is
changed or invented. No Windows/Chrome DRM binaries are included. Actual Amazon
license granting and rendered video have not been established on Android.

Verified build inputs from original maintainer metadata: AGP9.5.3, Media3 1.11.1,
Gradle9.9.3, Android SDK37.2, build-tools37.0.0, command-line-tools23.0.0. Local
existing JDK21 runs Java17-compatible sources. The SDK platform's new minor
numbering was accounted for; compileSdk uses release(37) with minorApiLevel2.

Actual checks:

- Debug and non-debuggable signed-release compilation; Android lint0 errors
  (six warnings concerning icon/layout-editor/orientation/localization).
- APK signature, binary manifest/badging, CRC, unique members and byte-exact
  bundled UI assets are checked by tools/package.py.
- A real Android TV API36 x86_64 emulator launched the APK without crashes.
- Real live Amazon public startup config and storefront returned147 cards;
  the native scene rendered actual returned artwork and original title glyphs.
- The real WebView followed the provider-declared /auth-redirect to Amazon's
  /ap/signin and displayed the email/mobile entry and Continue controls. No
  account input was entered; this is form access, not successful sign-in.
- Signed release installed and cold-launched in the isolated emulator; its
  account menu and complete diagnostic viewer opened successfully.

The deliverable is dist/SmoothPrime-Android-Private-0.1.0.apk, accompanied by
source ZIP, installation notes and SHA256 sums. Check evidence/package-validation
for the final bytes/hash. Keep private-signing securely for future update signing;
it is deliberately excluded from archives. No network upload/publication tool
was used. tools/release_smoke.py operates only on our emulator-5580.

Remaining: user signs in and plays a real selected movie on the ONN. If it fails,
collect the app's one complete redacted report from Settings. Do not present the
public catalog/emulator checks as proof of authenticated catalog, Amazon playback,
HD/4K quality or full pixel parity. Do not import desktop credentials into an APK.
