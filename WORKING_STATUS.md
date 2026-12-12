# SMooth Prime Android TV 0.1.22-private

Fixed Browse/Search continuation using Amazon's main browser request contract,
verified from current first-party JavaScript. The prior code chose Alexa's
capability from an unrelated sitewide fragment and stopped near60 raw results.
Current browser feature/decorations/widget selection preserves opaque tokens and
continues to the provider's explicit end. No invented endpoints or stream URLs.

Genres bind to their own Movies/TV section and page-owned direct Grid entities.
Nested related/action records cannot enter the catalog. All movies/TV combine
the provider-declared genre collections, maintain each cursor and deduplicate IDs
instead of flattening a handful of storefront shelves. Prime filtering is kept.
The public Kids directory has different typed shelves; their own declared links
are used, never unrelated genres. Availability, Prime eligibility and legitimate
genre overlap depend on the provider/session. No universal100k catalog claim.

Real native checks: eight genre/type combinations across multiple continuation
pages; Allmovies339unique/AllTV305unique aftereight batches withmore available;
native automatic near-end pagination113titles, selectedcard retained andBack
restores selectedgenre. Public raw HTTP correctedcapability reaches260withmore;
nativePrime-only counts are recorded separately. Nestedrelated contamination
case is explicitly constructed parser regression, not account or HTTP proof.

Changed productionJava only BrowseProtocol,MenuBrowser,MenuDocuments,MainActivity.
Original report/view/Save/share block, Diagnostics/ReportProvider, native player,
DRM, exactselectedstream/license request, local/cloud progress, singlefarthest
resume choice, profiles, Watchlist actions, hero/previews/sound and92assets exact.
Search, publicnativeplayback/report/export/signedupgrade outcomes are recorded
in catalog-search-check,catalog-playback-check,resume-report-export-check and
release-smoke. Authenticatedaccount and physicalONN checks remain unverified.

Signed0.1.22/code23 samepackage/signer; main/testing only, no release/ScottyWins or
distribution workflow changes. Gradle9.9.4 currentmaintainerpatch checksumverified;
AGP9.5.3,Media3/session1.11.1 reverified. No new runtime dependency. Signingkeys,
credentials, raw responses/private reports and downloaded tools excluded.

Final observed checks: actual native public Search returned9 matching results;
native feature rendered with Widevine, local and explicit45.195s resume,
single farthest choice, Start over/Back/Retry, OK pause,15s skips/Back Stop and
real PES Start/Update/Stop acknowledgments. Full diagnostic Save exported559951B/
1016validJSONL to a separateUID with catalog paging/search/native/PES events,
originalfilename/readgrant and logging_failurefalse. Signed0.1.21->22 install-r
retained previous report history, viewer and original Save. Build/lint passed
with0errors/6existingwarnings. Authenticated profile catalog/ONN remains unverified.
