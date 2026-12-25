# Android private test source and asset notices

The native Android application is developed for this private SMooth Prime test.
Its provider reader and playback requests port the independently written wire
contracts of the current SMooth Prime implementation. Its title renderer ports
the original SMooth Prime uniform-levels-v4 glyph layout.

The original Aurora Cinema interface is adapted from Scott's SmoothFlix:
https://github.com/AgreeWithScotty/SmoothFlix

Application source and the corresponding inherited interface assets are provided
under GPL-3.0-only; see LICENSE. Existing Amazon artwork remains provider content,
used through provider-returned URLs. No user's private catalog or credentials
are bundled.

Inter and Bebas Neue retain their SIL Open Font License notices in
app/src/main/assets/fonts/. The title glyph atlas is a lossless arrangement of
the same existing Bebas Neue RGBA glyphs and retains that font license.

AndroidX Media3 and its associated AndroidX libraries are maintained by Google
and distributed under their respective Apache-2.0 and accompanying notices.
Dependency POMs and Gradle's dependency metadata identify the exact artifacts.
No Google Chrome executable, Google Widevine library, Kodi executable, or Kodi
native CDM adapter is included in the Android APK. Android's installed Widevine
component and normal device provisioning supply DRM.

The historical Kodi NOTICE is retained as a labeled reference in the assets;
its Windows component descriptions do not describe this Android application.
This project does not claim affiliation with or endorsement by Amazon or Google.

Native sign-in uses jsoup 1.24.1, maintained by Jonathan Hedley, under the MIT
license included at app/src/main/assets/licenses/jsoup-MIT.txt. Google NIO
desugaring retains its Apache-2.0 and associated library notices.
