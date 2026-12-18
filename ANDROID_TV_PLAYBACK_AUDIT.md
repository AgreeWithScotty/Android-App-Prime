# Android TV playback audit — 2026-12-18

This audit was written from the documentation before implementation changes.
It covers in-app video playback, not Play Store submission or a claim of device
certification. User requirements retain OK pause, exact15-second seeks, Back
stop/return, the root double-Back exit, previews with sound and original Save.

| Area | Maintainer guidance and current finding | Action |
| --- | --- | --- |
| D-pad | Delegate Activity events to PlayerView and request focus. Center toggles, directions seek/peek. Existing implementation does this. | Retain and exercise all remote routes and audio/subtitle menus. |
| Full-screen video | TV-LO/TV-TR require original proportions, black bars and an opaque screen. Fixed in0.1.23 with native aspect/compositor evidence. | Retain and rerun layout regression. |
| Overscan | Native control screenshot places timeline/text/buttons closer than the layout guide's5% safe margin. Background/video must remain full screen. | Inset only controls/timebar; retain full-screen surface and scrim, then measure native control bounds and rerun navigation. |
| Ambient/power | TV-BU/TV-BY: block Ambient only for active user-started video. MainActivity currently sets KEEP_SCREEN_ON for its entire lifetime. | Remove global flag; keep only the active feature video view awake, clear on pause/suppression/buffering/end/release. Previews never inhibit Ambient. |
| Audio interruption | ExoPlayer should own audio focus. Existing feature/preview use handleAudioFocus=true; only preview enables becoming-noisy handling. | Enable feature auto-pause on output disconnect; checkpoint audio-focus suppression and restoration. |
| Buffering | PlayerView hides its buffering indicator by default. | Enable WHEN_PLAYING, leaving paused playback free of a loading spinner. |
| MediaSession | Existing session delegates transport and Stop. Default trusted controllers can also replace the media item/playlist, bypassing the selected provider binding. | Preserve trust defaults and transport, remove external item/playlist mutation commands. |
| Activity lifecycle | Video must stop when leaving the app; release limited player/decoder resources. Existing onStop checkpoints/releases feature and previews. | Retain; exercise real Home/return and session/media-key Stop. |
| Captions/audio | Keep native track selection, system caption preferences/style and D-pad-accessible track controls. | Verify defaults and native selectors; report available/selected track structure without IDs/URLs. |
| Surface/quality | Prefer SurfaceView for secure output, HDR, frame timing and full display resolution. | Retain native SurfaceView, measured capabilities, adaptive selection and seamless frame-rate hints. No quality/DRM/source substitution. |
| Progress/reporting | Keep selected title/profile progress and complete accessible diagnostics. | Preserve services and original viewer/Save/share block exactly; verify actual playback/resume/export and signed upgrade. |

Sources reviewed:

- [TV layout and overscan](https://developer.android.com/training/tv/playback/compose/layouts): safe margins apply to controls, not background video. Reviewed after native screenshot inspection and before the control inset change.

- [Android TV app quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality): TV-LO, TV-TR, TV-NP, TV-PC/PP, TV-BU/BY.
- [TV D-pad integration](https://developer.android.com/media/media3/ui/androidtv)
- [TV playback remote controls](https://developer.android.com/training/tv/playback/controls)
- [TV navigation](https://developer.android.com/training/tv/get-started/navigation)
- [Ambient Mode](https://developer.android.com/training/tv/playback/ambient-mode)
- [Audio focus](https://developer.android.com/media/optimize/audio-focus)
- [Audio output changes](https://developer.android.com/media/platform/output)
- [ExoPlayer.Builder](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder): setHandleAudioBecomingNoisy.
- [PlayerView](https://developer.android.com/reference/androidx/media3/ui/PlayerView): buffering, controls, subtitles.
- [Player events](https://developer.android.com/media/media3/exoplayer/listening-to-player-events): state, suppression, isPlaying, tracks, errors.
- [Track selection](https://developer.android.com/media/media3/exoplayer/track-selection)
- [TrackSelectionParameters.Builder](https://developer.android.com/reference/androidx/media3/common/TrackSelectionParameters.Builder): caption preferences.
- [MediaSession commands](https://developer.android.com/media/media3/session/control-playback)
- [MediaSession.Callback](https://developer.android.com/reference/androidx/media3/session/MediaSession.Callback): onConnectAsync and trust defaults.
- [AcceptedResultBuilder](https://developer.android.com/reference/androidx/media3/session/MediaSession.ConnectionResult.AcceptedResultBuilder): controller-specific command restrictions.
- [Surface types](https://developer.android.com/media/media3/ui/surface)
- [Player release](https://developer.android.com/media/media3/exoplayer/hello-world)

Runtime evidence and limits will be recorded after the checks. Native public
provider runs establish only public-session behavior. Physical ONN, HDMI/CEC,
Bluetooth hardware, authenticated profile progress and protected title grants
require the corresponding real environment; local state or generated clips do
not establish those outcomes.


## Observed results in 0.1.24-private

Native public-provider checks verified initial buffering indicator visibility;
native timeline/time/caption/settings bounds inside the5% safe area, with video
and scrim remaining full screen;
playing/paused screen-on transitions; actual OS transient audio-focus suppression
and restoration; exact selected media retained when a connected controller tried
to clear it; controller pause/15-second seek/play; D-pad access to native settings
and subtitle popups and Back dismissal; Home checkpoint/player/surface release
and return without feature autoplay. The complete native remote regression
covered OK/held OK, play/pause/toggle keys, visible/hidden/timeline15-second seeks,
held-direction seeks, Up peek, and Back/media Stop/MediaSession Stop restoration.

Android denied protected AUDIO_BECOMING_NOISY injection from shell. Feature
handling is enabled using the same Media3 facility already used by previews;
physical Bluetooth/output-disconnect behavior remains unverified. No forced
system event is presented as a real hardware disconnect.

Separate native layout checks retained black bars and original4:3/16:9/wide
proportions. Separate actual public feature checks retained resume and provider
PES acknowledgments. Original diagnostic export and signed upgrade passed.
Source comparisons preserve the original diagnostic viewer/Save/share block,
Diagnostics, ReportProvider, provider request/license code, progress services,
catalog/profile/Watchlist/hero/preview code and92assets. PrimePlayer's focus
checkpoints now additionally persist interruption positions and represent
suppressed playback as paused. This is not a change to the provider wire format.

Only MainActivity and PrimePlayer changed in production Java. This audit does
not claim complete Android TV certification, a physical ONN/HDMI/Bluetooth test,
authenticated protected-title playback or cross-device account readback.
Evidence: playback-audit-check.json, playback-audit-feature-check.json,
playback-layout-check.json, playback-audit-preservation-check.json,
playback-audit-report-export-check.json and release-smoke.json.
