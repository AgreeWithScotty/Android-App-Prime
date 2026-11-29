# SMooth Prime Android TV 0.1.13-private

Browsing previews now play WITH SOUND after a 1.2-second dwell on a movie/TV
card. The exact original hero artwork remains until the first decoded video
frame, then the native preview plays behind the original titles/navigation/cards.
The native surface is bounded to the hero; decoder cropping does not enlarge the
surface through the catalog row. Android manages audio focus; sound starts at
the first video frame. Leaving the card, menu/profile/account change, dialogs,
full movie playback, backgrounding and destruction cancel/release the preview.
Natural clip completion restores artwork. An unavailable/refused preview keeps
artwork without an error dialog. Explicit provider autoplay-disable is respected.

Only the selected detail page's own declared autoplay hero or explicit Trailer
action supplies the preview envelope/identity. Full Feature actions remain
excluded from previews; feature selection still excludes all trailers. Returned
manifest URLs and native Widevine sessions are used unchanged. No media URL is
invented, no full movie is silently substituted, and preview sessions do not
create media sessions or write resume/history. No dependency was added.

Actual public-provider native TV emulator checks passed: declared trailer PRS,
video decoding/advancement, real audio output buffers at volume 1, artwork-to-
first-frame handoff, unchanged catalog-thumbnail pixels, menu/dwell/dialog/
background cancellation, natural end and unchanged existing resume preferences.
The autoplay hero metadata variant was observed from Amazon's actual public
desktop response; native rendering was verified for the explicit Trailer action
returned to Android. Signed-in previews and physical ONN behavior are unverified.
No fake HTTP, login or provider playback success is asserted.

All seven startup roots, actual public movie/TV/service catalogs, next pages,
season/episode Back hierarchy, Search and Settings passed. One public genre read
initially omitted its collection; the same unchanged check passed on retry.
Real feature manifest/license/DRM frame, OK/held OK, 15-second skips, paused state,
Back/media/session Stop and resume after force-stop passed. Original Back exit
prompt/distinct-press/held/timeout behavior and original complete diagnostic
view/save/share exporter passed native checks. Full report attachment was read
and saved through the original content URI by a separate UID; logging_failure
was false. The report contains preview, menu/preload, movie controls, resume and
exit events. No diagnostic storage/format/save/share implementation changed.

The full movie player, measured capabilities, original feature parser/body/
resource/session/license rules, HTTP/redirect policy, menus, profile picker,
profile resume storage, fonts and artwork are preserved against 0.1.12.
Previous profile evidence remains labeled 0.1.12: one real profile, actual declared
same-profile POST/confirmation and Android storage isolation. Two real-profile
switching and PIN roundtrip remain unverified. New password login, physical ONN
and cross-device progress sync are not claimed.

Signed non-debuggable APK retains the original signing identity and package ID;
install over the existing app. Code 14. Main/testing only; no release branch,
release distribution, workflow dispatch or ScottyWins update. No credentials,
raw provider responses, private reports or signing keys are packaged.

Signed 0.1.12 -> 0.1.13 install-r upgrade, retained diagnostic history and the
original viewer/Save attachment passed. Lint passed with zero errors.
