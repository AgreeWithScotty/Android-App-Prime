# SMooth Prime Android TV 0.1.4-private

A saved verified account opens with Loading your programs while its session is
refreshed, rather than the default sign-in message. A provider-confirmed expired
session clears the cached sign-in state. No credentials are fabricated.

The actual 0.1.3 ONN report arrived intact: 195 JSON rows, 194 events, retained run
history and no logging failure. Sign-in and 72 catalog cards succeed. Playback is
Denied before manifest/license; page requests have a session cookie, but the
resource request targets amazon.com outside the signed-in primevideo.com domain.
The current provider browser SDK uses the current website domain for its playback
service endpoint by default. 0.1.4 applies that verified rule to the selected title
page and preserves Android cookie-domain scoping. It also recognizes globalError
as a provider refusal instead of reporting parser success.

A real public-provider native playback run now uses atv-ps.primevideo.com and
obtains a manifest, Widevine license, native keys and video frame on our L3 TV
emulator. This does not establish signed-in ONN playback or HD/UHD authorization.
See the current public-playback-contract and safe device-report-2 summary.
The signed in-place 0.1.0 to 0.1.4 upgrade, launch and report viewer checks pass.

The 0.1.3 report viewer/save/share functions and content provider remain byte-exact.
Private reports, signing keys, downloaded tools and test-only receiver are excluded.
Only Android-App-Prime main/testing are authorized; no release or ScottyWins.
