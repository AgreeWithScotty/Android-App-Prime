# SMooth Prime Android TV 0.1.1-private

This update replaces the empty legacy resource call with the provider-published
selected-feature envelope/session JSON protocol and native Android DRM requests.
Android Media3 handles decoding, adaptive DASH, tracks and native media sessions.
Capabilities come from Android's actual secure decoders/display/MediaDrm, without
a Windows profile or Chrome CDM adapter. Original interface assets are unchanged.

The real 0.1.0 device report verified sign-in and 72 cards, then recorded two
PRS.InvalidRequest resource refusals before manifest/license. No private report
or account data is distributed. 0.1.1 retains the package and signing identity
and increments versionCode to 2 for a normal update installation.

Current compiler/lint/signature/upgrade evidence and real public-provider results
are recorded under evidence. Public/emulator checks do not establish authenticated
ONN playback or HD/UHD licensing. The user must test a selected title on the ONN.

Publication is authorized to AgreeWithScotty/Android-App-Prime main and testing.
Never promote to release or update ScottyWins. Signing keys/build tools stay local.

Actual public-feature check obtained provider manifest/license, loaded native
Widevine keys and rendered video through Media3 on the L3 TV emulator. Signed
0.1.0 to 0.1.1 in-place upgrade, launch and diagnostic viewer also passed.
