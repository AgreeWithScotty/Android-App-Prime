# SMooth Prime Android TV 0.1.5-private

The actual 0.1.4 ONN run verifies sign-in and 72 catalog cards, then a selected
catalog detail URL returns HTTP404. It stops before feature envelope and playback
endpoint selection, so this run does not exercise the prior endpoint correction.
The complete report has 222 JSON rows / 221 events with no logging failure; raw private
report is excluded from distribution.

The live provider catalog contains hostname-leading title URLs without a scheme,
with HTML-escaped ampersands. URI-relative resolution put the hostname into the
path a second time. A real public same-title comparison reproduces that 404, then
returns 200 JSON with a playback envelope for the correctly resolved provider link.
0.1.5 recognizes approved provider hosts as HTTPS authorities and decodes HTML
ampersands. Selected title IDs and query values are preserved; no stream URLs or
alternate titles are invented.

The compiled app checked 114 real public catalog entries with 0 duplicated-host
paths. Three actual catalog-selected pages returned 200 with identity retained.
A separate real public feature obtained a manifest, Widevine license, native
keys and video frame through atv-ps.primevideo.com on the TV emulator. These
credential-free checks do not establish protected ONN account playback or HD/UHD.
Safe facts are in catalog-title-navigation, catalog-link-reproduction and the
current public-playback-contract evidence. Build/lint/signature/update facts
are recorded alongside them.

MainActivity, all report/view/save/share code, Diagnostics, ReportProvider,
player/DRM implementation, startup loading fix and graphics remain byte-exact
with 0.1.4. Only catalog URL resolution, its counters, relevant native checks and
build version metadata change. Only Android-App-Prime main/testing are authorized.
Never update release, ScottyWins or dispatch the public release workflow.
