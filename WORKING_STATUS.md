# SMooth Prime Android TV 0.1.14-private

Movies and TV now keep independent in-memory page, selected title/index and full
Back stacks across main menus. Returning from Watchlist restores the same genre
and program. Season/episode screens also retain their place. Pending navigation
returns to the previous valid snapshot, not an emptied loading page. Profile,
sign-out, sign-in and auth-expiry boundaries clear the memories. No cross-profile
cache is retained, and browser positions are not persisted across app restarts.

Hold OK on a program for Add/Remove Watchlist options. Short OK still opens the
program on key-up; native full-player OK/15-second controls remain unchanged.
Menu retains the original account/diagnostic actions. The Watchlist service uses
only the selected page's own declared action, requires verified account/profile,
checks its canonical title identity and same-origin watchlistToggle route, posts
the exact fresh query once, and confirms with fresh selected-title state before
showing success. No mutation POST is retried. Profile changes/cancel/background
invalidate outstanding actions. Only Watchlist's cache is invalidated afterward.
Actual guest long-OK/dialog behavior and real unsigned action metadata were
verified. Signed-in Add/Remove remains unverified; no saved credentials were used.
Do not present public or guest UI checks as provider account/write success.

Season images are bound to each season's own selected header/detail metadata,
with bounded parallel reads and cancellable context-scoped cache. Parent and
first unrelated images are not substituted. Real native checks compared three
season cards to independent reads of their respective provider pages; each had
its own different image. Genre metadata now contains 26 distinct provider assets
with distinct downloaded image SHA256s and a reviewed visual grid. Existing
graphic/font files remain exact; menu-genres.json is the intended metadata change.

Real native public-provider remote checks passed Movies/TV -> Watchlist -> return
same genre/program/full Back stack, independent sections, Back to genre and
season-screen restoration. All seven startup menus, movies/TV/service catalogs,
pagination, TV hierarchy, Search and Settings passed. Audible previews, artwork
handoff/card pixels, cancellation, natural clip end and unchanged resume storage
passed. Actual full feature manifest/license/keys/frame, OK/held OK, exact15-second
skips and Back/media/session Stop passed. Resume survived force-stop, with title
isolation/natural completion/fresh0ms. Original two-Back exit behavior passed.
Original diagnostic exporter/provider/report block is byte exact and actual
separate-UID Save received the complete report including new nav/season/options
and existing preview/movie/resume/exit events, logging_failure false.

Movie/preview players, DRM/session/manifest/license/capability/HTTP rules, profiles,
resume storage, episode/pagination and personal-collection parsing are preserved
against 0.1.13. Previous 0.1.12 profile evidence remains historical: one real
profile; two-profile/PIN roundtrip and new password login remain unverified.
No physical ONN or new account playback/write success is claimed.

Signed non-debuggable test APK/code15 uses the original package/signing identity.
Install over the current app. Main/testing only; no release branch, distribution
workflow dispatch, ScottyWins, signing keys, credentials or raw private reports.

Signed 0.1.13 -> 0.1.14 install-r upgrade retained report history and original
complete viewer/Save; lint passed with zero errors.
