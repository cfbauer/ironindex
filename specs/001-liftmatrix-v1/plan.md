# Implementation Plan: Lift Matrix v1

**Branch**: `001-liftmatrix-v1` | **Date**: 2026-11-24 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-liftmatrix-v1/spec.md`, with exact behaviour in
[`docs/liftmatrix-spec.md`](../../docs/liftmatrix-spec.md) ("Detail §n") and [`docs/seed-data.md`](../../docs/seed-data.md).

## Summary

Lift Matrix is an offline-first, single-user workout and body-tracking log for Android 10 and later. The first release
covers User Stories 1–7 and 12: logging, exercises, personal records, history with copy and move, local backup, restore
(replace or add) and export, routines, timers, and FitNotes import. Stories 8–11 ship in later updates on the same data
model.

Technical approach: a **Kotlin Multiplatform** project with a shared core and a native Android app.
- The shared core holds the database, migrations, domain rules, backup and CSV logic. These are platform-neutral
  (Constitution III) and reusable by the later iOS app.
- The Android app holds the Jetpack Compose UI and the Android-only services: rest timer foreground service, workout
  timer notification, WorkManager backup, Google authorisation and Drive.
- SQLDelight owns the schema and versioned migrations (`PRAGMA user_version`). Foreign keys with cascades enforce
  "no orphaned rows".
- Each multi-step operation runs as one transaction.

## Technical Context

**Language/Version**: Kotlin 2.x (latest stable when the project starts, pinned in the version catalog), JVM target 17.

**Primary Dependencies**: Kotlin Multiplatform; Jetpack Compose (Material 3) and Navigation Compose; SQLDelight 2.x;
kotlinx-coroutines; kotlinx-datetime; AndroidX DataStore (Preferences, multiplatform); Koin (dependency injection);
WorkManager; Google Identity Services Authorization API (Drive scopes); Ktor client (Drive REST v3). Exact versions and
rationale: [research.md](research.md).

**Storage**: Local SQLite through SQLDelight (Android driver now, native driver for iOS later). Preferences in DataStore.
Backup is a byte copy of the database file with a `settings` snapshot table (Detail §13).

**Testing**: kotlin.test in `commonTest`, run on a JVM target with the SQLite JDBC driver for fast database tests.
SQLDelight migration verification plus fixture-database upgrade tests. Compose UI tests and the Accessibility Test
Framework checks in instrumented tests. Macrobenchmark for the performance criteria. Android lint and detekt.

**Target Platform**: Android 10 (API 29) minimum; compile and target SDK at the latest stable level. iOS is later and
out of scope for this plan, except that shared code must not depend on Android APIs.

**Project Type**: Mobile app (Kotlin Multiplatform: shared library plus Android application).

**Performance Goals**: Measured on the reference phone (a mid-range Android phone about 4 years old) with the
reference history (10 years, about 100,000 sets):
- cold start to today's log under 2 s (SC-002)
- day switch, exercise open and set save under 300 ms (SC-003a)
- backup and restore under 15 s (SC-003b)
- graphs, breakdown and rep-max grid under 1.5 s (SC-003, in the release that ships analysis)

**Constraints**:
- Fully offline except Google Drive backup and sign-in.
- No advertising or billing SDKs.
- All user-facing text in string resources.
- Accessibility baseline FR-095 to FR-099: TalkBack, 200% text, 48 dp targets, 4.5:1 contrast, colour never the only
  signal.
- Unencrypted backup with a personal-data notice.
- Every multi-step write is atomic.

**Scale/Scope**:
- One user; up to about 100,000 sets, 102 seeded exercises and 18 tables.
- About 45 screens and dialogs across 12 stories, 8 of them in the first release.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design.*

| Principle / rule | How the plan complies | Pre | Post |
|---|---|---|---|
| I. Offline-first, local data | Only Drive backup and Google authorisation use the network. No analytics, ads or billing SDKs in the dependency list. Data stays in the app's private storage. | Pass | Pass |
| II. Data integrity | One SQLDelight `transaction {}` per multi-row operation. Foreign keys are on, with `ON DELETE CASCADE` where an owner exists. Polymorphic and sentinel references (set comments, default bar, comma-joined grid favourites) are cleaned up in the same transaction, and an orphan-audit test covers them ([data-model.md](data-model.md)). `user_version` comes from SQLDelight's schema version. | Pass | Pass |
| III. Backup compatibility | The backup is a plain SQLite file (WAL checkpoint, then copy, then add `settings`). Restore validates the file, refuses newer versions, and migrates older ones in a temporary copy before the swap ([contracts/backup-file.md](contracts/backup-file.md)). A FitNotes file is converted in the same temporary copy, and *Add workouts* merges in one transaction, so the live database is untouched on any failure ([contracts/fitnotes-import.md](contracts/fitnotes-import.md)). Format code lives in `shared/commonMain`. | Pass | Pass |
| IV. Spec-driven | Behaviour is taken from `docs/liftmatrix-spec.md`. Indexes, foreign keys and the column types in data-model.md are storage details, not behaviour changes. Any behaviour question found during build goes into the detail spec's Clarifications section. | Pass | Pass |
| Platform code behind interfaces | `shared/commonMain/.../platform` defines the timer, scheduler, notifier, file, authorisation, Drive and clock interfaces, with Android implementations in `androidApp` ([contracts/platform-interfaces.md](contracts/platform-interfaces.md)). | Pass | Pass |
| Strings and locale | Interface strings in Android resources. Seeded names are data shown from the stored English `name` in v1, with `builtin_key` kept for later translation. Dates and numbers use locale formatting, and parsing accepts the locale's decimal separator. | Pass | Pass |
| Test-first business logic | PR detection, estimated 1RM, plate search, unit conversion, migrations and restore get failing tests first in `shared/commonTest` (tasks are ordered so). | Pass | Pass |
| Migration test per schema change | `verifySqlDelightMigration` plus fixture-DB upgrade tests from each previous version. | Pass | Pass |
| Lint before merge | Android lint and detekt gate the CI workflow. | Pass | Pass |
| Accessibility and performance gates | The v1.1.0 constitution makes these mandatory. The spec defines the targets (SC-002–SC-003b, SC-010, FR-095–FR-099), and the plan enforces them through Macrobenchmark and Accessibility Test Framework checks in CI. | Pass | Pass |


## Project Structure

### Documentation (this feature)

```text
specs/001-liftmatrix-v1/
├── plan.md              # This file
├── research.md          # Phase 0: technology decisions
├── data-model.md        # Phase 1: tables, keys, cascades, validation, state
├── quickstart.md        # Phase 1: build, test and validation guide
├── contracts/           # Phase 1: external formats and platform interfaces
│   ├── backup-file.md
│   ├── fitnotes-import.md
│   ├── csv-export.md
│   ├── share-text.md
│   ├── drive-backup.md
│   └── platform-interfaces.md
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks), not created here
```

### Source Code (repository root)

```text
settings.gradle.kts
gradle/libs.versions.toml                 # pinned versions
shared/                                   # Kotlin Multiplatform library (android + jvm targets; ios later)
├── src/commonMain/kotlin/app/liftmatrix/core/
│   ├── db/                               # database factory, driver setup, seeding, transactions
│   ├── data/                             # repositories (sets, exercises, routines, comments, history…)
│   ├── domain/
│   │   ├── records/                      # PR detection, recompute, estimated 1RM
│   │   ├── units/                        # kg↔lbs, distance, locale number parsing
│   │   ├── plates/                       # plate loading search
│   │   ├── routines/                     # apply day / populate types
│   │   ├── history/                      # copy, move, delete history
│   │   ├── stats/  goals/                # counted sets, aggregates (later release)
│   │   └── timers/                       # rest/workout timer state machines (platform-neutral)
│   ├── backup/                           # create, validate, restore, settings snapshot
│   ├── export/                           # CSV and share-text formatters
│   ├── prefs/                            # typed preference keys and defaults (Detail §14)
│   └── platform/                         # interfaces implemented per platform
├── src/commonMain/sqldelight/app/liftmatrix/db/  # *.sq schema and queries
├── src/commonMain/sqldelight/migrations/          # *.sqm versioned migrations
├── src/commonTest/kotlin/                # test-first domain, repository and backup tests
├── src/jvmTest/resources/fixtures/       # databases of each released schema version
└── src/androidMain/kotlin/               # Android SQLite driver, DataStore file location
androidApp/
├── src/main/kotlin/app/liftmatrix/android/
│   ├── ui/ home/ training/ exercises/ categories/ routines/ calendar/ settings/ backup/
│   │      (later: analysis/ goals/ body/ plates/)
│   ├── ui/components/                    # accessible reorder list, pickers, dialogs, set row
│   ├── service/                          # RestTimerService (foreground), WorkoutTimerNotifier
│   ├── work/                             # AutoBackupWorker (later release)
│   ├── drive/                            # authorisation + Drive REST client (later release)
│   └── platform/                         # implementations of shared platform interfaces
├── src/main/res/values/strings.xml       # all user-facing text, built-in names by key
└── src/androidTest/kotlin/               # Compose UI, accessibility checks, end-to-end stories
benchmark/                                # Macrobenchmark + baseline profile module
tools/refdata/                            # generator for the 100,000-set reference history
```

**Structure Decision**: Kotlin Multiplatform with `shared` (platform-neutral core) and `androidApp` (UI and Android
services), plus `benchmark` for SC-002 to SC-003b. `shared` also targets the JVM so that domain and database tests run
fast on a laptop and in CI. An iOS target is added to `shared` when iOS work starts, with no change to `commonMain`.
Features from Stories 8–11 get their packages in later releases, but their tables exist in schema version 1.

## Release Slicing

| Release | Stories | Gate criteria |
|---|---|---|
| 1 (first public) | 1–7, 12 | SC-001, SC-002, SC-003a, SC-003b, SC-004–SC-007, SC-009–SC-012 |
| Update A | 8 Analysis and goals | SC-003 plus Story 8 scenarios |
| Update B | 9 Body tracker | Story 9 scenarios |
| Update C | 10 Plate and calculators | Story 10 scenarios |
| Update D | 11 Drive backup | SC-008 plus Story 11 scenarios |

Schema version 1 contains every table. Release 1 hides the entry points of unreleased features. The welcome dialog
still sets measurement units, because they are seeded in release 1.

## Complexity Tracking

No constitution violations to justify.
