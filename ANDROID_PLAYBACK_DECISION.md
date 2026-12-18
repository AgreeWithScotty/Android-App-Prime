# Android TV playback choice

The Android app is evaluated independently from Kodi. The current choice is
Media3 ExoPlayer, Android MediaDrm/Widevine, platform MediaCodec decoding, and an
Android MediaSession. The ONN report establishes an L1 Widevine implementation
and secure HEVC support; it does not establish a granted Amazon video license.

| Option | Assessment for this application |
| --- | --- |
| Media3 ExoPlayer + Android MediaDrm | Selected. Native Android DRM and decoder integration, adaptive DASH, subtitles, track selection, DRM session handling, and Android TV control integration fit the required in-app experience. |
| Platform MediaPlayer | Can use Widevine, but requires more application work for the streaming, tracks, diagnostics and playback lifecycle handled by Media3. No demonstrated quality advantage here. |
| WebView as the video player | Useful for Amazon's own sign-in UI. It adds a browser playback layer and its restrictions; it is not the selected video decoder/player. |
| Kodi or a Windows/Chrome CDM adapter | Not used. Neither is needed for native Android playback. |
| External Prime Video app handoff | Would delegate playback to Amazon's app, but hands the screen and playback controls to another app. It does not provide the requested self-contained SMooth Prime experience. |
| PlayReady | A separate DRM option on some Android TV implementations, not an interchangeable player. Use would require actual device support and Amazon authorization. The observed ONN L1 Widevine implementation gives no reason to add this second DRM path now. |

DRM and the player solve different problems. Android's Widevine component
processes the original CDM challenge and license. Media3 plays the resulting
provider DASH stream through Android decoders. Neither is selected merely
because Kodi used it. No Windows OS profile, Chrome download, CDM shim, software
security-level override, or invented HDCP capability is used.

The app advertises codecs and HDR only after checking Android's secure decoder
and display capabilities. UHD is requested when the active display and secure
HEVC decoder support 2160p; HD/SD follow measured DRM capability. HDR10 requires
an advertised secure HDR10 decode profile and HDR10 display support. Dolby
Vision requires both a secure Dolby Vision decoder and display support. Android's
generic HDCP V1 result is not treated as proof of HDCP1.4. Android native frame
rate hints use seamless changes only; MediaSession supplies system/remote
control integration. Media3 retains its native adaptive buffering and audio
capability handling rather than adding Kodi-specific heuristics.

The request protocol is chosen separately from the player. The current provider
page supplies a selected-feature playback envelope; Amazon's published SDK sends
that envelope in the VOD request and binds the resulting session handoff to the
license request. `WebPlayer` is that provider protocol family's name; decoding
and DRM remain native Android. The app reports Android and its measured
capabilities honestly. The prototype's empty legacy resource request has been
removed. No unrelated source, title, trailer or player is silently substituted.

Official platform references:

