# Patch Tracker

A native Android app (Kotlin + Jetpack Compose) for a local APA (American Poolplayers
Association) pool league. It tracks the patches players earn — who earned what, in which
session and division, on what date, and whether the patch was handed over at the time or is
still owed (with later fulfillment tracking).

## Features

- **Patch awards** — one entry per player per session can hold several patches, each with its
  own Awarded/Owed status and fulfillment date; optional photo of the player with their patches.
  The first award of a patch in a session and division is free, and each repeat costs the
  player $1 — the rep records the $1 before the repeat can be marked awarded (the mark is
  carried in the league sheet, so a restored phone keeps it).
- **Players & Teams** — a league roster (unique 5-digit player numbers) and teams (name,
  3-digit division, up to 8 players, captain in slot 1), with one-team-per-division-per-player
  enforcement.
- **Sessions** — each round of play is a session; the app tracks a "current" session, and a
  finished session can be exported to a self-contained `.zip` backup (data + photos), which also
  finalizes/locks it. Backups can be reopened read-only for review.
- **League report sync & restore** — any session can be sent to the league's online (Google
  Sheet) report, sending only what changed since that session's last successful sync (or nothing,
  with "Nothing to sync"), and a replacement phone can restore what it last sent.
- **Patch catalog** — ships with the real APA patch catalog (each with its own icon), self-heals
  on launch, and supports custom patch types with a captured photo.
- **CSV bulk import** for players and teams, with per-row skip-and-report validation.
- **Filters** on the Patches and Teams lists, a "Repeat" indicator for duplicate awards, and
  multi-select sharing of awards through the system share sheet.
- **In-app help** on every screen, rendered from [`FEATURES.md`](FEATURES.md).

See **[FEATURES.md](FEATURES.md)** for the full, plain-language feature guide.

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Room (SQLite) · Navigation-Compose · Coil.
`minSdk` 26, `targetSdk`/`compileSdk` track Android 14. No DI framework; a single shared
`ViewModel` talks to one `PatchRepository`. Package root `com.prolocity.patchtracker`.

## Building

Requires the Android SDK and JDK 17. From the repo root (Windows uses `gradlew.bat`):

```bash
./gradlew.bat :app:assembleDebug        # build the debug APK (app/build/outputs/apk/debug/)
./gradlew.bat :app:compileDebugKotlin   # fast compile-only check
./gradlew.bat :app:testDebugUnitTest    # JVM unit tests
./gradlew.bat :app:lintDebug            # Android lint
```

## Repository docs

- **[FEATURES.md](FEATURES.md)** — end-user / league-rep feature guide (also shown in-app).
- **[CLAUDE.md](CLAUDE.md)** — architecture overview and developer conventions.
- **[NOTES.md](NOTES.md)** — dated log of design decisions and notable fixes.
- **[PROGRESS.md](PROGRESS.md)** — current state and per-session progress log.
- **[docs/league-operator-setup.md](docs/league-operator-setup.md)** — click-by-click guide for the league operator: one Google Sheet, its Apps Script, tokens per rep and the league report. Screens to capture are listed in [docs/screenshots/README.md](docs/screenshots/README.md).
- **[docs/getting-started.md](docs/getting-started.md)** — plain-language first steps for a new rep: your first players, your first session, your first patch, and where the report link and device token go. Pictures for both phones are listed in [docs/screenshots/README.md](docs/screenshots/README.md).
- **[docs/tester-install.md](docs/tester-install.md)** — install steps for the current test build: the release APK for Android, and the unsigned iPhone/iPad build with the Sideloadly steps and the 7-day re-sign rule.

## Status

Pre-release. The app uses `fallbackToDestructiveMigration()` for schema gaps that don't yet have
a real migration, since there is no production data to preserve.
