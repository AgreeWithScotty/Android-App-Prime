# SMooth Prime Android TV 0.1.16-private

Artwork and browsing video are sized to a right-hand 1280x720 panel (x640) in the
1920x1080 scene. The left640px are black, with a96px blend at the media edge.
The broad full-width overlay is replaced. Artwork uses aspect fit. Native preview
viewport uses the same bounds and its child SurfaceView matches decoded width,
height and pixel aspect. SCALE_TO_FIT replaces cropped zoom; no surface extends
outside the panel. Shallow top/bottom fades cover only edge strips. Scene sizing
and root letterbox transforms stay aligned. Foreground cards keep their geometry.

Fallback title glyphs use primary56/secondary28 instead of100/50, a536px wrapping
width and176px maximum block. The original glyph atlas is shared, not decoded a
second time. Genre/section headings keep their original style. Optional provider
logos retain colors/proportions and fit536x176 in the black column. Metadata and
synopsis stay in that column. Original provider art/title/source selection remains.

Real public provider native checks passed artwork fitting without crop, narrow
edge alpha/pixels, undimmed image beyond that edge, logo PNG pixels/fallback,
glyph bitmap sharing, cache/cancel/context and source-matched preview surface
dimensions with no cropped scaling. Fallback ink measured101->57px. Actual preview
video/audio decoded; artwork remained until first frame, cards stayed unchanged,
natural end/menu/dialog/background cancellation and no resume writes passed.
All7 menu roots/catalogs/pagination/Search, Movies/TV positions and Back stacks,
own-season artwork, guest long-OK Watchlist options and original two-Back exit
passed. The menu test now selects its declared Action & adventure fixture by
name because the current provider puts Kids & family at index1. Production menu
code is unchanged; earlier fixed-index failures are retained in private reports.
Full movie/remote/resume runtime checks could not be repeated: the historical
public fixture's HTTP200 metadata no longer supplied its accepted selected feature
envelope. No replacement movie/preview stream, saved login or production protocol
change was used. Prior successful checks remain at delivered0.1.15 commit b70b6c3.

Full feature player/protocol/request/manifest/license/capabilities, profile/resume/
Watchlist services and all92 original assets are exact vs0.1.15. Preview license/
transport/audio/first-frame/start/shutdown logic stays exact; only native fitting
and geometry diagnostics change. Original report viewer/Save/share block,
Diagnostics and ReportProvider remain exact. Actual complete export to a separate
UID includes new geometry plus actual preview/navigation and failure events and
logging_failure false. No diagnostic UI or filename/permission behavior changed.

Physical ONN, new password login, authenticated Watchlist Add/Remove and two-real-
profile/PIN roundtrip remain unverified. Previous0.1.12 profile and0.1.14 genre
evidence are historical; their services/assets remain unchanged. No saved
credentials or mocked account/provider successes were used in this update.

Signed non-debuggable test APK/code17 retains the original package/signing key.
Main/testing only; no release branch, distribution workflow dispatch, ScottyWins,
signing keys, raw private reports or downloaded toolchains are uploaded.

Signed0.1.15->0.1.16 install-r retained complete report history/viewer/Save.
Build and lint passed with zero errors and six existing warnings.
