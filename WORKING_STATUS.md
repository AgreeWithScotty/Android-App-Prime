# SMooth Prime Android TV 0.1.26-private

Restored Android 0.1.24 sign-in after the user's 0.1.25 regression report.
Removed the Kodi-style SignInNavigation helper; original loginLinkFollowed and
sign-in method restored. The only retained addition within the method clears the
new public catalog cache beside the existing menu-position reset. Read
SIGNIN_RESTORATION.md before changing sign-in. All other production Java and
93 assets are unchanged from 0.1.25. Original report/view/Save/share code exact.

Actual native sign-in toolbar/provider navigation and Cancel/Back cleanup passed.
This does not verify an authenticated ONN account login. No credentials entered,
read or imported; no challenge bypassed. Native public playback/remote controls,
focus/power/session/Home, resume and original Save passed. Signed 0.1.25 -> 0.1.26
upgrade retained history/viewer/Save. Same package/private signer, code27,
nondebuggable; build/debug+release lint passed. Catalog/artwork/Recently Added,
DRM, progress, profiles and Watchlist actions retained. Dependency versions are
unchanged; previous maintainer verification receipts are dated historical evidence.

Main/testing only. No release, ScottyWins, workflow dispatch or neighboring Kodi
changes. No keys, saved credentials, private provider responses/reports or tools
packaged. Direct raw-host APK links remain in README/INSTALL.
