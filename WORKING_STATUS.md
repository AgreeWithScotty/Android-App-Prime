# SMooth Prime Android TV 0.1.9-private

The main menu now opens distinct screens/actions for Movies, TV, In Progress,
Extras, Watchlist, Search and Settings. Movies/TV open original illustrated genre
panels with independently selected Prime title lists. TV follows provider season
links and ordered episode records, including canonical/internal IDs paired with
compact link IDs for the same episode. No title or stream substitution occurs.
Back restores the selected genre, service or TV hierarchy level. Changing from
Movies to TV starts at its first genre instead of reusing another section index.

Extras follows the actual Browse all subscriptions directory and catalogs, with
no ownership filter or signup/checkout fallback. Search uses the provider's
actual form/action/query/hidden fields and its explicit Top results Grid; the
separate More to explore recommendations Grid is excluded. Movies/TV require
explicit Prime evidence; Search/Extras do not imply Prime access. Only declared
next links and the existing verified read-only PaginateCollection protocol are
used. Service tokens remain opaque. An occasional 502/503/504 read receives one
logged retry of the same route/payload. Other failures remain explicit.

In Progress and Watchlist request fresh provider data, scope it to explicit
Continue Watching or typed Watchlist collections, and distinguish unreadable from
confirmed empty. They never substitute recommendations/local history. Account
changes cancel old operations and clear navigation state. Personal refreshes
retain matching selection by title identity, and foreground/playback return
refreshes stay in the same account. These account contents have not been tested
with signed-in Android credentials: the actual credential-free UI check only
establishes their independent sign-in state. No ONN menu success is claimed.
Local per-title resume remains separate; no cloud progress sync is introduced.

Actual production Activity/D-pad/public-provider checks on the TV emulator:
- 13 movie genre choices, 9 first-page Prime movie cards plus 30 new cards from
  an actual next-page request, keeping the selected card.
- Separate TV genre state, 70 Prime TV cards, a provider-bound single season and
  its 2 ordered episodes; Back restored each hierarchy level.
- 102 subscription services and 92 cards from the selected service's catalog.
- Native Search dialog entered/submitted a query and rendered 9 real results;
  Back restored Search's own landing, and original Settings report actions stayed.
- Actual genre/episode/Extras/Search screenshots were visually inspected.

The complete 0.1.8 remote test passed again with real DRM video: exact fifteen-
second skips, OK in visible/hidden/timeline/after-skip states, held-key behavior,
play-state retention, and all four stop/release routes. Resume again saved 45013
ms to disk and rendered at 45013 ms after force-stop; other title isolation,
natural completion clearing and fresh restart at 0 ms passed.

The native player, DRM/feature/license implementation, capability probes,
ResumeStore, Diagnostics, ReportProvider, original report view/save/share block,
fonts and existing graphic assets are preserved. PrimeApi only adds redacted
menu-redirect-rejection diagnostics; HTTP and playback behavior stay unchanged.
New menu diagnostics record operation/attempt/stage/timing/status/redirects,
collection scope, parser/protocol inventories and explicit outcomes, excluding
raw titles/IDs, queries, opaque tokens, cookies or account values. Query text is
registered for redaction. The original Save action exported the complete
540329-byte/897-line report with menu, remote and resume events, read and saved
by a separate Android app under the original content-URI grant. logging_failure
was false. Signed 0.1.8 -> 0.1.9 install-r, launch, retained report history,
complete viewer and original attachment Save passed. See adjacent evidence.

New metadata uses the provider's actual genre routes and first matching Prime
movie/TV artwork for all 12 genres, plus the original genre PNG mapping. The
standard catalog row, menu assets and title glyphs retain their original bytes.
Lists use provider-supplied pages; exhaustive storefront coverage, personal
Android account views and ONN rendering remain outside the observed evidence.
Watchlist editing, purchases and collection bundles are not part of this update.

Only main/testing are authorized. Never update release/ScottyWins or dispatch the
distribution workflow. Signing keys, raw responses, reports and local helpers
remain excluded from source/APK uploads.
