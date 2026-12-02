# SMooth Prime Android TV 0.1.19-private

Resume now offers exactly one positive saved position: the maximum of the same
selected profile/title's Amazon and local TV positions. Three versus six minutes
shows only Resume from6:00, regardless of which source holds six minutes. Equal
positions also yield one choice. No device/source suffix. Start over, Back cancel,
and Retry after a failed cloud lookup retain their existing behavior. Diagnostics
still record the chosen source and exact position internally.

Only ResumeService.Plan.choices changes in production. All other production
files, original diagnostic viewer/Save/share, cloud uploads, local storage,
feature requests/DRM/decoding, controls, previews/UI/menus and92 assets stay exact
versus0.1.18. Current native checks passed single-choice/default remote selection,
the3-minute/6-minute case in both directions, Start over/Back cancel/Retry, actual
public Widevine video, pause/+/-15s/Back Stop and real PES Start/Update/Stop ACKs.
Positive saved-time inputs exercise UI/selection regression only, not a real
signed-in account. Physical ONN/account progress write/readback remains unverified.

Original complete Save exported137720B/258JSONL to a separate UID with original
filename/read grant and logging_failure false. Signed non-debuggable0.1.19/code20
retains package/signing identity. Build/lint0errors/6existing warnings. No new
dependency; maintainers' versions reverified. Main/testing test artifacts only;
release, distribution workflow and ScottyWins untouched. No keys/account data,
private reports or downloaded tools in the source archive.
