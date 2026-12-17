# NOTES.md — Patch Tracker

Append-only log of decisions, deviations, notable bugs, and their resolutions. **Do not delete existing entries.** Newest entries at the bottom.

Add an entry whenever:

- An architecture or design decision is made that isn't obvious from the code alone (especially ones with a rejected alternative)
- A non-obvious bug is found and fixed (root cause + fix, not just "fixed a bug")
- A dependency, API, or platform quirk causes unexpected behavior
- Scope is deliberately deferred (see PROGRESS.md for the running next-steps list instead of duplicating it here)

---

## Format

```markdown
### YYYY-MM-DD — Short title
**Type:** [Decision | Bug | Platform quirk | Other]
**What happened:**
**Resolution / decision:**
**Related metadata:** (commit hash, tag, file)
```

---

## Entries

### 2026-07-04 — Initial app build

**Type:** Decision
**What happened:** Built the initial Patch Tracker Android app from an empty Gradle/Compose scaffold: Room database (`Player`, `PatchType`, `PatchAward`), one shared ViewModel, Navigation-Compose with a 3-tab bottom nav (Patches / Players / Patch Types), and an add/edit screen per entity.
**Resolution / decision:** Used kapt instead of KSP for the Room annotation processor — KSP requires an exact version pairing with the Kotlin version and there was no reliable way to verify the correct pairing without a build attempt; kapt resolves off the already-pinned Kotlin plugin version instead. Chose `minSdk` 26 specifically so `java.time` could be used directly without core-library desugaring.
**Related metadata:** commit `e666665`

### 2026-07-04 — APA Scorekeeper-inspired theme

**Type:** Decision
**What happened:** Restyled the UI to resemble the APA Scorekeeper app (deep blue app bars, maroon destructive actions, flat list rows with a date-chip badge), based on colors sampled from real APA Scorekeeper screenshots pulled from its Play Store listing.
**Resolution / decision:** Did not copy any APA logos or copyrighted photos — only sampled brand colors and replicated general layout patterns.
**Related metadata:** included in commit `e666665`

### 2026-07-04 — surfaceContainer bleed-through bug

**Type:** Platform quirk
**What happened:** After defining a custom blue `lightColorScheme()`/`darkColorScheme()`, the bottom navigation bar rendered pale pink/lavender instead of on-brand blue.
**Resolution / decision:** Material3's `surfaceContainer*` and `surfaceTint` color roles are NOT auto-derived from `primary` when using the plain `lightColorScheme()`/`darkColorScheme()` factories — any role left unset silently falls back to the stock Material purple baseline palette. Fixed by explicitly setting all `surfaceContainer*`, `surfaceTint`, `outline`/`outlineVariant`, `secondaryContainer`, and `tertiary*` roles instead of leaving them at their defaults.
**Related metadata:** included in commit `e666665`

### 2026-07-04 — Committed as v0.1

**Type:** Other
**What happened:** Bumped `versionName` to `"0.1"` and made the first git commit for the whole project.
**Resolution / decision:** —
**Related metadata:** commit `e666665`, tag `v0.1`

### 2026-07-04 — Real APA patch catalog, icons, and camera capture

**Type:** Decision
**What happened:** Replaced the placeholder patch-type list with the real APA patch catalog (31 patches), researched from official APA regional league pages (stny/tampabay/setx.apaleagues.com — poolplayers.com itself had no single consolidated list).
**Resolution / decision:** Declined to scrape or reproduce APA's copyrighted product photos of the physical patches. Built an original icon system instead — Material icons colored by category (blue = 8-ball, green = 9-ball, gold = leadership/milestones/achievements, gray = misc) with number/score badges for numbered patches — and added camera capture so a league can photograph its own physical patches for custom patch types, which is arguably more useful than a stock photo anyway. Added `iconKey` / `badgeText` / `imagePath` columns to `PatchType`.
**Related metadata:** commit `27de623`

### 2026-07-04 — Badge text overflowing its icon circle

**Type:** Bug
**What happened:** 4-character badges (e.g. `"1000"`, `"20-0"`) rendered outside their circular icon bounds at small sizes (e.g. in dropdown menus at 28dp).
**Resolution / decision:** `Modifier.background(color, CircleShape)` only clips the *background paint* to that shape — it does not clip content drawn on top. Added `.clip(CircleShape)` and scaled the badge font size proportionally to icon size and text length instead of relying on fixed Material type-scale styles.
**Related metadata:** commit `27de623`, `PatchIcons.kt`

### 2026-07-04 — Seed catalog lost after destructive migration

**Type:** Bug
**What happened:** `RoomDatabase.Callback.onCreate` only fires on a database file's true first creation. A version-bump-triggered `fallbackToDestructiveMigration()` wipes and recreates the tables but does not reliably re-invoke `onCreate`, leaving the patch-type catalog empty on upgrade until a manual `pm clear`.
**Resolution / decision:** Added a unique index on `patch_types.name` and moved seeding from `onCreate` to `onOpen` using `OnConflictStrategy.IGNORE` inserts, so re-seeding is idempotent and runs on every app start regardless of how the database came to exist. `fallbackToDestructiveMigration()` itself is still a deliberate pre-release choice — see PROGRESS.md.
**Related metadata:** commit `27de623`, `AppDatabase.kt`

### 2026-07-04 — Commit hygiene gap found

**Type:** Decision
**What happened:** The entire "real APA patch catalog + icons + camera" feature (previous three entries) was built and fully verified on a physical device but left uncommitted for an entire turn before being noticed at the start of the next one.
**Resolution / decision:** Committed it retroactively. Added a standing rule to `CLAUDE.md` and to persistent assistant memory: always commit functional changes at the end of a turn without waiting to be asked.
**Related metadata:** commit `27de623`, `a9ecfe2`

### 2026-07-04 — Repo-root NOTES.md/PROGRESS.md were stray files

**Type:** Other
**What happened:** `NOTES.md` and `PROGRESS.md` already existed at the repo root but contained content from an unrelated Salesforce project ("PCSPartial" — Opportunity flow/Process Builder conversions). They predated this project's git history and were never part of any PatchTracker work.
**Resolution / decision:** Replaced both files with PatchTracker-specific content (this file, and `PROGRESS.md`) rather than merging or preserving the unrelated content.
**Related metadata:** —

### 2026-07-04 — Clean Sweep split into 8-ball/9-ball variants

**Type:** Decision
**What happened:** The catalog had a single game-agnostic "Clean Sweep" patch under Miscellaneous, but APA actually awards it per game type like Mini Slam/Break and Run/etc.
**Resolution / decision:** Replaced the single seed with "8-Ball Clean Sweep" and "9-Ball Clean Sweep", moved into their respective 8-Ball/9-Ball sections, both keeping the existing `clean_sweep` iconKey. Bumped `AppDatabase` to version 4 per the CLAUDE.md rule for catalog shape changes — `fallbackToDestructiveMigration()` wipes and reseeds, which also drops the now-orphaned old "Clean Sweep" row (acceptable pre-release, no prod data).
**Related metadata:** `DefaultPatchTypes.kt`, `AppDatabase.kt`

### 2026-07-04 — Custom app icon (WCN logo)

**Type:** Decision
**What happened:** Replaced the default Android Studio green-arrow adaptive icon with the "What Comes Next?" brand logo, sourced from `android-chrome-512x512.png` in the user's local logos folder (outside the repo).
**Resolution / decision:** No image-editing tool was available in the environment (no ImageMagick, no Python/PIL), so instead of resizing per density bucket, the single 512px PNG was copied once into `mipmap-xxxhdpi/ic_launcher_foreground.png` — Android's resource resolver downscales it cleanly for lower-density devices, and 512px already exceeds the xxxhdpi native size (432px) so no upscaling/blur occurs on any device. The adaptive icon foreground wraps that bitmap in an `<inset>` drawable (18% each side) to keep it inside the ~66/108dp safe zone so launcher masks (circle/squircle) don't clip the logo's sunburst rays. Background color changed from the old green (`#1B5E20`) to white (`#FFFFFF`) to match the logo's own `site.webmanifest` background_color.
**Related metadata:** `ic_launcher_foreground.xml`, `mipmap-xxxhdpi/ic_launcher_foreground.png`, `colors.xml`

### 2026-07-04 — Division tracked per patch award, not per player

**Type:** Decision
**What happened:** Needed to record the APA division a player was competing in when a patch was earned. First attempt added `division` to the `Player` entity, but that models a player's *current* division, not the division at a specific point in the past — APA players move between divisions across sessions, so a player-level field would silently rewrite history for old awards whenever it changed.
**Resolution / decision:** Reverted the `Player.division` attempt and added `division: String` to `PatchAward` instead, alongside the existing `session` field. Threaded through `PatchAwardDetails`/`PatchAwardDao` (added `pa.division AS division` to the join query), the add/edit form (`PatchEditScreen`, required field, numeric keyboard), and the list row (`PatchListScreen`, shown as "· Div 123"). Bumped `AppDatabase` to version 5.
**Related metadata:** `PatchAward.kt`, `PatchAwardDetails.kt`, `PatchAwardDao.kt`, `PatchEditScreen.kt`, `PatchListScreen.kt`, `AppDatabase.kt`

### 2026-07-04 — Teams feature: Room `@Relation`/`@Junction` instead of a hand-written projection

**Type:** Decision
**What happened:** Added a Teams tab (name, division, up to 8 players). Every other multi-table read in this app (`PatchAwardDetails`) uses a hand-written flattened projection per CLAUDE.md convention, but a team's roster is a genuine one-to-many/many-to-many (0-8 players per team via a `team_members` join table), which doesn't flatten into one row the way a patch award's single player + single patch type does.
**Resolution / decision:** Used Room's `@Relation`/`@Junction` (`TeamWithMembers`) instead of hand-rolling row-grouping logic in Kotlin — the idiomatic Room tool for this shape, not a deviation from the flattening convention (that convention applies to many-to-one joins, not one-to-many). `TeamDao.setMembers` clears and re-inserts the full membership list in one `@Transaction` on every save rather than diffing, since the edit screen already tracks "the current selected set," not incremental changes.
**Resolution / decision (2):** Compose bug caught in manual testing: the player checklist row was a `clickable` `Row` containing a `Checkbox` with its own `onCheckedChange` — tapping directly on the checkbox fired both handlers and toggled twice (net no-op). Fixed by setting `onCheckedChange = null` on the `Checkbox` so only the `Row`'s `clickable` drives the toggle.
**Related metadata:** `Team.kt`, `TeamMember.kt`, `TeamWithMembers.kt`, `TeamDao.kt`, `TeamEditScreen.kt`, `AppDatabase.kt` (version 6)

### 2026-07-04 — Team roster reworked: view/edit modes, 8 explicit player slots, captain

**Type:** Decision
**What happened:** Follow-up request changed the Teams feature: (1) opening an existing team should show a read-only view with an explicit "Edit Team" button rather than immediately editable fields, and (2) the player checklist should become 8 numbered dropdown slots instead of an unordered multi-select, with slot 1 designated team captain.
**Resolution / decision:** Added `position: Int` to `TeamMember` (slot index 0-7) since captain-ness now depends on *order*, which the checklist's `Set<Long>` couldn't represent. Learned Room's `@Relation`/`@Junction` (used for `TeamWithMembers`) does not guarantee it preserves the junction table's row order — relying on it for "slot 0 = captain" would be undefined behavior. Added a dedicated `TeamDao.getMemberIdsOrdered` (`SELECT playerId ... ORDER BY position ASC`) for the edit screen instead, and kept `TeamWithMembers` only where order genuinely doesn't matter (the list screen's member count). `TeamEditScreen` now tracks `List<Long?>` (nullable, size `MAX_TEAM_PLAYERS`, index = slot) instead of a `Set<Long>`; each `PlayerSlotDropdown` excludes players already chosen in a *different* slot to prevent duplicates, while still showing its own current pick. Generalized `SaveButton` to accept a `label` param (default `"Save"`) so the view-mode screen could reuse it for "Edit Team" instead of duplicating the button's styling. Bumped `AppDatabase` to version 7.
**Related metadata:** `TeamMember.kt`, `TeamDao.kt`, `TeamEditScreen.kt`, `Common.kt` (`SaveButton`), `AppDatabase.kt` (version 7)

### 2026-07-04 — Player screen reworked to match the Team view/edit pattern

**Type:** Decision
**What happened:** Follow-up request: the Player screen should also open read-only (not immediately editable), with an explicit "Edit Player" button; added `phoneNumber`/`email` contact fields to `Player`; and the view mode should show the player's earned patches (with a per-patch-type count) and the teams they belong to.
**Resolution / decision:** Reused the exact view/edit-mode shape already established for `TeamEditScreen` rather than inventing a new pattern. `phoneNumber`/`email` were added as nullable `String?` (unlike the required `name`/`playerNumber`) since not every league contact has both on file. For the patches-earned and teams lists, deliberately did not add new DAO queries — the ViewModel already exposes `patchAwards: StateFlow<List<PatchAwardDetails>>` and `teams: StateFlow<List<TeamWithMembers>>` for the Patches/Teams tabs, so `PlayerEditScreen` just filters those in-memory (`patchAwards.filter { it.playerId == playerId }.groupBy { it.patchTypeId }` for counts; `teams.filter { team -> team.members.any { it.id == playerId } }` for membership) instead of duplicating that data access at the DAO layer. Bumped `AppDatabase` to version 8.
**Related metadata:** `Player.kt`, `PlayerEditScreen.kt`, `PatchRepository.kt`, `PatchTrackerViewModel.kt`, `AppDatabase.kt` (version 8)

### 2026-07-04 — Patch awards restructured: one event, many patches, one photo

**Type:** Decision
**What happened:** Requested change to how patches are awarded: a single entry should let a league rep select a player, session, division, and date once, then attach multiple patches — each with its own independent Awarded/Owed status — plus an optional photo of the player with the patches.
**Resolution / decision:** Replaced the single `PatchAward` entity (one row = one player + one patch + one status) with two entities: `PatchAwardEvent` (playerId, session, division, dateEarned, photoPath) and `PatchAwardLine` (eventId, patchTypeId, awardedAtTime, fulfilledDate) — a one-to-many, since a rep filling out one form for several patches earned in the same session shouldn't produce disconnected records repeating the same session/division/date. Deleted `PatchAward.kt`/`PatchAwardDetails.kt`/the old `PatchAwardDao` methods outright rather than keeping a compatibility shim — pre-release, no production data, and `fallbackToDestructiveMigration()` already wipes on every schema bump. Considered Room's `@Relation` for the event→lines one-to-many (like `TeamWithMembers`), but rejected it here: each line also needs its patch type's name/icon/badge joined in for display, and `@Relation` can only pull columns from one target table, not a further join. Instead reads flatten to `PatchAwardLineDetails` (one row per line, joined against event+player+patchType) and `PatchListScreen` re-groups by `eventId` in Kotlin — the same hand-written-projection-plus-client-side-grouping approach already used for `PlayerEditScreen`'s per-patch-type counts. `PatchEditScreen` builds lines as an in-memory list ("+ Add Another Patch" / per-line delete, minimum of one) and saves the whole set via `PatchAwardDao.setLines`, which clears and re-inserts in one `@Transaction` — the same convention as `TeamDao.setMembers`. The status filter chips on the list screen now filter individual lines within a grouped event row rather than whole rows, hiding an event only when none of its lines match. The player-with-patches photo reuses the exact camera/FileProvider plumbing already built for custom patch-type photos (`PatchPhotos.kt`) unchanged — same storage mechanics, just attached to an event instead of a `PatchType`. Bumped `AppDatabase` to version 9.
**Related metadata:** `PatchAwardEvent.kt`, `PatchAwardLine.kt`, `PatchAwardLineDetails.kt`, `PatchAwardDao.kt`, `PatchRepository.kt`, `PatchTrackerViewModel.kt`, `PatchEditScreen.kt`, `PatchListScreen.kt`, `AppDatabase.kt` (version 9)

### 2026-07-04 — Sessions: real entity, current-session concept, clear/export/review

**Type:** Decision
**What happened:** Replaced the free-text `session` field on `PatchAwardEvent` with a first-class `Session` entity (name, created date, `isCurrent` flag) so the app has an app-wide "current session" that new patch awards default to, plus the ability to bulk-clear a finished session's awards and export/review a session as a backup file. Scope was deliberately limited to patch awards — Players, Teams, and Patch Types remain persistent master data shared across all sessions, not session-scoped.
**Resolution / decision:** This is the project's **first real Room `Migration`** instead of `fallbackToDestructiveMigration()` — with the feature now needing to preserve existing session history across the schema change, a destructive wipe was no longer acceptable. `MIGRATION_9_10` (`Migrations.kt`) creates the `sessions` table, backfills one `Session` row per distinct existing `patch_award_events.session` string (`createdDate` = earliest `dateEarned` for that string), marks the most-recently-dated one `isCurrent`, then rebuilds `patch_award_events` with a `sessionId` FK (SQLite can't `ALTER TABLE ADD` a column with a `FOREIGN KEY`, so this is a create-new-table/copy/drop/rename sequence, joining old rows to the new `sessions` table by name to resolve each `sessionId`). Verified on a physical device by installing the new build **over** an existing v9 install with two distinct free-text sessions already logged, confirming both became correct `Session` rows with accurate linkage and the newer one auto-selected as current — `.addMigrations(MIGRATION_9_10)` is registered ahead of the still-present general `fallbackToDestructiveMigration()`, which remains the fallback for any other version gap.
**Resolution / decision (2):** "Current session" is a plain `isCurrent: Boolean` column on `Session` (transactionally cleared-then-set by `SessionDao.setCurrent`, the same convention as `TeamDao.setMembers`/`PatchAwardDao.setLines`) rather than a separate settings/DataStore table — keeps everything in Room, matching the rest of this app's persistence approach, and avoids introducing a second persistence mechanism for a single flag.
**Resolution / decision (3):** Export/backup needed no new dependency: `org.json` and `java.util.zip` are already part of the Android SDK. A backup is a `.zip` (`session.json` denormalized award/patch data + a `photos/` folder of the actual JPEGs, deduped by absolute path) written via `ActivityResultContracts.CreateDocument`/read via `OpenDocument` (Storage Access Framework) — deliberately bypassing `FileProvider` entirely, since SAF reads/writes go through `contentResolver.openOutputStream/InputStream(uri)` directly and don't need the app's own file paths exposed. Loading a backup for review (`SessionReviewScreen`) unzips into `context.cacheDir/session_review/<uuid>/` and is **read-only** — it never writes into the live database, so opening an old backup can't duplicate or corrupt current data.
**Related metadata:** `Session.kt`, `SessionDao.kt`, `Migrations.kt`, `SessionBackup.kt`, `PatchAwardEvent.kt`, `PatchAwardDao.kt`, `PatchAwardLineDetails.kt`, `PatchRepository.kt`, `PatchTrackerViewModel.kt`, `ui/sessions/*`, `PatchEditScreen.kt`, `PatchListScreen.kt`, `AppDatabase.kt` (version 10)

### 2026-07-04 — Sessions: finalize-on-export locks editing and gates deletion

**Type:** Decision
**What happened:** Follow-up request: exporting a session should mark it "finalized," after which its patch awards can no longer be added to or edited, and only a finalized (and non-current) session can be deleted — the current session can never be deleted, finalized or not.
**Resolution / decision:** Added `Session.isFinalized: Boolean` (`MIGRATION_10_11`, a plain `ALTER TABLE ADD COLUMN` — no FK involved this time, unlike `MIGRATION_9_10`). `SessionDetailScreen`'s export flow calls `viewModel.markSessionFinalized(sessionId)` immediately after a successful write. Once finalized: the rename icon and "Set as Current" button are hidden (a finalized session can't become current again, since that would let new awards target it, defeating the lock); the delete icon shows a "must finalize first" dialog only when *not yet* finalized (checked after the existing "can't delete the current session" guard, which still takes priority) and the normal delete confirm once it is. `PatchEditScreen` computes `isLocked` by looking up the edited event's session in the already-loaded `sessions` list, disables `Save`, hides the delete-entry icon, shows a red banner, and disables "+ Add Another Patch"; the `SessionDropdown` for a *new* entry filters out finalized sessions entirely (`sessions.filter { !it.isFinalized || it.id == selectedSession?.id }`, keeping a locked entry's own finalized session visible without offering it for new picks) — the "default to current session" `LaunchedEffect` also skips defaulting when `currentSession.isFinalized` so a newly-added entry never silently targets a finalized current session. `PatchListScreen` hides the per-line "Mark Fulfilled" button and the per-event delete icon for finalized-session rows (row tap still navigates to the now-locked edit screen for reference). "Clear Patches for This Session" is deliberately left available regardless of finalized state — clearing is the sanctioned post-export cleanup step, not the "editing" being restricted.
**Related metadata:** `Session.kt`, `Migrations.kt` (`MIGRATION_10_11`), `SessionDao.kt`, `PatchRepository.kt`, `PatchTrackerViewModel.kt`, `SessionDetailScreen.kt`, `SessionListScreen.kt`, `PatchEditScreen.kt`, `PatchListScreen.kt`, `PatchAwardDao.kt`, `PatchAwardLineDetails.kt`, `AppDatabase.kt` (version 11)

### 2026-07-04 — Share selected patch awards to Facebook (photos + clipboard caption)

**Type:** Decision + platform constraint
**What happened:** Requested feature: select several patch-award records and post the players' names, their patches, and the award photos to the league's Facebook group.
**Resolution / decision:** Two hard Facebook constraints (researched, confirmed) shaped the whole design and rule out the "obvious" implementation. (1) **There is no way to post to a Facebook group programmatically** — Meta deprecated the Groups API with Graph v19 (Jan 2024) and removed it from all versions on 22 Apr 2024, including `publish_to_groups`; no app (Buffer/Hootsuite/etc.) can post to a group via API anymore, only manual posting through the Facebook app. (2) **Facebook strips pre-filled captions from image shares** via `ACTION_SEND` (deliberate policy — the user must type the caption). So no Graph API, no SDK, no OAuth: the app hands content to the **system share sheet** (`ShareCompat.IntentBuilder.startChooser()`), the user picks the group and posts manually. Chosen packaging (with the user): share the **raw award photos** as `image/*` streams plus a **text summary copied to the clipboard** (`ClipboardManager`) for the user to paste as the caption — no image generation needed. The summary is a header line + one line per selected award: `"{playerName} (#{playerNumber}) — {patch names}"`. Photos reuse the existing `patchPhotoUriFor` FileProvider mapping unchanged (award photos already live in `files/patch_photos/`, already mapped in `file_paths.xml`) — so no manifest/FileProvider/dependency changes. Falls back to `text/plain` when no selected award has a photo. UI is a **selection mode** on `PatchListScreen` (entered via a top-bar checklist icon or long-press; `combinedClickable`; checkboxes + highlighted rows; count/close/share in the toolbar; delete/Mark-Fulfilled buttons and the FAB suppressed while selecting; `BackHandler` exits selection). `PatchEventGroup` was made `internal` (was file-`private`) so the new `SharePatchAwards.kt` helper in the same package can consume it. Verified end-to-end on a physical device (seeded data via a pushed DB since the device had none): multi-select → share sheet shows "2 images" + Facebook as a target + the "Summary copied" toast; pasting confirmed the clipboard held exactly the selected awards' names+patches; and the no-photo text-only fallback. The final post to the group is inherently a manual user tap and can't be automated/verified on-device.
**Related metadata:** `SharePatchAwards.kt` (new), `PatchListScreen.kt`; reuses `PatchPhotos.kt` (`patchPhotoUriFor`), `file_paths.xml`, `androidx.core` `ShareCompat`. No data-layer/ViewModel/manifest/dependency/`AppDatabase`-version changes.

### 2026-07-05 — Committed a reloadable test dataset (`testdata/`)

