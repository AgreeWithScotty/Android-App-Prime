# SMooth Prime Android TV 0.1.2-private

The failure dialog's Diagnostic report button invokes the existing saveReport
operation directly. It no longer opens the full report viewer first. This is
one callback change from 0.1.1; all other application source bytes are unchanged.
Package/versionCode is updated for installation over the existing signed app.

Report format, saved filename, storage, file picker, sharing and report viewer
are unchanged. Existing reports and sign-in remain in the same application data.
Build/lint/signature and in-place 0.1.1 to 0.1.2 install/launch are verified on
our isolated Android TV emulator. The actual ONN export was not observed.

The historical 0.1.1 public provider check obtained a manifest, Widevine license,
native DRM keys and a video frame on an L3 emulator. This does not establish
signed-in ONN playback or HD/UHD authorization. That playback code is unchanged.

Authorized destinations: AgreeWithScotty/Android-App-Prime main and testing only.
Never update release or ScottyWins. Private reports and signing keys stay local.