- [Media3 DRM](https://developer.android.com/media/media3/exoplayer/drm)
- [Media3 supported formats](https://developer.android.com/media/media3/exoplayer/supported-formats)
- [Android TV playback](https://developer.android.com/training/tv/playback)
- [Platform MediaPlayer DRM](https://developer.android.com/media/platform/mediaplayer/drm)

Provider source reviewed November27,2026:
`https://cloudfront.xp-assets.aiv-cdn.net/family/web/ATVWebPlayerSDK-1.0/wave3/ATVWebPlayerSDK.js`.
Its SHA256 is recorded in the public protocol provenance. The SDK is inspected
as wire-contract evidence, not bundled as an application dependency.

0.1.4 endpoint correction: the browser SDK PartnerServiceEndpoint defaults
clientConfig.useCurrentDomain to true. It combines the current provider website
domain with the regional service prefix. The app now applies that rule to the
selected title page, keeping normal Android cookie-domain scoping. The actual
0.1.3 report showed authenticated primevideo.com page requests followed by an
unauthenticated atv-ps.amazon.com resource request and globalError Denied.
A current public-provider run using atv-ps.primevideo.com obtained a manifest,
Widevine license and rendered frame on the Android TV emulator; signed-in ONN
playback authorization remains unverified. The inspected SDK was re-fetched
byte-exact against its recorded SHA256 before this change.


Remote integration in 0.1.6 follows the maintainer's TV guidance: Activity key
events are delegated to PlayerView, the playback view receives focus, and
controls are shown on startup. Center toggles playback on the video; Left/Right
seek with video/timeline focus, held direction scrubs, and Up/Down reveals the
controls without pausing. The native timeline and buttons remain navigable.
A focusable Stop control, platform Back callback, media Stop key and MediaSession
Stop release playback and restore the selected catalog card. The current
onPlayerInteractionFinished callback handles session Stop without using the
deprecated onPlayerCommandRequest callback. Actual public-provider playback
checks exercised each stop route; no provider request or DRM wire change is
included in this update.

- [Media3 Android TV key delegation](https://developer.android.com/media/media3/ui/androidtv)
- [TV playback remote recommendations](https://developer.android.com/training/tv/playback/controls)
- [TV Back navigation](https://developer.android.com/training/tv/get-started/navigation)
- [MediaSession interaction callback](https://developer.android.com/reference/androidx/media3/session/MediaSession.Callback#onPlayerInteractionFinished(androidx.media3.session.MediaSession,androidx.media3.session.MediaSession.ControllerInfo,androidx.media3.common.Player.Commands))


## Full-screen containment: 0.1.23-private

Read before changing playback layout:

- Media3 PlayerView API: https://developer.android.com/reference/androidx/media3/ui/PlayerView
- AspectRatioFrameLayout API: https://developer.android.com/reference/androidx/media3/ui/AspectRatioFrameLayout
- Media3 surface guidance: https://developer.android.com/media/media3/ui/surface
- The installed media3-ui 1.11.1 AAR, res/layout/exo_player_view.xml.

RESIZE_MODE_FIT reduces the inner content frame's width or height to retain the
decoded aspect ratio. The maintainer's layout places exo_shutter INSIDE that
frame. A black shutter therefore does not cover the outer letterbox/pillarbox
space. The application must give the full-screen PlayerView an opaque black
background. A black Activity root alone is insufficient when the catalog is
another sibling beneath the player. Cropping, zooming or stretching the video
does not fix this containment error.

PrimePlayer now creates an opaque black PlayerView, explicitly selects FIT and
sets its shutter black before attachment. The catalog remains in place to retain
season selection/focus and is revealed by the existing stop/remove lifecycle.
Viewport diagnostics record the operation/attempt, trigger, elapsed time, root,
viewport, surface and decoded video dimensions, pixel ratio, opacity, fit mode
and coverage outcome. No title/account identifiers or stream URLs are added.

The native Android regression uses that exact production PlayerView factory and
real AVC decoding at 320x240, 384x160 and 320x180. It measures the native surface
and screenshots the bars above an intentionally visible sibling. Removing only
the outer background reproduces the leak; restoring it covers the sibling.
These local clips establish compositor/layout behavior, not Amazon playback or
Ghost Stories account access. A separate actual public-provider Widevine run
checks playback, resume, remote controls and progress acknowledgments. Physical
ONN/Ghost Stories validation remains unverified.


## Current TV integration: 0.1.24-private

Read ANDROID_TV_PLAYBACK_AUDIT.md for the documentation-to-code review and native
verification. Only active user-started feature video inhibits Ambient Mode;
browsing, previews, paused/suppressed/buffering/ended/released playback do not.
ExoPlayer owns audio focus and output-disconnect pause. Suppression/restoration
also checkpoints progress. Buffering uses Media3's WHEN_PLAYING indicator.
Controller trust defaults are retained while external replacement/clearing of
the selected provider item is disabled. Transport and Stop remain available.
The timeline and bottom controls use the documented5% overscan-safe margins;
background video, aspect ratio and the full-screen scrim remain unchanged.
The native caption/audio defaults, secure SurfaceView, FIT, seamless frame-rate
hints and adaptive quality remain. Current behavior supersedes the historical
0.1.6 on-screen Stop reference above: that button remains removed as requested.
