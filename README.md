# SMooth Prime Android TV test

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

Updates go `main` -> `testing` -> `release`, never straight to `release`.
This upload targets **main only**. No release branch or ScottyWins update is authorized.

Run **Update repository** manually from Actions (`workflow_dispatch` on `main`). It publishes the newest testing APK and, when `release` has one, the public APK. Stable URLs: https://github.com/AgreeWithScotty/Andoid-App-Prime/releases/latest/download/SmoothPrime.apk and https://github.com/AgreeWithScotty/Andoid-App-Prime/releases/download/testing/SmoothPrime-testing.apk.

## Current test build: 0.1.0-private

[Download the signed test APK](https://github.com/AgreeWithScotty/Andoid-App-Prime/raw/refs/heads/main/dist/SmoothPrime-Android-Private-0.1.0.apk)
· [Source ZIP](https://github.com/AgreeWithScotty/Andoid-App-Prime/raw/refs/heads/main/dist/SmoothPrime-Android-Private-0.1.0-source.zip)
· [SHA256 checksums](dist/SHA256SUMS.txt)

![Actual emulator catalog render](evidence/catalog-render.png)


Sideload-only Android TV test app for the ONN 4K Pro. The user authorizes its
source and signed test APK on `AgreeWithScotty/Andoid-App-Prime/main`, including
when that repository is public. This does not authorize a release-branch upload,
public release-channel promotion, or a ScottyWins update. The Kodi application
and its existing repairs are unchanged. Local signing keys remain excluded.

## Install and try it

1. Copy `SmoothPrime-Android-Private-0.1.0.apk` to the ONN using your existing
   local file-transfer method. Open it with a file manager and allow that file
   manager to install unknown apps if Android requests it. Install the APK.
2. Open **SMooth Prime Private**. Select **MOVIES** or **SETTINGS → Sign in**.
3. Complete Amazon's own sign-in page with the TV remote. Amazon may require a
   verification step. Choose **Done** in the toolbar after signing in.
4. Browse the returned catalog with Left/Right. Select a movie or an individual
   episode to try protected playback. Back stops playback and restores the
   selected card. Up returns to the top menu.
5. If any step fails, open **SETTINGS → Save diagnostic report** or **Share
   diagnostic report**. Choose a private destination. The complete report can
   also be read under **View diagnostic report**; a file/share app is optional.

The first milestone implements one provider storefront catalog. It does not
claim that every displayed title is included with Prime. The other top menu
labels preserve the original screen's appearance but are explicitly marked
unavailable when selected. Full genre browsing, TV hierarchy, Watchlist,
In Progress, purchases, search, resume, and progress synchronization are future
work. This app has its own Android data and sign-in; it does not import Kodi
credentials or require Kodi to run.

## Appearance and playback

The app uses the existing SMooth Prime fonts, textures, original RGBA title
glyphs, title splitting rules, card dimensions, and 1920×1080 scene coordinates.
The renderer scales that scene to the display. The native catalog scene is the
visual reference; Amazon's sign-in page and the initial Media3 player controls
use their own interfaces. Full pixel equality on the ONN has not been certified.

Android's installed Widevine component handles DRM. The app measures its actual
security level, secure HEVC decoder, and current display mode before requesting
quality. An L1 device with a secure 2160p HEVC decoder and 2160p display requests
UHD; other L1 devices request HD, and L3 devices request SD. Amazon can grant a
lower quality or refuse playback. No DRM security level or HDCP state is changed
or fabricated. The existing Windows/Chrome CDM bridge is not included.

Only the selected provider title and a manifest actually returned by Amazon are
used. There is no fabricated stream URL, alternative-title selection, external
player substitution, or hidden quality retry.

## Evidence and limits

The local checks use a real Android TV emulator, real Amazon HTTP responses,
and the compiled application. `evidence/live-provider-device-check.json` records
the returned card count and explicitly distinguishes public catalog access from
account sign-in and protected playback. `evidence/catalog-render.png` is an
actual emulator screenshot. Compiler, Android lint, APK signature and contents
checks are recorded in `evidence/package-validation.json` when packaged.

No Amazon account has been entered in the emulator. Successful authenticated
sign-in, a granted Amazon DRM license, rendered Amazon video, ONN remote behavior,
HD/UHD quality, and complete visual parity still require a real ONN run. The
emulator/public catalog check is not evidence for those claims.

Reports contain release/environment, run/operation/attempt IDs, stages, timings,
HTTP status, redacted destinations/redirects, parser structure, safe server error
codes, exception locations, rendered-frame counters, and explicit terminal
outcomes. Passwords, verification codes, tokens, cookie values and private account
identifiers are excluded. Reports survive process restarts. Sign-in is marked
verified only after both provider account evidence and an authentication cookie
are present; a visitor cookie alone is insufficient.

## Build privately

The maintainer version metadata is saved in `evidence/versions.json` and its
adjacent original metadata files. This build targets the newest published stable
AGP/Media3/Gradle and SDK platform found there on November 27, 2026. Java 17
source compatibility preserves older Android TV support; the available local
JDK 21 runs the build and is not represented as a newly verified JDK release.

On the current Windows development machine:

```powershell
python tools/bootstrap.py
python tools/install_sdk.py
python tools/prepare_assets.py
powershell -NoProfile -ExecutionPolicy Bypass -File tools/build.ps1
python tools/package.py
```

`prepare_assets.py` needs the neighboring existing SMooth Prime source and Pillow.
The copied assets are already in the source ZIP, so an independent build can
skip that step. `build.ps1` uses a local JDK path; adjust it to the available
compatible JDK on another development machine. If running bootstrap at a later
date, reconcile its newly verified versions with the Gradle files before building.

Keep `private-signing/` securely on this development machine. It contains the
local signing key required for future APK updates. It is excluded from the source
ZIP and is never uploaded. Do not uninstall the app between private test updates
unless account data should be erased. The deliverable is a signed, non-debuggable
release APK; the emulator uses a separate debug build and check APK.

Optional installation through an already authorized ADB connection:

```powershell
adb -s DEVICE_SERIAL install -r SmoothPrime-Android-Private-0.1.0.apk
```

No Android device is automatically paired or connected, and no remote device is
modified by the build scripts. Emulator scripts only target `emulator-5580`.

## Source and notices

See `NOTICE.md`, `LICENSE`, and the bundled font license files. Not affiliated
with Amazon. Android and Amazon retain their respective product names and marks.