**Type:** Decision + platform quirk
**What happened:** Captured the real dataset built up on the testing device (95 players, 35 teams / 219 memberships, 32 patch types, 1 session, 24 award events / 27 lines) and committed it so it can be reloaded on demand instead of re-entered by hand.
**Resolution / decision:** Chose a **data-only SQLite dump** (`testdata/test_data.sql`: `DELETE`s + `INSERT`s, text/diffable) over committing a binary `.db`, since Room owns the schema and a raw `.db` would fight Room's identity-hash check. Reload (`load_test_data.sh`) **pulls the app's current db first and applies the data into it**, rather than pushing a stored db — this reuses whatever schema/identity the installed build wrote, so it survives Room schema bumps as long as the referenced table/columns still exist. `patch_types` are dumped with explicit ids because award lines FK to them (on-open re-seeding wouldn't guarantee matching ids); `sqlite_sequence` (AUTOINCREMENT counters) is restored so post-reload in-app inserts don't collide. A `dump_test_data.sh` regenerates the SQL from the device. **Gotchas hit and encoded in the scripts:** (1) the SDK's Windows `sqlite3` can't open a Git Bash `/c/...` path passed to `.read` — feed the SQL via stdin redirection instead. (2) `sqlite3`'s AUTOINCREMENT tables auto-recreate `sqlite_sequence` rows during the `INSERT`s, so the dump must `DELETE FROM sqlite_sequence` *after* the data inserts and before setting captured values, or each counter gets duplicated (and AUTOINCREMENT may then pick the wrong/lower one). (3) pushing the db back is the fiddly part on Windows/Git Bash: `adb shell "cat > ..."` corrupts binary via PTY CRLF translation (Room then sees an unreadable file and destructively recreates an empty db — the tell is *only* `patch_types` coming back, via on-open re-seed); `adb exec-out ... "cat > ..."` with stdin hangs (no EOF); and `adb push` can't take `MSYS_NO_PATHCONV` (needed for the `/data` device arg) without breaking the local-file arg. Working method: `cd` into the temp dir and `MSYS_NO_PATHCONV=1 adb push <bare-filename> /data/local/tmp/...`, then `run-as PKG sh -c 'cp /data/local/tmp/... databases/patch_tracker.db'` (run-as's cwd is the app data dir, so the relative dest needs no path protection). (4) The dataset also revealed the installed build's schema no longer has the legacy `patch_awards` table (dropped from Room `entities`) though it lingered empty in the older on-device db — the dump omits it. Verified end-to-end: ran `load_test_data.sh`, confirmed on-device row counts and a clean `PRAGMA foreign_key_check`, and screenshotted the app rendering the reloaded session/awards.
**Related metadata:** `testdata/test_data.sql`, `testdata/load_test_data.sh`, `testdata/dump_test_data.sh`, `testdata/README.md` (all new). No app code changes.

### 2026-07-05 — "No division" patch awards (empty-string, not nullable)

**Type:** Decision
**What happened:** Needed to let a patch award have no division so it can be retained when a player is removed from a team lineup (the Division dropdown is otherwise limited to the player's team divisions, and a team-less player would have no selectable division and couldn't be saved).
**Resolution / decision:** Represented "no division" as an **empty `division` string** rather than making `PatchAwardEvent.division` nullable — this avoids a Room schema bump/migration (the column stays `TEXT NOT NULL`), and "" reads naturally as "no division" everywhere. To disambiguate "not chosen yet" from "explicitly no division" in the edit screen (both would otherwise be ""), the screen's `division` UI state was widened to `String?`: `null` = no choice made, `""` = No division, else a code. `canSave` now requires `division != null` (a deliberate choice was made) instead of a 3-digit value, so a multi-team player still must pick something but "No division" is a valid pick. The dropdown always lists "No division" regardless of the player's teams. Display sites (`PatchListScreen` row, `SessionReviewScreen`, and the Division **filter** dropdown) special-case a blank division to show "No division". Rejected the nullable-column alternative purely to skip the migration for a pre-release UI affordance; if award division ever needs to distinguish "unknown" from "none" at the data layer, revisit.
**Related metadata:** `PatchEditScreen.kt` (`DivisionDropdown`, `division: String?`), `PatchListScreen.kt` (row + filter option label), `SessionReviewScreen.kt`. No `AppDatabase` version change. Verified on device (create → save blank division → renders "No division" → deleted to restore data).

### 2026-07-05 — "Repeat" indicator for duplicate patch awards per session+division

**Type:** Decision
**What happened:** A patch line should be flagged when it isn't the first time a player earned that patch type within the same session and division — the same patch earned in a *different* division counts as a separate first award, and additional lines of the same type (whether in the same award event or a later one) get flagged.
**Resolution / decision:** Computed the flag **client-side in the UI, not stored** — there's no schema change and nothing to persist, since "is this a repeat" is purely a function of the existing award lines. Key is `(playerId, patchTypeId, sessionId, division)` (division deliberately in the key, so cross-division duplicates are each a first award); within each key the lines are sorted by `(dateEarned, eventId, lineId)` and every line after the earliest is flagged. Crucially the grouping runs across **all** award lines app-wide (from the `patchAwards` flow), not within a single `PatchEventGroup`, so a repeat spanning two separate award entries is caught — and even a second identical line within one event is flagged (the earliest single line is the sole unflagged "first"). Rendered as a new gold-accent `RepeatBadge` (in `Common.kt`, styled like `StatusBadge` but `LeagueGold`/`LeagueGoldContainerLight` so it reads distinct from the green/amber Awarded/Owed status) shown inline on the patch line. Also added to `SessionReviewScreen` for consistency, where the exported backup carries no line/event ids — there the key is `(playerNumber, division, patchName)` across the one session's awards and the flag is tracked by `(awardIndex, patchIndex)` position, ordered by `dateEarned`. Patch **name** is a safe stand-in for patchTypeId within a backup since names are unique per patch type.
**Related metadata:** `Common.kt` (`RepeatBadge`, new), `PatchListScreen.kt` (`repeatLineIds` compute + row render), `SessionReviewScreen.kt`. No data-layer/`AppDatabase` change. Verified on device: Leo Grant's 9-Ball-on-the-Break, div 692 — earliest (Jun 2) event unflagged, later (Jun 16) event's two identical lines both flagged Repeat; his 8-Ball (div 684) unflagged.

### 2026-07-05 — CSV bulk import for Players and Teams

**Type:** Decision
**What happened:** Added bulk CSV upload on the Players and Teams tabs (upload icon in the top bar → system file picker → summary dialog) so a league can onboard a full roster and team list without hand-entry.
**Resolution / decision:** DB-free parsing lives in `data/CsvImport.kt` (a small RFC-4180-style `parseCsv` handling quoted fields / escaped `""` / quoted newlines / CRLF / BOM, a `CsvHeader` that maps columns by normalized name so **column order and header spelling are flexible**, and an `ImportSummary` result). Validation + inserts live in `PatchRepository.importPlayersCsv/importTeamsCsv` (they need DAO access for dedup/lookup). Chose **skip-and-report** over all-or-nothing (per product decision): invalid rows are skipped with a per-row reason, valid rows still import — robust for messy real files. Team CSV shape is **fixed `player1`..`player8` columns** (captain = player1) referencing players by their 5-digit **playerNumber** (the human-facing unique id), rejected a single delimited "players" column as less spreadsheet-friendly. Rules mirror the in-app editors exactly: player number 5-digit+unique (checked against DB **and** earlier rows in the same file); team division 3-digit; **one team per division per player** — enforced during import by building a `division -> playerIds` occupancy map from existing rows *and updating it as each imported team is added*, so two teams in one import can't double-book a player (verified: Alex on Cue Crew row blocked him from Bank Shots in div 701). Unresolvable/conflicting team members are dropped with a **warning** but the team is still created (roster compacted so the first valid player becomes captain); a team whose (name, division) already exists is skipped so **re-importing the same file is idempotent**. No schema change — only added non-observed one-shot list queries (`PlayerDao.getAllList`, `TeamDao.getAllList/getAllMembers`). File picking reuses the Sessions screen's `ActivityResultContracts.OpenDocument()` pattern with a permissive MIME list (`CSV_MIME_TYPES`) since CSVs are labeled inconsistently across devices.
**Related metadata:** `data/CsvImport.kt` (new), `PatchRepository.kt` (+2 import methods), `PlayerDao.kt`/`TeamDao.kt` (+list queries), `PatchTrackerViewModel.kt` (+2), `ui/components/CsvImportResultDialog.kt` (new, `CSV_MIME_TYPES`), `PlayerListScreen.kt`/`TeamListScreen.kt` (upload action + launcher + dialog), `app/src/test/.../data/CsvImportTest.kt` (new, parser unit tests), `docs/csv-templates/` (starter files + README). Verified end-to-end on device from an empty app: players CSV → 4 added / 3 skipped (short number, missing name, in-file dup); teams CSV → 3 added / 1 skipped (bad division) / 2 warnings (division-conflict member, unknown player number); Cue Crew roster showed Alex captain + Jordan + Sam.

### 2026-07-05 — In-app Help sourced from the bundled FEATURES.md

**Type:** Decision
**What happened:** Added a Help (`?`) button to every tab's top bar that opens that screen's section of the feature guide in a full-screen dialog.
**Resolution / decision:** Made **FEATURES.md itself the single source of the help content** rather than hand-authoring a parallel copy of help strings in code (which would inevitably drift from the doc CLAUDE.md already requires be kept current). The repo-root `FEATURES.md` is copied into the app's assets at build time by a Gradle `Copy` task (`copyFeaturesDoc`, wired via `sourceSets["main"].assets.srcDir(<generated dir>)` + `preBuild dependsOn` — verified `assets/FEATURES.md` lands in the APK), so there's no committed duplicate and editing the doc updates the in-app help automatically. `ui/help/HelpContent.kt` loads the asset and splits it into sections keyed by H2 heading (`## Title`); each screen maps to its section (Sessions pulls both `Sessions` and `Data & backups`). Rejected pulling in a Markdown-rendering **library dependency** — the doc uses a small, known subset, so `ui/components/HelpDialog.kt` has a ~90-line renderer: block-level parse for `###` subheadings / `-` bullets (joining 2-space-indented wrapped continuation lines) / paragraphs (skipping `---` rules), and a recursive inline builder for `**bold**` / `*italic*` / `` `code` `` (recursive so `**`.zip`**`-style nesting renders). A reusable `HelpAction(title, sections)` composable drops one line into each screen's `BrandTopAppBar` actions. The only FEATURES.md table ("The five tabs" overview) isn't surfaced per-screen, so no table rendering was needed. Section content is parsed once and cached per process.
**Related metadata:** `app/build.gradle.kts` (copyFeaturesDoc task + generated assets srcDir), `ui/help/HelpContent.kt` (new), `ui/components/HelpDialog.kt` (new: `HelpAction`, `HelpDialog`, markdown renderer), and a `HelpAction(...)` added to the top bar of PatchListScreen / PlayerListScreen / TeamListScreen / PatchTypesScreen / SessionListScreen. Verified on device: Patches, Sessions (both sections concatenated), and Teams (incl. the CSV subsection) render headings/bullets/bold/monospace correctly and scroll.

### 2026-07-05 — Release signing + first distributable APK (v0.1.7)

**Type:** Decision
**What happened:** Produced the first installable (sideload) build to distribute to league reps, and published it as a GitHub Release asset.
**Resolution / decision:** Bumped `versionCode` 4→5 / `versionName` "0.1.4"→"0.1.7" so the app's reported version matches the feature guide (FEATURES.md had advanced to 0.1.7 while the app version sat at the 0.1.4 marker). Added a **release `signingConfig` driven by a gitignored `keystore.properties`** at the repo root (keystore lives in gitignored `keystore/patchtracker-release.jks`), following the standard Android pattern so signing secrets never enter git. The build.gradle.kts guards on `keystorePropertiesFile.exists()` — if the properties file is absent (a fresh clone without the secrets), the release build goes **unsigned** instead of failing configuration, so the project still builds for anyone; only the machine holding the keystore can produce a signed distributable. Generated a 2048-bit RSA key (alias `patchtracker`, 10000-day validity) with `keytool`. **The keystore + its password must be preserved and backed up** — Android requires every future update to be signed with the same key, or installed users must uninstall/reinstall. Built `assembleRelease` (minify off, so no ProGuard rules needed), verified with `apksigner verify` (V2 signature OK) and `aapt dump badging` (versionName 0.1.7, code 5). Did **not** test-install on the device: it currently runs the debug build (different signing key), so installing the release APK would force an uninstall and wipe the freshly-reloaded test dataset — signature/version were verified from the APK instead. Published via `gh release create v0.1.7` with the APK named `patch-tracker-v0.1.7.apk`.
**Related metadata:** `app/build.gradle.kts` (version bump + signingConfigs.release + keystore.properties loader), `.gitignore` (`/keystore.properties`, `/keystore/`). Keystore/properties are local-only and never committed. GitHub release: <https://github.com/atomictikijim/patch-tracker/releases/tag/v0.1.7>

### 2026-07-05 — Edge-to-edge modernization for Android 14+

**Type:** Decision / Platform quirk
**What happened:** Task was "optimize the app for Android OS 14 and up." Confirmed scope with the user: keep `minSdk 26` (no devices dropped — "optimize for 14+" = behave well on modern OSes, not raise the floor), focus on edge-to-edge + modern UI. `enableEdgeToEdge()` was already being called, but the app wasn't truly immersive: the outer NavHost `Scaffold` used the default `contentWindowInsets` (`systemBars`), so it reserved the top inset and the per-screen `TopAppBar`s sat *below* the status bar (status-bar area showed the plain window background).
**Resolution / decision:** Three changes.

1. **Immersive app bar** — set the outer NavHost `Scaffold`'s `contentWindowInsets = WindowInsets(0)` so the top inset flows through to each routed screen's own `Scaffold`/`TopAppBar`, letting the league-blue bar draw *behind* the status bar. Every routed screen has its own `Scaffold` (verified), so the outer one is purely a `NavigationBar` host. Added `.consumeWindowInsets(innerPadding)` on the `NavHost` so the bottom `NavigationBar` space (part of `innerPadding.bottom` on top-level screens) isn't re-applied as a bottom inset inside those screens' inner Scaffolds — the classic nested-Scaffold double-inset trap. Edit screens (no bottom bar) still get the bottom inset from their own Scaffold, so forms clear the gesture bar.
2. **Theme-inverted status-bar icon contrast** — the top app bar color flips by theme (`primary` = dark `LeagueBlue` in light theme, light `LeagueBlueLight` in dark theme), so the correct status-bar icon tint is the *opposite* of the usual `auto()` behavior: **light icons in light theme, dark icons in dark theme.** Set `statusBarStyle` explicitly in a `DisposableEffect(darkTheme)` inside `setContent` (re-applies on day/night switch): `SystemBarStyle.dark(TRANSPARENT)` in light theme (→ light icons), `SystemBarStyle.light(TRANSPARENT, TRANSPARENT)` in dark theme (→ dark icons). Left `navigationBarStyle` at the default `auto()` since the bottom sits over the surface-colored `NavigationBar` where normal contrast is correct.
3. **Predictive back gesture** — opted in with `android:enableOnBackInvokedCallback="true"` on `<application>` (Android 13+/14 system back animation; supported by Navigation-Compose 2.8.x and the `BackHandler` used in the Patches selection mode).

**Verified on device (physical, both themes):** dark mode — light-blue bar bleeds under the status bar with readable dark status icons; light mode — dark-blue bar with readable light status icons. Edit screen (Add Patch Award) app bar draws behind the status bar, content starts below it, form clears the gesture bar, back returns to the list cleanly. No FEATURES.md change — this is system-chrome presentation polish, not a documented user feature.
**Related metadata:** `MainActivity.kt` (theme-reactive `enableEdgeToEdge`), `ui/navigation/PatchTrackerNavHost.kt` (`contentWindowInsets = WindowInsets(0)` + `consumeWindowInsets`), `AndroidManifest.xml` (`enableOnBackInvokedCallback`).

---

## 2026-07-09 — "Choose from Device" option for patch-award photos

**Change:** Patch-award photos could previously only be captured with the camera (`ActivityResultContracts.TakePicture()`). Added a "Choose from Device" option so a league rep can attach a photo already in the gallery (e.g. one taken earlier, or received in a group chat).

**Decision — system Photo Picker, not a permission-gated gallery intent.** Used `ActivityResultContracts.PickVisualMedia()` (image-only) rather than `GetContent`/`OpenDocument` or a `READ_MEDIA_IMAGES`-gated `MediaStore` query. The Photo Picker needs **no runtime permission** (it runs out-of-process and returns only the single URI the user taps — see the "will only have access to the photos you select" banner), which keeps the manifest clean and is Google's recommended API on modern Android. activity-compose is already 1.9.3, so it's available with no new dependency.

**Decision — copy the picked bytes into app-private storage immediately.** The rest of the app stores photos as an *absolute file path* to a JPEG under `filesDir/patch_photos/` (see the 2026 photo plumbing in `PatchPhotos.kt`). A picker content-URI is transient (revoked when the process dies) and isn't a file path, so `copyUriToPatchPhotoFile()` opens the URI via `contentResolver` and copies it into a fresh `patch_photos/*.jpg` — reusing `createPatchPhotoFile()`. This keeps the DB column semantics identical to the camera path (an owned absolute path) with zero changes downstream (Coil, share/export, delete). Returns null on unreadable source (guarded with `runCatching`), leaving the existing photo untouched.

**Scope:** Patch awards only. The custom-patch-type dialog (`PatchTypeFormDialog`) still offers camera-only — the request was specific to patch awards, and that helper is a small, separate flow; the same `copyUriToPatchPhotoFile()` helper is ready to reuse there if wanted later.

**Verified on device:** picker launches from "Choose from Device", a selected photo copies in and renders as the form thumbnail, and the action row switches to Retake/Choose/Remove.

**Related metadata:** `ui/components/PatchPhotos.kt` (`copyUriToPatchPhotoFile`), `ui/patches/PatchEditScreen.kt` (gallery launcher + button).

---

## 2026-07-09 — Richer share-summary text (team + repeat; drop player number)

**Change:** The clipboard/share summary produced by `sharePatchAwards` (Patches list selection → Share) was `"{name} (#{number}) — {patches}"` per award. Reworked per request to: keep the player **name**, **drop the player number**, add the **team** the player is on for that award's division in parentheses, and mark any **repeat** patch. New per-line shape: `"{name} ({team}) — {patch}, {patch} (repeat)"`. Header "Patch awards! 🎉" unchanged.

**Where the data comes from:**

- **Team** — `sharePatchAwards` now takes the app's `List<TeamWithMembers>` (already collected in `PatchListScreen`). The team is `teams.firstOrNull { it.team.division == group.division && it.members.any { m -> m.id == group.playerId } }`. Relies on the existing one-team-per-player-per-division rule, so `firstOrNull` is unambiguous. Awards with "No division" (or a division the player has no team in) just show the bare name — no parens.
- **Repeat** — reused the list screen's existing `repeatLineIds: Set<Long>` (same set that drives the in-list gold "Repeat" badge — a line is a repeat if the player earned that patch type earlier in the same session+division). Passed into `sharePatchAwards` rather than recomputed, so the share text and the badge can never disagree. Patches are deduped by name (`distinctBy`) for display, matching the prior behavior; the retained line's repeat flag decides the "(repeat)" suffix.

**Verified on device (end-to-end):** selected two Div-682 awards (one flagged Repeat, one not), tapped Share, and read the copied clipboard text back via the keyboard clipboard strip + a `uiautomator dump` after pasting into a field. Output exactly: `Ariel Lopez (Storm Breakers) — 8-Ball Clean Sweep` / `Damian Aviles (ShotCallers) — 8-Ball Clean Sweep (repeat)` — number gone, team present, repeat only on the repeat line.

**Aside — the Patches list rendered empty despite 56 events in the DB.** Root cause: a large uncheckpointed WAL (~424 KB) that the running app couldn't fold in — logcat showed `avc: denied { ioctl } … patch_tracker.db … permissive=0` (SELinux blocking SQLite's WAL ioctl on this Samsung device). Reloading via `testdata/load_test_data.sh` (which checkpoints, `VACUUM`s, and pushes a single-file db, dropping the WAL) made all data show. Not an app bug — a device/test-data-handling artifact — but noted here since it wasted time and will recur when a big WAL is left behind by a prior debug session.

**Related metadata:** `ui/patches/SharePatchAwards.kt` (`sharePatchAwards`/`buildSummary` signatures + logic), `ui/patches/PatchListScreen.kt` (collects `teams`, passes `teams` + `repeatLineIds` to the share call).

---

## 2026-07-09 — Finalize-on-export carries owed patches forward, clears awarded

**Change:** Requested behavior: when a session is finalized, patches still owed should persist to the next session; only the already-awarded ones should be cleared. Finalization happens on **Export** (the existing export = finalize flow), so the carry-over is folded into export.

**Decisions (confirmed with the user):**

- **Trigger = on Export/finalize** (not the separate "Clear Patches for This Session" button, which is left unchanged as the nuke-everything cleanup). After the backup is written, the session's awarded lines are deleted, its owed lines move to the current session, then it's marked finalized.
- **Target = the current session; block if there isn't one.** Owed awards move into whatever session is marked current. Since owed patches move into the *current* session, you must export the *old* session after starting the next one. If the session being exported is itself the current session (nowhere to carry to), the Export button shows a "Start the next session first" dialog and does nothing — chosen over auto-creating a continuation session to keep session creation an explicit user act.

**What counts as "owed" vs "awarded":** owed = `isOutstanding` = `!awardedAtTime && fulfilledDate == null` (the same rule behind the Owed badge). Awarded (cleared) = the complement: handed over at the time, OR an owed patch since fulfilled.

**Mixed events:** a `PatchAwardEvent` can hold both awarded and owed lines. The cleanup is line-level: `deleteAwardedLinesForSession` drops the awarded lines, then `moveOwedEventsForSession` reassigns to the target session every event that still has ≥1 line (carrying the whole event — preserving its original `dateEarned`/division/photo — with only its owed lines), then `deleteEventsForSession` deletes the now-empty (all-awarded) events left behind. All three run in one `@Transaction` (`PatchAwardDao.finalizeCarryingOwed`). Repository (`finalizeSessionCarryingOwed`) then calls `sessionDao.markFinalized` after the award mutation; the backup was already written before any of this, so the exported `.zip` preserves the complete pre-clear record. No schema change — only new queries and row moves/deletes.

**Verified on device (end-to-end):** with "Lake & Osceola Summer 2026" current (32 owed + 27 awarded lines across 56 events): exporting it while current → blocked with the "Start the next session first" dialog. Started "Fall2026" (now current), exported the old session → old session finalized with 0 entries; Fall2026 gained exactly the 30 events / 32 owed lines (0 awarded), shown as editable Owed on their original Jul-7 dates, Repeat badge still correct. DB counts reconciled (26 all-awarded events deleted, 30 owed-bearing events moved, 27 awarded lines cleared). Restored baseline test data afterward via `load_test_data.sh`.

**Related metadata:** `data/PatchAwardDao.kt` (`deleteAwardedLinesForSession`, `moveOwedEventsForSession`, `finalizeCarryingOwed`), `data/PatchRepository.kt` (`finalizeSessionCarryingOwed`), `ui/PatchTrackerViewModel.kt` (+wrapper), `ui/sessions/SessionDetailScreen.kt` (carry-target guard, blocked-export dialog, export-callback carry-over, explanatory caption).

## 2026-07-10 — Carried-over owed patches excluded from repeat detection

**Change:** Owed patches carried into a session on export must not participate in that session's Repeat-badge logic — they should neither be flagged as repeats nor count as a prior award that flags a genuinely-new same-patch award earned in the new session. Requested alongside the guarantee that carried patches are dated before the target session's creation and land as Owed.

**Detection mechanism = the earned date.** Rather than add a "carried" flag column (no schema change wanted), a line is treated as carried-over when its `dateEarned` predates the session it now lives in — `PatchAwardLineDetails.isCarriedOver = dateEarned.isBefore(sessionCreatedDate)`. To make that reliable, `moveOwedEventsForSession` now caps the carried event's date: `dateEarned = MIN(dateEarned, targetCreatedEpochDay - 1)`. In the normal case the original (prior-session) date is already earlier, so MIN is a no-op and the true earned date is preserved; only a pathological owed event dated on/after the new session's creation gets pulled back to the day before. `finalizeCarryingOwed` takes the target session's `createdDate` (epoch day) — `PatchRepository.finalizeSessionCarryingOwed` looks the target session up to pass it. Carried lines are already Owed because only outstanding lines survive the awarded-line delete; the cap just guarantees the "dated before" half.

**Repeat logic (two places) filters carried lines out entirely before grouping:**

- `PatchListScreen` (live): `patchAwards.filterNot { it.isCarriedOver }` before the existing group-by-(player,patchType,session,division)/drop-earliest. Needed `s.createdDate AS sessionCreatedDate` added to both `getAllLineDetails`/`getLineDetailsForSession` projections (and the new field on `PatchAwardLineDetails`).
- `SessionReviewScreen` (exported backup): the backup has no line ids, so it excludes whole awards where `award.dateEarned.isBefore(backup.createdDate)` when building `repeatRefs`. `backup.createdDate` added to the `remember` key.

Excluding carried lines from the grouping (not just from the flagged set) is what makes the *first* genuinely-new award in the new session unflagged: the carried duplicates no longer occupy the "earliest = first award" slot.

**Verified against a copy of the real device DB** (not run destructively on device — it held live league data). Simulated `finalizeCarryingOwed(4 → new session 99, createdDate 20644)` in sqlite3: all 30 owed-bearing events moved with 32 owed lines / 0 awarded, an artificially forward-dated owed event (20650) capped to 20643, mixed event kept only its owed lines. Then mirrored the Kotlin repeat computation in SQL over session 99 with player 16 holding two carried pt-11/div-692 owed lines plus two genuinely-new same-patch awards: only the *second* new award flagged; the carried lines and the first new award unflagged. Exactly the intended behavior.

**Related metadata:** `data/PatchAwardLineDetails.kt` (`sessionCreatedDate`, `isCarriedOver`), `data/PatchAwardDao.kt` (`sessionCreatedDate` in both projections, date cap in `moveOwedEventsForSession`, `targetCreatedEpochDay` param on `finalizeCarryingOwed`), `data/PatchRepository.kt` (`finalizeSessionCarryingOwed` looks up target `createdDate`), `ui/patches/PatchListScreen.kt` (`filterNot { it.isCarriedOver }`), `ui/sessions/SessionReviewScreen.kt` (`dateEarned.isBefore(createdDate)` exclusion). No schema change (projection-only column, in-place row edits).

## 2026-07-18 — iOS port verification moves from "wait for a Mac" to Codemagic-only CI

**Type:** Decision

**What happened:** The iOS port (Phases 0–2, committed but never compiled — see `71f5b90`/`4c05f00`) was blocked on "verify on a Mac" per `PROGRESS.md`, but there is no Mac available for this project at all, only Codemagic. The user wants to use Codemagic (already wired up for Android CI/CD as of `8ea049d`/`f5739f1`) as the iOS build/test environment going forward, since it provides macOS instances without needing local hardware.

**Resolution / decision:**

- Added an `ios-ci` workflow to `codemagic.yaml`: macOS instance (`mac_mini_m2`), runs `xcodegen generate` → `xcodebuild build` → `xcodebuild test` against an iOS Simulator destination on every push/PR. **Deliberately unsigned** (`CODE_SIGNING_ALLOWED=NO`) — simulator builds need no code signing or Apple Developer account, so this workflow is unblocked despite no Apple account existing yet (confirmed with the user: none set up as of this date).
- Added a `PatchTrackerTests` unit-test target to `ios/project.yml` (wired into the `PatchTracker` scheme's test action) plus two real test files (`DateOnlyTests.swift`, `DefaultPatchTypesTests.swift`) covering existing Phase 0/1 logic — the walking-skeleton step doubles as actual test coverage rather than a throwaway trivial test, since real code already existed to test.
- Rewrote `IOS_PORT_PLAN.md`'s workflow assumptions: a new "Development workflow: Codemagic-only, no local Mac" section covers why the Android-style fast local compile loop doesn't apply (every check is a CI round-trip), why Apple Developer Program enrollment isn't a Phase 0 blocker (only simulator builds are needed until Phase 4's signed TestFlight workflow), and why XcodeGen (project.yml, not a hand-authored `.xcodeproj`) was already the right call for a no-Mac authoring environment.
- Signed/device builds (TestFlight, App Store) remain gated on Apple Developer Program enrollment, which does not exist yet — tracked as a Phase 0-parallel/Phase 4-blocking action item, not solved here.

**Related metadata:** `codemagic.yaml` (`ios-ci` workflow), `ios/project.yml` (`PatchTrackerTests` target + scheme wiring), `ios/PatchTrackerTests/*.swift`, `IOS_PORT_PLAN.md`, `ios/README.md`, `PROGRESS.md`.

**Follow-up (same day) — first `ios-ci` run and two setup quirks:**

- The Codemagic app for this repo had a stale webhook, so it was only ever running its auto-generated "default" workflow and had never actually parsed `codemagic.yaml` (not even for the existing Android workflows). Clicking **Update Webhooks** in the app's settings fixed detection; `debug-build`/`release-build`/`ios-ci` then appeared as selectable workflows.
- The first `ios-ci` run failed immediately (exit 70, before any Swift compiled) because the destination `platform=iOS Simulator,name=iPhone 15,OS=latest` doesn't exist on Codemagic's current macOS image — its simulator catalog starts at iPhone 16e/17-class devices, no iPhone 15. Fixed by switching the build step to the device-agnostic `-destination 'generic/platform=iOS Simulator'` (compiles without needing a concrete runtime — resilient to the device catalog changing again) and pinning the test step to `name=iPhone 17,OS=latest` (tests need one real simulator instance to run against).
- With that fixed, **the build step passed — all the previously-uncompiled Phase 0–2 Swift compiled clean on the first real attempt.** The test step then failed with `Could not find test host for PatchTrackerTests`, right after package resolution with no build output at all, across four increasingly-specific wrong guesses before finding the real cause:
  1. `CODE_SIGNING_ALLOWED=NO` on the test action — dropped it, identical error persisted.
  2. `xcodebuild test`'s combined build+test action being flaky about build ordering — split into `build-for-testing` + `test-without-building` with a shared `-derivedDataPath`; failed identically **even on `build-for-testing` itself**, before attempting to build anything, ruling out sequencing.
  3. The `scheme: testTargets:` shorthand not marking the app target `buildForTesting` — replaced with an explicit top-level `schemes:` block (`build.targets: { PatchTracker: [run, test, profile, analyze, archive], PatchTrackerTests: [test] }`). Identical error persisted again.
  4. The app target's `PRODUCT_NAME` was set to `Patch Tracker` (with a space, for the home-screen display name) — so the real built bundle is `Patch Tracker.app`, but XcodeGen's auto-computed `TEST_HOST` path assumes the bundle is named after the Xcode target identifier, `PatchTracker.app` (no space), which never exists. No scheme or command-sequencing fix could ever have worked — the path itself was wrong. Fix: `PRODUCT_NAME: PatchTracker` (no space); the display name is unaffected since `INFOPLIST_KEY_CFBundleDisplayName: Patch Tracker` already controls that separately.
  5. With all of the above fixed, the target dependency graph finally resolved correctly (`PatchTrackerTests` → `PatchTracker` → `ZIPFoundation`) and the build actually started — then failed with `Cannot code sign because the target does not have an Info.plist file`, because `PatchTrackerTests` (unlike the app target) never had `GENERATE_INFOPLIST_FILE: YES` set. Added it to the test target's settings.
- **`ios-ci` passed in full after that fix** — `PatchTrackerTests` (`DateOnlyTests`, `DefaultPatchTypesTests`) ran and passed against the Phase 0–2 code, with zero actual Swift changes needed anywhere in the process. Every failure in this whole trail was Codemagic/XcodeGen configuration, not app bugs.
- Also added a Codemagic `when: changeset:` filter to `debug-build` so pushes that only touch iOS files don't also trigger an Android APK build — scoped to `app/**`, the Gradle files, etc. Per Codemagic's docs, edits to `codemagic.yaml` itself are always included in the changeset regardless of this filter.
- Fixing the webhook also meant `debug-build` (Android) ran for real for the first time ever, and immediately hit its own dormant bug: `./gradlew: Permission denied` (exit 126). `gradlew` was tracked in git as mode `100644` (non-executable) rather than `100755` — it silently lost its executable bit at some point while being authored/committed on Windows (NTFS has no real unix permission bits, so a plain commit from this machine can't regress an already-correct mode, but it evidently was never correct here). Fixed with `git update-index --chmod=+x gradlew` (mode-only change, same blob). Since this had never run before, it's unrelated to the iOS work — just surfaced by the same webhook fix.

## 2026-07-18 — Default patch catalog: renamed "9-Ball on the Break", dropped Matches-Played milestones

**Type:** Decision

**What happened:** User request: rename "9-Ball on the Break" to "9-Ball on the Snap", and remove the 9 Matches-Played milestone patches (100 through 3000) from the seeded baseline catalog on both platforms.

**Decision (confirmed with the user):** seed-source-code change only, no data migration. The app's self-heal seeding (`OnConflictStrategy.IGNORE` by unique name, re-run every launch) only ever *adds* missing catalog entries — it never renames or deletes existing rows. So this change affects **fresh installs / anything not already in a device's local catalog** going forward; it does not rename or remove any already-seeded "9-Ball on the Break" or milestone rows (or any awards using them) on an existing device. User confirmed no real award data uses these yet, so this gap was accepted rather than building a migration.

**Changed:** `DefaultPatchTypes.SEEDS` (Android, `app/src/main/java/com/prolocity/patchtracker/data/DefaultPatchTypes.kt`) and `DefaultPatchTypes.seeds` (iOS, `ios/PatchTracker/Data/DefaultPatchTypes.swift`) — both edited in lockstep to stay mirrored. Catalog drops from 32 to 23 seeds. iOS `DefaultPatchTypesTests.testSeedCountMatchesAndroidCatalog` updated to assert 23. The now-unreferenced `milestone` icon spec in `PatchIcons.kt`/`PatchIcon.swift` was left in place (harmless, not cleaned up — out of scope for this change).

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/data/DefaultPatchTypes.kt`, `ios/PatchTracker/Data/DefaultPatchTypes.swift`, `ios/PatchTrackerTests/DefaultPatchTypesTests.swift`, `FEATURES.md` (date bumped only — the Patch Types section already describes the catalog generically, no specific patch names to update).

## 2026-07-18 — iOS Phase 3 (editing flows) written and verified green

**Type:** Decision / scope note

**What happened:** Implemented Phase 3 of the iOS port per `IOS_PORT_PLAN.md`: `PlayerDetailView`/`PlayerEditView`, `TeamDetailView`/`TeamEditView`, `PatchEditView`, a new `NewPatchTypeView`, and a new shared `PlayerLookupField` component, replacing the `ContentUnavailableView` stubs from Phase 2. Ported closely from the equivalent Android screens (`PlayerEditScreen.kt`, `TeamEditScreen.kt`, `PatchEditScreen.kt`, `PatchTypeFormDialog.kt`), adapted to SwiftUI/SwiftData idioms.

**Decisions:**

- **Photo capture/picker deliberately out of scope**, matching `IOS_PORT_PLAN.md`'s Phase 3/4 split — `PatchEditView` has no photo section at all yet, and `NewPatchTypeView` creates patch types with no `iconKey`/`imagePath` (falls back to the generic icon). Both get real photo UI in Phase 4 once `UIImagePickerController`/`PhotosPicker` wrapping exists.
- **Custom patch type creation reuses an existing same-named type instead of erroring**, mirroring `PatchRepository.addPatchType`'s `findByName` check — `PatchType.name` is `@Attribute(.unique)`, so this avoids a save-time unique-constraint failure on an accidental duplicate name.
- **View/edit split instead of Android's single-screen toggle:** Android's `PlayerEditScreen`/`TeamEditScreen` combine view+edit+delete in one composable with an `isEditing` toggle; the iOS Phase 2 stubs had already committed to a different, more native-iOS shape (separate `*DetailView` for the read-only view + Delete, `*EditView` presented as a `.sheet` for add/edit) — Phase 3 followed that existing split rather than replicating Android's single-screen approach.
- **`PlayerLookupField` (type-ahead player search) is a new hand-built SwiftUI component**, not a system control — SwiftUI has no `ExposedDropdownMenuBox` equivalent for a large searchable list. Built as a bordered `TextField` with an inline suggestions list appearing below it (not a true floating overlay), reusing the existing `FilterMenu`'s bordered-field visual style. Used by both `TeamEditView` (8-slot roster) and `PatchEditView` (player selection).
- **Session/division/patch-type pickers use native `Menu`**, not a custom dropdown — these are small, closed option sets (unlike the player list), so `Menu` gives native chrome for free and matches the existing `FilterMenu` precedent of preferring simple built-in SwiftUI controls over reimplementing Android's `ExposedDropdownMenuBox`.
- **Clear-and-reinsert on save** for both team rosters (`TeamMember` rows) and patch-award lines (`PatchAwardLine` rows), matching the Android `TeamDao.setMembers`/`PatchAwardDao.setLines` convention already documented in `CLAUDE.md` — the edit screen always deletes the existing child rows and reinserts the current in-memory set, rather than diffing incremental changes.
- **No new automated tests.** XCUITest isn't scaffolded in this project yet, and these are UI/interaction-heavy screens rather than pure logic, so there was nothing suitable to unit-test the way `DateOnlyTests`/`DefaultPatchTypesTests` cover the data layer.

**Verification status:** written and manually self-reviewed for likely Swift/SwiftUI compile pitfalls (tuple keypaths in `ForEach`, `@Bindable` vs plain `let`, `Binding` subscripting, memberwise-init interactions with `@Environment`/`@State`/`@Query`) since there is no local Mac to compile against, then pushed to `ios-ci`.

**The manual review caught most of it, but not everything** — the first `ios-ci` run found one real Swift bug: `PlayerLookupField.swift`'s `.onChange(of: query)` handler had `if let selected, new != display(selected) { selected = nil }`. The `if let selected` unwraps the `@Binding var selected: Player?` into a **local immutable `let selected: Player`** that shadows the binding for the rest of that scope — so the `selected = nil` inside the block was trying to reassign that shadowed `let`, not the binding, which xcodebuild correctly rejected: `cannot assign to value: 'selected' is a 'let' constant`. Fix: rename the unwrapped local (`if let currentSelection = selected, ...`) so the binding's name stays unshadowed and assignable. Checked every other `if let event`/`if let team`/`if let player`-style unwrap across the new files for the same pattern — none of the others reassign the shadowed name itself (they only mutate the unwrapped object's own properties, e.g. `team.name = ...`, which is fine even through a `let`).

**Outcome: `ios-ci` fully green (build + `PatchTrackerTests`) after that one fix** — a single round-trip for the entire Phase 3 batch (5 screens + 1 shared component), the largest single Swift change since the initial scaffold.

**Related metadata:** `ios/PatchTracker/UI/Players/PlayerDetailView.swift`, `ios/PatchTracker/UI/Players/PlayerEditView.swift`, `ios/PatchTracker/UI/Teams/TeamDetailView.swift`, `ios/PatchTracker/UI/Teams/TeamEditView.swift`, `ios/PatchTracker/UI/Patches/PatchEditView.swift`, `ios/PatchTracker/UI/PatchTypes/NewPatchTypeView.swift`, `ios/PatchTracker/UI/PatchTypes/PatchTypesView.swift`, `ios/PatchTracker/UI/Components/PlayerLookupField.swift`.

## 2026-07-18 — iOS Phase 4 (platform integrations) written, pending verification

**Type:** Decision / scope note

**What happened:** Implemented Phase 4 of the iOS port per `IOS_PORT_PLAN.md`: photo capture + library pick for patch awards and custom patch types, CSV import for players/teams, and a selection-mode share on the Patches list. Ported closely from the equivalent Android code (`PatchPhotos.kt`, `CsvImport.kt` + `PatchRepository.importPlayersCsv`/`importTeamsCsv`, `SharePatchAwards.kt`), adapted to SwiftUI/SwiftData/PhotosUI idioms. Interdependent list filters and repeat-award detection, also nominally Phase 4 scope per the plan, turned out to already be fully implemented as part of `PatchListView` back in Phase 2/3 — confirmed by reading the current file before starting, so no work was needed for either.

**Decisions:**

- **One shared `PhotoField` component for both photo-capture call sites**, parameterized by `allowsLibraryPick: Bool`. `PatchEditView` uses `allowsLibraryPick: true` (camera + `PhotosPicker`, matching Android's "Take Photo"/"Choose from Device" on patch awards); `NewPatchTypeView` uses `allowsLibraryPick: false` (camera-only, matching Android's custom-patch-type dialog, which never got a gallery option). Both write through the existing `PhotoStorage.save(_:)` (already built in an earlier phase, unused until now) rather than a new storage path.
- **Camera wrapped via `UIViewControllerRepresentable` around `UIImagePickerController`** (`CameraCaptureView`) — SwiftUI has no native camera-capture view. Presented with `.fullScreenCover`, not `.sheet`, matching the system camera's own chrome. Guards `UIImagePickerController.isSourceTypeAvailable(.camera)` and disables the Take Photo button when false (true on the Simulator, where `ios-ci` runs) rather than letting a user tap into a broken picker.
- **Library pick via `PhotosPicker` (PhotosUI), not a permission-gated picker** — mirrors Android's `ActivityResultContracts.PickVisualMedia` (the system Photo Picker, no storage permission needed); confirmed no `NSPhotoLibraryUsageDescription` is required in `project.yml` because `PhotosPicker` runs out-of-process like Android's picker.
- **CSV import has no repository layer to hang off of** (this app talks to `ModelContext` directly from views, per the established convention) — `CsvImporter.importPlayers`/`importTeams` in `CsvImport.swift` are static functions taking a `ModelContext` directly, fetching existing rows via `FetchDescriptor`, mirroring `PatchRepository.importPlayersCsv`/`importTeamsCsv` line-for-line including the exact skip/warning message strings (so a league rep sees identical feedback on either platform) and the same validation order (blank check → format check → duplicate check for players; blank → format → duplicate-team → per-slot warnings for teams).
- **CSV result surfaced as a sheet, not a true alert** (`CsvImportResultView`) — Android's `CsvImportResultDialog` is an `AlertDialog` with a scrolling column of skip/warning strings; SwiftUI's `.alert` can only show a single `Text` message, not an arbitrary scrollable view, so a small `NavigationStack`-in-a-sheet was used instead. Same content (added count, warnings section, skipped section, "Nothing to import" fallback), different chrome.
- **`.fileImporter` with `[.commaSeparatedText, .plainText]`**, not a broader Android-style MIME list — iOS `UTType`-based content types don't map 1:1 to Android's MIME array; these two cover real CSV exports (Numbers/Excel/Google Sheets) without accepting arbitrary binary files.
- **Share built on `UIActivityViewController` (`ShareSheet`), not SwiftUI's `ShareLink`** — `ShareLink` can't cleanly mix a text summary with a variable number of `UIImage` attachments the way this needs (Android's `ShareCompat.IntentBuilder` does exactly that). `UIPasteboard.general.string` is always set before presenting, mirroring Android's belt-and-suspenders clipboard copy (the original Android rationale: Facebook drops pre-filled captions on image shares).
- **Share always includes every line of a selected event**, not just the lines matching the currently-active Awarded/Owed filter chip — matches the Android behavior exactly (`sharePatchAwards` is called with the unfiltered `groups`, not the status-filtered `filtered` list), so narrowing the visible list to "Owed" and then sharing still shares the full award.
- **Selection mode**: long-press a row or tap a new toolbar checklist button; while active, the toolbar swaps the +/checklist buttons for Cancel/Share, tapping a row toggles a checkmark instead of opening the edit sheet, and swipe-to-delete is suppressed. Mirrors Android's `combinedClickable` long-press + checklist-icon entry point.
- **New `CsvImportTests`.** Covers the parser (quoted fields, embedded `""`, BOM, CRLF, blank-row dropping) and every player/team validation rule (missing columns, missing name, bad number/division length, duplicate-in-DB, duplicate-within-file, unknown player number warning, already-rostered-in-division warning, same-row duplicate silently ignored, `captain` alias for `player1`). Weighted this phase's test coverage more than Phase 3's UI-heavy screens, per the plan's guidance that pure-logic correctness (like CSV validation) is exactly what the no-Mac workflow should lean on automated tests for, rather than manual review.

**Verification status:** written and self-reviewed carefully (no local Mac to compile against). Existing UIKit-interop precedent in `PatchListView.swift` (`Image(uiImage:)` already compiling without an explicit `import UIKit`, confirmed green in Phase 2/3) suggests SwiftUI's iOS overlay re-exports UIKit symbols, but `import UIKit` was added explicitly to every new/touched file that uses `UIImagePickerController`/`UIActivityViewController`/`UIPasteboard` anyway, to not rely on that assumption for the parts that are new. The build itself compiled clean on the first `ios-ci` run; the app code (`PatchListView`, `PatchEditView`, `PhotoField`, `NewPatchTypeView`, `PlayerListView`, `TeamListView`) never needed a single fix. All the trouble was in `CsvImportTests`, across three rounds:

1. `testParseCsvStripsBOMAndToleratesCRLF` failed because `parseCsv`'s char-by-char scan treated an entire `"\r\n"` as a single element and never matched it against the separate `\r`/`\n` branches. Root cause: Swift's `Character` type (unlike Kotlin's `Char`, which is a UTF-16 code unit) collapses `"\r\n"` into **one grapheme cluster** — `Array(someCrlfString)` never contains a standalone `"\r"` or `"\n"` Character when they appear adjacent, so the `c == "\r"` swallow branch and the `c == "\n"` row-terminator branch were both silently skipped and the whole `"\r\n"` fell through to `field.append(c)`, leaving the literal control characters embedded in the field text. Fixed by normalizing line endings (`"\r\n"` and lone `"\r"` both replaced with `"\n"`) on the whole string *before* converting to a `Character` array.
2. With that fixed, the CsvImportTests suite deterministically completed only its 4 parser-only tests and then the whole process disappeared — `xcodebuild` reported "Restarting after unexpected exit, crash, or test timeout" and the step exited 65, with **no `Fatal error` text anywhere in the log**, right at the first test that called `makeContext()` (i.e. the first one to construct a `ModelContainer`). Since the XCTest bundle is hosted *inside* the already-launched `PatchTracker.app` process, whose `PatchTrackerApp.init()` had already created its own real, file-backed `ModelContainer` for this same seven-model schema — the first hypothesis was a configuration-name collision (an unnamed `ModelConfiguration(isStoredInMemoryOnly:)` defaults to the same `"default"` name the app's own container uses). Giving the test container an explicit distinct name (`ModelConfiguration("CsvImportTests", isStoredInMemoryOnly: true)`) did **not** fix it — the exact same failure (suite completes 4 tests, then vanishes) recurred identically on the next run, ruling that theory out. With no crash/error text ever printed and the failure being perfectly deterministic (not flaky — it happened on every one of three separate pushes, always at the identical boundary), the most likely remaining explanation is a genuine deadlock the moment a *second* `ModelContainer` is constructed for these `@Model` classes while the app's own container is already live in the same hosted process — something not confirmed with certainty, since nothing in the log ever named the actual failure.
3. Rather than keep spending Codemagic round-trips guessing at SwiftData/CoreData internals blind, decided (with the user) to stop constructing a `ModelContainer` in these tests at all. Refactored `CsvImporter.importPlayers`/`importTeams` to take a new `CsvImportStore` protocol (identity by business key — player number, team name+division — rather than `PersistentIdentifier`, since that's all the validation logic actually needs) instead of a `ModelContext` directly; `SwiftDataCsvImportStore` adapts that protocol to the real app data for production, and `context:`-based convenience overloads on `CsvImporter` mean `PlayerListView`/`TeamListView` needed zero changes. `CsvImportTests` now drives a small in-memory `FakeCsvImportStore` (plain arrays, no SwiftData/CoreData involved at all), which sidesteps the whole category of problem by construction rather than chasing the specific mechanism.

**Still open:** the plan's Phase 4 also calls for a signed `ios-testflight` Codemagic workflow (App Store Connect API key, `.ipa` build, TestFlight upload) — blocked on Apple Developer Program enrollment, which hasn't been started yet. Not gating Phase 5. Also worth a future look: if any *other* test ever needs a real `ModelContainer` while hosted inside the app process, the deadlock above will likely recur — the `CsvImportStore`-style protocol-seam pattern (test the logic against a plain fake, keep `ModelContext` only in a thin adapter) is probably the way to route around it again rather than a from-scratch investigation.

**Related metadata:** `ios/PatchTracker/Data/CsvImport.swift`, `ios/PatchTracker/UI/Components/CsvImportResultView.swift`, `ios/PatchTracker/UI/Components/CameraCaptureView.swift`, `ios/PatchTracker/UI/Components/PhotoField.swift`, `ios/PatchTracker/UI/Components/ShareSheet.swift`, `ios/PatchTracker/UI/Patches/PatchEditView.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`, `ios/PatchTracker/UI/PatchTypes/NewPatchTypeView.swift`, `ios/PatchTracker/UI/Players/PlayerListView.swift`, `ios/PatchTracker/UI/Teams/TeamListView.swift`, `ios/PatchTrackerTests/CsvImportTests.swift`.

## 2026-07-18 — iOS Phase 5 (sessions & backup) written, `ios-ci` green

**Type:** Decision / scope note

**What happened:** Implemented Phase 5 per `IOS_PORT_PLAN.md`: full session lifecycle management (`SessionDetailView` — rename, set current, clear awards, delete with the same guard rules as Android), `.zip` export via ZIPFoundation (`SessionBackup.swift`), the finalize-on-export owed-patch carry-forward, and a read-only backup review screen (`SessionReviewView`) reachable from `SessionListView`'s new "open backup" toolbar button. Ported closely from `SessionDetailScreen.kt`, `SessionBackup.kt`, `SessionReviewScreen.kt`, and `PatchAwardDao.finalizeCarryingOwed`/`moveOwedEventsForSession`.

**Decisions:**

- **Split the backup data into a wire-format struct (`SessionBackupData`, `Codable`, ISO date strings + bare photo filenames) and a display-ready struct (`ResolvedSessionBackup`, real `Date`s + resolved photo `URL`s)**, with a pure `SessionBackup.resolve(_:photosDir:)` mapping between them. Android's `SessionBackupData` does both jobs at once (its `resolvePhoto` closure is baked into `fromJson`); splitting them on iOS meant the JSON schema, the resolve step, and repeat-detection could all be unit-tested as plain value-type logic with zero disk/SwiftData access — see `SessionBackupTests.swift`.
- **The date-capping rule behind finalize-on-export carry-forward (`SessionFinalize.outcome`/`capDate`) is a separate pure function from the SwiftData mutation (`SessionFinalize.apply`)**, deliberately mirroring the `CsvImportStore` protocol-seam lesson from Phase 4 (see 2026-07-18 entry above): the *rule* (does this event carry or get dropped, and what date does it carry with) is exactly the kind of subtle, off-by-one-prone logic worth locking down with a test, but `apply` still has to touch live `Session`/`PatchAwardEvent`/`PatchAwardLine` objects directly through `ModelContext`, which stays untested per the established policy of not constructing a `ModelContainer` in tests.
- **Zip I/O goes through `FileManager.zipItem(at:to:shouldKeepParent:compressionMethod:)`/`unzipItem(at:to:)`** (ZIPFoundation's directory-level convenience API), not manual `Archive`/`ZipEntry` construction like the Android `ZipOutputStream`/`ZipInputStream` code — `makeZipData` writes `session.json` + a deduped `photos/` folder into a scratch temp directory then zips its *contents* (`shouldKeepParent: false`, so the archive has no wrapping folder, matching Android's flat layout) into an in-memory `Data` blob; `readZipData` reverses this into a fresh cache directory (`Caches/session_review/<uuid>/`), mirroring the Android app's cache-dir-and-don't-clean-up-immediately approach for reopened backups. Both functions take/return only `Data`/`SessionBackupData` — no live `Session` object touches ZIPFoundation directly, which is what keeps them unit-testable (see below).
- **Export via `.fileExporter(document:)` (a `ZipDocument: FileDocument` wrapper around the already-built zip `Data`), not a lower-level `UIDocumentPickerViewController`.** This is a real behavioral difference from Android: `ActivityResultContracts.CreateDocument`'s callback hands back the destination URI *after* the user picks a location, so Android builds the zip lazily inside that callback; SwiftUI's `.fileExporter(document:)` needs a ready `FileDocument` *before* presenting the picker, so `beginExport()` builds the backup+zip eagerly, then shows the picker. Functionally equivalent (the write to the chosen destination still only happens if the user doesn't cancel), just a different order forced by the platform API shape.
- **Finalize runs in the `.fileExporter` completion handler on `.success` only** — mirrors Android's "write the backup first, then finalize" ordering; a user-cancelled export (or a `.failure` result) leaves the session untouched and un-finalized, so a cancelled export can be retried.
- **Rename uses an inline `.alert` with a `TextField`**, matching the existing `SessionListView.startNewSession` alert idiom (Android's equivalent is a separate reusable `SessionFormDialog` composable) — not worth a shared component for two call sites in a SwiftUI codebase where `.alert` already reads as the natural, minimal-ceremony choice.
- **`PatchIcon` gained an `overrideImage: UIImage?` parameter** (default `nil`, so every existing call site is unaffected) so `SessionReviewView` can render a patch photo loaded from an arbitrary extracted-zip path. The existing `imagePath` parameter is always resolved through `PhotoStorage`, which assumes the app's own `Documents/patch_photos/` directory — wrong for a backup review, where photos live under a temp `Caches/session_review/...` path instead.
- **New `SessionBackupTests`.** Covers the JSON round trip, `resolve`'s pure URL/date mapping (including blank-filename → nil), repeat-detection (later-same-key flagged, different-division exempt, carried-over-before-createdDate excluded from both directions), the finalize decision function (delete vs. carry, date capped only when it would otherwise land on/after the target's creation), and — since `makeZipData`/`readZipData` only touch `SessionBackupData` + the filesystem, never a live SwiftData `Session` — a real end-to-end zip write/reopen round trip including a photo carried through `PhotoStorage`.

**Verification status:** written and self-reviewed carefully (no local Mac to compile against), following the same conservative-batching approach as Phases 3–4. Specific pitfalls checked by hand: `ForEach` over `.enumerated()` tuples (avoided entirely in favor of `ForEach(collection.indices, id: \.self)`, after Phase 3's `PlayerLookupField` shadowing bug made tuple/closure-destructuring footguns feel worth designing around rather than re-verifying by eye); `ZIPFoundation`'s destination-must-not-preexist requirement for both `zipItem`'s target zip file and (per its README example) `unzipItem`'s target directory — neither `makeZipData` nor `readZipData` pre-creates its destination path, letting ZIPFoundation create it. **`ios-ci` came back fully green (build + `SessionBackupTests`) on the first push — no fixes needed.** Unlike Phase 4 (where the app code was clean but `CsvImportTests` took three rounds to sort out the `ModelContainer` deadlock), Phase 5's batch — including the first real exercise of ZIPFoundation and `.fileExporter` in this codebase — compiled and passed on the very first attempt.

**Related metadata:** `ios/PatchTracker/Data/SessionBackup.swift`, `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`, `ios/PatchTracker/UI/Sessions/SessionReviewView.swift`, `ios/PatchTracker/UI/Sessions/SessionListView.swift`, `ios/PatchTracker/UI/Components/PatchIcon.swift`, `ios/PatchTrackerTests/SessionBackupTests.swift`.

## 2026-07-18 — iOS Phase 6 (help, polish, iPad adaptivity) written, `ios-ci` green

**Type:** Decision / scope note

**What happened:** Implemented the actionable parts of Phase 6 per `IOS_PORT_PLAN.md`: in-app Help sourced from the bundled `FEATURES.md`, adaptive light/dark brand colors, VoiceOver polish, and `NavigationSplitView` iPad adaptivity for the three list→detail flows. Device testing on both idioms via TestFlight stays blocked on Apple Developer Program enrollment (unchanged, tracked separately) — everything here is verified only by `ios-ci`'s build/test step, not by eyes-on-a-device, which the plan's own Phase 6 description already anticipated ("plus real-device time this app has never had").

**Decisions:**

- **`FEATURES.md` is bundled as a build-time XcodeGen resource entry (`path: ../FEATURES.md, buildPhase: resources`), not a checked-in duplicate under `ios/`.** Mirrors the *intent* of the Android `copyFeaturesDoc` Gradle task (bundle the single source-of-truth doc at build time so in-app help can never drift) even though the mechanism differs — XcodeGen can reference a source file outside the target's own directory tree directly, so there's no copy step needed at all; every `xcodegen generate` picks up the current repo-root file as-is.
- **`HelpContent.parseFeatureSections` ports the Android splitter line-for-line** (split on `"## "` H2 headings, drop the heading line, trim each body) but normalizes CRLF→LF first — the exact same class of bug fixed in Phase 4's CSV parser (`parseCsv`), since a repo file checked out on this Windows machine could carry CRLF line endings into the bundled resource and leave a trailing `"\r"` glued to the end of every split line.
- **Inline Markdown styling (`**bold**`/`*italic*`/`` `code` ``) uses `Text`'s native `AttributedString(markdown:)` initializer instead of porting Android's hand-rolled `appendInline` span builder.** The Android `HelpDialog` predates SwiftUI having this for free; block-level structure (`###` headings, `-` bullets with wrapped-continuation-line joining, blank/`---`-separated paragraphs) still needed a hand-written line-based parser ported from Android, since `AttributedString(markdown:)`'s default (`.inlineOnlyPreservingWhitespace`) interpretation doesn't distinguish headings/lists as separate renderable blocks.
- **Made `HelpView.parseBlocks` and its `MdBlock` enum internal (not `private`) specifically so `HelpContentTests` could unit-test the block splitter directly** — the same reasoning as every other "is this pure logic worth locking down with a test" call made throughout this port (CsvImport, SessionBackup): parsing/joining/wrapped-continuation logic is exactly the kind of thing a subtle off-by-one wouldn't be visually obvious for, unlike a layout bug.
- **`LeagueColors` gained four adaptive (light/dark) tokens — `blue`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`** — via a new `Color.adaptive(light:dark:)` helper (wraps `UIColor { trait in ... }`, since `Color` has no light/dark initializer of its own). These specifically mirror the Android `MaterialTheme.colorScheme.primary`/`onPrimary`/`primaryContainer`/`onPrimaryContainer` roles, which really do swap between `LightColorScheme`/`DarkColorScheme` in `Theme.kt`. Confirmed by reading `Theme.kt`/`Color.kt`/`Common.kt` first that the *rest* of the palette (status badge green/amber, the gold Repeat badge, the patch-icon per-category colors) is intentionally **not** theme-adaptive on Android either — those are paired as raw constants directly, not through `MaterialTheme.colorScheme` — so only `DateBadge`, `InitialsAvatar`, and `TagPill`'s "prominent" variant needed to change, not the status/repeat/icon palette. Also added a dark appearance to the `AccentColor` asset catalog entry so the system accent tracks the same value.
- **No `BrandTopAppBar`-equivalent exists on iOS, and Phase 6 didn't invent one.** Android's app bar is a solid league-blue color-scheme-driven bar; the iOS port has used native `.navigationTitle`/toolbar chrome since Phase 2 with `.tint(LeagueColors.blue)` for accent color instead — a deliberate platform-idiom divergence already established, not a gap this phase needed to close.
- **VoiceOver: `.accessibilityElement(children: .combine)` only on the *static* portions of each row**, not whole rows indiscriminately — `PatchListView`'s per-line "Mark Fulfilled" button meant combining the entire event row would have swallowed that button into a non-interactive combined element (a real regression, not an improvement), so only the player/division/session header text got combined; the interactive patch-line rows were left alone. `SessionReviewView`'s award rows have no interactive children at all (it's read-only), so those were combined in full. `InitialsAvatar` and award/patch-award photo thumbnails got `.accessibilityHidden(true)` (decorative, redundant with the adjacent name text); `DateBadge` got `.accessibilityElement(children: .ignore)` + a single combined date label so VoiceOver reads one date instead of "JUL" then "18" as two stops.
- **`NavigationSplitView` iPad adaptivity required zero changes to `PlayerListView`/`TeamListView`/`SessionListView`/their detail screens.** The value-based navigation API (`NavigationLink(value:)` + `.navigationDestination(for:)`, already how every list screen was written since Phase 2/3) resolves correctly regardless of which container it's declared inside — a `NavigationStack` pushes on top; a `NavigationSplitView`'s sidebar column shows the destination in the detail column instead. So the only change is in `ContentView`: `@Environment(\.horizontalSizeClass)` picks between wrapping each of the three tabs in `NavigationSplitView { ListView() } detail: { ContentUnavailableView(...) }` (regular width) or the existing `NavigationStack { ListView() }` (compact width). Patches (edit is a sheet, no pushed detail) and Patch Types (no detail screen at all) stay `NavigationStack`-only on every idiom, since neither has a genuine list→detail flow to split.
- **New `HelpContentTests`.** Covers `parseFeatureSections` (H2 splitting, blank-line trimming, CRLF normalization) and `HelpView.parseBlocks` (heading/bullet/paragraph recognition, wrapped-bullet-continuation joining, `---` as a separator not content, empty input). Didn't test `inlineText`'s `AttributedString(markdown:)` call itself — it's a thin wrapper around a system API, not logic this port owns.

**Verification status:** written and self-reviewed carefully (no local Mac to compile against). The riskiest piece — whether `NavigationSplitView` adaptivity is correct — was scoped down specifically to minimize what can't be verified: rather than threading a `selection` binding through each list screen (a real, more invasive redesign that would also work, but touches more files and has more surface for a subtle bug `ios-ci` can't catch, since it only builds generically for `iOS Simulator` and only *runs tests* on an iPhone 17 simulator — no iPad target at all), the chosen design leaves every list/detail screen's code completely untouched and isolates the entire size-class decision to `ContentView`, which is small enough to review by inspection with real confidence. **`ios-ci` came back fully green (build + `HelpContentTests`) on the first push — no fixes needed**, matching Phase 5's clean run (Phase 3 needed one fix, Phase 4 needed three rounds on `CsvImportTests`). The genuine remaining unknown — does this actually *look* right, side-by-side, on a real iPad — is exactly what the plan's own Phase 6 description flags as needing real-device time this project doesn't have yet, and stays open until TestFlight/device access exists. This closes out every phase in `IOS_PORT_PLAN.md`.

**Related metadata:** `ios/PatchTracker/Data/HelpContent.swift`, `ios/PatchTracker/UI/Components/HelpView.swift`, `ios/PatchTracker/UI/Theme/Theme.swift`, `ios/PatchTracker/UI/Components/Badges.swift`, `ios/PatchTracker/Resources/Assets.xcassets/AccentColor.colorset/Contents.json`, `ios/PatchTracker/App/ContentView.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`, `ios/PatchTracker/UI/Players/PlayerListView.swift`, `ios/PatchTracker/UI/Teams/TeamListView.swift`, `ios/PatchTracker/UI/Sessions/SessionListView.swift`, `ios/PatchTracker/UI/Sessions/SessionReviewView.swift`, `ios/PatchTracker/UI/PatchTypes/PatchTypesView.swift`, `ios/project.yml`, `ios/PatchTrackerTests/HelpContentTests.swift`.

### 2026-07-19 — Third patch-line status: "Opted for Mini Mania raffle" (Android only)

**Type:** Decision

**What happened:** Added a third mutually-exclusive status to each patch line, alongside the existing Awarded/Owed pair, for a player who chooses to enter the Mini Mania raffle instead of taking the physical patch.

**Resolution / decision:** Rather than replacing `awardedAtTime: Boolean` + `fulfilledDate: LocalDate?` with a full status enum column (a bigger schema rework touching every migration and both platforms), added one more nullable-free boolean, `optedForRaffle`, kept it mutually exclusive with the other two fields at the UI layer (`PatchEditScreen`'s three `FilterChip`s reset each other), and centralized the three-way read logic in one pure function, `patchLineStatus(awardedAtTime, fulfilledDate, optedForRaffle): PatchLineStatus`, reused by `PatchAwardLine`, `PatchAwardLineDetails`, and `SessionBackupPatch` so the derivation only exists in one place despite three call sites. `StatusBadge` now takes a `PatchLineStatus` instead of a bare `awarded: Boolean`. A raffle-opted line is treated as **resolved, not outstanding** — `isOutstanding` is `status == OWED` only — so it does *not* carry forward on session finalize; `PatchAwardDao.deleteAwardedLinesForSession` now also deletes `optedForRaffle = 1` lines, same as awarded/fulfilled ones. Bumped `AppDatabase` to version 13 with a real `MIGRATION_12_13` (plain `ALTER TABLE ... ADD COLUMN ... DEFAULT 0`) rather than relying on `fallbackToDestructiveMigration()`, since the app now has real on-device league data (unlike the pre-release state `CLAUDE.md` describes) — verified end-to-end on the connected device: existing awards survived the migration with correct status, and a new raffle-opted line round-tripped through save/list/filter with the new purple "Raffle" badge. iOS was explicitly out of scope for this pass per the user's request ("let's do this in the android version first") — `ios/` has not been touched and is now behind the Android data model.

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardLine.kt`, `PatchAwardLineDetails.kt`, `PatchAwardDao.kt`, `AppDatabase.kt`, `Migrations.kt`, `SessionBackup.kt`, `ui/theme/Color.kt`, `ui/components/Common.kt`, `ui/patches/PatchEditScreen.kt`, `ui/patches/PatchListScreen.kt`, `ui/sessions/SessionReviewScreen.kt`.

### 2026-07-19 — Ported the raffle status to iOS

**Type:** Decision

**What happened:** Ported the same-day Android change (third patch-line status, "Opted for Mini Mania raffle") to the iOS SwiftUI/SwiftData port, closing the gap the earlier Android-only entry left open.

**Resolution / decision:** `PatchAwardLine` (`@Model`) gained `var optedForRaffle: Bool = false`; a new `PatchLineStatus` enum (`.awarded`/`.owed`/`.raffle`) and a pure free function `patchLineStatus(awardedAtTime:fulfilledDate:optedForRaffle:)` — both declared in `PatchAwardLine.swift` — are the single derivation shared by the live model (`status`/`isOutstanding`), the backup wire struct (`SessionBackupPatch`), and the display-ready resolved struct (`ResolvedBackupPatch`, whose old `isAwarded: Bool` was replaced with a real `status`). No `VersionedSchema`/migration plan exists in this project (`ModelContainer(for:)` has no schema versioning registered) — SwiftData's lightweight/automatic migration is expected to pick up the new stored property with its default value with no extra code, unlike Android's Room, which required a hand-written `Migration`. `PatchEditView`'s `PatchLineState` grew a computed `status` property with a custom getter/setter that keeps `awardedAtTime`/`optedForRaffle` mutually exclusive, bound directly to a 3-case segmented `Picker` (replacing the old 2-case `Bool`-tagged one) — this is the same UI idiom already used for the 2-way toggle, just extended, rather than introducing a new control type. `PatchListView`'s `StatusFilter` gained a fourth case; `StatusBadge` now takes a `PatchLineStatus` instead of a bare `Bool` and renders a third purple pill (`LeagueColors.purple80`/`purple40`, hex-matched to the Android `Purple80`/`Purple40` constants, declared as flat non-adaptive colors alongside green/amber per the existing status-palette convention). `SessionFinalize.apply`'s carry/delete split needed **no code change** — it already keys off `!$0.isOutstanding`, which now correctly buckets raffle-opted lines with awarded/fulfilled ones once `isOutstanding` was redefined. The one platform-specific wrinkle: `SessionBackupPatch`'s synthesized `Codable` would fail to decode a pre-existing `.zip` export that lacks the new `optedForRaffle` key at all (unlike Android's `org.json` `optBoolean` which tolerates a missing key natively) — added a custom `init(from decoder:)` (`decodeIfPresent(...) ?? false`) plus an explicit memberwise init with a defaulted parameter, so both old exports and existing test call sites keep working unchanged. New `SessionBackupTests` cases cover the `patchLineStatus` derivation directly, the missing-key decode, and `SessionBackup.resolve` propagating `optedForRaffle` into `.raffle` — no SwiftData/`ModelContainer` involved, consistent with why those tests stay pure per the 2026-07-18 entry. First `ios-ci` push failed on a real compile error in `ResolvedBackupPatch` (see the follow-up entry below); fixed and repushed, and `ios-ci` came back fully green.

**Related metadata:** `ios/PatchTracker/Data/Models/PatchAwardLine.swift`, `ios/PatchTracker/Data/SessionBackup.swift`, `ios/PatchTracker/UI/Components/Badges.swift`, `ios/PatchTracker/UI/Theme/Theme.swift`, `ios/PatchTracker/UI/Patches/PatchEditView.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`, `ios/PatchTracker/UI/Sessions/SessionReviewView.swift`, `ios/PatchTrackerTests/SessionBackupTests.swift`, `IOS_PORT_PLAN.md`.

### 2026-07-19 — Share summary tags raffle-opted patches alongside repeats

**Type:** Decision

**What happened:** Follow-up request: the clipboard/share summary produced when sharing patch awards should flag a patch the player opted into the Mini Mania raffle for, the same way it already flags a repeat.

**Resolution / decision:** Both platforms' share-summary builders already computed a per-patch `(repeat)` suffix from a boolean check; generalized each to build a small tag list (`repeat`, `raffle`) and join whichever apply into one parenthetical, e.g. `"8-Ball on the Break (repeat, raffle)"` — a patch can be both at once (earned again in the same session/division, and this time raffled instead of handed over), so the two tags are independent, not mutually exclusive alternatives. Android: `SharePatchAwards.kt`'s `buildSummary` now checks `line.status == PatchLineStatus.RAFFLE` alongside the existing `repeatLineIds` lookup. iOS: `PatchListView.swift`'s `buildShareSummary` mirrors it with `line.status == .raffle`. Verified on the Android device: created a raffle-opted award for a patch the player already had Awarded in the same session/division (to trigger both tags at once), shared it, and read the actual clipboard contents back by pasting into an in-app text field and dumping the UI hierarchy (`uiautomator dump`) — Android's clipboard is otherwise unreadable from the shell on API 29+ — confirming the exact string `"Angel Ponce (Fantastic 8) — 8-Ball on the Break (repeat, raffle)"`. iOS change compiler-verified via `ios-ci` (bundled into the same push as the raffle-status port above, green after the `ResolvedBackupPatch` fix).

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/ui/patches/SharePatchAwards.kt`, `ios/PatchTracker/UI/Patches/PatchListView.swift`, `FEATURES.md`.

### 2026-07-19 — `ios-ci` build-for-testing failure: one missed default parameter

**Type:** Bug

**What happened:** The push containing the iOS raffle-status port failed `ios-ci`'s "Run unit tests" step with a confusing top-level error — `xcodebuild test-without-building` reported `PatchTracker.app is missing its bundle executable` during install, which looked like a destination/simulator/environment problem. The actual cause, visible further up the same step's log, was a plain Swift compile error: `SessionBackupTests.swift:110: error: missing argument for parameter 'optedForRaffle' in call`, inside the pre-existing `award(...)` test helper that predates the raffle-status field. The "missing bundle executable" message was just downstream fallout of the *test target* failing to compile — the app target itself built fine, so nothing about `codemagic.yaml`'s destinations or Xcode/simulator versions was at fault.
**Resolution / decision:** `SessionBackupPatch` got a defaulted `optedForRaffle: Bool = false` parameter via a custom init (needed anyway for backward-compatible JSON decoding), but the parallel `ResolvedBackupPatch` struct only got a plain non-defaulted stored property with no custom init — so its *synthesized* memberwise init required the new argument, breaking the untouched test helper. Fixed by adding the same explicit init with a defaulted `optedForRaffle` parameter to `ResolvedBackupPatch`, matching `SessionBackupPatch`'s pattern. General lesson for this codebase: any new field added to a plain (non-Codable) struct that already has external constructors needs either a stored-property default or an explicit init with a default — a bare `let` addition silently tightens the synthesized memberwise init for every call site.

**Related metadata:** `ios/PatchTracker/Data/SessionBackup.swift` (`ResolvedBackupPatch`), commit `e95167e`.

### 2026-07-19 — Share summary silently dropped same-patch duplicates within one award (both platforms)

**Type:** Bug

**What happened:** User report: when a player is awarded the *same* patch twice within one award entry (two separate `PatchAwardLine`s, e.g. entered together in one form submission), the shared/clipboard summary text only showed the patch once, with no indication of the second — it didn't drop to a repeat tag or anything else, it just vanished. Root cause: both platforms' summary builders deduped lines by patch name before building the tag string (`Android: group.lines.distinctBy { it.patchName }`, `iOS: seenNames.contains(name)` guard), keeping only the *first* matching line and silently discarding every later one — including its own status/tags. Confirmed via the in-app Patches list that the underlying data and the gold "Repeat" badge were already correct (each line renders as its own row there); the bug was specific to the text-summary builder's dedup step.

**Resolution / decision:** Traced the exact interaction with the user first (a genuinely ambiguous report — "shows a 2x" could have meant several different screens) before touching code, since guessing wrong here would have meant reworking the wrong function. First pass: group lines by patch name (preserving first-seen order) instead of dropping duplicates, rendering a group of 2+ identical-name lines as one text entry with a `×N` suffix and tags taken from the group's first line only. The user then refined this: a duplicate-within-one-award and a genuine repeat are separate facts that can both be true, so the `(repeat)` tag needed its own count — how many of the `×N` lines are themselves a repeat (i.e. not the player's first-ever award of this patch this session) — landing on `"×3 (repeat ×2)"` for 3 of the same patch where the first is genuinely first-of-session, or `"×2 (repeat ×1)"` for 2. Implementation: for each patch-name group, `count` = group size, `repeatCount` = how many of those lines are in `repeatLineIds`/`repeatLineIDs`, `isRaffle` = whether any line in the group is raffle-status. Tag is `"repeat"` (no count) only for a lone non-duplicated line that's itself a repeat, or `"repeat ×repeatCount"` whenever `count > 1` and `repeatCount > 0` (structurally always true once `count > 1`, since among duplicates every line but the earliest is flagged); `"raffle"` stays unqualified either way. Android: `SharePatchAwards.kt`'s `buildSummary` groups via `group.lines.groupBy { it.patchName }` (Kotlin's `groupBy` preserves first-seen key order). iOS: `PatchListView.swift`'s `buildShareSummary` mirrors it with a manually-built ordered `[String: [PatchAwardLine]]` grouping (no `Dictionary(grouping:)`, since that doesn't preserve insertion order the way Kotlin's `groupBy` does). Verified end-to-end on the Android device twice: first with 2 duplicate lines (confirmed `"8-Ball on the Break ×2"` before the repeat-count refinement), then with 3 duplicate lines after the refinement (confirmed the in-app list showed the 2nd and 3rd lines gold-badged "Repeat"), shared, and read the clipboard text back via the same `uiautomator dump` paste-and-read trick used in the raffle-tag entry above — confirmed the exact string `"Angel Ponce (Fantastic 8) — 8-Ball on the Break ×3 (repeat ×2)"`. Reverted the test duplicate lines afterward so the live data was left unchanged. iOS change confirmed via a manually-triggered `ios-ci` run (green, no errors), then confirmed a second time by the user directly on their iPhone (sideloaded via the `native-ios-unsigned` unsigned IPA) — the `×N`/`(repeat ×K)` text renders correctly there too.

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/ui/patches/SharePatchAwards.kt`, `ios/PatchTracker/UI/Patches/PatchListView.swift`.

### 2026-07-19 — iOS: tapping "Take Photo" opened the photo library first, then the camera

**Type:** Bug

**What happened:** User report: on the iOS app's patch-award photo field, tapping *either* "Take Photo" or "Choose from Device" opened the photo library first; closing it then launched the camera. `CameraCaptureView` itself was already correctly hard-coded to `sourceType = .camera` — not a library/camera mixup at the `UIImagePickerController` level.

**Resolution / decision:** `PhotoField`'s `Take/Retake Photo` button, `PhotosPicker` ("Choose from Device"), and `Remove Photo` button were three unstyled interactive controls stacked in a `VStack` that forms a single row inside a SwiftUI `Form` `Section` (`PatchEditView`'s `Section("Photo") { PhotoField(...) }`). This is a known SwiftUI Form/List behavior: without an explicit button style, multiple controls sharing one row can all fire together off a single tap instead of each claiming its own tap target — matching the symptom exactly (whichever control you tap, the `PhotosPicker` presents first, and the queued `.fullScreenCover(isPresented: $showingCamera)` presents next once the first is dismissed). Fixed by adding `.buttonStyle(.borderless)` to all three controls in `PhotoField`, giving each its own discrete tap target. Also applies to `NewPatchTypeView`'s reuse of the same component (custom patch-type photo, camera-only) once it has 2+ controls (Retake + Remove). Confirmed via a manually-triggered `ios-ci` run (green, no errors), then confirmed fixed by the user on their physical iPhone via the `native-ios-unsigned` sideloaded build — tapping either "Take Photo" or "Choose from Device" now opens only the control that was tapped.

**Related metadata:** `ios/PatchTracker/UI/Components/PhotoField.swift`.

### 2026-07-19 — All Codemagic workflows switched to manual-trigger-only

**Type:** Decision

**What happened:** User requested every Codemagic workflow require a manual trigger from the dashboard/API rather than firing automatically on `push`/`pull_request`/`tag`.

**Resolution / decision:** Removed the `triggering:` block (and, on `debug-build`, its now-meaningless `when: changeset: includes: [...]` filter, since changeset filtering only matters for automatic triggers) from `debug-build`, `release-build`, and `ios-ci` in `codemagic.yaml`. `native-ios-unsigned` already had no `triggering:` block (it's been manual-only since it was added), so this brings all four workflows to the same manual-only model. In Codemagic, a workflow with no `triggering:` section simply never auto-fires — it only runs when started by hand — so this is a pure removal, no new syntax. Practical effect: pushing to `main` (or opening a PR, or pushing a tag) no longer costs any build minutes or triggers `ios-ci`/`debug-build`/`release-build` automatically; each must be started manually from the Codemagic dashboard when verification is actually wanted.

### 2026-07-22 — Patch award photo viewer/editor, dedicated storage folder, SD-card option (Android-only)

**Type:** Decision

**What happened:** Added the ability to view a patch award's photo full-size and crop/rotate it, plus an Android-only setting to store award photos on a removable SD card, and an export-time cleanup pass for orphaned photo files.

**Resolution / decision:**
- **Crop/rotate is hand-rolled in Compose**, not a third-party library — a deliberate choice to avoid a new dependency for "basic" editing. The crop overlay's screen-to-bitmap coordinate math replicates `ContentScale.Fit`'s own scale/center formula (`PhotoEditor.kt`'s `computeFitRect`) so the hand-drawn overlay lines up pixel-for-pixel with the real `Image` composable without needing `onGloballyPositioned` round-trips. Corner/body drag handlers use `rememberUpdatedState` with `pointerInput(Unit)` (never restarting) rather than keying `pointerInput` on the crop rect itself — keying on a value that changes *during* the gesture it's handling is a classic Compose pitfall that would otherwise restart (and visibly stutter) the drag on every frame.
- **EXIF orientation** is read via the framework's `android.media.ExifInterface` (not the androidx library) — no new Gradle dependency needed since only JPEG is involved and minSdk is 26. The editor pre-rotates the decoded bitmap to match what Coil already renders for the thumbnail/viewer (Coil already respects EXIF), so the crop/rotate preview doesn't visibly disagree with the photo the user just tapped.
- **Patch award photos got their own dedicated folder** (`patch_award_photos/`), split out from patch-type photos (now `patch_type_photos/`) which previously shared one flat `patch_photos/` folder. The old folder is kept (and still declared in `file_paths.xml`) so photos already referenced by existing DB rows keep resolving — no migration needed since paths are always absolute.
- **Orphaned award-photo cleanup runs at session export/finalize** (`SessionDetailScreen`'s `exportLauncher`, `cleanUpOrphanedAwardPhotos` in `PatchPhotos.kt`) rather than trying to patch every individual orphan-producing code path (cancelled captures, retakes, "Remove Photo", finalize's own event deletes — none of which have ever deleted a file). It's a full reconciliation scan: every file in the award-photos folder(s) not in the current `patch_award_events.photoPath` set gets deleted. Caught a real ordering bug while wiring this up: `PatchTrackerViewModel.finalizeSessionCarryingOwed`/`markSessionFinalized` are fire-and-forget (`viewModelScope.launch { }`, called directly from Compose UI, not awaited elsewhere in the app) — the cleanup needs the DB state *after* finalize's deletes, so the call site now does `.join()` on the returned `Job` before querying referenced paths, otherwise the cleanup could run before (or racing) the deletes it depends on.
- **SD-card storage** uses `Context.getExternalFilesDirs()` (an automatic app-private folder on the card) rather than a Storage Access Framework folder picker — no runtime permission needed on any Android version, and it keeps every existing `File`-based code path (Coil, the editor's `Bitmap` I/O, the cleanup scan) working unchanged against a different root. Discovered mid-implementation: `FileProvider`'s `<external-files-path>` only maps to the *primary* external volume, never a secondary one like an SD card — so `SharePatchAwards.kt`'s share-sheet flow would silently fail to grant a URI for an SD-card-stored photo. Fixed by copying such a photo into a `patch_photos_share_cache/` scratch folder under internal storage first (`preparePhotoForSharing`), cleared at the start of each share call.
- Settings lives behind a new gear icon on the Patches screen only (not all five tabs, unlike Help/About) via a new `SettingsAction()`/`SettingsDialog` following the existing `AboutAction`/`HelpAction` pattern; the one boolean preference uses plain `SharedPreferences` (`AppSettings.kt`) rather than pulling in Jetpack DataStore for a single flag.
- **Scope cuts, deliberate:** no pinch-zoom in the full-size viewer (full-screen `ContentScale.Fit` on black was judged enough for "view it full-size"); the pre-existing gap where Take/Retake/Choose/Remove Photo buttons aren't gated by `isLocked` was left as-is (new Edit-photo entry points *are* gated, but this PR didn't touch the older buttons); mirrored/flipped EXIF orientations aren't corrected (rare from real camera/gallery JPEGs). The session-export-triggered cleanup path was verified by code review and by exercising every other piece live on-device, but not by actually finalizing a session end-to-end — the only session on the test device was the real one in active use, and finalizing is explicitly irreversible, so that specific trigger is worth double-checking on the next real export.
- **Android-only.** Nothing under `ios/` was touched; `IOS_PORT_PLAN.md` notes this is an intentional platform divergence, not a parity gap to close.

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/ui/components/{PhotoViewerDialog,PhotoEditor,SettingsDialog,PatchPhotos}.kt`, `app/src/main/java/com/prolocity/patchtracker/AppSettings.kt`, `app/src/main/java/com/prolocity/patchtracker/ui/patches/{PatchEditScreen,PatchListScreen,SharePatchAwards}.kt`, `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt`.

### 2026-07-22 — Editable share-text preview before sending

**Type:** Decision

**What happened:** User request: after selecting patch awards to share, let the person sharing add to/edit the auto-generated summary text before it's actually copied to the clipboard and handed to the share sheet.

**Resolution / decision:** Split `SharePatchAwards.kt`'s single `sharePatchAwards(context, groups, teams, repeatLineIds)` (build text + share, all in one call) into two steps: `buildShareSummary(groups, teams, repeatLineIds)` (the existing text-building logic, widened from `private` to `internal` so `PatchListScreen` can call it) and `sharePatchAwards(context, groups, text)` (now takes the final text directly rather than building it — clipboard copy, photo attachment, and the share-sheet intent are unchanged). A new `ShareSummaryDialog` composable (plain `AlertDialog` + multi-line `OutlinedTextField`, prefilled with `buildShareSummary`'s output) sits between them: `PatchListScreen`'s Share icon now builds the summary and opens this dialog instead of sharing immediately; only tapping the dialog's own **Share** button calls `sharePatchAwards` with whatever the user left in the field. Verified end-to-end on the device: opened the dialog, inserted extra text mid-string, confirmed the share sheet opened with 1 image attached and the "Summary copied" toast fired — the edited text flows into both the clipboard and the intent by construction, since both read the same `finalText` parameter passed from the dialog's confirm callback.

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/ui/patches/{SharePatchAwards,PatchListScreen}.kt`.

**Related metadata:** `codemagic.yaml`.

### 2026-07-22 - Ported the editable share-text preview to iOS

**Type:** Decision

**What happened:** Ported the same-day Android editable-share-text feature to the iOS app, per user request ("port these updates to the iOS version"). The other same-day Android feature (photo viewer/editor + SD-card storage) was *not* ported, since `IOS_PORT_PLAN.md` already records it as an intentional Android-only divergence, not a parity gap.

**Resolution / decision:** iOS has no `AlertDialog`-with-a-text-field equivalent that fits a multi-line editable preview well - `Alert` can't host a `TextField` at all, and this project already has a precedent for that exact gap (`CsvImportResultView`'s doc comment: "the Android counterpart is an `AlertDialog`, but iOS alerts can't host a scrollable list... so this uses a small sheet instead"). Followed the same convention: new `ShareSummaryEditView` (`ui/Components/ShareSummaryEditView.swift`) is a `NavigationStack`-wrapped `TextEditor` presented as a `.sheet`, with Cancel (`.cancellationAction`) and Share (`.confirmationAction`) toolbar buttons, bound to a `@Binding<String>` so edits write straight back into the caller's state. `PatchListView`'s single `performShare()` (build summary → clipboard → share sheet, all at once) split into `prepareShare()` (builds `pendingShareText` via the existing `buildShareSummary`, stashes the selected events in `pendingShareEvents`, exits selection mode) and `performShare(_:text:)` (the actual clipboard write + `ShareSheet` presentation, now taking the finalized text as a parameter instead of building it). The new sheet is driven off `pendingShareEvents != nil` (mirrors the existing `pendingDelete`-driven alert `Binding` pattern already in this file) rather than adding a second `Identifiable` wrapper type. Not yet verified - no local Mac/Xcode exists for this project (Codemagic-only per `IOS_PORT_PLAN.md`), and `ios-ci` is manual-trigger-only as of 2026-07-19, so this needs to be started by hand from the Codemagic dashboard before it's confirmed to actually compile.

**Related metadata:** `ios/PatchTracker/UI/Patches/PatchListView.swift`, `ios/PatchTracker/UI/Components/ShareSummaryEditView.swift`.

### 2026-07-22 - Ported the photo viewer/editor and dedicated photo folders to iOS (SD-card setting excluded)

**Type:** Decision

**What happened:** User request: port the same-day Android photo-editing feature set (full-size viewer, crop/rotate editor, "Save to Photos" gallery export, dedicated award/type photo folders, export-time orphan cleanup) to iOS, explicitly **excluding** the SD-card storage setting — there's no removable-media concept on iOS's sandboxed filesystem, so it stays Android-only. `IOS_PORT_PLAN.md`'s divergence note (written earlier the same day) is corrected accordingly.

**Resolution / decision:**
- **`PhotoStorage.swift` split into award/type folders** (`patch_award_photos/`/`patch_type_photos/`), mirroring the Android split, via a new `PhotoKind` enum threaded through `url(for:kind:)`/`image(for:kind:)`/`save(_:kind:)` (all defaulting to `.award` to minimize call-site churn — only `PatchIcon.swift` and `NewPatchTypeView.swift`'s `PhotoField` needed an explicit `.type`). The pre-split flat `patch_photos/` folder is kept as a read-only fallback in `url(for:kind:)` so filenames saved before this change still resolve — same "keep the old folder, never migrate" approach as Android. `SessionBackup.makeZipData`'s photo-copy loop, which previously resolved one merged list of award+type filenames through a single un-kinded lookup, now resolves each list with its own `PhotoKind` (`awardFileNames`/`typeFileNames`, each via a local `copyIfNeeded(_:kind:)`) so it keeps working now that the two live in different folders.
- **No EXIF-reading step needed, unlike Android.** `UIImage(contentsOfFile:)` already incorporates the file's EXIF orientation into `.imageOrientation`, and `Image(uiImage:)` already renders it correctly (this is why the existing thumbnail/list-row code never needed orientation handling). The catch: `cgImage` (needed for pixel-space cropping) ignores `.imageOrientation` entirely, so cropping against raw pixel coordinates computed from the logical (already-rotated) `image.size` would be wrong whenever orientation isn't `.up`. Fixed with one `UIImage.normalizedOrientation()` extension (`PhotoEditor.swift`) that redraws the image into a fresh `UIGraphicsImageRenderer` context once at load time — after that, `image.size` and the backing pixel buffer are guaranteed to agree, so all later rotate/crop math can ignore orientation entirely. Simpler than Android's manual `ExifInterface.TAG_ORIENTATION` read, since iOS already parses EXIF for the `UIImage` API to begin with.
- **Crop overlay drag handling is simpler than Android's for a structural reason, not a design choice.** The Android editor needed `rememberUpdatedState` + `pointerInput(Unit)` specifically to avoid Compose's "keying pointerInput on a value that changes during its own gesture" pitfall. SwiftUI's `DragGesture` reports `translation` relative to the gesture's *start*, not frame-to-frame, so the natural pattern - capture a `dragStartRect` on the gesture's first `.onChanged` call, apply `translation` against that fixed base - has no equivalent restart bug to work around. `CropOverlay` (in `PhotoEditor.swift`) uses plain `@State private var dragStartRect: CGRect?`, reset to `nil` in `.onEnded`.
- **Crop-rect reset on rotate** uses `cropRect: CGRect?` (nil = "not yet touched, use the current fit rect") rather than Android's "key on bitmap identity" `remember(workingBitmap)` trick - `rotate(by:)` just sets `cropRect = nil`, and the view's `Binding` getter falls back to the freshly-computed `fitRect` for the new (possibly width/height-swapped) image automatically.
- **"Save to Photos" uses `PHPhotoLibrary`'s add-only scope** (`PHAssetChangeRequest.creationRequestForAsset(from:)`, gated by a new `NSPhotoLibraryAddUsageDescription` in `project.yml`) rather than the full read/write photo-library permission - `performChanges` triggers the system permission prompt itself on first use, so (unlike Android's API 26-28 manual runtime-permission dance) no explicit pre-check/request code is needed; a denial just surfaces as `success == false` in the completion handler, shown as the same "Couldn't save photo" toast used for an actual write failure.
- **Toast pattern**: reused the existing inline `.overlay(alignment: .bottom) { Text(...).background(.thinMaterial, in: Capsule()) }` pattern already used for `PatchListView`'s "Summary copied" toast, rather than extracting a shared component - this project has exactly one prior instance of this pattern and no established shared-component convention for it yet.
- **Thumbnail tap-to-view uses a styled `Button`, not a bare `.onTapGesture`.** `PhotoField` already has a documented bug in this exact file (see the 2026-07-19 entry above) where multiple unstyled interactive controls sharing one `Form` row can misfire each other's taps. Rather than risk the same class of bug with a raw gesture recognizer, the thumbnail's new `onViewPhoto` tap target is a `Button` with the same `.buttonStyle(.borderless)` already applied to the field's other controls, disabled when `onViewPhoto` is nil (the patch-type photo context, which has no viewer).
- **Wiring is award-only, matching Android exactly**: `PhotoField` gained an `onViewPhoto: (() -> Void)?` parameter (nil almost everywhere; only `PatchEditView` passes one), so the viewer/editor entry point exists only on a patch award's photo thumbnail - not the Patches list rows, and not a custom patch type's photo, mirroring the Android plan's explicit scope.
- **Orphan cleanup wiring needed no Android-style ordering fix.** `SessionDetailView.finalizeAfterExport()` calls `SessionFinalize.apply(...)` synchronously (a plain SwiftData mutation, not a fire-and-forget coroutine `Job` like the Android ViewModel), so `PhotoStorage.cleanUpOrphanedAwardPhotos` can just run immediately afterward with no `.join()`-equivalent needed - the ordering bug the Android port had to catch and fix mid-implementation structurally can't occur here.
- Not yet verified - no local Mac/Xcode exists for this project; needs `ios-ci` triggered by hand from the Codemagic dashboard (manual-trigger-only as of 2026-07-19), and, once buildable, live confirmation of the crop/rotate math and "Save to Photos" on-device via a signed build.

**Related metadata:** `ios/PatchTracker/Data/{PhotoStorage,SessionBackup}.swift`, `ios/PatchTracker/UI/Components/{PhotoField,PhotoViewerView,PhotoEditor,PatchIcon}.swift`, `ios/PatchTracker/UI/PatchTypes/NewPatchTypeView.swift`, `ios/PatchTracker/UI/Patches/PatchEditView.swift`, `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`, `ios/project.yml`.

### 2026-07-22 - Fixed: iOS-shared photos always posted to Facebook in landscape

**Type:** Bug

**What happened:** User report: shared a batch of patch award photos to Facebook from the iOS app (one taken in landscape, the rest in portrait) — every photo, portrait ones included, posted in landscape.

**Resolution / decision:** Root cause is that two different code paths for the same `UIImage` disagree on whether they honor `.imageOrientation`. A photo taken in portrait has a sensor-native (landscape) `cgImage` pixel buffer plus an orientation tag (e.g. `.right`) telling a renderer how much to rotate it for display. In-app rendering (`Image(uiImage:)`, `UIImageView`) always applies that tag, which is why the thumbnail/viewer/editor all looked correct and nothing seemed wrong until sharing. But `UIActivityViewController`'s hand-off to the Facebook share extension apparently reads raw JPEG bytes without reliably applying `.imageOrientation` first, so every photo came out in its sensor-native orientation regardless of how the phone was actually held. Fixed at the root: moved `UIImage.normalizedOrientation()` (previously local to `PhotoEditor.swift`, added the same day for the crop/rotate editor's own pixel-space math) into `PhotoStorage.swift`, and `PhotoStorage.save(_:kind:)` now calls it before encoding to JPEG - every future capture/edit is written to disk with orientation already baked into the pixel buffer (`.imageOrientation == .up`), so no downstream consumer's handling of the tag matters anymore. Also applied defensively at the exact failure point, `PatchListView.performShare`'s image-building line (`PhotoStorage.image(for:)?.normalizedOrientation()`), since photos already captured before this fix shipped are still sitting on the user's device with the old (un-normalized) bytes - this repairs those at share time without needing a re-capture. `normalizedOrientation()` is a cheap no-op for anything already `.up` (the common case going forward), so this costs nothing for newly-saved photos. Not applied to `PhotoStorage.image(for:)` universally (e.g. list-row thumbnails) to avoid a redraw on every render of a photo-heavy scrolling list - the bug is specifically in the share hand-off, not in-app display, so the fix is scoped to where photos are written and where they're shared. Not yet verified — no local Mac/Xcode; needs `ios-ci` plus, ideally, an actual Facebook share test on a signed build once one exists, since this exact failure mode (silent in-app, wrong only in a third-party extension's ingestion) can't be caught by a compile or unit test.

**Related metadata:** `ios/PatchTracker/Data/PhotoStorage.swift`, `ios/PatchTracker/UI/Components/PhotoEditor.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`.

### 2026-07-22 - Fixed: iOS photo editor crashed on a second rotation and saved the wrong crop region

**Type:** Bug

**What happened:** User report: in the iOS photo editor, tapping Rotate twice crashed the app, and saving a crop selection produced a completely different image than what was framed on screen - zoomed into one corner.

**Resolution / decision:** Both bugs traced to the same root cause: `UIGraphicsImageRenderer(size:)`, used in both `UIImage.normalizedOrientation()` (`PhotoStorage.swift`) and `rotatedImage()` (`PhotoEditor.swift`), defaults its `format.scale` to the main screen's scale (3x on most current iPhones) rather than 1. That silently makes the redrawn `cgImage`'s actual pixel buffer 3x wider and 3x taller (~9x the pixel area) than `image.size` reports - breaking the assumption, documented in `cropImage`'s own doc comment, that `image.size` and the backing pixel buffer agree 1:1. `mapToImageRect`/`cropImage` compute crop coordinates in terms of `image.size`, so once that buffer silently ballooned to 3x, the crop rect only ever covered a small corner of the real pixels - exactly the "zooms into a corner" symptom. The crash was the same defect compounding: each rotation re-renders the *entire* (already 3x-oversampled) image through another full-resolution `UIGraphicsImageRenderer` pass, so a device-camera photo (already several megapixels) became a ~9x-inflated buffer after the first rotation and a further blown-up multi-hundred-megapixel working set on the second, enough to trigger an out-of-memory crash on-device. Fixed by explicitly setting `format.scale = 1` on the `UIGraphicsImageRendererFormat` passed to both renderers, so the redrawn image's pixel buffer always matches its logical `size` exactly, matching what the crop math already assumed and keeping memory use flat across repeated rotations. Not yet verified - no local Mac/Xcode; needs a signed on-device build via `ios-ci` to confirm the crash is gone and a cropped save now matches the on-screen selection.

**Related metadata:** `ios/PatchTracker/Data/PhotoStorage.swift`, `ios/PatchTracker/UI/Components/PhotoEditor.swift`.

### 2026-07-22 - iOS versioning caught up to Android; unsigned IPA now named with version

**Type:** Decision

**What happened:** iOS's `ios/project.yml` had been stuck at `MARKETING_VERSION: "0.1.0"` / `CURRENT_PROJECT_VERSION: "1"` since the port was scaffolded, while Android's `versionName` moved on through several releases up to `"1.0"` (`versionCode` 8, tagged `v1.0` on 2026-07-19) with no corresponding iOS bump ever happening alongside it. Separately, the `native-ios-unsigned` Codemagic workflow zipped its build into a generically-named `unsigned_app.ipa`, giving no indication of which app or version a downloaded artifact actually was.

**Resolution / decision:** Confirmed with the user: versioning is shared across platforms, not tracked independently — one version number for "the app," bumped on both platforms together, covered by a single git tag rather than a separate iOS-only tag/version sequence (see the new "Versioning" bullet under CLAUDE.md's Working conventions). Caught iOS up now: `MARKETING_VERSION` → `"1.0"`, `CURRENT_PROJECT_VERSION` → `"8"` (matching Android's current `versionName`/`versionCode` exactly). Deliberately did **not** move or duplicate the existing `v1.0` git tag — it already points at an earlier commit (`4208ec1`) cut before this catch-up, and several unrelated commits (the photo-editing/share-preview iOS ports, the Facebook-orientation and rotate-crash fixes) landed after it. The next real version bump will be the first one both platforms share and get one tag for. Also updated `native-ios-unsigned`'s IPA-packaging step to read `CFBundleShortVersionString`/`CFBundleVersion` straight out of the just-built `PatchTracker.app/Info.plist` via `PlistBuddy` and name the zip `PatchTracker-<version>-b<build>.ipa` (e.g. `PatchTracker-1.0-b8.ipa`) instead of a fixed name — this stays correct automatically on every future build without needing another `codemagic.yaml` edit, since it reads the version that was actually baked into that specific build rather than hardcoding one. Not yet verified — needs `native-ios-unsigned` triggered by hand (manual-trigger-only) to confirm `PlistBuddy`'s path/key names resolve correctly against the actual built bundle and the artifact glob (`PatchTracker-*.ipa`) picks up the renamed file.

**Related metadata:** `ios/project.yml`, `codemagic.yaml`, `CLAUDE.md`.

### 2026-07-23 — Rewrote iOS photo editor's rotate/crop/normalize math on Core Image instead of Core Graphics

**Type:** Decision

**What happened:** User reported that after the 2026-07-22 rotate-crash/wrong-crop fix, rotate was still broken. Rather than debug a third round of hand-rolled `UIGraphicsImageRenderer`/`CGContext` pixel math (this file had already seen two rounds of bugs in that code — the Facebook-orientation fix and the rotate-crash/wrong-crop fix, both 2026-07-22), the user asked to replace the underlying rotate/crop/normalize operations with Apple's Core Image framework instead, keeping the existing hand-rolled SwiftUI drag-crop overlay UI as-is (Core Image has no interactive UI of its own — only the pixel transform math changes).

**Resolution / decision:** Replaced all three pixel operations with Core Image equivalents backed by one shared, reused `CIContext` (`sharedCIContext`, `PhotoStorage.swift`):

- `UIImage.normalizedOrientation()` now uses `CIImage.oriented(_:)` with a `CGImagePropertyOrientation` derived from `UIImage.Orientation` via a same-name case mapping (the two enums are parallel by design — matching by case name, not raw integer value, is the correct/unambiguous conversion; `PhotoStorage.swift`).
- `rotatedImage(_:byDegrees:)` (`PhotoEditor.swift`) now applies a hand-built `CGAffineTransform` for the quarter turn instead of `CGAffineTransform(rotationAngle:)`/`CGContext.rotate(by:)` — avoids two failure modes at once: (1) `UIGraphicsImageRenderer`'s default render scale matching the screen (not 1), which is what caused the 2026-07-22 crash/wrong-crop bug, and (2) sin/cos floating-point error on an exact 90°, which can produce a fuzzy/shifted edge after repeated rotations. The matrices were derived directly in Core Image's own coordinate space (bottom-left origin, y-up — the opposite convention from `CGContext`/`UIView` drawing) by reasoning through where a test image's edges land under a physical clockwise/counterclockwise turn, then solving for the exact integer-coefficient rotation matrix — deliberately not reusing the old code's rotation-direction assumption, since that was never independently verified either.
- `cropImage(_:to:)` (`PhotoEditor.swift`) now renders through `CIContext.createCGImage(_:from:)` instead of `CGImage.cropping(to:)`. Since the crop rect is computed in top-left-origin, image-pixel space (matching `image.size`) but Core Image addresses its extent bottom-left-origin/y-up, the render rect's y has to flip (`image.size.height - rect.maxY`) before being handed to Core Image — get this backwards and the crop lands vertically mirrored to the intended region.

Not yet verified — no local Mac/Xcode; needs a signed on-device build via `ios-ci` to confirm rotate direction, repeated-rotation stability, and that the crop still matches the on-screen selection. The Facebook-share crash reported in the same conversation is a separate, still-open bug (in `PatchListView.performShare`/`ShareSheet`, not the editor) — not addressed by this change.

**Related metadata:** `ios/PatchTracker/Data/PhotoStorage.swift`, `ios/PatchTracker/UI/Components/PhotoEditor.swift`.

**Update 2026-07-23:** Verified — `ios-ci` came back green and the user confirmed the crop/rotate editor on-device (rotate direction, repeated rotations, and saved-crop region all correct).

### 2026-07-23 — Fixed: iOS app crashed instantly on tapping the Facebook icon in the share sheet

**Type:** Bug

**What happened:** User report: from the Patches list's selection-mode share, opening the system share sheet and tapping the Facebook icon crashed the app immediately — before Facebook's own composer UI ever appeared.

**Resolution / decision:** Root cause: `UIActivityViewController` was handed a plain `String` (the share summary text) in the same `activityItems` array as the photo attachments. Facebook's share extension has a well-known bug where receiving a plain-text item alongside image items crashes it outright, and it does so at activity-item-resolution time — i.e. the instant the user taps the Facebook icon, before its own UI loads — which matches the reported symptom exactly. (This app already suspected something was off here: `performShare`'s existing "copy to clipboard first" step was added because "some share targets drop pre-filled text on image shares" — Facebook apparently doesn't just drop the text, it can crash on it.) Fixed with a new `ShareTextItemSource` (`UIActivityItemSource`, `ShareSheet.swift`) that supplies the text to every destination *except* any activity type whose identifier contains "facebook" (matched case-insensitively, since the modern Facebook app's share extension registers its own bundle-based `UIActivity.ActivityType` rather than the old deprecated `.postToFacebook` Social-framework constant) — Facebook gets only the photos, everyone else still gets the text. Also switched `PatchListView.performShare` from handing over decoded `UIImage` instances to file `URL`s (`shareableImageURL(for:)`) — passing an already-decoded bitmap to an out-of-process share extension is unnecessary memory pressure on a process with a much lower memory ceiling than the host app; a `URL` lets the extension read the file itself. Photos already normalized on disk (everything saved after the 2026-07-22 Facebook-orientation fix) are shared by their real file URL directly; a legacy pre-fix photo is still repaired via `normalizedOrientation()` but now written to a throwaway temp file instead of held as an in-memory bitmap. Not yet verified — needs `ios-ci` plus an actual on-device Facebook share test to confirm the crash is gone and Facebook still receives the photos correctly (without the caption, by design — the clipboard copy remains the intended paste-in-caption path for that destination).

**Related metadata:** `ios/PatchTracker/UI/Components/ShareSheet.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`.

### 2026-11-30 — Android league sync: the payload is built at export, the token is added at send

**Type:** Decision

**What happened:** The Google Sheets pilot (`web/apps-script/`) accepts one finalized session as JSON. The obvious Android client — read the session's lines when the rep taps Sync, build the body, POST it — cannot work: `PatchRepository.finalizeSessionCarryingOwed` *deletes* the session's awarded lines on export (it clears the resolved ones and carries the still-owed ones into the current session), so by the time anyone would tap Sync there is nothing left to read. The only complete copy of a finalized session at that point is the `.zip` the rep just saved.

**Resolution / decision:**

- **Build the body during export, persist it, send it later.** `SessionDetailScreen`'s export callback already has `lines` in memory for the backup, so it also builds the upload body and writes it to `filesDir/pending_sync/session_<id>.json` via `PendingSync`. The new **Sync now** button loads that file and sends it, deleting it only on success. Rejected alternative: upload inline during export — that turns a flaky network into a failure in the middle of an irreversible finalize, and leaves the rep no way to retry. Only the first finalize writes the file (`wasFinalized` guard), so re-exporting a locked session cannot overwrite a waiting upload with the handful of carried-over lines that remain.
- **The token is injected by `SyncClient`, not baked into the body.** `SyncPayload.build` deliberately emits no `token` field; `SyncClient.uploadBlocking` adds it just before sending. That keeps the on-disk pending file free of a secret while still satisfying the endpoint, which requires the token in the body because Apps Script's `doPost(e)` cannot read request headers at all.
- **Redirects are followed by hand.** `HttpURLConnection`'s `instanceFollowRedirects` does convert a 302'd POST into a GET, which is exactly what the second hop needs — but it does so invisibly, leaving no way to tell "the redirect served an empty body" from "the upload failed". `SyncClient` sets `instanceFollowRedirects = false` and walks 3xx responses itself (max 3 hops), so each hop is visible and a loop is a clear error instead of a mystery.
- **`Session.syncId` is a nullable `String?`, not `String = ""`.** The column is the upload's idempotency key (a retry must replace that device's rows, not append). `MIGRATION_13_14` therefore does `ALTER TABLE sessions ADD COLUMN syncId TEXT` with no `NOT NULL` and no `DEFAULT`, which is exactly the schema Room generates for a nullable field — a `NOT NULL DEFAULT ''` column Room didn't ask for is the classic "migration didn't properly handle" validation failure. The id is generated lazily on first sync rather than backfilled.
- **Unit tests use the real `org.json`.** Android's `org.json` is a stub in the JVM unit-test classloader (`Method put not mocked`), so `testImplementation("org.json:json:20240303")` puts a real implementation ahead of it. Without that the payload tests can only run on a device.

**Update 2026-11-30 (second pass): compiled and tested for real, and three things had to be fixed.** Installing Temurin JDK 17 plus SDK platform 35 / build-tools 35 into the workspace was enough to run the build: `:app:compileDebugKotlin`, `:app:assembleDebug` and `:app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.Sync*"` all pass (10/10).

- **`com.sun.net.httpserver` cannot be used from an Android unit test.** The test's loopback server did not compile at all — `Unresolved reference 'sun'` — because AGP compiles `src/test` against `android.jar`, which carries `java.*` but none of the JDK-only modules (`jdk.httpserver` included). Reading the code would never have caught this. Replaced with a small `ServerSocket` stub using only `java.net`/`java.io`, serving one request at a time and absolutizing a relative `Location` the way a real server may send it.
- **The manifest had no `INTERNET` permission.** `SyncClient` compiles and runs fine without it; the socket simply fails on the device (`EPERM`), which `SyncClient` would have reported as "Couldn't reach the league report" on every single attempt, with nothing in the build to hint at why. Added `<uses-permission android:name="android.permission.INTERNET" />`.
- **A payload test asserted the wrong thing.** `buildsTheShapeTheEndpointExpects` passed three different `eventId`s to a test that then asserted `awards.length() == 1` with three patches, so it failed while the payload was correct. Fixed the fixture to one event with three lines (the separate-awards case already has its own test).

Also confirmed mechanically that `MIGRATION_13_14` matches what Room expects: the generated `AppDatabase_Impl` declares `new TableInfo.Column("syncId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY)` — nullable, no default — which is exactly what `ALTER TABLE sessions ADD COLUMN syncId TEXT` produces.

Still unverified: the 13→14 migration against an existing v1.0 install on a device (the generated schema is confirmed, the upgrade itself is not), and one real export + **Sync now** against a deployed pilot.

**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/data/SyncClient.kt`, `SyncPayload.kt`, `PendingSync.kt`, `data/Session.kt`, `data/Migrations.kt` (`MIGRATION_13_14`), `ui/sessions/SessionDetailScreen.kt`, `ui/components/SettingsDialog.kt`, `app/src/test/java/com/prolocity/patchtracker/data/SyncClientTest.kt`, `SyncPayloadTest.kt`.

### 2026-11-30 — iOS league sync: one wire format, URLSession's own redirects, the body built at export

**Type:** Decision

**What happened:** The Android half of the league sync landed first (`web/apps-script/` pilot, `SyncPayload`/`SyncClient`/`PendingSync`). The iPhone/iPad app had the same gap — a finalized session had nowhere to go — but not the same constraints: there is no `HttpURLConnection`, no numeric row id on a SwiftData model, and no Settings hub to hang a report URL on.

**Resolution / decision:**

- **The wire format is duplicated deliberately, field for field.** `ios/PatchTracker/Data/SyncPayload.swift` emits the same body Android does — `schema` 1, `syncId`, `platform`, `appVersionName`/`appVersionCode`, `session{name,createdDate,exportedAt}`, `awards[]{playerNumber,division,dateEarned,patches[]{name,awardedAtTime,fulfilledDate,optedForRaffle}}` — because the pilot's `Code.gs` is the contract and one endpoint serves both platforms. `SyncPayloadTests.testBodyCarriesNothingButTheContract` asserts the *exact key set* at every level, so a future field added on one platform fails a test instead of silently uploading a shape the server ignores.
- **A nil fulfilment date is encoded as an explicit `null`.** Codable's synthesized encoder omits optionals, which the endpoint tolerates, but Android sends `null`; `SyncPatch` writes `encode(to:)` by hand so the two clients stay byte-comparable when diffing a failed upload.
- **Redirects are walked by hand on iOS too.** The first cut left the 302 to `URLSession`'s automatic following (RFC 9110: a 302'd POST becomes a bodyless GET, exactly the hop Apps Script needs). Running the suite under a real Swift toolchain killed that idea: under a stub `URLProtocol` the follow never happened, the 302's empty body was parsed as "not JSON", and the upload reported unreachable. Whether that is a corelibs-foundation gap or a stub artefact, an implicit hop is untestable and platform-dependent — so `SyncClient` now blocks URLSession's own following (`RedirectBlocker: URLSessionTaskDelegate`, returning nil) and walks up to 3 hops itself, the same shape as Android. If a platform follows the redirect anyway, the loop simply sees the 200 and parses it, so both behaviours converge on the right answer.
- **The token is inserted into the JSON at send time**, exactly as on Android, so the body waiting on disk holds no secret. It also means the pending file can be written before the rep has any network at all.
- **The body is built at export and keyed by `syncId`, not by a row id.** Finalizing deletes the session's awarded lines, so the weather between "export" and "sync" cannot be re-read later; the file is written in `.fileExporter`'s success callback *before* `finalizeAfterExport()` runs, and only on the first finalize (re-exporting a locked session would otherwise replace a waiting upload with the few carried-over lines left). Files live in Application Support, not Documents, so they are never offered to the Files app.
- **`Session.syncId` is an optional `String`.** The project has no versioned SwiftData migration plan (unlike Android's `MIGRATION_13_14`), so the column is added by lightweight migration — which requires it to be optional with a default. Same shape as Android's nullable column, and for the same reason.
- **Settings live on the Sessions tab.** iOS has no Settings hub, and the Android SD-card switch there is Android-only, so `SyncSettingsAction` (a gear in the Sessions toolbar, following the `AboutAction`/`HelpAction` convention) opens a small `Form` sheet that persists the URL and token in `UserDefaults`.
- **The test transport is a stub `URLProtocol`.** This project avoids `ModelContainer` in tests (see 2026-07-18), so the payload builder is pure (takes ISO strings/trimmed values) and the client is exercised through `URLSessionConfiguration.protocolClasses`. One gotcha worth remembering: inside a `URLProtocol`, `URLRequest.httpBody` is nil — the body has moved to `httpBodyStream` — which is why the token assertion reads the stream.

**Verified as far as this workspace allows, with a Swift 6.0.3 Linux toolchain.** The four Foundation-only files type-check cleanly against stub models, and all 10 cases in `ios/PatchTrackerTests/SyncTests.swift` run green, including the redirect follow and the loop guard. That found two real defects before Codemagic saw them: every `.unreachable("…")` call was missing its label (a case declared `case unreachable(message: String)` must be *constructed* with that label — a hard compile error on iOS, not a style nit), and the implicit-redirect problem above.

What that cannot cover: `SessionDetailView`, `SessionListView`, `SyncSettingsView` and `Session` import SwiftUI/SwiftData, which do not exist on Linux, so those were only syntax-parsed. `ios-ci` (xcodegen + simulator build + unit tests) is the first full type-check, then a real export → **Sync now** against a deployed pilot. iOS's App Transport Security also means a plain `http://` report URL fails on the device, the same way Android 9+ blocks cleartext.

**Related metadata:** `ios/PatchTracker/Data/SyncPayload.swift`, `SyncClient.swift`, `PendingSync.swift`, `SyncSettings.swift`, `Data/Models/Session.swift`, `UI/Sessions/SessionDetailView.swift`, `UI/Sessions/SessionListView.swift`, `UI/Components/SyncSettingsView.swift`, `ios/PatchTrackerTests/SyncTests.swift`.

### 2026-11-30 — Proving both phone clients against the real Code.gs

**Type:** Verification

**What happened:** Three layers existed and nothing joined them. `Code.test.js` proved the endpoint against a fixture written by hand inside `Code.gs`; `SyncPayloadTest` (Android) and `SyncPayloadTests` (iOS) proved each client's serialization against its own expectations; the contract between them lived only in prose and in `FIXTURE_JSON`. A renamed field on either phone would have passed every test that existed and failed *silently* in a real sheet — the endpoint ignores unknown extra fields and treats a missing one as blank, so the only loud failures are `unknown_token` and the `invalid_*` family.

**Resolution / decision:**

- **Check the shipping serializers' own output, never a hand-written fixture.** `fixtures/android-payload.json` is a dump from `SyncPayload.build` (a throwaway `:app:testDebugUnitTest` case, deleted after the dump); `fixtures/ios-payload.json` is a dump from `SyncPayload.makeBody` + `SyncPayload.awards(for:)` compiled straight from `ios/PatchTracker/Data/SyncPayload.swift` with swiftc against stub models. Only the two iOS version fields are supplied by hand, because a scratch build has no `Bundle.main` Info.plist; everything the server validates comes from shipping code.
- **One fake spreadsheet, not two.** The Apps Script sandbox (`FakeRange`/`FakeSheet`/`makeSandbox` and the helpers) moved out of `Code.test.js` into `harness.js`. The extraction was mechanical (marker-based split, not retyped) and the 30 existing endpoint tests re-ran green immediately afterwards.
- **21 contract checks** in `verify-clients.js`, all passing: payload keys are exactly the contract's at all three levels and carry no token/names/photos/prices; a payload without its token is refused; both are accepted (4 and 3 lines); the padded player number arrives trimmed; the no-division award keeps a blank division instead of inventing one; the raffle line is stored as raffle with its fulfilment date dropped; the fulfilled date survives; both platforms land on one normalized `sessionKey`; a re-send replaces rather than doubles; the Report totals 5 issued / $20.00 / 1 unpriced with the raffle line excluded; the same patch from two reps is flagged as a duplicate and never merged; voiding it by the `rowKey` the client actually produced drops the pair and the spend; and each rep gets a counts-only tab per division.
- **Two client differences the run made explicit, both harmless:** Android trims to `12345` before sending while iOS sends it already trimmed (the server normalizes either way), and iOS emits `"fulfilledDate": null` where Android also emits an explicit null — the endpoint would equally accept an omitted key, which is why the iOS encoder writes one deliberately.

**Not proven:** no real deployment. The 302/`ContentService` hop, the live `initSheet` token mint, and Google's own JSON/ScriptProperties behaviour are all stubbed here, so the first real export → **Sync now** against a published `/exec` is still the remaining proof. The fixtures are also only as current as their last dump — the README says to regenerate them, and `verify-clients.js`'s header records how.

**Related metadata:** `web/apps-script/harness.js`, `verify-clients.js`, `fixtures/android-payload.json`, `fixtures/ios-payload.json`, `Code.test.js`, `README.md`.

### 2026-11-30 — Testing the 13→14 migration without a v13 schema on disk

**Type:** Decision

**What happened:** `MIGRATION_13_14` (the nullable `syncId` upload idempotency key) had no automated test, so the only proof of it was a generated `AppDatabase_Impl` declaring a nullable, default-less `syncId` column — a match on paper, not a migration ever replayed. `MigrationTestHelper` needs an exported schema JSON for the *starting* version to build its pre-upgrade database, and this project had never exported schemas at all.

**Resolution / decision:**

- **Schema export is a build setting, not a checked-in artifact from somewhere else.** `AppDatabase` gained `exportSchema = true` and `app/build.gradle.kts` a top-level `kapt { arguments { arg("room.schemaLocation", "$projectDir/schemas") } }`, so `14.json` is compiler output committed for future migrations to replay against. `androidTestImplementation("androidx.room:room-testing:$roomVersion")` supplies the helper (same version as `room-runtime`, so validation uses the same rules the app opens with).
- **The schemas have to be *assets of the test APK*, not files on the build machine.** `MigrationTestHelper` reads `<AppDatabase canonical name>/<version>.json` from the instrumentation context's assets, so `sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")` is what makes `runMigrationsAndValidate` work at all — without it the test fails at runtime with a missing-asset error even though everything compiles. Verified by unzipping `app-debug-androidTest.apk` and seeing `assets/com.prolocity.patchtracker.data.AppDatabase/{13,14}.json`.
- **`13.json` is derived from `14.json` rather than hand-written or produced by reverting the entity.** Hand-typing a 400-line schema is a transcription exercise with a guaranteed typo; temporarily deleting `syncId` from `Session` and rebuilding would produce a genuine file but risks leaving the entity edited. A short script copies `14.json`, sets `version: 13`, drops the `syncId` field and its `createSql` column, and rewrites the identity hash — so the pre-migration schema is provably identical to v14 in every other respect (indices, foreign keys, column affinities), which is exactly what makes the migration the *only* variable in the test.
- **A placeholder identity hash in `13.json` is safe.** The hash in `setupQueries` only tells Room "this file is at version 13"; the version number is what triggers `onUpgrade`, and the migrated database is then validated against the *current* `@Database` hash and given that hash by Room itself. The placeholder is fixed (not random) so the file is stable in git.
- **Rows come from raw SQL against the v13 database, and the test seeds every state the UI distinguishes** — a current session, a finalized one, a built-in patch type with an icon and a custom one with a photo path, an awarded-at-time line, an owed-then-fulfilled line, a raffle line, and a non-captain roster slot — because "nothing is lost" is meaningless without something of each shape to lose.
- **The last assertion opens the migrated file through `Room.databaseBuilder` instead of the raw handle.** That is the check a user actually experiences: Room validates the schema and identity hash on open, and `SessionDao.getById`/`setSyncId` then prove the new column reads NULL on old rows and survives a write on one session without leaking to another.

**Not proven:** the test has never executed. This workspace has no device or emulator, so it is verified only as far as `:app:compileDebugAndroidTestKotlin` and `:app:assembleDebugAndroidTest`, plus the schema assets being present in the test APK. The first real run is `connectedAndroidTest` on Codemagic or a phone, alongside the still-pending 13→14 upgrade over a real v1.0 install.

**Related metadata:** `app/src/androidTest/java/com/prolocity/patchtracker/data/Migration13To14Test.kt`, `app/schemas/com.prolocity.patchtracker.data.AppDatabase/{13,14}.json`, `app/build.gradle.kts`, `data/AppDatabase.kt`.

### 2026-11-30 — Where the instrumented tests actually run

**Type:** Decision

**What happened:** `Migration13To14Test` existed, compiled, and shipped its schema JSONs inside the test APK, but had never executed — this workspace has no device or emulator, and `debug-build` only ran `:app:testDebugUnitTest`. Everything about the test that only exists at runtime (reading `13.json` from the instrumentation assets, `MigrationTestHelper` accepting a derived schema, `runMigrationsAndValidate` on the real SQLite build, the raw `PRAGMA` assertions) was unproven.

**Resolution / decision:**

- **A separate `android-instrumented-tests` workflow, not another step on `debug-build`.** Emulator boot plus `connectedAndroidTest` adds several minutes to whatever carries it, and `debug-build` is the fast changeset-filtered feedback loop; the instrumented run also needs a longer `max_build_duration` than the build workflows. It started manual-trigger-only like every other workflow (2026-07-19), but a test nobody starts never proves anything, so it now carries a push trigger of its own (see the later 2026-11-30 entry) — which is exactly why it is separate from `debug-build` rather than bolted onto it.
- **Linux only.** macOS build machines cannot run an Android emulator (Apple's Virtualization API has no nested virtualization), so the emulator step is deliberately not shared with the iOS workflows.
- **Launch the preinstalled AVD named `emulator`.** Codemagic's Linux images ship exactly one AVD called `emulator`; `emulator -list-avds` is echoed into the log so a renamed image shows up as a wrong name rather than a mystery timeout. The docs sample still says `cd $ANDROID_HOME/tools`, which is stale on current images, so the script resolves the binary via `command -v` with a `$ANDROID_SDK_ROOT/{emulator,tools}` PATH fallback.
- **Wait for `sys.boot_completed`, not just `adb wait-for-device`.** `adb wait-for-device` returns as soon as the device answers on the socket, minutes before Android is up; `connectedAndroidTest` at that point fails to install the APK. The wait is bounded (`timeout 300`) and dumps `emulator-boot.log` on expiry, so a boot failure is visible instead of hanging until Codemagic's own timeout.
- **`-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect`.** There is no display on these machines, and software rendering is the combination that boots reliably without a GPU.
- **Results are published, not just printed.** `test_report: app/build/outputs/androidTest-results/connected/**/*.xml` puts pass/fail in the build overview (the `**` covers AGP's extra `connected/debug/` level), and the HTML report plus `emulator.log` are artifacts, because a migration failure is diagnosed from the device log, not from Gradle's summary.

**Not proven:** the workflow has not been triggered — this VM has no Codemagic access and no emulator. First manual run is the proof, and the things most likely to need a nudge are the AVD name and the emulator boot timeout, which is why both are logged rather than assumed.

**Related metadata:** `codemagic.yaml` (`android-instrumented-tests`), `app/src/androidTest/java/com/prolocity/patchtracker/data/Migration13To14Test.kt`, `app/schemas/com.prolocity.patchtracker.data.AppDatabase/{13,14}.json`.

### 2026-11-30 — `android-instrumented-tests` gets a push trigger scoped to Android paths

**Type:** Decision

**What happened:** The workflow that actually runs `Migration13To14Test` was manual-trigger-only, like every Codemagic workflow here since 2026-07-19. That left the only automated proof of the 13→14 upgrade dependent on someone remembering to click it — in practice the test was still never executed. Triggering the emulator on *every* push is the opposite failure: docs, iOS and web commits would each pay for an emulator boot plus a Gradle instrumented run, which is the cost the separate workflow was created to avoid.

**Resolution / decision:**

- **`triggering: events: [push]` on `main` only**, so work on a short-lived branch doesn't fire emulator builds.
- **The scope comes from a workflow-level `when: changeset:`, not from the trigger.** Codemagic's `triggering` block has no path filter at all (only events, branch/tag patterns and `cancel_previous_builds`); `when.changeset` is the native mechanism, and at workflow level it skips the entire build instead of running it and skipping steps — so an out-of-scope push costs nothing here.
- **`includes` is an allow-list of what can actually break the Android build:** `app/` (main, androidTest and the exported schemas), `gradle/`, `gradle.properties`, `build.gradle.kts`, `settings.gradle.kts`, `gradlew`, `gradlew.bat`. Everything else — `ios/`, `web/`, `docs/`, the Markdown logs — is out of scope by omission, so no exclusion list has to be maintained.
- **`codemagic.yaml` is always watched by Codemagic**, so editing this workflow still runs it even though it isn't in `includes` (and the docs' `when.changeset` note is the reason that's safe to rely on).
- **`cancel_previous_builds: true`** so a burst of pushes leaves one emulator run instead of a queue of them.
- **A deliberately narrow reversal of the 2026-07-19 "all workflows manual" decision.** `debug-build`, `release-build`, `ios-ci` and `native-ios-unsigned` keep no `triggering` block. If manual-only is ever restored wholesale, this is the one workflow to reconcile.

**Two Codemagic behaviours to expect on the first run** (both documented, neither a bug): the first build after a changeset filter is added always runs regardless of contents, because it establishes the baseline later pushes are compared against; and push triggering needs the repository webhook to exist in the app's Codemagic settings (`Settings → Webhooks → Create webhook`) — the yaml only says what to do when a webhook arrives.

**Not proven:** this workspace cannot reach Codemagic, so the trigger has not been observed firing. What was checked is structural: the document validates against Codemagic's published JSON schema, and both step scripts pass `bash -n`.

**Related metadata:** `codemagic.yaml` (`android-instrumented-tests`), `PROGRESS.md`.

### 2026-12-03 — Patch prices are current, not historical

**Type:** Decision
**What happened:** W2 shipped an Android-only unit price per patch type (`PatchType.unitCostCents`, nullable integer cents, `MIGRATION_14_15`) and a session cost report from it. The league's pilot prices each line by the price effective on its own `dateEarned` (`WEB_REPORTING_PLAN.md`'s `Prices` tab), but the app has no per-line price history: a price change silently re-costs every past session on this phone.
**Resolution / decision:** Accepted for now rather than building a price-history table the phone would have to render. The two only disagree when a price changes mid-season, and the app's number is never uploaded — the server prices the report itself, so a stale phone price can't under-report spend to the league. `FEATURES.md` says so plainly, so a rep comparing the phone total to the owner's sheet is warned rather than confused.
**Related metadata:** `data/SessionReport.kt`, `data/PatchType.kt`, `FEATURES.md`, `MIGRATION_14_15`

### 2026-12-03 — Removing `fallbackToDestructiveMigration()` broke the existing migration test

**Type:** Bug
**What happened:** Dropping the fallback so an unmigrated gap fails loudly instead of wiping history was correct, but `Migration13To14Test` reopens its migrated file through the app's own `Room.databaseBuilder(...).addMigrations(MIGRATION_13_14)`. Once `AppDatabase` became version 15 that Room instance needed a 14→15 step too, so the test would have failed inside its own setup — the schema change broke a test it wasn't aimed at.
**Resolution / decision:** The 13→14 test now adds both `MIGRATION_13_14` and `MIGRATION_14_15`, with a comment saying why, and both migration tests were run on the emulator (2 tests, 0 failures). Worth remembering: with the fallback gone, *every* test or code path that opens a pre-current database through Room now has to list the migrations it needs.
**Related metadata:** `androidTest/.../Migration13To14Test.kt`, `data/Migrations.kt`, `data/AppDatabase.kt`

### 2026-12-03 — A seeded raffle line is never "issued", and a test caught it

**Type:** Bug
**What happened:** The first run of `Migration14To15Test` failed on its own fixture: the "unpriced issued" line was seeded with `fulfilledDate` *and* `optedForRaffle = 1`, and `patchLineStatus` gives raffle precedence over fulfilled, so the line counted as a raffle entry and never as issued — `expected:<1> but was:<0>`.
**Resolution / decision:** The fixture is now a plain owed-then-fulfilled, unpriced line, and the raffle case stays where it is already covered (the 13→14 test's data). The cost definitions were right; the seed was wrong.
**Related metadata:** `androidTest/.../Migration14To15Test.kt`, `data/PatchAwardLine.kt` (`patchLineStatus`)

### 2026-12-03 — The guide's version line drifted from the app's versionName

**Type:** Decision
**What happened:** `FEATURES.md`'s header read `Version 0.1.17` while `versionName`/`MARKETING_VERSION` still read `1.0`. Not a typo: the guide's rule is to bump its `Version` line with every functional change, and it did (0.1.10 → 0.1.17 across the changes after v0.1.9), while the app's version name only moves on a version bump — and the v1.0 milestone bump itself never touched the header. So the guide's 0.1.x number kept counting change-to-change while `versionName` jumped to `1.0` and then stopped, leaving the guide's line, not `versionName`, as the real release sequence (its 0.1.17 is the number tagged here).
**Resolution / decision:** The header version should be the app's version, so the app side was the stale one for a release cut as `v0.1.17`: `versionName` and iOS's `MARKETING_VERSION` are both `0.1.17` now (`versionCode` 10 / `CURRENT_PROJECT_VERSION` 10 unchanged), so the tag, the guide and the app agree. CLAUDE.md's `FEATURES.md` rule now says the `Version` number moves only with a version bump, and a guide edit without a release bumps only `last updated` — that is what keeps the two from drifting again. The `v1.0` milestone tag is left alone: it marks a historical stable milestone, not the head of the 0.1.x line.
**Related metadata:** `FEATURES.md`, `app/build.gradle.kts`, `ios/project.yml`, `CLAUDE.md`, `PROGRESS.md`

### 2026-12-03 — The iPhone shows session costs too, with no network and no export

**Type:** Decision
**What happened:** Pricing had been Android-only since W2: the iOS `PatchType` had no price column and `SessionDetailView` showed no totals, so one session could read $20.00 on the Android phone and nothing at all on the iPad. Porting the totals needed two things beyond the sum itself — a way to price the seeded APA patches (`NewPatchTypeView` was add-only, so the 33 shipped types could never get a price) and a way to exercise the arithmetic without Xcode.
**Resolution / decision:** `PatchType.unitCostCents` is a nullable `Int` (SwiftData's lightweight migration adds the column; mirrors Android's `MIGRATION_14_15`), entered on the same form that adds a type — the form is now add-or-edit, with a pencil on every row, so the seeded catalog can be priced. `Data/SessionReport.swift` repeats the Android definitions exactly (issued = awarded or since-fulfilled and not raffled; owed and raffled never costed; an unpriced issued line counted and named, never $0.00) and `SessionDetailView` shows them in a Cost section. The sum, `formatCents` and the price parser are Foundation-only, and `PatchLineStatus` moved out of the SwiftData model file into `Data/PatchLineStatus.swift` (same enum, same free function, no behaviour change) so that logic no longer drags SwiftData in. Not ported: the CSV report and the price inside a `.zip` — neither was asked for, and iOS's backup JSON has no price field — so the iPhone shows the totals but cannot export them, which `FEATURES.md` now says. **Verified, and how:** this machine's Swift 6.3.2 has no MSVC/Windows SDK headers and WSL has no Swift, so locally the new Swift/SwiftUI files could only be syntax-parsed (`swiftc -parse`). `ios-ci` is the first real type-check and run, and it came back **green** on the push that added its trigger — the simulator build and the `Run unit tests` step (including the 7 new `SessionReportTests` cases) both passed. Still unverified: the behaviour on a device or simulator — the totals, and entering a price on a seeded type.
**Related metadata:** `Data/SessionReport.swift`, `Data/PatchLineStatus.swift`, `Data/Models/PatchType.swift`, `UI/PatchTypes/NewPatchTypeView.swift`, `UI/PatchTypes/PatchTypesView.swift`, `UI/Sessions/SessionDetailView.swift`, `PatchTrackerTests/SessionReportTests.swift`, `FEATURES.md`

### 2026-12-03 — A seeded patch's name is its identity, so only its price and photo may change

**Type:** Bug
**What happened:** The new iOS edit form exposed the seeded APA types — and let a price edit rename them. Both seeders (`Seeder` on iOS, `AppDatabase.onOpen` on Android) re-insert any missing seed by unique name on every launch, so renaming "8 on the Break" to anything else would make the next launch quietly insert a second "8 on the Break" — the catalog self-healing turned into duplication. Android already had the same hole: its `PatchTypeFormDialog` had always let an edit change the name.
**Resolution / decision:** A seeded type's name is locked in the form on both platforms (`iconKey != null` on Android, `iconKey != nil` on iOS), with a line of supporting text saying why; the price and photo stay editable, which is the whole point of editing a built-in. iOS additionally refuses to write a seeded name in `save()`, so a future caller that enables the field still can't break the seeder. Custom types are untouched — their names are arbitrary and no seed shares them. **Verified that it compiles:** the Android side builds, and the iOS side builds and tests clean (`ios-ci` green on the same push). **Not verified on a device or simulator:** the fix's real test is adding a price to a seeded type on each platform and confirming the catalog still has one of each after a relaunch.
**Related metadata:** `UI/PatchTypes/NewPatchTypeView.swift`, `UI/PatchTypes/PatchTypesView.swift`, `ui/components/PatchTypeFormDialog.kt`, `ui/patchtypes/PatchTypesScreen.kt`, `Data/Seeder.swift`, `FEATURES.md`

### 2026-12-03 — Prices belong on the sheet, so the app's price data came back out

**Type:** Decision
**What happened:** W2 had just shipped on both platforms: a nullable `unitCostCents` on `PatchType`, a session cost total (issued = awarded or since-fulfilled, never raffled or still owed), a CSV cost report, and `report.csv` inside every `.zip`. The owner then said the price does not need to be in the app — the Google Sheet can hold it. That matches how the league actually bills: `WEB_REPORTING_PLAN.md`'s `Prices` tab prices each line by the date it was `dateEarned`, while the app kept a single current price per patch type, so editing a price silently re-costed every past session on the phone and the phone's total could never equal the sheet's.
**Resolution / decision:** Remove the price data rather than keep two sources of truth. Deleted on both platforms: the price property (`PatchType.unitCostCents` on Android and in the SwiftData model), `data/SessionReport.kt` and `ios/.../Data/SessionReport.swift`, the session Cost section, the price field and price subtitle in the patch-type list/form, the price in `session.json`/`SessionBackupPatch`, `report.csv` in the zip, and the standalone CSV export — plus `SessionReportTest`/`SessionReportTests`. Android's schema goes to 16 with `MIGRATION_15_16`, which drops the column by rebuilding `patch_types`: `ALTER TABLE ... DROP COLUMN` needs SQLite 3.35, minSdk 26 ships 3.19. The rebuild copies `id, name, iconKey, badgeText, imagePath` (ids matter — `patch_award_lines.patchTypeId` references them) and recreates the unique `index_patch_types_name`, which is what keeps the self-healing seeder from duplicating a built-in. `MIGRATION_14_15` stays in the chain so a device that skipped v15 still opens, and `Migration15To16Test` replays the drop against a real v15 file while `Migration14To15Test` now chains through to Room at v16. Two things were deliberately kept: the **seeded-name lock** (its reason is the launch-time seeder, not pricing — the iOS and Android seeders still re-insert by name, so renaming a built-in still duplicates it) and the sync result's "No price set yet for: …" note, which reports names the *sheet* cannot price, not anything the app stores. iOS is the exception: `PatchType.unitCostCents` stays **declared but unused** for one release. Apple's lightweight-migration list includes removing a property (the attribute is simply dropped, its values discarded), so deleting it should work — but that path cannot be exercised on this machine (no Xcode, and `ios-ci` only builds and unit-tests), and if it went wrong the store would refuse to open and the app would be unusable on every existing iPhone. Keeping the attribute means the schema is byte-for-byte unchanged, so an existing store opens with no migration at all. Remove it in a later release, once a build that declares it has opened each installation's store once.
**Verified, and how:** the Android side compiles clean (`:app:compileDebugKotlin`, plus both test source sets), the exported v16 schema was compared against `MIGRATION_15_16`'s rebuilt table (same columns, order and `index_patch_types_name`), `:app:testDebugUnitTest` passes, and `Migration15To16Test` + `Migration14To15Test` ran green on the physical tablet. The real-world path was then exercised on that tablet: the debug build was installed over a live v15 database and opened, and the file came back at version 16 with all 95 players, 35 teams, 33 patch types and 2 sessions intact, no `unitCostCents` column, no duplicate names, `integrity_check` ok — and the Patch Types list renders one-line rows with no price. **Operational warning:** running `:app:connectedDebugAndroidTest` on a device *uninstalls the app afterwards*, which deletes its data; that happened here, and the league data was recovered only because a `patch_tracker.db` pull had been kept (`/tmp/db5`) and was copied back with `adb exec-in run-as … sh -c 'cat > databases/patch_tracker.db'` (`adb push` to `/data/local/tmp` fails with `fchown()` on this tablet). Prefer an emulator, or pull the database first, before any instrumentation run on a device holding real data. **iOS:** `ios-ci` came back **green** on the push that kept the attribute (`cd38759`, Codemagic build `6b10ebba3513aaa9846db907`) — the simulator build and the `Run unit tests` step both passed, which is the first real type-check of the deleted `SessionReport.swift`, the trimmed `SessionDetailView`/`PatchTypesView`/`NewPatchTypeView` and the kept-but-unused `PatchType.unitCostCents`. The push before it (`3f9f449`) was cancelled by that one, per `cancel_previous_builds`.
**Related metadata:** `app/src/main/java/com/prolocity/patchtracker/data/Migrations.kt`, `data/PatchType.kt`, `data/SessionBackup.kt`, `app/src/androidTest/.../Migration15To16Test.kt`, `ios/PatchTracker/Data/Models/PatchType.swift`, `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`, `FEATURES.md`, `WEB_REPORTING_PLAN.md`

### 2026-12-03 — The phone has to say who it is, because the token's name is invisible on the device

**Type:** Decision
**What happened:** `Code.gs` already generated one tab per `(rep, division)` — tab name from the token's `Devices.reporterName`, division from each line. But nothing about that identity reached the phone: the owner had to rename every token by hand after `addRep('Rep One')`, a rep could not see which tab their patches would land on, and an award logged without a division fell into a division-less tab that reads like a mistake. The request was simply "the app needs a way to identify which Division Representative is reporting".
**Resolution / decision:** An optional `reporter: {name, division}` block in the upload body, filled from new **Your name on the report** / **Your division** settings and captured at export time (so a waiting upload carries the identity it was built with). `Code.gs` validates both, adopts a non-blank name onto that token's **own** `Devices` row — that is what renames the tab, with no owner round-trip — and uses the declared division for awards that have none; the response echoes `reporterName`. The token stays the only gate: a declared name can only relabel the authenticated rep's own row, so it cannot write into someone else's tab, and that is why this is safe to let a phone set. Blank name or absent block keeps the old behaviour exactly (the unchanged client fixtures in `web/apps-script/fixtures/` now serve as that compatibility case rather than being regenerated). Rejected: a separate spreadsheet per rep (Sheets permissions are per file, so a rep with access to their own sheet would see everything anyway — the existing tabs plus the documented warning are the honest version), and letting the phone post an arbitrary `reporterId` (that would break attribution, which is the whole point of one token per rep).
**Verified, and how:** `node web/apps-script/Code.test.js` 34/34 (name adoption, division fallback, rejection of a 41-char name and a 2-digit division with nothing written, and the no-block path) and `node web/apps-script/verify-clients.js` 23/23 (both shipping payload shapes still accepted, plus a declared block relabelling that rep's tab and echoing the name). `:app:compileDebugKotlin` and `:app:testDebugUnitTest` pass, including three new `SyncPayloadTest` cases (name+division, division only, block omitted). On the physical tablet: the two fields accepted `Dana`/`012`, wrote `sync_reporter_name`/`sync_reporter_division` into `shared_prefs`, survived force-stop + relaunch, and the finalized Lake & Osceola session screen shows "Reporting as Dana · 012". iOS is syntax-parsed only until `ios-ci` runs, and no live Google deployment exists to POST against.
**Related metadata:** `web/apps-script/Code.gs`, `Code.test.js`, `verify-clients.js`, `README.md`, `app/.../data/SyncPayload.kt`, `app/.../AppSettings.kt`, `ui/components/SettingsDialog.kt`, `ui/sessions/SessionDetailScreen.kt`, `ios/.../Data/SyncSettings.swift`, `Data/SyncPayload.swift`, `UI/Components/SyncSettingsView.swift`, `UI/Sessions/SessionDetailView.swift`, `FEATURES.md`

### 2026-12-03 — A rep's roster number is the identity; a typed name is only a label

**Type:** Decision
**What happened:** The rep identity added earlier that day was a free-text name plus a division. The owner then pointed out that division reps are also players, with a 5-digit player number that is unique league-wide — which is a far better key than a name two people can spell alike, and it is the same number the roster and every award line already use.
**Resolution / decision:** `reporter.playerNumber` joins the upload block (5 digits or blank, `invalid_player_number` with `field: "reporter.playerNumber"` otherwise) and is adopted onto that token's own `Devices` row in a new `playerNumber` column. The column is **appended** as column 7 so no existing index shifts, and `ensureDevicePlayerNumberColumn_()` writes just that header cell at upload time — a live sheet needs no `initSheet()` re-run and keeps every value. Labels now carry it: the per-rep tab is `Dana (#12345) · 012` and the Duplicates tab's *Reported by* shows the same, so two reps named "Dana" can never collapse into one tab, which was the point of the reporterId fallback. Both phones show the identical line ("Reporting as Dana (#12345) · 012") so the rep can see exactly what the sheet will call their tab. Everything stays optional: no number, no name, no block all behave as before.
**Verified, and how:** `Code.test.js` 37/37 (number stored on the rep's own row, tab labelled with it, a number-only rep keeping the token name, the on-demand column, and rejection of a 4-digit number with nothing written) and `verify-clients.js` 23/23 (the declared block now carries a number and expects `Dana R. (#12345) · 014`). Android: `:app:compileDebugKotlin`, `:app:testDebugUnitTest` (21 tests, 0 failures) and, on the tablet, typing `12345` into the new field wrote `sync_reporter_player_number` and the session screen read "Reporting as Dana (#12345) · 012". iOS is syntax-parsed only until `ios-ci` runs. Not verified: a live Google deployment (none exists), and the older-sheet path against a real spreadsheet — only against the sandbox.
**Related metadata:** `web/apps-script/Code.gs`, `Code.test.js`, `verify-clients.js`, `README.md`, `app/.../AppSettings.kt`, `ui/components/SettingsDialog.kt`, `data/SyncPayload.kt`, `ui/sessions/SessionDetailScreen.kt`, `ios/.../Data/SyncSettings.swift`, `Data/SyncPayload.swift`, `UI/Components/SyncSettingsView.swift`, `UI/Sessions/SessionDetailView.swift`, `FEATURES.md`, `WEB_REPORTING_PLAN.md`

### 2026-12-03 — The phones now mirror the server's trim-then-40 reporter-name rule

**Type:** Bug
**What happened:** `Code.gs` has always rejected a declared rep name longer than `REPORTER_NAME_MAX = 40` with `invalid_reporter_name`, which rejects the **whole upload** — every award line with it. Both phones pre-checked the player number (5 digits) and division (3 digits) on the session screen but not the name, so a rep who pasted or typed a long name saw a green sync button, sent the session, and got the whole thing refused with only the server's error code to show for it. The name is free text (unlike the two digit fields, which also filter input), so there is nothing to filter — it has to be a before-send check.
**Resolution / decision:** `SyncPayload.reporterNameProblem` mirrors the server's rule exactly rather than approximately: trim whitespace first, then reject anything longer than 40 (`REPORTER_NAME_MAX_LENGTH` on Android, `reporterNameMaxLength` on iOS). The server applies `controlFree_(reporter.name).trim()` before its length check, so checking the untrimmed length on a phone would flag names the server accepts; checking after trimming means the two can never disagree. Blank still passes (it means "fall back to the token's mint-time name"), exactly 40 passes, 40 plus surrounding spaces passes, 41 fails. The problem joins the existing `playerNumberProblem`/`divisionProblem` list that prints red text on the session screen and disables **Sync**, so all three identity fields now fail in the same place, in the same way, before anything is sent. Not added: filtering the name field or capping it at 40 — a name is not digits and silently truncating someone's typed name is worse than telling them it is too long.
**Verified, and how:** `:app:compileDebugKotlin` clean and `:app:testDebugUnitTest` green (24 tests, including the new `flagsANameTheServerWouldReject`: blank/40/spaces-around-40 pass, 41 and spaces-around-41 fail, and the exact message). iOS: `swiftc -parse` clean locally, then the push (`5782be3`) came back **green** from `ios-ci` — the Codemagic simulator build and the unit-test step both passed, so the new XCTest compiled and ran (Codemagic spent ~50 minutes queued before a macOS runner picked it up; `cancel_previous_builds` means a later push would cancel a still-waiting run). Still unverified: the SwiftUI red text and the disabled Sync button on an actual device/simulator. Nothing on the server changed, and no live deployment exists to test against.
**Related metadata:** `app/.../data/SyncPayload.kt`, `ui/sessions/SessionDetailScreen.kt`, `app/src/test/.../SyncPayloadTest.kt`, `ios/.../Data/SyncPayload.swift`, `UI/Sessions/SessionDetailView.swift`, `ios/PatchTrackerTests/SyncTests.swift`, `FEATURES.md`, `web/apps-script/Code.gs` (`REPORTER_NAME_MAX`)

### 2026-12-04 — Driving the reporter-name guard: tablet for Android, a UI test for iOS

**Type:** Decision
**What happened:** The name guard could be checked by unit test alone on both phones, which proves the rule but not that the screen ever shows it. Android can be driven here (adb on the tablet), and it was: with the report URL and a token set and a waiting upload on the finalized session, a 41-character name printed the red reason and greyed out **Sync now**, and 40 characters cleared both. iOS cannot — this is a Windows laptop with no Xcode, no simulator, and no device tooling — so the only honest way to cover the iPhone/iPad screen from here is a test that runs on Codemagic's macOS runner.
**Resolution / decision:** A new `PatchTrackerUITests` target (`bundle.ui-testing`, generated by XcodeGen from `project.yml`, added to the `PatchTracker` scheme) with `ReporterNameUITests`, which launches the app, types 41 characters into **Your name on the report**, asserts the reason and the disabled Sync, then types 40 and asserts both clear. Two details make it testable without baking fixtures into the product: the report URL and token arrive as `-league_report_url`/`-league_report_token` launch arguments, which land in `UserDefaults`' argument domain so `SyncSettings.isConfigured` is true without touching persisted settings; and `--uitest-seed-finalized-session`, honoured only in `#if DEBUG`, makes `Seeder` insert one finalized session with a `PendingSync` file so the League Report section exists without driving the system file exporter. Rejected: having the test process write into the app's SwiftData store (separate process, separate container), and driving the exporter through the document picker (system UI, slow and flaky in CI). Two accessibility identifiers (`reporterNameField`, `syncNowButton`) make the assertions independent of placeholder text, and `ios-ci` gained a **Run UI tests** step (`-only-testing:PatchTrackerUITests`) while the unit-test step now pins `-only-testing:PatchTrackerTests`, so a failure names the kind of test that broke instead of one anonymous run.
**Verified, and how:** Android, on the tablet: 41 characters → red reason + disabled Sync (screenshots `/tmp/pt_88.png`), exactly 40 → reason gone and Sync enabled (`/tmp/pt_90.png`), baseline at `Dana` enabled (`/tmp/pt_85.png`); the injected test token, report URL and pending-upload file were removed afterwards and the real `Dana`/`12345`/`012` settings restored. iOS: `swiftc -parse` clean on every touched Swift file, and the simulator run is `ios-ci`'s to report — this machine cannot run it.
**Related metadata:** `ios/PatchTrackerUITests/ReporterNameUITests.swift`, `ios/project.yml`, `ios/.../App/PatchTrackerApp.swift`, `Data/Seeder.swift`, `UI/Components/SyncSettingsView.swift`, `UI/Sessions/SessionDetailView.swift`, `codemagic.yaml`

### 2026-12-04 — The unsigned iOS IPA is built on demand, not on every push

**Type:** Decision
**What happened:** `native-ios-unsigned` (the device-SDK unsigned `.ipa`, the one a rep sideloads) was manual-only, so every iOS change needed someone to open the Codemagic dashboard and start it by hand — which is exactly how the earlier Facebook-share and photo-editor builds got checked, and it is easy to forget. Giving it the same push trigger as `ios-ci` was the first attempt, but the owner wanted it buildable on request instead of on every push: a second macOS build per iOS change is a lot of runner time for an artifact only needed when a rep is handed a new phone.
**Resolution / decision:** Moved it to a **tag** trigger: `events: [tag]` with `tag_patterns: ios-unsigned-*`. A normal iOS push runs only `ios-ci`; asking the agent to trigger an unsigned build pushes an `ios-unsigned-<version>` tag on the commit to build, and Codemagic builds that tag's commit. Rejected: the Codemagic REST API (needs an account-level API token that should not sit in a repo or a chat), a GitHub Actions `workflow_dispatch` wrapper (same token, plus a second CI system to maintain), and a dedicated branch push (a commit just to ask for a build). Tag builds deliberately have no `when: changeset` filter: the tag is the intent, and the filter could otherwise skip the build it was asked for.
**Verified, and how:** YAML edited and parsed (`tag_patterns: ios-unsigned-*`, `events: [tag]`), not yet exercised — no tag has been pushed, so the first trigger attempt is the first real run; watch for a `Native iOS Unsigned Build` check and the `PatchTracker-<version>-b<build>.ipa` artifact. Separately, `ios-ci` on the XCUITest commit (`054cdef`) **failed** its `Run UI tests` step (exit 65) while build and unit tests passed; that UI test is still unproven, and its log is only visible in Codemagic itself.
**Related metadata:** `codemagic.yaml` (`native-ios-unsigned`), `PROGRESS.md`

### 2026-12-04 — The operator guide was walked against Google's real menus, and the labels moved

**Type:** Decision
**What happened:** The guide had been written from memory of the Apps Script UI, and Google has changed several labels since. Walked every step against Google's current documentation for Apps Script web-app deployment, deployment updates, first-run authorization and the Sheets Extensions menu.
**Resolution / decision:** Corrected four places. The project rename is a dialog with a **Rename project** box and a **Rename** button (pressing Enter may not rename it). The **Select type** gear is labelled **Enable deployment types settings**. The first-run consent now has two shapes: the older **Authorization required → Review permissions → Advanced → Go to … (unsafe) → Allow**, and the newer "You've been given access to an app that's currently being tested" screen ending in **Continue** (and newer consent pages list permissions with tick boxes). A **Gemini** panel now opens itself on new scripts, so the guide says to close it with the ×. The guide now lives at `docs/league-operator-setup.md`, linked from README, with `docs/screenshots/README.md` as the capture manifest. Screenshots are deliberately not captured yet: the browser panel is signed out of Google, and typing account credentials is not something this agent does — the operator signs in themselves, then the screens are captured from the live UI rather than substituted with mock-ups or copied from Google's help pages.
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`, `README.md`, `PROGRESS.md`

### 2026-12-04 — Every guide screen was captured from the live UI, on a scratch sheet

**Type:** Decision
**What happened:** The guide had been checked against Google's documentation, but the operator asked for screenshots of the actual screens — and documentation can be behind the UI, as the Rename and deployment-type labels already showed. So the guide was re-walked in a real signed-in browser, on a scratch spreadsheet, and screenshotted.
**Resolution / decision:** The Local browser tab was signed in by the operator (no credentials typed by the agent). `Code.gs` and `appsscript.json` were put on the clipboard by fetching them from the public repo inside the page and pressing Ctrl+V, rather than retyping 42 KB; `initSheet` then ran, minted a token, built every tab, and a web app was deployed so the `/exec` test page could be captured. Screens that the panel cannot show were not faked: the sign-in consent is a separate popup window, and the test answer renders in Google's sandboxed frame (Google also rejects a plain curl POST with 411). Secrets were redacted by overlaying the exact client rects of the token, deployment ID and account address, and the manifest records what was redacted. The scratch sheet, project and deployment stay in the account as test artifacts for the operator to delete.
**Related metadata:** `docs/screenshots/*.png`, `docs/screenshots/README.md`, `docs/league-operator-setup.md`

### 2026-12-04 — The declared division list is capped at ten, against the design's "no arbitrary cap"

**Type:** Decision
**What happened:** The design said the `Your divisions` field would hold "up to what a rep actually covers (five in the owner's case; no arbitrary cap)". The operator asked to raise the possible number to 10 instead, so a list could no longer grow without a limit.
**Resolution / decision:** The cap is 10 on all three surfaces: the endpoint refuses an eleventh entry with `too_many_divisions` (`max: 10`, before anything is written), and both phones name the reason and disable Sync before sending. The design's goal line and anti-goal are corrected in the plan's docs task, not here, so the spec and the plan do not disagree twice. Also settled while implementing: a `DivisionFixes` correction is applied to the `Lines` row **on write**, not only at report time, so the `Lines` tab, the per-rep tab and the Report all read the same division, and a bad override is counted in the Report header rather than rejecting a refresh (it is the operator's typo, not a phone's upload).
**Related metadata:** `docs/superpowers/plans/2026-12-04-multi-division-reporter.md`, `web/apps-script/Code.gs`, `web/apps-script/Code.test.js`
- **iOS `undivisionedAwards` takes the flattened awards, not the session.** No iOS unit test builds a SwiftData `ModelContainer` (see `SessionBackupTests`/`CsvImportTests`, which avoid it on purpose), so a helper taking `Session` could not be unit-tested at all. `SessionDetailView` passes `SyncPayload.awards(for: session)`, which keeps the warning on exactly the award entries the upload will send, and `SyncTests` can build `SyncAward`s directly.
- **iOS export warning splits `presentExporter` out of `beginExport`.** Both the button and the alert's "Export anyway" have to reach `.fileExporter` the same way; duplicating the `SessionBackup.buildData` + `ZipDocument` lines would let the two paths drift.
- **The pull returns the rows as they were written, not as they now read.** An operator's `Voids`/`DivisionFixes` row is applied when a `Lines` row is written, so a pull taken before the rep's next upload still shows the old division and still lists a voided line. That is deliberate: the pull is a restore of what the phone sent, not a second report, and making it recompute would need a second copy of the write-time logic on a money path.
- **"Synced before" is a marker file, not `session.syncId`.** `getOrCreateSyncId` writes the id *before* the request goes out, so gating the empty-session clear on it would let a failed first upload clear the sheet rows of a session that never reached it. The marker is written only on `SyncResult.Uploaded`, which also keeps the idempotency key and the "has been synced" fact separate.
- **A restore drops the older copy of a still-owed patch.** Finalizing carries owed lines into the next session, so the old session's `Lines` rows and the new session's rows both list the same owed patch; a faithful restore would show it owed twice. The restore keeps the newer copy, the same rule finalizing applies, because `SyncAward`/`Lines` carry no "carried forward" flag to tell the two copies apart.
- **A restored player is named by their roster number.** The sheet never holds player names, so inventing one would be worse than an obvious placeholder: the rep renames the player, and the number is the identity that survives.

### 2026-12-04 — A repeat patch costs $1, and Awarded waits for the mark

**Type:** Decision
**What happened:** The league's rule is that the first patch of a patch type in a session and division is free and each repeat costs the player $1, who may decline (and then gets no patch). The app recorded repeats but had no fee, so the operator asked for a mark that the $1 was collected — and for a repeat to be recorded but unable to be marked Awarded until it is.
**Resolution / decision:** `PatchAwardLine` gained `repeatFeePaid` (Room 16 → 17, `INTEGER NOT NULL DEFAULT 0`, with `@ColumnInfo(defaultValue = "0")` so the exported schema and the migration agree; iOS gained the defaulted attribute), a pure `RepeatRules` helper owns "is this line a repeat" on each phone (the list's rule moved verbatim, the form's draft rule with the edited event's own lines excluded and the `dateEarned` tie-break, and carried-over owed lines excluded — which corrected an iOS badge that had never matched Android), and the gate blocks **Awarded at the time** / **Mark Fulfilled** until the mark is set, with the repeat saving as **Owed**. Rulings: a repeat is still recorded (not only when paid — the earlier "record it only when paid" answer was superseded, because an unpaid repeat must stay visible so the rep can collect later); the fee is asked and shown only where it applies, so a raffle-opted repeat pays nothing and shows no fee controls; changing a repeat's status never clears the mark, and wiping the earlier line that made a line a repeat never refunds it; the mark rides in the sheet's `Lines` `feePaid` column as `TRUE`/`FALSE`, so a restore brings back which repeats were paid. The compatibility rule: a report written **before** this deployment (no `Lines.feePaid` column) counts every repeat as **paid**, because every repeat it recorded was recorded without a fee decision; an old **phone** that sends no `feePaid` key writes `FALSE` — waiving the $1 for every repeat an unupdated phone records is the money this feature exists to collect, and an awarded-but-unpaid repeat stays settlable because **Collect $1** shows on any unpaid repeat. Deferred and worth knowing: the click-level gate wiring has no UI test (the decision itself is unit-tested), and the iOS screens and tests have never been compiled or run here (`ios-ci` owns them).

**Whole-branch review pass:** the first fix made the *server* default a missing key to paid, waiving the fee for every repeat from an unupdated phone and contradicting this plan's own test — reverted to `FALSE`, and the corner it was written for is settled by showing **Collect $1** on any unpaid repeat (not only outstanding lines, which is where iOS had it) plus the quiet **Paid** mark beside the badge on both lists. The save guard re-checks the gate (tick the fee, pick Awarded, untick and Save would have stored an awarded unpaid repeat), and Android's upload marks **only the lines its body carried**, so an award added while the request was in flight is not silently marked as sent (pinned by a new instrumentation test). The review's Design/Quality minors (single owners for the marks, the re-derived decisions, the test scaffolding and the key machinery) stay deferred.
**Related metadata:** `docs/superpowers/specs/2026-12-04-repeat-fee-design.md`, `docs/superpowers/plans/2026-12-04-repeat-fee-and-changes-only.md`, `web/apps-script/Code.gs`, `data/PatchAwardLine.kt`, `data/RepeatRules.kt`, `ui/patches/PatchListScreen.kt`, `ui/patches/PatchEditScreen.kt`, `ios/.../Data/RepeatRules.swift`

### 2026-12-04 — Only a session's changes are synced, and deleting an award re-sends it

**Type:** Decision
**What happened:** Every tap of **Sync now** sent a session's whole body, even with nothing edited since the last successful upload, and the button offered to send anyway. The operator asked for a session to sync only when something changed since it last synced.
**Resolution / decision:** `PatchAwardLine` gained `syncedAt` (same Room 17 migration; iOS a defaulted attribute), set for every line of a session only after a successful before-finalize upload and cleared by every edit (a new award, the status, the awarded time, date earned, division, patch type, raffle choice or the repeat fee). `SyncGate` gained `anyUnsynced`, so an open session is ready only when it has an unsynced line or it was synced before and is now empty (the empty-clear case), and says **Nothing to sync** when every line is synced. Rulings: the finalized prepared-body path is untouched, and only a successful upload marks lines synced, so a failed tap leaves the session ready to retry; deleting an award unmarks the session's remaining lines, so the next tap rewrites the session and the deleted row goes; the marker (`SessionSyncState`) still guards the empty clear, because per-line marks cannot express "had lines, now has none"; the upload still **replaces** a session's rows, so a changed line updates its own `rowKey` and is never a second copy, and a delta upload was rejected because the sheet's `rowKey` is positional. Deferred and worth knowing: deleting an award is now covered by an instrumentation test, but the click-level button has no UI test (the gate's table is unit-tested), and the iOS gate, marks and tests have never been compiled or run here (`ios-ci` owns them).
**Related metadata:** `docs/superpowers/specs/2026-12-04-unsynced-changes-only-design.md`, `data/SyncGate.kt`, `data/SyncMarks.swift`, `ui/sessions/SessionDetailScreen.kt`, `ios/.../UI/Sessions/SessionDetailView.swift`

### 2026-12-05 — A UI-test launch argument shadows the app's saved settings, and launch() returns before the first frame

**Type:** Platform quirk
**What happened:** This was the first time `ios-ci` ever ran the app's tests, and three failures in a row were all in the UI fixture, not the app. First the test target did not compile (a `XCTAssertTrue` with its message and condition swapped). Then `Run UI tests` failed before reaching the Sessions tab: `XCUIApplication.launch()` returns before the first frame renders, so the fixture's back helper saw no tab root and tapped the Patches tab's first bar button — "Add patch award" — whose sheet covered the tab bar. With that fixed it reached the League Report screen and failed on the reporter identity: a `-league_report_reporter_divisions 012` launch argument lands in `UserDefaults`' argument domain, which shadows the app's own saved value for the whole run, so the sheet could save `012, 0` but every read still saw `012` (and the saved value then leaked into the next test).
**Resolution / decision:** The fixture waits for the tab bar before navigating, only taps a back button from the pushed session, types the reporter identity through the sheet, and blanks it per test with a Debug-only `--uitest-reset-league-reporting` flag. The URL and token still come from launch arguments, since nothing needs to change them. The seeded waiting upload is now written on every launch, because the second run finds the session already there. `ios-ci` is green: build 0:36, unit tests 3:00, UI tests 5:56.
**Related metadata:** commits c6cd107, fc13fa0, ebfb4b1; `ios/PatchTrackerUITests/ReporterNameUITests.swift`, `ios/PatchTracker/Data/Seeder.swift`, `ios/PatchTracker/App/PatchTrackerApp.swift`.

### 2026-12-05 — test_report reads JUnit XML only, and the UI runner can stall on the unit-test simulator

**Type:** Platform quirk
**What happened:** `test_report` accepts JUnit XML (or Flutter's `--machine` JSON), never an `.xcresult`, so a failing iOS test would have stayed unnamed. After the conversion was wired in, the UI runner (sharing `DerivedData` with the unit tests) stalled for five minutes in `XCTWaiter(StallHandling) handleStalledWait` while preparing to run tests and crashed before the first test (`6b137408`), though the same pair of steps had passed earlier.
**Resolution / decision:** Each test step converts its newest `.xcresult` with `xcode-project junit-test-results` right after the run — even when the run fails — and names the output through `test_report`; the UI step shuts every simulator down first and retries once, only on that exact runner crash. Build `6b1376bc` on `fc56173` is green: 106 unit tests and 2 UI tests, 0 failures, both JUnit reports saved.
**Related metadata:** commits 6318d77, fc56173; `codemagic.yaml` (`ios-ci` script `Run unit tests`, `Run UI tests`).
### 2026-12-05 — Mini Mania is an add-on, and its $1 is collected at the opt-in

**Type:** Decision
**What happened:** Owner ruling: "Opting for Mini Mania is an add on and can be instead of getting the patch or in addition to receiving the patch. A rep will need to collect $1 from the player for entrance in the raffle." The app modelled the raffle as a third, mutually-exclusive status (Raffle *instead of* Awarded/Owed), so a player who took the patch **and** entered the raffle could not be recorded, and the raffle entry cost nothing.
**Resolution / decision:** `optedForRaffle` is now a mark on a patch line rather than a replacement for one: it may sit alongside `awardedAtTime`/`fulfilledDate`. `patchLineStatus` on both platforms resolves a taken patch first — awarded or fulfilled is Awarded even with the raffle marked — and only falls back to the Raffle status when nothing was handed over, which is still the resolved (non-outstanding) state that finalize clears instead of carrying. **No schema change was needed on either platform**: there is no stored status column to alter and no new field, a pre-existing raffle-only line derives exactly the status it did before, and the `.zip` backup, the sync payload and the pull already carried all three booleans, so a reviewed or restored raffle line comes back unchanged.

The raffle's $1 is deliberately **not** stored, unlike the repeat's. The repeat's mark decides whether the patch was handed over, so it has to survive a restore; the raffle $1 is taken as the player opts in — there is nothing to hand over later — so the award form simply refuses to save a raffle entry until **Raffle $1 collected** is ticked, seeding that tick from the existing raffle mark when editing. That reuses the repeat fee's refusal mechanism (`canSave` re-check included) instead of adding a `raffleFeePaid` column, a `Lines` cell and a wire key that would always be true on a saved line.

`RepeatRules.feeShown`'s exemption now keys off "the raffle replaced the patch" — renamed `raffleInsteadOfPatch` on both platforms — not off "is in the raffle": an awarded repeat that also entered the raffle still costs its $1, while a repeat taken instead of the patch still pays nothing.

The list's **Raffle** filter and the share summary's `(raffle)` tag now key off the raffle mark rather than the status, so the rep drawing the raffle sees every entrant; a handed-over entry wears a purple **Raffle** pill beside its status pill (new `RaffleBadge`/`RaffleBadge()`). The sheet's Report used to drop every `optedForRaffle` line, which would now have costed a handed-over patch at zero: it excludes only a raffle line with no patch behind it (`optedForRaffle` and not `awardedAtTime` and no `fulfilledDate`), so an add-on entry is counted — and duplicate-checked — like any other issued patch.

Deliberately **not** modelled: a raffle entry on a patch that is still owed. The form offers the add-on only on an awarded line, and "Still owed" clears the raffle mark. With a single raffle flag the app cannot tell "owed and in the raffle" from "raffle instead of the patch", and the second must stay resolved or a raffle line would be carried forward as a patch the league owes. A rep records that raffle once the patch is handed over.

**Related metadata:** `PatchAwardLine.kt` / `Data/PatchLineStatus.swift` (`patchLineStatus`), `RepeatRules` (both platforms), `PatchEditScreen.kt` / `PatchEditView.swift` (add-on tick, `Raffle $1 collected`, the save gate), `PatchListScreen.kt` / `PatchListView.swift` (Raffle filter, `RaffleBadge`, share tag), `SharePatchAwards.kt`, `Common.kt` / `UI/Components/Badges.swift`, `web/apps-script/Code.gs` (`refreshReport`); tests: `PatchLineStatusTest` (new), `RepeatRulesTest`, `SyncTests`, `SessionBackupTests`, `Code.test.js`. No version bump (0.1.17).
### 2026-12-05 — The 20-0 shutout patch is named simply "20-0", renamed in place

**Type:** Decision
**What happened:** Request: "The patch catalog is missing a 9-ball patch for achieving a 20-0 score against an opponent, The patch name is simply 20-0." The achievement was already in the catalog, seeded as **9-Ball 20-0 Shutout** — the name the guide and both seeders carried since the real APA list was compiled.
**Resolution / decision:** The seed was renamed to **20-0** on both platforms (`iconKey` stays `shutout_9`, `badgeText` stays `20-0`, so the icon still shows the score). Renaming the seed alone would have been wrong: seeding is insert-if-absent by unique name, so an existing device would keep its old row **and** gain a new "20-0" row on the next launch, with every award already recorded against the shutout still pointing at the old name. Built-in renames are therefore applied **in place, before seeding**, via a new `DefaultPatchTypes.RENAMES` map: Android runs `UPDATE OR IGNORE patch_types SET name = ? WHERE name = ?` synchronously in `AppDatabase`'s on-open callback (the insert-if-absent seeding runs after it in the same callback, so the old name can never come back); iOS mutates the fetched models in `Seeder.seedDefaultPatchTypes` before computing which seeds are missing. The row keeps its id, so `patch_award_lines.patchTypeId` — and every award, count, backup and synced line already recorded — follows the new name with no migration and no database version bump (schema unchanged). A device that somehow already holds a row under the new name (a custom patch the league added) is left alone rather than failing the unique-name constraint. `DefaultPatchTypesTest` pins that the seed list holds "20-0" once, no longer holds the old name, and that the rename map still carries it — a future edit that re-adds the old name would otherwise recreate the duplicate on upgraded installs only.

**Related metadata:** `data/DefaultPatchTypes.kt` (`SEEDS`, `RENAMES`), `data/AppDatabase.kt` (on-open), `ios/PatchTracker/Data/DefaultPatchTypes.swift`, `ios/PatchTracker/Data/Seeder.swift`, `app/src/test/.../DefaultPatchTypesTest.kt` (new), `FEATURES.md` (Patch Types). No version bump (0.1.17).

### 2026-12-05 — The catalog shows the league's own patch photos, cut out of their white background

**Type:** Decision
**What happened:** Request: "grab patch images from this site https://apamarylandpatchstore.com/#shop and add them to the correct patches in the catalog. Clear the white background from the patch images." Every seeded patch drew a generic coloured icon + badge, while the league already photographs each physical patch on white for its own online store. The store is the league's own ("APA Pool League of Maryland & Eastern WV Patch Store"), and the site is a client-rendered SPA, so the plain page is only a shell: the 20 product images were read out of the rendered page, not by scraping markup.
**Resolution / decision:** Sixteen store patches matched catalog seeds and are now bundled as transparent PNGs — the eight 8-ball/9-ball on-the-break/break-and-run/mini-slam/clean-sweep pairs, Rackless, the 20-0 shutout, the three "I Beat a …" 9-ball patches and the three 8-ball ones, plus Team Captain. The four Masters patches (8/9 on the break, 8/9 break and run) have **no catalog seed**, so they were deliberately left out rather than inventing split 8-ball/9-ball Masters entries the league does not have. Mapping is by patch **name**, because `iconKey` is not unique (`beat_9` alone covers three patches, `beat_8` three more); `BundledPatchPhotos` holds the map and `PatchIcon`/`PatchTypeIcon` renders it between a user photo and the icon spec, unclipped (patches are pentagons/rectangles, and a circle would cut the corners while its badge duplicates the embroidered score).
Background removal (Pillow, no ImageMagick on this machine): a flood fill from every border pixel through "light and near-neutral" pixels (min channel ≥ 150, chroma ≤ 35) takes the white studio and its grey drop shadow while stopping at saturated colours and dark borders, so white starbursts/lettering *inside* a patch survive. The mask is feathered by a 0.8 px Gaussian, edge pixels are un-premultiplied by their alpha (so the pale rim does not keep a white halo on the coloured background), the result is trimmed to its alpha bounds, padded 3% into a square and downscaled to 256 px. Both the light and dark contact sheet look clean, and all 16 assets (1.7 MB each on Android and iOS) are packaged in the debug APK.
Deliberately not done: no circular mask or badge for these artworks, no bundled artwork for the 33-patch list's other entries (they have no store photo), and nothing for custom patches.
This **supersedes** the earlier "not scraped/copied APA artwork" rule from the seeding-notes decision: the operator authorized their league's own product photography for this app, so the artwork is no longer treated as off-limits. If these photos ever turn out to belong to a third party rather than the league, replace them — the catalog and both apps still work without them.
**Related metadata:** `ui/components/BundledPatchPhotos.kt` (new), `ui/components/PatchIcons.kt`, `res/drawable-nodpi/patch_*.png`, `ios/PatchTracker/Data/BundledPatchPhotos.swift` (new), `ios/PatchTracker/UI/Components/PatchIcon.swift`, `ios/PatchTracker/Resources/Patches/*.png`; tests `BundledPatchPhotosTest` (new), `BundledPatchPhotosTests` (new). No version bump.

### 2026-12-05 — The bundled patch photos are skipped below 32 dp, where they blur into each other

**Type:** Decision
**What happened:** Owner feedback after the store photos landed: "In tiny icon slots like the patch-type pickers the bundled photos are hard to tell apart — the two 'I Beat a 7' patches especially. Keep the badge overlay, or fall back to the coloured icon below a small size." The 8-ball and 9-ball "I Beat a 7" are genuinely near-identical artwork (same pentagon, same wording, a different ball); at the pickers' 28 dp they are two small coloured blobs, and worse, the photo branch had no badge, so the one thing that did tell them apart — the skill number — was gone exactly where it was needed.
**Resolution / decision:** The bundled photo is drawn only at 32 dp and above (`BUNDLED_PHOTO_MIN_SIZE_DP` / `usesBundledPhoto` on Android, `bundledPhotoMinSize` on iOS); below that the coloured icon spec and its `badgeText` are used, which differ by colour (`beat_8` blue vs `beat_9` green) **and** by the number. 32 dp was chosen from the sizes actually in use rather than guessed: the patch list, session review and the iOS picker use 24 dp, the patch-type pickers and player detail use 28 dp, and the patch-types list uses 40 dp — so every cramped slot keeps the badge and the two comfortable rows keep the real patch. The threshold lives in a pure function so `BundledPatchPhotosTest` (Android) pins 24/28 → coloured, 32/40 → photo, and `BundledPatchPhotosTests` (iOS) pins the same boundary from the other side. Rejected: drawing the badge *over* the photo. It would have kept the number, but a badge on top of a badge (the artwork has its own embroidered score) at 24 dp is worse than a clean coloured icon, and the coloured icon reads better against a dark list row than a shrunken photo on transparent.
**Related metadata:** `ui/components/PatchIcons.kt`, `ios/PatchTracker/UI/Components/PatchIcon.swift`, `app/src/test/.../BundledPatchPhotosTest.kt`, `ios/PatchTrackerTests/BundledPatchPhotosTests.swift`, `FEATURES.md` (Patch Types). No version bump.

### 2026-12-05 — The two Clean Sweeps get their own small-size icons, fixed in place

**Type:** Bug
**What happened:** Owner request: "Give the 8-Ball and 9-Ball Clean Sweep patches distinct small-size icons so they stop collapsing to the same grey icon." Both seeds carried `iconKey = "clean_sweep"`, whose spec is one grey broom and which has no `badgeText` — unlike the other shared keys (`beat_8`/`beat_9`), where the skill number tells them apart. Every other 8/9 pair is separated by colour (`EIGHT_BALL` blue, `NINE_BALL` green), including the two that share a glyph (break and run, on the break/snap, mini slam); the Clean Sweeps were the only pair with nothing at all, so at 24/28 dp the fallback drew one grey icon for two patches (only the name beside it differed), and the store photos only rescued them at 40 dp where the photo is drawn.
**Resolution / decision:** `clean_sweep` is now the 8-ball spec (`EIGHT_BALL` colour, blue) and a new `clean_sweep_9` is the 9-ball one (green), matching the rest of the catalog; iOS's `clean_sweep` sparkles became `eightBall` with `clean_sweep_9` → `nineBall`. Changing the seed alone would have been wrong for the same reason as the 20-0 rename: seeding is insert-if-absent by unique name, so every existing device would keep its old row on the shared key. A new `DefaultPatchTypes.ICON_FIXES` (iOS `DefaultPatchTypes.iconFixes`) list therefore moves the key **in place, before seeding**: Android runs `UPDATE patch_types SET iconKey = ? WHERE name = ? AND iconKey = ?` synchronously in `AppDatabase`'s on-open callback, iOS mutates the fetched models in `Seeder` and saves when anything changed. The old key is part of the WHERE clause, so a row that somehow already carries another key is left alone; no schema change, no Room migration, no version bump. `DefaultPatchTypesTest` pins that **no two seeds share `iconKey` + `badgeText`** (the invariant the shared key broke) plus the split itself, `PatchIconSpecsTest` pins that every seed key and every fix target resolves to a spec, and `DefaultPatchTypesTests` mirrors both on iOS. On the tablet: after installing, the live `patch_types` rows read `8-Ball Clean Sweep|clean_sweep` and `9-Ball Clean Sweep|clean_sweep_9` (the in-place fix moved it, seeded rows untouched), the 24 dp Patches rows and the 28 dp patch picker show a blue broom for the 8-ball patch and a green one for the 9-ball patch, side by side. The temporary award created to reach the 24 dp row was deleted afterwards, the real awards were left alone, and auto-rotate was restored. Rejected: a badge overlay. A "8"/"9" number on a Clean Sweep means nothing (no score is involved) and is already the language of skill-level patches, so colour is the honest separator here.
**Related metadata:** `data/DefaultPatchTypes.kt` (`ICON_FIXES`, 9-Ball seed), `data/AppDatabase.kt` (on-open), `ui/components/PatchIcons.kt`, `ios/PatchTracker/Data/DefaultPatchTypes.swift`, `ios/PatchTracker/Data/Seeder.swift`, `ios/PatchTracker/UI/Components/PatchIcon.swift`; tests `DefaultPatchTypesTest`, `PatchIconSpecsTest` (new), `DefaultPatchTypesTests`. No version bump (0.1.17).

### 2026-12-05 — The on-open icon fix is proved by an instrumentation test, through a test-only build entry

**Type:** Decision
**What happened:** The 9-ball Clean Sweep icon key split was covered by unit tests over `DefaultPatchTypes` and by reading the tablet's database, but the half that actually repairs an upgraded device — `AppDatabase`'s on-open `UPDATE patch_types SET iconKey = ? WHERE name = ? AND iconKey = ?` — had no automated coverage, so a regression there would only surface on a real phone.
**Resolution / decision:** `CatalogIconFixTest` opens a real database on the device with production's own callback and asserts the update, which a JVM unit test cannot do (it needs Room and SQLite). To reach the production callback without clobbering the app's database, `AppDatabase.getInstance` now delegates to a private `build(context, scope, name)`, and a `buildForTest(context, scope, name)` (`.kt`) exposes it for the test only — never cached in `INSTANCE`, so a test database can never become the app's. Rejected: copying the `UPDATE` into the test. It would have proved the SQL but not that the production callback runs it; rejected too: clearing/overwriting `patch_tracker.db` via `getInstance`, because that is the tablet's real award history. The test writes the pre-fix state by hand (`8-Ball Clean Sweep` and `9-Ball Clean Sweep` both `clean_sweep`, plus a league patch named differently on `clean_sweep`), reopens with the callback, and asserts the 9-ball row moved to `clean_sweep_9`, the 8-ball row kept `clean_sweep`, and the league patch was untouched. `:app:connectedDebugAndroidTest` runs 9 tests, 0 failures on the tablet (SM-P613); `:app:compileDebugKotlin :app:testDebugUnitTest` pass.
**Related metadata:** `data/AppDatabase.kt` (`build`, `buildForTest`), `app/src/androidTest/.../CatalogIconFixTest.kt` (new), `CLAUDE.md`. No version bump.

### 2026-12-05 — Seeder's icon fix is unit-tested through a protocol seam, not a ModelContainer

**Type:** Decision
**What happened:** After proving the Android on-open fix by opening a real database through production's callback, the iOS counterpart needed the same coverage — `Seeder.seedDefaultPatchTypes` mutates the fetched `PatchType` models in place, and nothing proved it. The obvious mirror (build an in-memory `ModelContainer` in `SeederIconFixTests`, seed it, assert) is exactly what this project stopped doing in 2026-07-18: a second `ModelContainer` constructed inside the already-launched app process deterministically crashes/hangs the hosted test bundle with no error text, and `CsvImportTests`/`SessionBackupTests` were refactored to avoid it.
**Resolution / decision:** The fix rule moved from `Seeder` onto `DefaultPatchTypes.applyIconFixes<T: PatchTypeIconFixTarget>(to:)`, which mutates any target with a `name` and settable `iconKey` and returns whether anything moved. `PatchType` conforms to the protocol; `Seeder` passes the live fetched models, so production still runs the same mutation, and `SeederIconFixTests` passes a plain `FakePatchType`, so the mutation itself is covered with no SwiftData involved — the same `CsvImportStore` protocol seam the repo chose in 2026-07-18 (its `SwiftDataCsvImportStore` adapter keeps SwiftData in production only), not a new pattern. The tests pin that an existing 9-ball row on `clean_sweep` moves to `clean_sweep_9`, the 8-ball row keeps `clean_sweep`, a league patch on another name stays put, and an already-fixed or differently-keyed row is left alone with `false` returned. Rejected: constructing a `ModelContainer` (deterministically broken here); rejected: copying the loop into the test (it would prove a copy, not `Seeder`'s code path).
**Seam tidy-up, Android:** `AppDatabase.buildForTest` is now `internal` rather than public — androidTest compiles against the app's `internal` declarations (the same friend-module setup the unit tests use), so the production surface shrinks to the app module. Its doc-comment also records why the test database never gets the 23 seeded rows: the callback's seeding coroutine looks the DAO up through `INSTANCE`, which `buildForTest` deliberately never sets (setting it would make a test database the app's database), so seeding is a no-op there and `CatalogIconFixTest` sees exactly the rows it wrote.
**Related metadata:** `ios/PatchTracker/Data/DefaultPatchTypes.swift` (`applyIconFixes`, `PatchTypeIconFixTarget`), `ios/PatchTracker/Data/Seeder.swift`, `ios/PatchTrackerTests/SeederIconFixTests.swift` (new), `data/AppDatabase.kt` (`buildForTest` now internal + comment), `CLAUDE.md`. No version bump (0.1.17).
**Android's rename-before-seed order is pinned on iOS too:** `CatalogIconFixTest` on Android proved it, but iOS's `Seeder` did the rename inline, so nothing on iOS showed the order was safe against a duplicate. Moved the whole catalog step onto `DefaultPatchTypes.applyCatalogFixes<T: PatchTypeCatalogTarget>(to:)` — renames AND icon-key fixes in place, then the seed list filtered by the resulting names — and `Seeder` now just inserts `missingSeeds` and saves when anything changed. `PatchTypeCatalogTarget` refines `PatchTypeIconFixTarget` (adding a settable `name`), so `PatchType` is the only production conformer and the new `SeederRenameTests` drives it with one more plain fake — no `ModelContainer`, per 2026-07-18. The test starts from a store holding only `9-Ball 20-0 Shutout`, asserts `applyCatalogFixes` renames it to `20-0` and does not return the `20-0` seed (the duplicate pair), then asserts a store already on `20-0` renames and seeds nothing. No new production behaviour: `Seeder` ran the same steps in the same order; only the seam and the save condition (`fixes.changedAnything`) are new.
**Reviewed, then simplified:** the protocol seam was heavier than the problem it solved. The rule behind it (2026-07-18) bans a `ModelContainer` in iOS unit tests, not a `@Model` — instantiating and mutating a `PatchType` needs no container, only `context.insert`/`save` do. So `PatchTypeIconFixTarget`/`PatchTypeCatalogTarget`, their `PatchType` conformance extensions and both `FakePatchType` classes are gone; `applyIconFixes`, `applyRenames` and `applyCatalogFixes(to:)` take `[PatchType]` directly and the two tests construct real models. The other finding: `SeederRenameTests` pinned the order inside `applyCatalogFixes(to:)`, but a call-site reorder could have stayed green, since `Seeder` could compute its own name set before calling it. Moved the whole step — fetch, renames and icon fixes, missing seeds, one save — onto `DefaultPatchTypes.applyCatalogFixes(in: ModelContext)`, and `Seeder.seedDefaultPatchTypes` is now a single call to it: there is no call-site sequence left to reorder and no room to compute a seed set. That function itself is not unit-testable without a container (same 2026-07-18 rule), so the order it follows is still pinned through `applyCatalogFixes(to:)`; what the one-liner adds is that the only wrong order left would be inside the one function the test covers. Verified by `ios-ci` that real `PatchType` instances work in the hosted test bundle.
**The untested hop, covered from the outside:** after `Seeder` became a one-liner, the only part of the catalog step without a test was the fetch/insert/save inside `applyCatalogFixes(in:)` — and it cannot get one in the unit-test bundle, since that is exactly the `ModelContainer` 2026-07-18 rules out. Added `SeededCatalogueUITests` (UI-test target) instead: it launches the real app, opens the Patch Types tab, walks the whole list collecting labels and asserts every one of the 23 seed names is there. On a UI-test run the simulator has no app data, so the first launch is the fresh-install case the hop needed to be checked against; seeding only inserts what is absent, so the same assertion holds on later launches too, which keeps the test order-independent. The UI-test bundle cannot import the app module, so the 23 names are spelled out there; `DefaultPatchTypesTests.testSeedCountMatchesAndroidCatalog` still guards the count itself. Labels are collected with `contains` rather than exact equality because SwiftUI combines a row's children into one VoiceOver label, which is also why the test scrolls instead of asserting a count.
**Follow-up (same day) — the rename-before-seed order is pinned too:** `CatalogIconFixTest` gained `renamingThePreRenameShutoutHappensBeforeTheSeedSoItCannotDuplicate`, which opens a hand-written pre-rename `9-Ball 20-0 Shutout` row through production's callback, asserts the old name is already gone when open returns (the renames are synchronous in `onOpen`, ahead of the seeding coroutine), then replays the seeding step through the production DAO and seed list, because seeding never runs against a `buildForTest` database. The replay must land on the unique name and add no second `20-0` row — the duplicate pair an upgraded device would get if renames ever moved after the insert-if-absent seeding. Rejected: setting `INSTANCE` from the test to make the seeding coroutine run (it would hand `buildForTest`'s file over as the app's own database, the one thing the seam exists to prevent). `:app:connectedDebugAndroidTest` 10 tests / 0 failures on the tablet (SM-P613).
**The league-added patch, seeded on both platforms:** iOS covers it by relaunching the real app (`LeaguePatchSurvivesLaunchUITests`); Android had no counterpart — `CatalogIconFixTest` writes a `League Custom Patch` row, but only as a bystander for the icon fix, so nothing showed the seeding step leaves it alone. New `CatalogSeedSurvivalTest` writes a hand-made custom row into a plain database, opens it through production's callback, then replays the seeding step with the production `PatchTypeDao.insertAll` and `DefaultPatchTypes.SEEDS` (seeding never runs against a `buildForTest` database, as with the rename-order test). It asserts the row is still exactly one, still has no icon key and no photo, and that the whole catalog arrived beside it (`SEEDS.size + 1` rows). Rejected: a real relaunch, which cannot reach seeding against `INSTANCE` and would make a test database the app's own; rejected: hanging the assertions off `CatalogIconFixTest`, which is about the icon fix, not the seeding step. `:app:connectedDebugAndroidTest` 11 tests / 0 failures on the tablet (SM-P613).
**Shared androidTest helpers, per-class state:** `CatalogIconFixTest` and `CatalogSeedSurvivalTest` had three copies of the same `patch_types` INSERT (with its explicit current column list), two copies of "open with no callback", and two copies of `countNamed`. Moved the write, the no-callback opener and the row counts into `TestPatchTypesTable.kt` in the androidTest source set — the same move as the iOS `PatchTypesTab.swift`. Kept per class: the database name and `@After` (a failed teardown cannot poison the other class), the seed replay (the two tests make different claims about it, so its reason stays beside the assertion), and `CatalogIconFixTest`'s `iconKeyOf` (only that class reads a key). The helpers assert nothing, so a failure still names the claim rather than the helper. Rejected: moving the migration tests' `seedVxxData` in too — they write older schemas (`unitCostCents`), so a current-shape helper would wrongly couple them.
**The real seeding path, reachable after all:** the catalog tests could only replay the seed step because seeding looks the DAO up on `INSTANCE`, which `buildForTest` never sets — so nothing showed a launch actually seeding the app's own database, the Android half of the iOS `SeededCatalogueUITests`. `CatalogSeededOnLaunchTest` launches `MainActivity`: `PatchTrackerApplication` opens the database through `getInstance`, which sets `INSTANCE`, so production's own seeding coroutine runs, and the test waits for it and then asserts every seed name is present exactly once. This is the only Android test that touches the app's real database, and that is safe on the owner's tablet: it deletes nothing, and the only writes are the seeding, renames and icon fixes every launch already makes. On a fresh install (Codemagic's emulator) it is the fresh-install case itself; because seeding only inserts what is absent the assertions also hold where the catalogue already exists, which is what makes it safe to run locally. Rejected: deleting `patch_tracker.db` first to force a truly empty store — that is the owner's real award history (see the 2026-12-04 entry on the icon fix test). `:app:connectedDebugAndroidTest` 12 tests / 0 failures on the tablet (SM-P613).

### 2026-12-06 — Add rep… on the sheet's menu, and the launch seeding test now skips a seeded store

**Type:** Decision
**What happened:** Two follow-ups from the catalog/test review. (1) The owner had to rename every rep's tab by hand after `addRep`: the function only takes a name argument, and the editor's Run button passes none, so the row was labelled with its `repId`. Apps Script can ask, but only from a UI context — `SpreadsheetApp.getUi().prompt()` throws "Cannot call SpreadsheetApp.getUi() from this context" when a function is started from the editor — so the prompt needed a menu item. (2) `CatalogSeededOnLaunchTest` asserts every seed is present exactly once, and seeding only inserts what is absent, so on the owner's already-seeded tablet it reported a pass that proved nothing: the catalogue was complete before the launch, and a launch that seeded nothing would also pass.
**Resolution / decision:** (1) `onOpen()` gained **Add rep…** → `addRepFromMenu()`: two `ui.prompt` dialogs (a prompt has one field, and asking for the number separately lets it be validated on its own), Cancel at either box adds nobody, a name that is blank refuses, a number that is not 5 digits refuses, and the token — printed once, hashed at rest — is shown in the closing alert as well as the log so it can be copied. `addRep(reporterName, reporterPlayerNumber)` keeps the old one-argument call sites working, and writes the number through `ensureDeviceColumns_` + `setDevicePlayerNumber_` (the helpers an upload already calls) so an older sheet gains the column by header name rather than the number landing in another column; a malformed number throws at mint time instead of costing that rep's first upload `invalid_player_number`. Rejected: a modal HTML form (two fields and digits-only typing in one dialog, but a new `.html` file plus `google.script.run` for one convenience); rejected: a prompt from `addRep` itself (no UI when run from the editor, which is the way the setup guide tells the owner to mint). (2) `CatalogSeededOnLaunchTest` now counts the app's own store before launching and `Assume.assumeTrue(count == 0)` — a seeded device becomes an explicit skip, and CI's fresh emulator keeps the real check. The count uses `buildForTest` rather than `openWithoutCallback`: it registers the real migrations, so an older store opens instead of throwing on a version gap, and it never sets `INSTANCE`, so its callback seeds nothing — the read is a count. Rejected: a seeding-completed marker written by the callback (a new shipped behaviour and a schema-visible pref, to save one test's honesty); rejected: deleting `patch_tracker.db` to force an empty store (the owner's real history — the same reason 2026-12-04 rejected it). Found while verifying: AGP uninstalls the app after `connectedDebugAndroidTest`, so every run starts from a fresh install on the tablet; the skip was proven by installing the APK, launching it once to seed, and then running the class alone (1 test, 1 skipped), while the full suite run before that was 12 tests / 0 failures.
**Related metadata:** `web/apps-script/Code.gs` (`onOpen`, `addRep`, `addRepFromMenu`), `web/apps-script/harness.js` (scripted `getUi`), `web/apps-script/Code.test.js`, `web/apps-script/README.md`, `docs/league-operator-setup.md` (Step 6), `app/src/androidTest/.../CatalogSeededOnLaunchTest.kt`, `data/AppDatabase.kt` (`DATABASE_NAME` now `internal`), `PROGRESS.md`. No version bump (0.1.17).

### 2026-12-06 — One shared catalog list, production's own step in the tests, and the rule/idempotency checks

**Type:** Decision
**What happened:** Six follow-ups from the catalog review of the Android/iOS seeding tests. (1) The two catalogs are meant to mirror each other, but iOS pinned a count (23) and nothing pinned Android's list at all, so a rename on one platform alone kept every check green. (2) Android had no size check whatsoever, since `CatalogSeededOnLaunchTest` compared against `SEEDS.size` itself. (3) The rename and icon-fix rules were only tested for today's single entry each, so a second entry could break the rule silently. (4) Both Android catalog tests replayed the seeding step by hand (`insertAll(SEEDS.map { PatchType(...) })`), which would drift from the callback without any failure. (5) Nothing proved the catalog step is harmless on a second open, though it runs on every launch. (6) `SeededCatalogueUITests` only checked that each seed was present, so a duplicate row still passed — the iOS counterpart of Android's exact-one count was missing.
**Resolution / decision:** (1) `shared/default-patches.csv` (name, icon key, badge; 23 rows) is now the one list both platforms' unit tests compare against — read as a unit-test resource on Android (`sourceSets["test"].resources.srcDir(rootProject.file("shared"))`, the same build-time copy as `FEATURES.md`) and bundled into both iOS test targets by XcodeGen (`path: ../shared/default-patches.csv`, `buildPhase: resources`, mirroring the app's `../FEATURES.md` entry). iOS's count test became a full comparison, which also covers (2) for Android. (3) Loops over every `RENAMES`/`ICON_FIXES` entry on both platforms: a rename's target is seeded, its old name is not, the two differ; an icon fix's keys differ and its seed carries the fixed key. (4) `AppDatabase` now owns the step's two halves — `applyCatalogFixes(db)` for the in-place SQL and `seedCatalog(dao)` for the insert-if-absent mapping — and `onOpen` is a two-line call to them, so the tests replay the code the callback runs instead of a copy of it. (5) New `CatalogReseedTest` (seeding twice adds no second row, every name still exactly once) and `SeederRenameTests.testASecondCatalogPassChangesAndSeedsNothing` (a second `applyCatalogFixes` renames nothing, re-keys nothing, misses nothing, so it saves nothing). (6) `SeededCatalogueUITests` counts, per name, the maximum of the exact static text and the combined cell in one snapshot; a row is one form or the other and duplicates sort beside each other, so one snapshot sees both — documented, since a mixed pair could in principle be missed. Rejected: sorting the fixture to scroll to each name in list order (a second O(n²) pass, and the app's sort order is not the fixture's). Also fixed the `android-instrumented-tests` comment, which still claimed only `Migration13To14Test` and `ExampleInstrumentedTest` run there, and noted in `SeederRenameTests` that the end-to-end ordering half is Android's alone (no iOS unit test may own a `ModelContainer` — 2026-07-18 — and a UI-test process cannot write a pre-rename row into the app's store).
**Not done, deliberately:** running the instrumented suite on a second API level (minSdk 26 or the CI image's level) — over an hour on hardware for a low-probability `onOpen`/`onCreate` difference; and pushing, so neither `android-instrumented-tests` nor `ios-ci` has seen these commits (`ios-ci` is the first real check on the iOS changes, which only parse-check here — no Xcode).
**Related metadata:** `shared/default-patches.csv` (new), `app/build.gradle.kts`, `app/src/test/.../DefaultPatchTypesTest.kt`, `app/src/main/.../data/AppDatabase.kt`, `app/src/androidTest/.../CatalogIconFixTest.kt`, `CatalogSeedSurvivalTest.kt`, `CatalogReseedTest.kt` (new), `ios/project.yml`, `ios/PatchTrackerTests/DefaultPatchTypesTests.swift`, `SeederRenameTests.swift`, `ios/PatchTrackerUITests/SeededCatalogueUITests.swift`, `codemagic.yaml`, `CLAUDE.md`, `PROGRESS.md`. No version bump (0.1.17).

### 2026-12-06 — A catalog-only edit now runs both CI workflows

**Type:** Decision
**What happened:** `shared/default-patches.csv` has been bundled into both platforms' unit tests since 2026-12-06, but neither Codemagic workflow's `changeset.includes` listed `shared/`. So an edit to that one file — a seed added, renamed or dropped, the thing both platforms' tests fail on if it diverges — triggered no build on either platform, which is exactly the case the catalog work was for. The `ios-ci` comment even says the filter skips "the whole build ... when nothing iOS-related moved", while that file is now iOS-related by definition.
**Resolution / decision:** Added `'shared/'` to `changeset.includes` in both `android-instrumented-tests` and `ios-ci`. `codemagic.yaml` is already always-watched (a workflow edit runs regardless), so the iOS filter now has two ways in. The *trigger* scope was deliberately left alone: `android-instrumented-tests` still auto-fires on `main` pushes only, so a catalog-only edit on a `freebuff/**` branch starts nothing on Android, while `ios-ci`'s `freebuff/**` pattern does cover that branch.
**Not done:** triggering `android-instrumented-tests` for `b548342`. The Builds API accepts `branch` or `tag`, never a commit SHA (docs.codemagic.io/rest-api/builds), so an arbitrary commit cannot be selected; no build of that commit exists either. The token used in the earlier session is no longer in the shell (fresh shell per command) and still needs rotating.
**Related metadata:** `codemagic.yaml`. No version bump (0.1.17).

### 2026-12-06 — The shared-catalog work ran on the emulator, via the Builds API

**Type:** Decision
**What happened:** `android-instrumented-tests` is the only place the whole `app/src/androidTest` source set runs on a fresh install, and it auto-fires only on `main` pushes, so the catalog test work stayed unverified there. Its `changeset` filter also lacked `shared/` until the commit before this one, so a catalog-only edit would have started nothing even on `main`.
**Resolution / decision:** Triggered it through the Builds API instead: `POST https://api.codemagic.io/builds` with `appId`, `workflowId` and `branch` (`freebuff/code-review-bugs-iphone-android`), token in `x-auth-token`. API-started builds ignore the yaml `triggering` block and take exactly one of `branch`/`tag` — never a commit SHA — so it built the branch head `e4d37f8`, which differs from `b548342` only in `codemagic.yaml`, `PROGRESS.md` and `NOTES.md` (identical `app/`, `gradle/` and `shared/`). Build `6b14d4e6d64911751f24e73d` is green in 5 m 48 s: `Launch emulator` 11.3 s, `Run instrumented tests` 5 m 18 s with `has_test_results: true`; its bundled JUnit XML reports 13 tests / 0 failures / 0 errors / 0 skipped (UTP `OK (13 tests)` in 33.7 s on API 34), and `CatalogSeededOnLaunchTest.launchingTheAppSeedsTheWholeCatalog` ran for real on the fresh emulator (25.1 s) rather than skipping as it does on the already-seeded tablet. The repo check run `Android Instrumented Tests (emulator)` landed on `e4d37f8` as `success`.
**Notes:** To build a *specific* commit rather than a head, push a throwaway branch at it first — the API has no SHA parameter. Keep the token shell-only (`x-auth-token`), never in a file or commit, and rotate it after it has been pasted in chat.
**Related metadata:** no repo files changed by the trigger; `PROGRESS.md`. No version bump (0.1.17).

### 2026-12-06 — Proving a changeset filter, and rotating the API token

**Type:** Decision
**What happened:** Adding `shared/` to both `changeset.includes` lists is a config change whose effect only appears on a later push, so it needed a shared-only push to prove rather than a reading of the yaml. And the API token had been pasted in chat twice by then, so it had to be rotated.
**Resolution / decision:** Pushed commit `8e1e1dd` on a throwaway branch (`freebuff/prove-shared-changeset`) that adds only `shared/.changeset-probe`. Exactly one check run appeared — `iOS CI (Simulator build + tests)` — and it is green (Codemagic build `6b14d854dbe73ff72bee884c`: simulator build 0:35, unit tests 2:44, UI tests 9:42). `android-instrumented-tests` started nothing because its `triggering.branch_patterns` is `main` alone; its `changeset` filter therefore cannot be exercised from any other branch, and an API-started build bypasses filters entirely, so only a push to `main` can prove it. The probe branch was deleted afterwards (locally and remotely).
**Token rotation:** Codemagic documents rotation as Revoke + Show in the UI; the same effect works from the API — `DELETE https://codemagic.io/api/v3/user/api-key` with `x-auth-token` returned **204**, and the revoked token then answered **401** on both `codemagic.io/api/v3` and `api.codemagic.io`. A fresh token appears under Account settings > API token > Show (rotation is destructive, so nothing is left valid until that click).
**Related metadata:** no persistent repo change beyond this log. No version bump (0.1.17).

### 2026-12-06 — Proving the Android changeset include on main

**Type:** Decision
**What happened:** The `shared/` include had been proven only on `ios-ci`, because a `freebuff/**` branch can never reach `android-instrumented-tests` (it triggers on `main` alone). Proving Android needed a shared-only push to `main`. Checking first showed `main` (`1c4ff46`) was a strict ancestor of the branch, 9 commits (22 files) behind `eb1ba82`, with no `shared/` directory and no `shared/` include — so a shared-only probe on `main` as it stood would have proven only the pre-fix behaviour.
**Resolution / decision:** With the user's authorization for the `main` push, fast-forwarded `main` to `eb1ba82` (`1c4ff46..eb1ba82`, no merge commit), then pushed `a4f39f5`, which adds only `shared/README.md` (the directory's own documentation, kept rather than reverted so `main` carries no throwaway file). That shared-only push started **both** workflows: `Android Instrumented Tests (emulator)` success (build `6b14dd2f`, 5m 50s) and `iOS CI (Simulator build + tests)` success (build `6b14dd2fdbe73ff72bee9bd0`) — the Android half is what this change was for.
**Side facts:** the full-changeset fast-forward push started both workflows too, but its Android run was `cancelled` mid-flight and its iOS run `skipped` while queued, both superseded by the probe push (`cancel_previous_builds: true`). `main` also runs GitHub's code-scanning `Analyze` jobs on every push, which no `codemagic.yaml` changeset filter touches. A queued macOS build can take several minutes before it posts its check run, so the iOS check appeared ~4 minutes after the Android one.
**Related metadata:** `shared/README.md` (new, on main), fast-forward `1c4ff46..eb1ba82`. No version bump (0.1.17).

### 2026-12-06 — The operator guide split into sheet prep and rep onboarding

**Type:** Decision
**What happened:** `docs/league-operator-setup.md` had grown by accretion: it interleaved the sheet work (create, script, deploy, test, price) with the per-rep work (mint, install, settings) and the season habits, in one flat 14-step list. Several changes had landed without it: the `DivisionFixes` tab was missing from the `initSheet` tab list entirely, the up-to-10-divisions field and the `Export anyway` warning were only half described, the app's no-prices model was implied rather than stated, and the `12-tabs-after-init.png`/`13-devices-tab.png` screenshots are older than the current tabs and columns.
**Resolution / decision:** Reworked it into three parts with continuous step numbers, so the screenshot manifest and every cross-reference still line up: **A** sheet prep (Steps 1–6), **B** rep onboarding (Steps 7–11), **C** running the season (Steps 12–15). Added the missing pieces rather than a changelog: `DivisionFixes` in the tab list, the correction habit and the troubleshooting row; the several-divisions rule (a blank award is filled only when exactly one is declared; several leave it blank, and exporting warns first); the app's no-prices rule stated in the sheet-vs-phone table and under Patch Types; the per-screen help/about buttons; `Sessions.uploadedAt` as the only progress signal; and the answer fields `lines`, `unpriced` and `skippedAwards`. The screenshot manifest now marks both older images as predating the tab and the two **Devices** columns. Rejected: re-capturing the screenshots (the browser panel is signed out of Google, and capturing them is a separate job) and a "what changed" changelog inside the guide (the guide is instructions; PROGRESS/NOTES carry the history).
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`. No version bump (0.1.17).

### 2026-12-06 — Documenting the Sessions tab's clear and review

**Type:** Decision
**What happened:** The reworked operator guide covered the Sessions tab's start / rename / set-current / export / sync, but not the two lifecycle actions beside the export: **Clear Patches for This Session** and **Review a backup**. Both exist in the app (`SessionDetailScreen` with its `Clear this session's patches?` confirm, `SessionReviewScreen`), and clearing is the one place the finalize lock is deliberately waived, so an operator could reasonably assume a finalized session is untouchable — or that clearing moves owed patches forward like an export does. Neither is true, and neither was written down.
**Resolution / decision:** Added **Step 12** to Part C, splitting the two: clearing deletes every award entry in the session (session kept, no other session touched, button disabled with no awards, irreversible without a `.zip`, still-owed patches included, allowed on a finalized session); a review only reads a backup (nothing written to live data, safe mid-season or while phones sync, shows the backup's dates and lines with status and repeat badges, cannot restore or re-send anything, and holds no prices). Chose a new step over a footnote under the export so the finalize-lock exemption is stated where an operator looks for it; renumbered the later steps 13–16 and moved every cross-reference and the screenshot manifest's pointer rather than leaving the numbering half-shifted. Rejected: folding review into the export step (they are separate buttons with opposite effects on the data, and one writes while the other only reads) and adding it to Part B (it is season work, not rep onboarding).
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`. No version bump (0.1.17).

### 2026-12-06 — The review action is a top-bar icon, and two screens can't be captured

**Type:** Decision
**What happened:** Step 12 called it "the review action on the Sessions tab", which reads like a button on a session's screen. In the app it is a top-bar icon on the Sessions *list* (`SessionListScreen`'s `Icons.Filled.FileOpen`, `SessionListView`'s `square.and.arrow.down`), with the label only in accessibility ("Open backup for review"), so an operator hunting for a labelled button on a session would not find one.
**Resolution / decision:** Named the exact icon and placement per platform in Step 12 and said neither shows text on screen. Added the clear confirmation and the review screen to the screenshot manifest's not-captured table with their reasons: the clear dialog only appears on a session that has awards, and a review needs an exported `.zip` plus the phone's own file picker (a system dialog the browser panel can't drive), so both stay described in words rather than captured. Rejected: capturing the clear dialog from a scratch sheet (it needs awards, i.e. a real or test upload, the same blocker as the Report/Prices rows) and substituting a mock-up of the review screen (it would have to invent a backup's contents).
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`. No version bump (0.1.17).

### 2026-12-06 — The session screen's three other actions had no place in the guide

**Type:** Decision
**What happened:** Step 12 documented clearing and reviewing, and the Sessions-tab list in FEATURES.md mentioned renaming, setting current and deleting, but the operator guide never said where any of the three lived, what they look like, or what stops them — an operator would hunt for a "Delete" button on the Sessions list rather than behind the trash icon on the session's own screen.
**Resolution / decision:** Documented all three from `SessionDetailScreen`/`SessionDetailView`: rename and delete are **top-bar icons** (pencil / trash) on the session's screen and set-current is a button in its body; rename and delete use their own dialogs (**Rename Session** with Save/Cancel; **Delete session?** with Delete/Cancel), delete is gated behind the current-session and not-exported guards (both plain **OK** dialogs), and set-current has no confirmation at all. Recorded what the code does on delete beyond the row: `PendingSync.clear` and `SessionSyncState.clear` for the session, so the guide says its pending-upload and last-sync records go too. Also retitled the step, since a title about clearing and reviewing only would hide the new section. Rejected: putting these on the Sessions list description or in Step 13 (they act on a session, not on the sheet).
**Related metadata:** `docs/league-operator-setup.md`, `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt`, `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`. No version bump (0.1.17).

### 2026-12-06 — Auditing the steps that weren't the session screen: what the guide left out

**Type:** Decision
**What happened:** Steps 1–11 and 13–16 had never been checked against the app's own actions. The sheet-side steps matched (the menu is only **Add rep…** and **Refresh reports**, and those are Steps 7 and 13), but the phone-side steps documented only the happy path for reporting: no way to fix or delete an award, nothing about adding or deleting players/teams/patch types, nothing about the CSV summary dialog or the share-a-night feature, and no mention that a deleted built-in patch type comes back.
**Resolution / decision:** Added what the code actually does, platform differences included: **patch types** can be added (Android `+` "Add patch type"; iOS `+` "Add patch type") and edited (Android pencil labelled **Rename**, iOS "Edit patch type"), but **only Android deletes** one — the iOS patch-types screen and form have no delete at all (checked: no `deletePatchType` or delete action anywhere in `ios/PatchTracker/UI/PatchTypes`), so the guide says iPhone/iPad can't. The delete is also undone for a *standard* patch at the next launch because seeding re-inserts missing seeds by name on both platforms (`AppDatabase.seedCatalog` / `DefaultPatchTypes.applyCatalogFixes`), while the award records it deleted are gone — documented, because it looks like a bug otherwise. **Awards** can be edited (tap the row → `Edit Patch Award`) and deleted (`Delete patch award?`), but exporting locks them from both, so the guide points at `Voids` for a post-export correction. **Settings** has an Android-only **Patch Award Photos** switch (new photos only, disabled with no SD card). **Roster** additions cover the import result dialog (added/skipped/warnings) and the one-team-per-division, 8-player, slot-1-captain rules that live in `TeamEditScreen`/`TeamEditView`. **Share the night's awards** (selection mode → `ShareSummaryDialog` "Edit Share Text" → system share sheet, text on the clipboard and photos attached) is described as a social post that sends nothing. Also recorded the player/team deletes' consequences and two new troubleshooting rows, and added the roster rules to the season checklist. A later check against iOS corrected the share paragraph: `PatchListView.performShare` does copy the summary (`UIPasteboard.general.string`) and attach the photos, but as orientation-repaired **file URLs**, not `UIImage`s, and `ShareTextItemSource` **withholds the text from Facebook** (its extension crashes on text + images in one activity-items array), so the iPhone shares photos only to Facebook and the clipboard copy is the caption. The summary is `Patch awards! 🎉` plus *player (team) — patches*, with no player number on either platform. Rejected: turning the operator guide into a phone manual (it stays reporting-focused — settings like the photo switch get one sentence), and listing the share feature under Step 13 (it's a rep's night activity, not a sheet habit).
**Related metadata:** `docs/league-operator-setup.md`; sources `ui/patchtypes/PatchTypesScreen.kt`, `ui/components/SettingsDialog.kt`, `ui/patches/PatchListScreen.kt`, `ui/patches/PatchEditScreen.kt`, `ui/patches/SharePatchAwards.kt`, `ui/components/CsvImportResultDialog.kt`, `ui/players/PlayerEditScreen.kt`, `ui/teams/TeamEditScreen.kt`, `data/AppDatabase.kt`, `ios/PatchTracker/UI/PatchTypes/PatchTypesView.swift`, `ios/PatchTracker/UI/Patches/PatchListView.swift`, `ios/PatchTracker/UI/Patches/PatchEditView.swift`, `ios/PatchTracker/Data/Seeder.swift`. No version bump (0.1.17).

### 2026-12-06 — The guide points at the manifest rather than repeating it

**Type:** Decision
**What happened:** Step 12 and Step 14 quote the clear, review and delete dialogs in full, but the guide never said where those wordings are recorded for a reader who wants to check them against a screen — `docs/screenshots/README.md`'s not-captured table. While wiring the pointer up, the session delete turned out to have no row there at all, so "Delete session? is in the same table" would have been false.
**Resolution / decision:** Linked the table from both steps instead of restating it (Markdown link to `screenshots/README.md` plus the section title, not an anchor — GitHub's em-dash anchor is fragile), and added the missing **Delete session?** row to the manifest: it only appears on an exported session with awards that isn't current. Deliberately left the two dialogs that can precede it (**"Can't delete the current session"**, **"Export this session first"**) out of the table and out of the pointer sentence, rather than claiming they were recorded there. Rejected: dropping the wording from the guide and keeping it only in the manifest (the guide is meant to be readable on its own), and adding a **Rename Session** row (not a destructive dialog; its wording is still quoted in Step 12).
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`. No version bump (0.1.17).

### 2026-12-06 — The intro points at the table instead of counting screens

**Type:** Decision
**What happened:** The guide's "Which screenshots this guide uses" note said *"Two screens are only described in words"*. That was true when the manifest's not-captured table had two rows; it has ten now (Google consent, test answer, the `Report`/`Prices`/`Duplicates` row, the clear confirmation, the review screen, **Delete session?**, the three phone deletes, **Edit Share Text**), so the sentence understated the table and would go stale again with each row.
**Resolution / decision:** Dropped the count and pointed at the same table Steps 12 and 14 already link, keeping one clause on what the screens are (a popup-window consent, a sandboxed test answer, phone dialogs that are not the Google UI). Rejected: restating the current count (obsolete the next time a row is added) and moving the paragraph into the manifest (a reader decides from the intro whether a screen exists at all before following any step).
**Related metadata:** `docs/league-operator-setup.md`. No version bump (0.1.17).

### 2026-12-06 — Audited the guide's numbers against the code

**Type:** Decision
**What happened:** Both docs state counts, and two had gone stale without anyone noticing: Step 8 called the seeded catalog **33 patches** (it is 23 — `DefaultPatchTypes.SEEDS`/`.seeds` and `shared/default-patches.csv` agree), and the intro note said **one** screenshot was older than the current sheet when the manifest marks two (`12-tabs-after-init.png` for the missing `DivisionFixes` tab, `13-devices-tab.png` for the header's `playerNumber`/`divisions`).
**Resolution / decision:** Corrected both, and re-derived every other count rather than trusting it: Part A's six steps, Part B's five, nine sheet tabs (`SHEETS` in `Code.gs`), eight `Devices` columns, five app tabs, eight players per team, ten division codes, four test-upload lines, three phone deletes and the 200 KB `maxBytes` limit all still matched. Left the per-file "older than the current sheet" notes in the manifest alone and kept the list of older files in one place (the intro), so a third stale screenshot needs one sentence changed, not a count plus a list in two files. Rejected: dropping the number from the Step 8 sentence entirely (a rep comparing their phone against the guide benefits from knowing how many to expect) and marking screenshots as current by re-capturing them (the machine cannot sign into Google, so a fresh capture is the operator's to take).
**Related metadata:** `docs/league-operator-setup.md`, `docs/screenshots/README.md`; sources `data/DefaultPatchTypes.kt`, `ios/PatchTracker/Data/DefaultPatchTypes.swift`, `shared/default-patches.csv`, `web/apps-script/Code.gs`. No version bump (0.1.17).

### 2026-12-10 — Bold titles stayed bold on the rows a shorter report reused

**Type:** Bug
**What happened:** The owner saw two bold rows about halfway down the `Report` tab with nothing to explain them. The Report (and each rep tab) is rewritten in place, and `clearContents()` empties cells but **does not clear formatting**. Every refresh bolds its own title and header rows — and the report changes length as lines are added, voided or fulfilled — so a bold title from the previous refresh stayed bold on whatever row happened to land there this time. The two the owner saw were last refresh's owed-block title and header, now sitting on data rows.
**Resolution / decision:** Each writer now resets the grid's font weight to `normal` (`sh.getRange(1, 1, sh.getMaxRows(), width).setFontWeight('normal')`) after `clearContents()` and before writing, then bolds only the rows it wrote this run. Applied to `writeReport_` and `writeRepTab_`, which share the cause. The harness's fake sheet now records bold rows per sheet and does not clear them on `clearContents` (matching Sheets), so a test can prove a shorter refresh leaves no stale bold: `Code.test.js` bolds the expected rows only (rows 1 and 4 plus each block's title and column header). Rejected: bolding only the header rows and not the titles (the titles are what make a long tab readable), and tracking the previous write's height in a script property (the grid reset is one call and cannot drift).
**Related metadata:** `web/apps-script/Code.gs`, `web/apps-script/harness.js`, `web/apps-script/Code.test.js`, commit `1debb58`'s follow-up. No version bump (0.1.18).

### 2026-12-10 — A date cell comes back as a Date, not the text that was written

**Type:** Platform quirk
**What happened:** The Date earned columns showed `Tue Jun 02 2026 00:00:00 GMT+0100` instead of a day. `refreshReport` read the cell as `String(row[col.dateEarned])`, and Sheets parses a `YYYY-MM-DD` string it recognises into a real date value — `String()` on that gives the long form with a time. The same raw value fed the duplicate key and `priceFor_`, so a parsed cell could also miss its price and fail to match another rep's duplicate.
**Resolution / decision:** Added `dateText_` (beside `compare_`): a date value becomes `YYYY-MM-DD` from its own day, and text is cut at the first ten characters, so an ISO timestamp is covered too. Every read of the column now goes through it, and the normalised value is what the duplicate key and the price lookup see. Rejected: formatting the `Lines` column as plain text (`@`) on write — every read of the column would still have to cope with a sheet that already holds parsed dates, and the owner can retype a cell anyway.
**Related metadata:** `web/apps-script/Code.gs`, `web/apps-script/Code.test.js`. No version bump (0.1.18).

### 2026-12-10 — One sorted list per block, and formatting recorded as rows are pushed

**Type:** Decision
**What happened:** The owed block was added as counts, then a list under it; the repeat block was added the same way afterwards. Each addition copied the shape of the last one — the division sort appeared four times, every block re-declared two row-number variables used only for bold text, and every push carried a six-cell row of empty strings.
**Resolution / decision:** Four small helpers now carry the repetition: `divisionOf_` names a line's division (`no division` when it has none, so no caller uses `|| 'no division'` twice), `compareDivisions_` is the one place the "`no division` last" rule lives, `sortByDivision_(lines, withinDivision)` sorts a list with it and takes the block's own order as a second comparator, and `countBy_` tallies a list by key. `oweTotal`/`repeatTotal` are the list lengths — a count can no longer be summed separately from the rows it describes. `title()` and `header()` push a block's heading and record its 1-based row in a `bold` array as they go, so the formatting loop reads that array instead of twelve hand-built calls, and rows are pushed short and padded to the seven-column width once before writing. Deliberate effect: **By session**'s title and header are bold like the other blocks', where before they were the only plain headings — the helpers made consistency the default and special-casing it would have cost more than it was worth. Rejected: extracting a generic "write a block(title, header, rows, total)" function (the four blocks differ in per-division subtotals, two-marker rows and message wording, so the abstraction would need callbacks for each and would hide more than it saved).
**Related metadata:** `web/apps-script/Code.gs` (`writeReport_` and the four helpers above it), `web/apps-script/Code.test.js`. Verified cell-for-cell against the previous generator on three fixtures. No version bump (0.1.18).

### 2026-12-10 — Every repeat on the live sheet reads unpaid, and that is the data, not a misread

**Type:** Other
**What happened:** The owner saw all 16 repeats on the live `Report` marked `unpaid` and asked whether the phones send "not paid" when the $1 had been collected. Checked the sheet: one session, uploaded 2026-12-10 by iOS 0.1.18 (11), 129 lines, and **every** `feePaid` cell is `FALSE` — not blank, not `TRUE`. Checked both phones' code: Android puts `line.repeatFeePaid` into the payload (`SyncPayload.kt`), iOS does the same (`SyncPayload.swift`), the sheet writes `feePaid ? 'TRUE' : 'FALSE'` from `patch.feePaid`, and both list screens offer **Collect $1** on an unpaid repeat, which sets the mark and clears `syncedAt`/`syncs` so the session is sent again. None of that is broken.
**Resolution / decision:** No code changed. The repeats are all dated on or before 2026-11-24, and the $1 mark only arrived in the app on 2026-12-04 (`8de3fb9`), so those lines carry the database default `false` — no fee was ever recorded for them to send. The sheet is reading the flag correctly; `false` means "not recorded as collected", and until a rep ticks **Collect $1** and re-syncs, the report will say unpaid. The open question is a policy one, not a bug: should a repeat recorded before the mark existed count as paid (as the restore path does for a missing `feePaid` key, `RestorePlan`/`RestorePlan.swift`), or stay unpaid until a rep confirms? Left as unpaid, because the conservative reading cannot overstate money collected. A new repeat entered from now on is settled by the gate that blocks awarding it until the box is ticked.
**Related metadata:** `web/apps-script/Code.gs` (`refreshReport` fee read), `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt`, `ios/PatchTracker/Data/SyncPayload.swift`. No version bump (0.1.18).

### 2026-12-10 — A repeat with no fee mark but handed over counts as paid

**Type:** Decision
**What happened:** Every repeat on the live Report read `unpaid`. All 16 predate the $1 mark (2026-12-04), so their lines carry the database default and iOS 0.1.18 sends that default honestly. The sheet stores only `TRUE`/`FALSE`, so it cannot tell "no fee decision was ever recorded" from "the rep recorded it unpaid" — and the old rule (`feeCell !== '' && truthy_`) also read a **blank** cell as unpaid, the opposite of what the README and the restore path (`RestorePlan`/`RestorePlan.swift`: a missing key means paid) say.
**Resolution / decision:** Two readings were possible: count a pre-mark repeat unpaid until a rep confirms, or count it paid as a restore does. Chosen: **paid when there is no mark and the repeat was handed over** (`awardedAtTime` or a `fulfilledDate`). That combination is only reachable for a pre-mark line, because since 2026-12-04 both phones refuse to mark a repeat awarded — or fulfil one — until **$1 collected** is ticked, and an owed repeat can be saved without it. A blank fee cell now counts as paid too, matching the documented rule and the restore. A repeat the phone records as unpaid that is still owed keeps the unpaid marker, because that is the one a rep can still settle with **Collect $1**. Rejected: a date cutoff on `dateEarned` before 2026-12-04 (it would mark a genuinely unpaid repeat paid whenever an old award is entered now — exactly the 694/5180 line, earned 2026-10-08 and still owed), and adding a "no decision" value to the phones' payload (a schema change and a migration to fix numbers the sheet can already reason about).
**Related metadata:** `web/apps-script/Code.gs` (`refreshReport`), `web/apps-script/Code.test.js`, `web/apps-script/README.md`, `docs/league-operator-setup.md`. No version bump (0.1.18).

### 2026-12-10 — Two-device sync: designed, planned, deliberately not built

**Type:** Decision
**What happened:** The owner asked how one rep's tablet and phone could stay in step on one shared
token. Today both devices upload to the same sheet and an upload **replaces** the whole session, so
if the same session exists on both, the second upload erases the first one's lines. `Restore from
the league report` only adds sessions the phone does not have, so it can never update one both hold.
Two designs were worked up and each was reviewed against the code: a per-line merge (line ids, an
edit stamp per line, sheet-side upsert, a `Deletions` tab, `schema: 2`, a migration on each phone)
and a stale-upload guard (one install id per phone, two columns appended to `Sessions`, a refusal
with a three-way choice on the phone).
**Resolution / decision:** The guard is the chosen route because it costs far less — no Room
migration, no SwiftData change, no schema bump — and it stops the only real data loss, while the
per-line merge buys nothing extra unless one session is genuinely edited on both devices between
syncs. Both documents are in the repo, reviewed and corrected: the guard's spec and plan
(`docs/superpowers/specs/2026-12-10-stale-upload-guard-design.md`,
`docs/superpowers/plans/2026-12-10-stale-upload-guard.md`) and the parked per-line design and plan
(`…two-device-sync-design.md`, `…two-device-sync-per-line-merge.md`). **The owner then chose to hold
off entirely and watch how the app behaves with several testers before any further updates**, so no
code was written and no phone or sheet was touched. The guard is the documented next step; the
per-line merge stays behind it as the fallback for a rep who does edit one session on both devices.
**Related metadata:** `PROGRESS.md` (Next action), `web/apps-script/README.md` (Next steps),
`docs/superpowers/specs/`, `docs/superpowers/plans/`. No version bump (0.1.18).

### 2026-12-10 — The new-rep guide ships without its pictures

**Type:** Decision
**What happened:** The owner asked for a step-by-step guide for new, non-technical reps, with
screenshots of both the Android and iPhone apps. This workspace has **no connected phone or
tablet** (`adb devices` is empty, no emulator image is installed) and **no Xcode, simulator or
iPhone**, so no app screenshot can be taken here. The operator-guide pictures in
`docs/screenshots/` are all browser shots of Google Sheets and Apps Script, not the app.
**Resolution / decision:** Wrote the guide anyway (`docs/getting-started.md`), complete and plain
enough to follow with no pictures, and put an image link at every step pointing at the exact file
name it needs: `app-android-NN-<step>.png` beside `app-ios-NN-<step>.png`. `docs/screenshots/README.md`
now lists all 30 files with what each must show, plus the rule that they use test players, a fake
token and a scratch report link — a real token in a public repo is a real key to the league's sheet.
A dropped-in file appears in the guide with no edit, so the pictures can land later without
rewriting prose. Rejected: drawing mock screens as placeholders (they would mislead a first-time
rep about what the app looks like) and leaving the steps without image slots (the file names are
the capture checklist).
**Related metadata:** `docs/getting-started.md`, `docs/screenshots/README.md`, `README.md`,
`docs/tester-install.md`. No version bump (0.1.18).

### 2026-12-10 — iPhone guide pictures are taken by CI, on a simulator

**Type:** Decision
**What happened:** The new-rep guide needs 15 iPhone/iPad pictures and this workspace is Windows:
Xcode and the iOS Simulator exist only on macOS, and no iPhone is attached. The Android half was
photographed on the owner's tablet. Two ways to get the iPhone half were possible — the owner runs
the app in Xcode on a Mac, or a CI job drives the simulator.
**Resolution / decision:** A UI test, `NewRepGuideScreenshots`, on the macOS runner `ios-ci` already
uses. It seeds made-up league data (`--uitest-seed-guide-data`: Dana #11111, Sam #22222, Jamie
#33333, team Sharks 012, session Fall 2026, three awards with one owed), blanks League Reporting
with `--uitest-reset-guide-reporting` plus empty launch-argument values, walks the screens and
attaches one picture per screen under the guide's own file names. A workflow step exports the
attachments (`xcrun xcresulttool export attachments`), captures picture 01 as a simulator home
screen (an app cannot screenshot its own icon), renames the files with
`ios/scripts/rename-screenshot-attachments.py`, and publishes `ios/Screenshots/*.png` as an artifact
so no Codemagic login is needed. The filled-in settings picture types an obviously fake link and
token, so no real key exists anywhere in the pipeline. Rejected: seeding a real-looking token (it
would sit in a screenshot forever), and driving the file exporter's document picker for the Export
picture (system UI, slow and flaky in CI — the same conclusion NOTES 2026-12-04 reached). Consequence
to remember: the pictures are **not** in the repo until a green build's artifact is downloaded and
copied into `docs/screenshots/`, and pictures 13 and 14 are the same session screen.
**Related metadata:** `ios/PatchTrackerUITests/NewRepGuideScreenshots.swift`,
`ios/PatchTracker/Data/Seeder.swift`, `ios/PatchTracker/App/PatchTrackerApp.swift`,
`ios/scripts/rename-screenshot-attachments.py`, `codemagic.yaml`,
`docs/screenshots/README.md`, `docs/getting-started.md`. No version bump (0.1.18).

### 2026-12-10 — The guide is also a PDF manual

**Type:** Feature (docs)
**What happened:** A rep asked for a printable copy. `docs/getting-started.md` is Markdown with 25
pictures, and this machine has no pandoc, no Python-Markdown and no WeasyPrint — only Chrome.
**Resolution / decision:** `docs/build-manual.py` converts the Markdown itself (headings, lists,
tables, blockquotes, inline code, links, pictures), writes a styled A4 page, and prints it with the
Chrome that is installed, so nothing has to be installed and the Markdown stays the only source.
Pictures are grouped into one row per step: Android left, iPhone right, with the alt text as a
caption, so a step and both phones stay on one page. `git` keeps the PDF and ignores the generated
HTML. Rebuild with `python docs/build-manual.py` after a guide or picture change.
**Rejected:** adding a Markdown library to the machine (a dependency for one file), and a
hand-written Python PDF (re-typesetting by hand, and the tables and lists would drift from the
Markdown). Also rejected for the page numbers: a PDF library to stamp them afterwards, and
splitting the content into fixed-height pages by hand (it would change the layout).
**Page numbers:** Chrome's command line prints either no footer or its own header with the file
path. `docs/print-pdf.mjs` instead drives the same Chrome over its debugging port and calls
`Page.printToPDF` with a footer template (`Page N of M`, centred, 8 pt), so the pages can be cited
from a printed copy. Node 21 and newer have `WebSocket` built in, so nothing is installed; without
node, `build-manual.py` falls back to the plain print and says the pages have no numbers. Checked by
decoding the footer of every page stream: 1…16 of 16, with the layout unchanged at 16 pages and 25
pictures.
**Related metadata:** `docs/build-manual.py`, `docs/print-pdf.mjs`, `docs/getting-started.pdf`,
`.gitignore`, `docs/getting-started.md`. No version bump (0.1.18).

### 2026-12-10 — Build 154's iPhone pictures: ten kept, five rejected

**Type:** Bug (test) + partial result
**What happened:** The first `ios-ci` run with `NewRepGuideScreenshots` passed (131.9 s) and
published all fifteen names, but five pictures did not show what the guide needs. 01 was the Apple
logo: the workflow's home-screen shot ran before the simulator had drawn it (71 KB against
150–400 KB for a real screen). 07 was the award form with the number pad up and nothing picked. 12
showed the fake link but no token. 13 and 14 were the League Reporting sheet again, because the
**Done** tap missed and the next tab tap landed on the sheet. The names also still carried Xcode's
`_0_<UUID>` suffix, so `rename-screenshot-attachments.py` matched nothing.
**Resolution / decision:** Publish the ten good pictures and leave the five placeholders, rather
than shipping wrong screens into a guide for non-technical reps. Each cause is fixed: the icon shot
is retried until it passes 100 KB, the test finds the player box and the patch picker by identifier,
types the token by identifier, closes the sheet with a retry loop before the next step, and scrolls
the control into view before its picture. The rename script now strips the UUID suffix itself, and
`import-ios-screenshots.py` matches a file by the step name it starts with, so either naming works.
**Rejected:** editing the five pictures by hand (a picture of a screen must be the screen), and
re-running before fixing the causes (a macOS build per guess).
**Not checked:** the fixes have not compiled or run — no Swift toolchain here. The next `ios-ci` run
is their first test, and it should also be the run that fills the five gaps.
**Related metadata:** `ios/PatchTrackerUITests/NewRepGuideScreenshots.swift`, `codemagic.yaml`,
`ios/scripts/rename-screenshot-attachments.py`, `docs/screenshots/import-ios-screenshots.py`,
`docs/screenshots/app-ios-*.png`, `docs/getting-started.md`. No version bump (0.1.18).

### 2026-12-10 — The iPhone screenshot test stops guessing

**Type:** Change
**What happened:** `NewRepGuideScreenshots` had never compiled, let alone run, and it was written
from guesses: it looked for `app.textFields.firstMatch` on the award form (a form with several text
fields), tapped a bare `Dana` when the suggestion row reads `Dana (#11111)`, hunted the patch picker
by placeholder text, and leaned on `sleep` for every transition. One moved control would have cost
the whole run, on a machine nobody watches.
**Resolution / decision:** Four accessibility identifiers in the app, no behaviour change:
`playerLookupField`, `patchPicker`, `reportURLField`, `reportTokenField` (the settings page already
had `restoreButton` and `syncNowButton`, which the test now uses too). The test waits for the
control it is about to tap (15 s, 60 s for the first tab) instead of sleeping, clears a field before
typing so no remembered value reaches a picture, closes the keyboard by Return then by key label,
scrolls up to four times to reach the lower controls, pins the language with `-AppleLanguages (en)`,
and keeps a visible-label fallback for every identifier. Each step stays guarded, so a screen that
moves costs one picture, not the run.
**Rejected:** fixing the test after the first CI log (a macOS run per guess), and driving the app
through the seed only (the pictures have to match the screen a rep actually sees).
**Not checked:** no Swift toolchain on this Windows machine, so neither the app nor the test has been
compiled since; the first `ios-ci` run on a commit under `ios/` is what proves them. Only the
bracket balance and the fifteen picture names were checked locally.
**Related metadata:** `ios/PatchTrackerUITests/NewRepGuideScreenshots.swift`,
`ios/PatchTracker/UI/Components/PlayerLookupField.swift`,
`ios/PatchTracker/UI/Patches/PatchEditView.swift`,
`ios/PatchTracker/UI/Components/SyncSettingsView.swift`. No version bump (0.1.18).

### 2026-12-10 — Three Android guide pictures are drawn, not photographed

**Type:** Decision
**What happened:** Twelve of the fifteen Android pictures in `docs/getting-started.md` were
screenshots from the owner's tablet. The other three are the League Reporting page (11 empty, 12
filled in) and the page with the Restore button (15), and that page on this tablet shows the owner's
real report link, name, player number and divisions. A screenshot of it cannot go in a public repo,
and typing a made-up token to photograph the filled-in state would overwrite the real one — which
cannot be recovered, because the sheet keeps only its SHA-256 hash.
**Resolution / decision:** Draw the three from the real screen instead of photographing them, on the
owner's own suggestion. `docs/screenshots/render-android-settings.py` keeps the real screen's layout
and colours, paints each field's interior with that field's own fill colour, and writes the values
back: 11 the app's own hint (`https://script.google.com/macros/s/…/exec`) and an empty token box, 12
a clearly fake link (`…/FAKE-not-a-real-id/exec`) and a masked token, 15 the hint texts `12345`,
`Dana` and `012, 034` with the **Restore from the league report** button. The guide and
`docs/screenshots/README.md` both say those three carry made-up values, so nobody mistakes them for
a device's own screen. The script is committed, takes the source screenshot and output folder as
arguments, and was checked to reproduce the three files byte for byte from the source it was made
from. Rejected: leaving the three as placeholders (a rep reading the setup section has nothing to
match the screen against), and generating them from scratch (the font and spacing would not match
the other twelve pictures). Replace them with real screenshots when a device with blank League
Reporting settings is free.
**Related metadata:** `docs/screenshots/render-android-settings.py`,
`docs/screenshots/app-android-{11,12,15}-*.png`, `docs/getting-started.md`,
`docs/screenshots/README.md`. No version bump (0.1.18).
### 2026-12-10 — The manual's Contents list gives each part's page

**Type:** Feature (docs)
**What happened:** The PDF manual has a footer (`Page N of 16`), but its Contents page was a bare
list of eleven links, so a printed copy still had to be flipped through to find a part.
**Resolution / decision:** The numbers come from the PDF, not from a guess. `docs/print-pdf.mjs`
now prints with `Page.printToPDF`'s `generateDocumentOutline`, so Chrome writes a bookmark for every
heading; `docs/build-manual.py` prints once without numbers, reads each heading's page out of that
outline, writes the numbers into the Contents rows (a dotted leader and the number on the right),
prints the finished PDF, and then checks every number against the finished PDF's own outline — it
prints again if adding a number moved a heading, and stops with an error if any entry has no number.
Chrome names a heading that crosses a page twice in the outline, so `tidy_title` keeps one copy. Two
prints per build (a few seconds each, on the Chrome that is already installed), and the bookmarks are
a side benefit for a PDF reader. Layout is otherwise untouched: 16 pages, 25 pictures, the
`Page N of 16` footer, one row of pictures per step. Rejected: typing the numbers in by hand (they
go stale at the next guide edit), a PDF library to stamp or post-process them, and CSS
`target-counter()` for cross-references (Chrome does not support it).
**Not checked:** the PDF is printed headless, and a headless Chrome draws its PDF viewer blank, so
the Contents page was checked in the same CSS rendered as HTML, not as a PDF page. Every number was
compared with the finish PDF's outline; the alignment of the numbers in the printed page was not
looked at.
**Reviewed and cut:** re-read once it worked. The two prints stand: Chrome knows a heading's page
only after it has printed, and its outline is the only page map it writes, so there is no one-print
version; the parser's three parts are each needed to turn a destination like `[31 0 R]` into a page
number (object list, page tree, destination). What came out was the bookkeeping around them: a
Contents row now raises when it has no page (instead of `write_html` returning its output so `main`
could count blank spans), the finished outline is compared with `==` (instead of merging two dicts
by hand), and a run that never settles stops with an error instead of a warning. Kept on purpose:
the octal branch of `pdf_text` (never runs for these titles, but it makes the decoder correct) and
`tidy_title` (Chrome names a heading twice when it starts a page, as parts 4 and 11 do).
**Code-shaped link text:** `[`tester-install.md`](tester-install.md)` printed as raw markdown,
because `inline()` split code spans before it looked for links, so the link never matched and its
pieces were escaped as text. Links and pictures are now cut out first, with code and bold applied
inside each piece. Checked: no `[...](...)` left anywhere in the generated HTML, 17 links and 25
code chips, and both the intro sentence and the problem-table row render.
**Related metadata:** `docs/build-manual.py`, `docs/print-pdf.mjs`, `docs/getting-started.pdf`.
No version bump (0.1.18).

### 2026-12-10 — Shorter cover title, so the bookmark is one line

**Type:** Other
**What happened:** Chrome writes the PDF's heading outline from the headings it printed, and its
name for the cover was "Patch Tracker — first steps for anew rep": the h1 wrapped onto two lines,
and Chrome joined them with no space.
**Resolution / decision:** The title is now `Patch Tracker — first steps`. The cover draws it at
30pt, where the old 42-character title took more than the 180mm text width and wrapped; the new one
fits one line, so the outline entry is clean. "for a new rep" stays in the cover's subtitle ("A
step-by-step manual for league reps"), so nothing is lost for the reader. Checked: the rebuilt
manual's outline lists `Page 1  Patch Tracker — first steps`, and the manual is still 16 pages with
25 pictures and the same Contents page numbers (2, 4, 6, 7, 7, 9, 10, 12, 13, 14, 16). The cover
was looked at as HTML in headless Chrome, not as a printed PDF page.
**Related metadata:** `docs/getting-started.md`, `docs/getting-started.pdf`. No version bump
(0.1.18).

### 2026-12-10 — Part titles no longer appear twice in the PDF bookmarks

**Type:** Platform quirk
**What happened:** The PDF's bookmark (outline) list showed parts 4 and 11 twice, as one entry whose
title read "4. Start a session4. Start a session". The two copies were inside a single `/Title`
string, so Chrome had collected the heading's text twice, not written two entries.
**Resolution / decision:** The space above a part title was `margin-top: 9mm`. When that margin fell
on a page break, Chrome put the margin on the old page and the text at the top of the next, and the
outline title picked up the text from both places. The space is now `padding-top: 9mm` with
`margin-top: 0`, plus `break-inside: avoid`, so the title's box stays on one page. Measured: only
titles at the top of a page (y≈792) were doubled, and which ones doubled changed with the layout (a
run with no Contents numbers doubled part 6 instead), so it follows the page break, not the part.
Tried and rejected: dropping `page-break-after: avoid` (part 11 stopped, part 4 still doubled, and a
title could then sit alone at the foot of a page), `break-after: avoid` and `break-after:
avoid-page` (no effect), removing the heading's border (no effect).
**Side effect:** part 1 used to start at the foot of page 2, right under the Contents rows; it now
starts page 3, and the Contents numbers are 3, 4, 6, 7, 7, 9, 10, 12, 13, 14, 16. Still 16 pages,
25 pictures, `Page N of 16` footer, and every number matches the finished PDF.
**Removed:** `tidy_title`, which hid the doubled title by cutting it in half. With the cause fixed it
never fires; if a title doubles again the build now stops on that Contents row ("no page number for
the Contents entry …") instead of printing a title cut in the wrong place.
**Not checked:** the PDF pages themselves (headless Chrome draws a blank PDF viewer). The Contents
area and the gap above a part title were looked at in the HTML.
**Related metadata:** `docs/build-manual.py`, `docs/getting-started.pdf`. No version bump (0.1.18).

### 2026-12-12 — One trash button clears every team, and the roster rows do not lean on the cascade

**Type:** Decision
**What happened:** Teams accumulated across a season with no way to empty the list, so the end of a
session left the rep deleting teams one at a time. Teams are not session-scoped (`Team` holds only a
name and a division), so this had to be a plain "clear the list" action rather than anything tied to
a session.
**Resolution / decision:** A red **trash** button in the Teams top bar (Android `TeamListScreen`, iOS
`TeamListView`) asks "Delete all teams?" with the count and deletes every team. It sits on the Teams
tab, not on a session screen: a session screen would imply the deletion only affects that session,
which is not true. Players, patch awards and patch types stay — a team is only who plays in what
division, and the per-award division is a column on the award, not a reference to a team. Both
platforms also drop the division filter, because a filter left over from the cleared teams would
hide the first new one. The Android button appears only while teams exist; iOS disables it instead
of hiding it, so the toolbar does not reflow.
`TeamDao.clearAll()` deletes `team_members` and then `teams` inside one `@Transaction` instead of
running a bare `DELETE FROM teams` and trusting the two `onDelete = CASCADE` foreign keys. A roster
row left behind would silently keep that player out of the team picker for that division in the next
season, which is the kind of failure nobody reports — the test can only see it because the rows are
deleted explicitly. `ClearAllTeamsTest` (in-memory Room, on a device) pins it: both teams and all
three roster rows go, the two players, the award and the patch type stay, and the same player can
join that division again directly afterwards.
**Not checked:** the button and its dialog were never opened on a device — the owner's tablet was in
use at the time, so nothing was tapped. iOS is unverified beyond reading, as usual without Xcode.
**Related metadata:** `app/.../data/TeamDao.kt`, `PatchRepository.clearAllTeams`, `TeamListScreen.kt`,
`ios/.../UI/Teams/TeamListView.swift`, `app/src/androidTest/.../ClearAllTeamsTest.kt`, `FEATURES.md`
(Teams → Delete all teams). No version bump (0.1.18).

### 2026-12-13 — The roster pull script comes back, and its numbers get three rules

**What happened:** The owner asked for the script that pulls all players and teams off
league.poolplayers.com, with three rules for the files it writes: teams must carry their division
as 3 digits and their players in order with the captain first, and player numbers must lose the
league part (`321`) without losing leading zeros. The script was not in this checkout: it was
added in `d72b641` on branch `freebuff/bff18ae53397fb964c0cd83e` and last changed in `0d454fe`,
and it was never merged to `main`, so the copy the owner remembered on another computer had no
counterpart here.

**Resolution / decision:** Restored `import/pull-roster.js` and wrote a new `import/README.md`
for this league, then changed the script:
- Numbers keep their zeros because they are built as **strings** — `memberNumber.slice(3)` on
  `32100574` gives `00574`, where any `Number()` round-trip would drop all three. A number that
  is not `321` + 5 digits is left out of the file and named in a console warning, instead of being
  silently cut to 5 characters the way the old `slice(-5)` did.
- A division is `padStart(3, '0')` on the number the API returns, so `14` becomes `014` and a
  value that already arrives as `014` is unchanged. A division that is not 3 digits is a warning,
  because the app refuses the row.
- The roster order is the site's own, with the captain moved to the front **only when the API
  marks one**. The API shape is not documented anywhere in this repo, so the script tries
  `isCaptain`, then `captain`, then the plain roster, and the first query that does not error is
  used for every division (division 1's rosters are reused, so the probe costs nothing). When no
  flag exists the run still works and the console says the captain is the site's first name, so
  nobody assumes it was checked. Rejected: asking for a captain field unconditionally — a field
  the API does not have fails the whole query and leaves the owner with no files at all.
- `localeCompare` was a real bug: it collates, so `'00999'.localeCompare('00007')` is negative and
  the players file came out `00999, 00007, 00012 …`. Plain `<` / `>` comparison sorts the strings
  as written. This is the kind of thing only a run shows — it type-checks and looks right.

**Not checked:** the live site. It needs the owner's login token, which this session does not have,
so the script was run against a stub API in a throwaway Node harness (deleted afterwards): a roster
with the captain flagged second, a bye team, `14` and `3` as division numbers, and numbers
`32100574` / `32100007` / `32100321`. The harness now lives only in this entry's description — if
the script changes again, rebuild it rather than trusting a green run that proved a stub.

**Found by asking the live API (2026-12-13):** the site's GraphQL endpoint answers **without a
login** for `league(slug:)`, its sessions and its divisions, so the league and division list could be
checked for real from this machine: `https://league.poolplayers.com/lakeosceola/divisions` is league
1486 **Lake and Osceola APA**, with sessions `Spring 2027` (141) and `Fall 2026` (140), and its
division numbers already arrive as 3-character strings (`"014"`, `"060"`), so the `padStart(3,'0')`
is a guard rather than a fix. `division(id:).teams.roster` is the part that needs the token and
answers `FORBIDDEN: You are not allowed to access this data.` without one. The captain field is
**`teamCaptain`** on the roster's `Player` type — not something to guess: a wrong field name comes
back as `Cannot query field "isCaptain" on type "Player". Did you mean "teamCaptain"?`, which is how
it was found, because `__type` introspection is disabled. The script now asks for `teamCaptain`
first, moves that player to `player1`, and keeps the older names as fallbacks. When every roster
shape fails, the thrown message now carries the site's own reason and says a permission error means
"log in and reload", instead of asking whether the token is valid.

**Confirmed by the owner against the site (2026-12-13):** the console said *106 of 106 teams* had the captain moved to `player1`, and the two teams whose name does **not** match `player1` were right: `Oscar's Team T-9` is captained by Andrew Johnson and `Will Power T-2` by Peggy Wojnicki. So a team name is not a guide to the captain and the earlier name-prefix check was the thing that was wrong, not the file. The console line was reworded because it called every team "moved": it now says how many of how many teams have the marked captain in `player1`, and how many of those were moved from further down the site's list, which distinguishes "the mark was read" from "the order happened to match". A team the site marks with two captains is now a warning.

**A divisions setting, so nobody cuts the files down by hand (2026-12-13):** `DIVISIONS` at the top of `pull-roster.js` (default `['066', '682', '684']`, the owner's own) narrows the pull before any roster request is made, so a three-division pull costs three requests instead of thirteen. It is checked after the divisions are fetched and before the roster probe, which is why `pad3` had to move above the fetch — a helper used before its `const` line is a temporal-dead-zone error that would only show at run time, not in `node --check`. Naming is `spring-2027-066-682-684-players.csv` with `[]` giving the old full-pull names, so a narrow pull beside a full pull cannot overwrite it; the players file is built from the chosen rosters, so it holds only those players without a second filter. A named division missing from the session is a warning, and none of them matching stops the run and lists what the session has, because a silent empty pull would look like a broken site. Rejected: filtering after the pull (same requests, more memory) and a prompt for the codes (the owner runs this repeatably and wants the file to say what it pulls).

**Related metadata:** `import/pull-roster.js`, `import/README.md`. No app change, so `FEATURES.md`
and the version stay as they were (0.1.18).

### 2026-12-13 — Delete all players, and why it cannot be the teams reset with a different table

**What happened:** The owner asked for a delete-all button on the players list, matching the one the Teams
tab got for the end of a session.

**Resolution / decision:** The Teams reset deliberately keeps players and awards; the Players reset cannot,
because a patch award belongs to a player. So the button deletes the awards too, and the dialog says so in
the same words the single-player delete uses ("every patch record for that player"). The one design choice
worth recording:
- **`PlayerDao.clearAll()` deletes in order inside a `@Transaction`** — `patch_award_lines`,
  `patch_award_events`, `team_members`, `players` — instead of one `DELETE FROM players` and letting the
  three `onDelete = CASCADE` keys do it. Same reason as `TeamDao.clearAll()`: the cascades are correct
  today, but an explicit order is a readable statement of what the operation means, and a leftover roster
  row is invisible until a player cannot be rostered in a division next season.
- **The orphaned award photos are cleaned up straight after**, which the teams reset never needed. Every
  award is gone, so every file in the award-photo folder is unreachable — without the scan, clearing a
  season's roster would silently leave hundreds of JPEGs on the phone, and the existing cleanup only runs
  on session export. Android reuses `cleanUpOrphanedAwardPhotos` and **joins the delete `Job` first**:
  `clearAllPlayers()` is fire-and-forget on `viewModelScope`, and the same ordering trap as the export
  path applies — a scan that runs first would read the still-referenced paths and delete nothing. iOS
  deletes through SwiftData's cascade rules and calls `PhotoStorage.cleanUpOrphanedAwardPhotos`.
- **Android hides the trash while the roster is empty; iOS disables it.** Copied from the Teams screens on
  purpose: the two platforms already differ there and matching each platform's own precedent beats making
  them agree in a feature that is not about toolbars.

**Checked on the tablet (2026-12-13):** `ClearAllPlayersTest` passes (1 test, 0 failures) and the button and dialog were driven by hand: two made-up players, the dialog's count and text, **Cancel** keeping them, **Delete** emptying the list and hiding the trash, and the database back to 0 players with 23 patch types. Its first run failed on the test's **own** last assertion — it expected the re-added player to be on the team again, but the team stays with an empty roster, which is the correct outcome. Worth remembering when writing a bulk-delete test: the surviving parent is emptied, it does not get its child back.

**Related metadata:** `PlayerDao.clearAll`, `PatchRepository.clearAllPlayers`,
`PatchTrackerViewModel.clearAllPlayers`, `ui/players/PlayerListScreen.kt`,
`ios/.../UI/Players/PlayerListView.swift`, `app/src/androidTest/.../ClearAllPlayersTest.kt`, `FEATURES.md`
(Players → Delete all players). No version bump (0.1.18).

### 2026-12-13 — Codemagic goes manual-only, and the guide gets the players reset

**What happened:** Two requests: no Codemagic build may start unless the owner asks for one, and the new-rep
guide must cover the new players delete-all button, then the PDF must be rebuilt.

**Resolution / decision:**
- **The push triggers are gone, and so are the changeset filters.** `ios-ci` (main, `freebuff/**`) and
  `android-instrumented-tests` (main) were the only two workflows that fired on a push. Removing the trigger
  alone would have left a trap: `when.changeset` is evaluated for a manually started build too, and against a
  last-build baseline a hand-started run can be skipped as "nothing Android/iOS changed" — a build that is
  asked for and quietly does not run. A manual workflow has no filter to need, so both blocks went with the
  triggers. `native-ios-unsigned` keeps its `ios-unsigned-*` tag trigger: the tag is the request, and it is the
  only way an unsigned `.ipa` gets built without a Mac here.
- **This reverses PROGRESS.md 2026-12-03**, which added the `ios-ci` push trigger because a manual-only iOS
  workflow let pushes land unverified. The trade is now the other way: macOS minutes are spent only when
  asked for, and an iOS change stays unverified until somebody starts `ios-ci`. The next iOS change must not be
  called "verified" on the strength of a green push.
- **The guide paragraph sits in part 9, after the teams reset, not in a new numbered part**, for the same
  reason the teams paragraph did: renumbering parts 10 and 11 would move every Contents number and every
  bookmark for one short section. The PDF rebuild moved part 10 from page 14 to page 15 and the Contents list
  follows it, because `build-manual.py` reads the numbers from the PDF's own outline rather than a typed list.
- **The PDF text was checked in the PDF**, not only in the Markdown. Chrome puts every glyph behind a
  `ToUnicode` map, so a byte search finds nothing; a hand-written CMap decoder timed out on this file, and
  `pypdf` (installed for the check) read it straight back: page 14 carries the steps, page 15 the warning and
  `Export the session first`.

**Related metadata:** `codemagic.yaml`, `docs/getting-started.md` (part 9), `docs/getting-started.pdf`.
No app change, so no version bump (0.1.18) and no `FEATURES.md` change.

### 2026-12-13 — The unsigned iPhone build reaches the release, replacing a same-named older one

**What happened:** The owner downloaded the `ios-unsigned-0.1.18-3` build to
`C:\Users\james\Downloads\PatchTracker-0.1.18-b11.ipa`, which closes the last open item from the players
reset: the `.ipa` that Codemagic built could not be fetched or attached from here before.

**Resolution / decision:**
- **The release already had a file with that exact name, and it was the wrong one.** `PatchTracker-0.1.18-b11.ipa`
  was attached on 2026-12-10 at 3,590,698 bytes. The new file is 3,601,597 bytes. Size alone is weak evidence, so
  both archives were opened and their `PatchTracker` binaries searched: the new one contains "Delete all players?",
  "every patch record for them", "Delete all teams?" and "Teams lose those players"; the old one contains none of
  them. Both carry 0.1.18 / build 11 / iOS 17.0, so a tester could not tell them apart by version.
- **The old asset was deleted, not kept beside the new one**, because the name is generated by Codemagic from the
  version and build number and cannot be changed. Two assets with one name is not possible, and a renamed file
  (`…-players.ipa`) would drift from what the build produces and from what the release notes call it. The cost is
  that any copy downloaded before 2026-12-13 is silently the old build — so both the notes and the tester guide now
  give the byte size to check.
- **The tester guide checks the Players trash, not the Teams one.** The old instructions said "look for the Teams
  trash to prove it is the new build"; every build that has the Teams button may still lack the Players one, so the
  Players button is the stricter test. Both are described.
- **`docs/tester-install.md` no longer tells testers to ask the owner for the `.ipa`.** It links the release asset
  directly, which is now the newest file.

**Related metadata:** release `v0.1.18` (asset replaced, notes edited), `docs/tester-install.md`. No app change, so no
version bump (0.1.18 / build 11) and no `FEATURES.md` change.

### 2026-12-17 — An MVP pull script for 1st and 2nd place in each division

**What happened:** The owner asked for a browser script like `import/pull-roster.js` that lists
the players sitting in the 1st or 2nd place MVP spot in their division: name, player number,
skill level and division.

**What the site's API has (found live, 2026-12-17):** the MVP tab at
`/<league>/divisions/<divisionId>/mvp` is rendered from `division(id:) { mvp { … } }`. The
`MVP` type has `id active programTitle playersToDisplay notes numberOrPercent
minimumMatchesToQualify`, `tiers { id tierName beginningSkill endingSkill players(qualified,
limit) }` and `players(qualified, limit)` (the "All Skill Levels" table). Player fields
`id displayName memberNumber skillLevel matchesPlayed matchesWon member { id }` sit on the
`Player` interface; `matchesNeededToQualify pa ppm rank` exist only on `EightBallPlayer` and
`NineBallPlayer`, so they are selected through inline fragments as the site's own query
does. The site queries with `qualified: true` by default (the "Qualified" view) and
`qualified: false, limit: 2000` for its "All" filter. `division.mvp` needs the login like the
rosters: without a token the API validates the query and answers FORBIDDEN at
`division.mvp` ("You are not allowed to access this data."), which is how the query shape was
checked from here. Introspection is disabled, so the site's own JS bundle (chunk
`7d284739c03756578959.js`) was read for the query AST; field names were then checked against
the live API one by one.

**Decision — rank is per Skill Level Grouping (tier), not per division.** APA Divisional MVPs
are the top finishers in each skill-level tier in a division (e.g. 8-Ball SL 2-3, 4-5, 6-7;
9-Ball SL 1-3, 4-5, 6-9), which is exactly what the site's MVP page lists in its tier tables.
So the script reads `mvp.tiers[].players` only and keeps players whose `rank` is in
`PLACES` (`[1, 2]`). `mvp.players` (the combined all-skill-levels table) is used only as a
fallback when a division sends no tiers; mixing it in normally would add players who are not
1st or 2nd in their tier. Qualified rankings are used (`qualified: true`), matching the
page's default view, so unqualified players (rank null or not returned) never appear.

**Design choices:**
- Same shell as `pull-roster.js` (logged-in token from `localStorage`, session picker, gql
  helper, batches of five divisions, `DIVISIONS` filter with 3-digit padding). The first
  division is fetched alone so a permission error stops with one clear message instead of a
  partial file; later division failures are warnings and that division is skipped, as is a
  division with no active MVP program (`mvp` null or `active === false`).
- Player numbers use the same 321-strip and 5-digit rule as the roster pull. Unlike the
  roster pull, a bad member number is kept as sent with a warning, not dropped: the player
  still holds a 1st/2nd place in the file.
- Output columns: `name,playerNumber,skillLevel,division,divisionName,tier,rank` (the four
  asked-for fields plus the division name and the place so the row can be checked). One CSV
  `spring-2027-mvp.csv`, or `spring-2027-066-682-684-mvp.csv` when `DIVISIONS` narrows it.
- Rows are de-duplicated per division and player (keeping the better rank), sorted by
  division, tier starting skill, rank, then player number; CSV escaping and plain-string
  sorting are copied from the roster pull (no `localeCompare`, so leading zeros stay in
  order).

**Checked:** `node --check import/pull-mvp.js` and a throwaway Node harness against a stub
GraphQL API (deleted afterwards) covering: ranks 1 and 2 kept in two tiers, 3rd and null-rank
players dropped, tier-name fallback from skill numbers, number stripping and leading zeros,
bad-number warning while keeping the row, inactive program warning, one failing division
listed in warnings, no-tiers all-levels fallback, CSV quoting of a name with double quotes,
file name and sort order. The exact MVP query was also sent to the live API and passed
validation (it returned only the expected FORBIDDEN without a token).

**Not checked:** a real logged-in run. There is no site token on this machine, so the script
has never seen a live MVP response; the owner should run it once in the browser and compare
the table against the site's MVP page. If the owner's account cannot open a division's MVP
tab, the script will stop on the first division and show the site's message.

**A silent stop gets a visible reason (2026-12-17):** The owner ran `import/pull-mvp.js` and got
nothing, not even the session prompt. The top-level async IIFE had no rejection handler, so an
error thrown before `prompt()` (no token, stale token, network error, wrong league) only made a
rejected promise, which a console can hide. Fixed with an explicit `.catch` that prints
`MVP pull failed: <message>` with `console.error`, shows an alert with the same message, and
stores `window.mvpPull = { error }`. A cancelled prompt (`prompt()` returns null) now stops
quietly with `MVP pull: stopped. No session picked.` instead of `Session "null" not found.`, an
unknown session name lists the sessions the league has, and the first lines `MVP pull: starting.`
and `MVP pull: league "…", session "…".` show that the paste ran. `import/README.md` says what
each line means and what to check if nothing at all appears (console context, red error at the
bottom). Checked: `node --check import/pull-mvp.js`, and a throwaway Node harness against a stub
API (deleted): happy path still 2 rows and the file name, missing token and API error both alert
with the reason, cancelled prompt logs stopped and no alert. Not checked: a real logged-in run.

**Related metadata:** `import/pull-mvp.js`, `import/README.md` (**MVP pull** section). No app
change, so no `FEATURES.md` change and no version bump (0.1.18).

### 2026-12-17 — The MVP pull covers every division in the session

**What happened:** The owner ran `import/pull-mvp.js` and it worked, but the file held only the
five divisions from the roster pull's `DIVISIONS` list (`066`, `682`, `684`, `692`, `694`).
They want every player in every division of the Lake & Osceola league.

**Resolution / decision:** `DIVISIONS` in `import/pull-mvp.js` now defaults to `[]`, which the
script already reads as "every division in the session" — the full list the league's
`divisions(session:)` query returns. A full pull is named `spring-2027-mvp.csv` (no division
numbers); listing divisions still narrows the pull and puts their numbers in the file name.
The script still asks for the session first; the divisions are the ones in that session.
`import/pull-roster.js` was not changed; it keeps the owner's own edit on that line.

**Checked:** `node --check import/pull-mvp.js`. The `[]` path was already covered by the earlier stub harness (all divisions chosen, no division numbers in the name), so no new harness was written. The owner then ran it in the browser against the live site and said it worked perfectly (2026-12-17), so both the earlier silent-stop fix and the all-divisions pull are confirmed live. The owner also confirmed `import/pull-roster.js` works perfectly; its `DIVISIONS` list is the owner's own edit naming the five divisions `066`, `682`, `684`, `692`, `694`.

**Related metadata:** `import/pull-mvp.js`, `import/README.md`. No app change, so no
`FEATURES.md` change and no version bump (0.1.18).
