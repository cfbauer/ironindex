---

description: "Task list for IronIndex v1"
---

# Tasks: IronIndex v1

**Input**: Design documents from `specs/001-ironindex-v1/`: [plan.md](plan.md), [spec.md](spec.md),
[research.md](research.md), [data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md).
Exact behaviour is in [`docs/ironindex-spec.md`](../../docs/ironindex-spec.md) (cited as "Detail §n") and
[`docs/seed-data.md`](../../docs/seed-data.md). Visual design is the Claude Design canvas "IronIndex"
(<https://claude.ai/artifact/GAM6zgdahUvRgHm6tD7GuP>; read `project/canvas.json`, then each board's
`project/<Board>.dc.html`). Use its **IronIndex screens** page (`ironindex2`) for screens and its **IronIndex tokens**
page (`tokens`) for tokens; ignore the **IronIndex v1** page (early drafts). PNG exports of the screens are in
`docs/design/IronIndex-png/`, for anyone who can't open the canvas. The detail spec decides behaviour, the comps decide
layout, wording and look, and the canvas wins over a PNG; raise any conflict rather than guessing.

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/ (all present).

**Tests**: Included. The constitution requires test-first business logic (PR detection, estimated 1RM, plate
calculator, unit conversion, migrations, backup restore), a migration test per schema change, and accessibility and
performance gates. Test tasks marked "write first" MUST fail before the implementation task that follows them.

**Organization**: Tasks are grouped by user story. Release 1 is Phases 1–10 plus the release-gate tasks in Phase 15.
Phase 10 is User Story 12 (FitNotes import and the restore choices), added on 2026-12-09 and numbered after the
P3 stories because it came later. Phases 11–14 (Stories 8–11) ship in later updates on the same schema.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: the user story the task belongs to (US1–US12)
- Every task names the file it creates or changes

## Path Conventions

Kotlin Multiplatform layout from plan.md:

| Short name | Path |
|---|---|
| shared main | `shared/src/commonMain/kotlin/app/ironindex/core/` |
| shared tests | `shared/src/commonTest/kotlin/app/ironindex/core/` |
| schema | `shared/src/commonMain/sqldelight/app/ironindex/db/` |
| android main | `androidApp/src/main/kotlin/app/ironindex/android/` |
| android tests | `androidApp/src/androidTest/kotlin/app/ironindex/android/` |

Task descriptions use the full paths.

## Cross-cutting rules for every UI task

- Every icon-only control has a content description. Every target is at least 48 dp (FR-095, FR-097).
- Every drag-to-reorder list also offers Move up / Move down actions (FR-096).
- All text is in `androidApp/src/main/res/values/strings.xml`. Layouts reflow at 200% font scale with no clipping
  (FR-097). Colour is never the only signal (FR-099).
- Colours, type, shapes and spacing come only from the theme tokens (task "Compose theme" in Phase 2).
- Entry points for features not in the current release are hidden, not disabled (spec Assumptions).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Gradle project, modules, tooling and CI.

- [X] T001 Create the Gradle multi-module project with modules `shared`, `androidApp`, `benchmark` and `tools:refdata` in settings.gradle.kts and the root build.gradle.kts
- [X] T002 Pin all dependency versions from research.md (Kotlin 2.x, Compose BOM and Material 3, Navigation Compose, SQLDelight 2.x, kotlinx-coroutines, kotlinx-datetime, DataStore Preferences, Koin, WorkManager, Ktor client, Identity Services, sqlite-jdbc, Macrobenchmark, Accessibility Test Framework, detekt) in gradle/libs.versions.toml
- [X] T003 Configure the `shared` module in shared/build.gradle.kts: targets `android` (AGP 9 `com.android.kotlin.multiplatform.library` plugin, with host tests in `androidHostTest`) and `jvm`, SQLite 3.18 dialect (API 29 ships SQLite 3.22), SQLDelight database `IronIndexDb` (package `app.ironindex.db`, `verifyMigrations = true`, schema output directory), and no Android dependencies in `commonMain` (contracts/platform-interfaces.md, Rules)
- [X] T004 Configure the Android app in androidApp/build.gradle.kts: application id `app.ironindex` (placeholder, research R13), debug build type with `applicationIdSuffix = ".debug"` and a distinct launcher label (for example "IronIndex Debug") so debug and release builds install side by side, minSdk 29, compile and target SDK at the latest stable level, Compose enabled, dependency on `:shared`
- [X] T005 [P] Add detekt configuration in config/detekt/detekt.yml and Android lint configuration (warnings as errors for accessibility and hard-coded text) in androidApp/lint.xml
- [X] T006 [P] Add the pull-request CI workflow from research R12 (`:shared:jvmTest`, `:shared:verifySqlDelightMigration`, lint, detekt, instrumented tests on API 29 and latest-API emulators), plus a dependency check that fails the build if an advertising or billing SDK is on the classpath (FR-003, Constitution I) in .github/workflows/ci.yml
- [X] T007 [P] Add the nightly and pre-release Macrobenchmark workflow in .github/workflows/benchmark.yml
- [X] T008 [P] Add Gradle and Android build outputs (`build/`, `.gradle/`, `local.properties`, `*.iml`, `.idea/`) to .gitignore
- [X] T009 [P] Create androidApp/src/main/AndroidManifest.xml with `MainActivity`, the `POST_NOTIFICATIONS` and foreground-service permissions, and the foreground-service type for the rest timer chosen in research R8

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Schema version 1 with every table, seeding, preferences, platform interfaces, theme, navigation shell
and shared UI components.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Schema (all 18 tables, data-model.md)

- [X] T010 [P] Write shared/src/commonMain/sqldelight/app/ironindex/db/Category.sq: table, CRUD and ordering queries; constraints per data-model.md Category.name, Category.builtin_key, Category.colour, Category.sort_order
- [X] T011 [P] Write shared/src/commonMain/sqldelight/app/ironindex/db/Exercise.sq: table with **FK ↓ Category**, CRUD, search and favourite queries; constraints per data-model.md exercise.name, exercise.builtin_key, exercise.category_id, exercise.exercise_type_id, exercise.notes, exercise.weight_increment, exercise.default_graph_id, exercise.default_rest_time, exercise.weight_unit_id, exercise.is_favourite
- [X] T012 [P] Write shared/src/commonMain/sqldelight/app/ironindex/db/TrainingLog.sq: table with indexes `(date)`, `(exercise_id, date)`, `(exercise_id, is_personal_record)` and day, exercise-history and counted-set queries; constraints per data-model.md training_log.exercise_id, training_log.date, training_log.metric_weight, training_log.reps, training_log.unit, training_log.distance, training_log.duration_seconds, training_log.routine_section_exercise_set_id, training_log.timer_auto_start, training_log.is_personal_record, training_log.is_complete, training_log.is_pending_update
- [X] T013 [P] Write shared/src/commonMain/sqldelight/app/ironindex/db/Comment.sq, WorkoutComment.sq and WorkoutTime.sq with index `(owner_type_id, owner_id)` and upsert-by-date queries; constraints per data-model.md Comment.date, Comment.owner_type_id, Comment.owner_id, Comment.comment, WorkoutComment.date, WorkoutComment.comment, WorkoutTime.workout_date, WorkoutTime.start_date_time, WorkoutTime.end_date_time
- [X] T014 [P] Write shared/src/commonMain/sqldelight/app/ironindex/db/Routine.sq covering Routine, RoutineSection, RoutineSectionExercise and RoutineSectionExerciseSet with their cascades and the unique `(routine_section_id, exercise_id)`; constraints per data-model.md Routine.name, Routine.notes, RoutineSection.routine_id, RoutineSection.name, RoutineSection.sort_order, RoutineSectionExercise.routine_section_id, RoutineSectionExercise.exercise_id, RoutineSectionExercise.sort_order, RoutineSectionExercise.populate_sets_type, RoutineSectionExerciseSet.routine_section_exercise_id, RoutineSectionExerciseSet.metric_weight, RoutineSectionExerciseSet.reps, RoutineSectionExerciseSet.sort_order, RoutineSectionExerciseSet.distance, RoutineSectionExerciseSet.duration_seconds, RoutineSectionExerciseSet.unit
- [X] T015 [P] Write the later-release tables so schema version 1 is complete: shared/src/commonMain/sqldelight/app/ironindex/db/Goal.sq, Measurement.sq (Measurement, MeasurementRecord, MeasurementUnit with **FK ✕**), Plate.sq, Barbell.sq, ExerciseGraphFavourite.sq and RepMaxGridFavourite.sq; constraints per data-model.md Goal.type_id, Goal.exercise_id, Goal.metric_weight, Goal.reps, Goal.unit, Goal.distance, Goal.duration_seconds, Goal.start_date, Goal.target_date, Goal.sort_order, MeasurementUnit.type, MeasurementUnit.long_name, MeasurementUnit.short_name, Measurement.name, Measurement.builtin_key, Measurement.unit_id, Measurement.goal_type, Measurement.goal_value, Measurement.custom, Measurement.enabled, Measurement.sort_order, MeasurementRecord.measurement_id, MeasurementRecord.date, MeasurementRecord.time, MeasurementRecord.value, MeasurementRecord.comment, Plate.weight, Plate.unit, Plate.count, Plate.enabled, Plate.colour, Plate.width_ratio, Plate.height_ratio, Barbell.weight, Barbell.unit, Barbell.exercise_id, ExerciseGraphFavourite.group_id, ExerciseGraphFavourite.exercise_id, ExerciseGraphFavourite.graph_type_id, ExerciseGraphFavourite.sort_order, ExerciseGraphFavourite.is_default, ExerciseGraphFavourite.time_period, ExerciseGraphFavourite.custom_start_date, ExerciseGraphFavourite.custom_end_date, RepMaxGridFavourite.exercise_ids, RepMaxGridFavourite.rep_counts, RepMaxGridFavourite.is_default, RepMaxGridFavourite.sort_order
- [X] T016 Implement the database factory in shared/src/commonMain/kotlin/app/ironindex/core/db/DatabaseFactory.kt: `PRAGMA foreign_keys = ON` on every connection, WAL mode, `user_version` from the SQLDelight schema version (Detail §3.5), database file in the default databases directory (`Context.getDatabasePath`) so Android backup includes it (research R14), plus the Android driver in shared/src/androidMain/kotlin/app/ironindex/core/db/AndroidDriver.kt. For tests, declare `expect fun createTestDriver(): SqlDriver` (plus `createTestDatabase()` on top of it; the atomicity harness wraps the raw driver) in shared/src/commonTest/kotlin/app/ironindex/core/db/TestDatabase.kt, with `actual` implementations using the in-memory sqlite-jdbc driver (same pragmas as the factory) in shared/src/jvmTest/kotlin/app/ironindex/core/db/TestDatabase.jvm.kt and shared/src/androidHostTest/kotlin/app/ironindex/core/db/TestDatabase.android.kt, so every `commonTest` database test runs on both JVM-based targets
- [X] T017 Implement the transaction helper used by every multi-row write (Constitution II) in shared/src/commonMain/kotlin/app/ironindex/core/db/Transactions.kt
- [X] T018 Write the atomicity harness (after T017, because it adds the fault hook to shared/src/commonMain/kotlin/app/ironindex/core/db/Transactions.kt) in shared/src/commonTest/kotlin/app/ironindex/core/db/AtomicityHarness.kt: a test-only fault hook in the transaction helper that throws after the Nth statement, and a row-for-row snapshot comparison of every table; include a test that a forced failure inside the helper leaves the database unchanged (SC-007)
- [X] T019 [P] Implement the enumerations from Detail §3.3 (ten exercise types with their fields, distance units, populate types, graph types, goal types) in shared/src/commonMain/kotlin/app/ironindex/core/model/Enums.kt

### Seed data and integrity tooling

- [X] T020 [P] Write first: seed test in shared/src/commonTest/kotlin/app/ironindex/core/db/SeedTest.kt asserting 11 categories with their colours (Abs #F1C40F), 102 exercises with category, type and `builtin_key`, 15 measurements with their `builtin_key` per data-model.md Measurement.builtin_key, 6 measurement units, plates and bars exactly as docs/seed-data.md
- [X] T021 Implement seeding at version-1 creation only (never in migrations, data-model.md Migration policy) in shared/src/commonMain/kotlin/app/ironindex/core/db/Seed.kt
- [X] T022 [P] Implement the orphan audit (polymorphic comments, default-bar sentinel, comma-joined grid favourites, research R3) as a test utility in shared/src/commonTest/kotlin/app/ironindex/core/db/OrphanAudit.kt
- [X] T023 [P] Set up the migration harness: export the version-1 schema, create shared/src/jvmTest/resources/fixtures/v1.db, and add shared/src/jvmTest/kotlin/app/ironindex/core/db/MigrationTest.kt that opens each fixture with the current code (Constitution, migration test per schema change) and asserts the upgrade adds, renames and removes no built-in row (rows with a `builtin_key` are unchanged; FR-020a)

### Preferences, units and formatting

- [X] T024 Implement the typed preference registry with every key and default from Detail §14 (including `rest_timer_seconds` 180) in shared/src/commonMain/kotlin/app/ironindex/core/prefs/PrefKeys.kt, the DataStore-backed store in shared/src/commonMain/kotlin/app/ironindex/core/prefs/PreferenceStore.kt, and its file location in shared/src/androidMain/kotlin/app/ironindex/core/prefs/DataStoreLocation.kt (under `files/datastore/`, the path Android backup includes; research R14)
- [X] T025 [P] Write first: unit conversion tests (kg↔lbs with 2.20462 and 0.45359…, distance units, 2-decimal storage, locale decimal parsing so `62,5` reads 62.5) in shared/src/commonTest/kotlin/app/ironindex/core/domain/units/UnitConversionTest.kt
- [X] T026 Implement unit conversion and locale number parsing in shared/src/commonMain/kotlin/app/ironindex/core/domain/units/Units.kt
- [X] T027 [P] Write first: date title tests (Today, Yesterday, Tomorrow, `EEEE, MMMM d` with the year when not this year) in shared/src/commonTest/kotlin/app/ironindex/core/format/DateTitleTest.kt, then implement shared/src/commonMain/kotlin/app/ironindex/core/format/DateTitle.kt

### Platform interfaces

- [X] T028 Declare every interface in contracts/platform-interfaces.md (Clock, NameResolver, NumberFormatter, TimerHost, WorkoutTimerNotifier, BackupScheduler, FileGateway, DatabaseFiles, GoogleAuthorizer, DriveStore, AppRestarter, PermissionGate) in shared/src/commonMain/kotlin/app/ironindex/core/platform/PlatformInterfaces.kt
- [X] T029 [P] Add a fake for each platform interface in shared/src/commonTest/kotlin/app/ironindex/core/platform/Fakes.kt
- [X] T030 [P] Implement `Clock`, `NumberFormatter` and `NameResolver` for Android in androidApp/src/main/kotlin/app/ironindex/android/platform/BasicPlatform.kt. In v1 `NameResolver` returns the stored English name (FR-020b, research R11); no `builtin_*` string resources are needed yet
- [X] T031 Wire dependency injection: shared modules in shared/src/commonMain/kotlin/app/ironindex/core/di/CoreModule.kt and Android modules in androidApp/src/main/kotlin/app/ironindex/android/di/AppModule.kt

### Theme, shell and shared components

- [X] T032 Transcribe the Claude Design tokens page (all Material 3 colour roles for dark and light, IronIndex tokens, type scale and numeral styles, shapes, spacing, elevation, icon list, motion) into docs/design/tokens.md, so the values are versioned in the repo
- [X] T033 Implement the Compose theme from docs/design/tokens.md in androidApp/src/main/kotlin/app/ironindex/android/ui/theme/ (Color.kt, Type.kt with Roboto Flex numeral styles, Shape.kt, IronTokens.kt, Theme.kt). Light theme uses Volt only as a fill: override components that draw `primary` as text or lines (text buttons, focus ring, switch, radio, slider, text field focus, date and time pickers) to `onSurface`
- [X] T034 [P] Write first: category display colour tests (keep hue, mix toward white in dark or black in light in 2% steps until 3:1 against `surfaceContainerHighest`; colours that pass are unchanged; Detail §5) in shared/src/commonTest/kotlin/app/ironindex/core/domain/colour/DisplayColourTest.kt, then implement shared/src/commonMain/kotlin/app/ironindex/core/domain/colour/DisplayColour.kt
- [X] T035 Implement the app shell in androidApp/src/main/kotlin/app/ironindex/android/MainActivity.kt and androidApp/src/main/kotlin/app/ironindex/android/ui/AppNavHost.kt: bottom navigation bar with Today, Calendar and Settings on top-level screens only, hidden on detail screens (FR-010a, Detail §4.1)
- [X] T036 [P] Implement release gating (Progress, Body, Graph tab, Stats, calculators, Drive backup hidden in release 1) in androidApp/src/main/kotlin/app/ironindex/android/ReleaseFeatures.kt
- [X] T037 [P] Implement the accessible reorderable list (drag handle plus Move up / Move down custom accessibility actions, FR-096) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/ReorderableList.kt
- [X] T038 [P] Implement the number stepper (− / + by increment, locale input, restacks below the number at large font scale) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/NumberStepper.kt
- [X] T039 [P] Implement the set row (number, weight, reps or distance and time, PR trophy plus "PR" label, comment button, optional complete checkbox, planned styling) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/SetRow.kt
- [X] T040 [P] Implement the set selection dialog (all ticked, exercise heading toggles its sets, select all, Cancel / Edit / action; Detail §7) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/SetSelectionDialog.kt
- [X] T041 [P] Implement shared dialogs (confirm, confirm with required checkbox, discard changes) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/Dialogs.kt
- [X] T042 [P] Add the instrumented accessibility check helper that runs Accessibility Test Framework checks on a composable (SC-010) in androidApp/src/androidTest/kotlin/app/ironindex/android/a11y/AccessibilityChecks.kt

**Checkpoint**: the app launches to an empty shell with seeded data; all foundational tests pass.

---

## Phase 3: User Story 1 - Log today's workout (Priority: P1) 🎯 MVP

**Goal**: Page through days, pick an exercise, log, edit, delete, comment, reorder and share sets, with prefill from
the last real session.

**Independent Test**: On a fresh install, choose a unit system, log three exercises with several sets each, edit one
set, delete one, add comments, reorder, restart, and confirm everything shows exactly as entered (spec US1).

### Tests for User Story 1 (write first) ⚠️

- [X] T043 [P] [US1] Write the set lifecycle tests in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/SetLifecycleTest.kt: all-zero form refused; save target order (sole placeholder, then first pending by lowest id, then insert) per data-model.md training_log "Save target"; Update clears `is_pending_update`; prefill rules including pending prefill (Detail §4.2, FR-042)
- [X] T044 [P] [US1] Write the ordering tests in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/OrderingTest.kt: exercise reorder rewrites the day's rows with new ids and re-points comments per data-model.md Comment.owner_id; set reorder keeps the id sequence (Detail §4.3)
- [X] T045 [P] [US1] Write the comment and cascade tests in shared/src/commonTest/kotlin/app/ironindex/core/data/CommentRepositoryTest.kt: one comment per set, deleting a set deletes its comment, workout comment is one row per date per data-model.md WorkoutComment.date; run the orphan audit after each delete
- [X] T046 [P] [US1] Write the counted-set and day-summary tests (pending and all-zero rows excluded, FR-061) in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/DaySummaryTest.kt
- [X] T047 [P] [US1] Write the replace-exercise tests (fields the new type lacks are zeroed, PR flags cleared; Detail §14.1) in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/ReplaceExerciseTest.kt
- [X] T048 [P] [US1] Write golden share-text tests (all options off, each option on its own, all on) with a fixed locale and clock (contracts/share-text.md), in shared/src/commonTest/kotlin/app/ironindex/core/export/ShareTextTest.kt

### Implementation for User Story 1

- [X] T049 [P] [US1] Implement the training log repository (day sets, exercise history, insert, update, delete in one transaction with comment cleanup) in shared/src/commonMain/kotlin/app/ironindex/core/data/TrainingLogRepository.kt; field rules per data-model.md training_log.metric_weight, training_log.unit, training_log.is_pending_update
- [X] T050 [P] [US1] Implement the comment repository (set comments, workout comment upsert per date) in shared/src/commonMain/kotlin/app/ironindex/core/data/CommentRepository.kt; rules per data-model.md Comment.comment, WorkoutComment.date
- [X] T051 [US1] Implement the set lifecycle (validation, prefill, save target, select / update / delete, `timer_auto_start` handling) in shared/src/commonMain/kotlin/app/ironindex/core/domain/logging/SetLifecycle.kt
- [X] T052 [US1] Implement exercise and set ordering in shared/src/commonMain/kotlin/app/ironindex/core/domain/logging/Ordering.kt
- [X] T053 [P] [US1] Implement the day summary (exercise count, counted sets, total weight) in shared/src/commonMain/kotlin/app/ironindex/core/domain/logging/DaySummary.kt
- [X] T054 [P] [US1] Implement day-summary actions (delete exercises from the day, replace exercise) in shared/src/commonMain/kotlin/app/ironindex/core/domain/logging/DayActions.kt
- [X] T055 [P] [US1] Implement the share-text formatter per contracts/share-text.md in shared/src/commonMain/kotlin/app/ironindex/core/export/ShareTextFormatter.kt
- [X] T056 [US1] Implement the welcome dialog (unit system required before OK; also sets built-in measurement units; FR-101, Detail §10) in androidApp/src/main/kotlin/app/ironindex/android/ui/welcome/WelcomeDialog.kt
- [X] T057 [US1] Implement Home in androidApp/src/main/kotlin/app/ironindex/android/ui/home/HomeScreen.kt and HomeViewModel.kt: 1000-page day pager with optional skip-empty-dates, date title that returns to today, previous / next arrows (long press jumps 7 days), summary row, one card per exercise showing its name and every set (no category, count or "+N more"), the whole card opens the exercise, Add exercise button, empty-day Start New Workout
- [X] T058 [US1] Implement Home selection mode (long press, Delete, Replace exercise, Select all, reorder by drag or Move up / down) in androidApp/src/main/kotlin/app/ironindex/android/ui/home/HomeSelectionMode.kt
- [X] T059 [US1] Implement Home's ⋮ day menu (Add, Workout comment, Share, plus slots that US4, US6 and US7 fill) and the workout comment dialog in androidApp/src/main/kotlin/app/ironindex/android/ui/home/DayMenu.kt and androidApp/src/main/kotlin/app/ironindex/android/ui/home/WorkoutCommentDialog.kt
- [X] T060 [US1] Implement the share workout dialog (set selection, Options, share sheet) in androidApp/src/main/kotlin/app/ironindex/android/ui/home/ShareWorkoutDialog.kt
- [X] T061 [US1] Implement the basic exercise picker (A–Z list, category chips, last-performed detail line, tap opens the training screen for the viewed date) in androidApp/src/main/kotlin/app/ironindex/android/ui/exercises/ExerciseListScreen.kt
- [X] T062 [US1] Implement the training screen shell (app bar with notes and rest-timer slots, Track and History tabs, no ⋮ in release 1) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/TrainingScreen.kt and TrainingViewModel.kt
- [X] T063 [US1] Implement the Track tab in androidApp/src/main/kotlin/app/ironindex/android/ui/training/TrackTab.kt: fields by exercise type, unit shown as a label only, steppers by the exercise increment, Save / Clear swapping to Update / Delete when a set is selected, set list with comment buttons, drag and Move up / down, scroll to the saved row, toast
- [X] T064 [US1] Implement Mark Sets Complete and Auto-Select Next Set on the Track tab (checkbox per row, completed / pending counts, Next Exercise prompt; FR-015, Detail §4.2) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/CompletionFlow.kt
- [X] T065 [US1] Implement the set comment dialog (read-only for an existing comment, edit, delete with confirm; Detail §4.4) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/SetCommentDialog.kt
- [X] T066 [US1] Implement the workout bar and sheet (bar shows `Workout · n of m` with no date; sheet shows the date, the day's exercises with set counts, tap to switch, Add exercise, Go to day view; FR-010b) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/WorkoutSheet.kt
- [X] T067 [US1] Implement the History tab (all sets newest first, sticky date headers, day statistics dialog, set detail dialog with volume or speed and pace, Edit sets, Copy sets, Edit set, Copy set creating pending sets on the viewed date; Detail §5) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/HistoryTab.kt
- [X] T068 [US1] Implement the Settings screen with the General section (theme, unit system, week start, default weight increment, Home Screen Settings, Mark Sets Complete, Auto-Select Next Set, Keep Screen On; Detail §14.1) in androidApp/src/main/kotlin/app/ironindex/android/ui/settings/SettingsScreen.kt
- [X] T069 [P] [US1] Write the Compose UI tests for acceptance scenarios 1–8 of User Story 1 with accessibility checks, plus SC-001: with history, opening an exercise and tapping Save logs a copy of last session's first set in two taps, in androidApp/src/androidTest/kotlin/app/ironindex/android/home/LogWorkoutTest.kt

**Checkpoint**: User Story 1 works on its own and is the MVP.

---

## Phase 4: User Story 2 - Manage exercises and categories (Priority: P1)

**Goal**: Search, favourite, create, edit and delete exercises and categories, with safe type and unit changes.

**Independent Test**: On a fresh install, confirm the seeded lists, create a custom exercise, log a set, change its
weight unit with each option, change its type, and delete it; history is converted, zeroed or removed as described
(spec US2).

### Tests for User Story 2 (write first) ⚠️

- [X] T070 [P] [US2] Write the exercise repository tests (unique trimmed name per data-model.md exercise.name, rename clears `builtin_key`, list order is alphabetical ignoring letter case (FR-024), delete cascades to sets, comments, routine entries, goals, graph favourites and bars, and removes the id from grid favourites per data-model.md RepMaxGridFavourite.exercise_ids; orphan audit after each) in shared/src/commonTest/kotlin/app/ironindex/core/data/ExerciseRepositoryTest.kt
- [X] T071 [P] [US2] Write the exercise type change tests (zeroes fields the new type lacks in training_log and RoutineSectionExerciseSet, deletes invalid goals and graph favourites; Detail §5) in shared/src/commonTest/kotlin/app/ironindex/core/domain/exercises/TypeChangeTest.kt
- [X] T072 [P] [US2] Write the weight unit change tests (Convert Existing Values vs Just Change Unit across training_log, RoutineSectionExerciseSet and Goal; per data-model.md exercise.weight_unit_id) in shared/src/commonTest/kotlin/app/ironindex/core/domain/exercises/WeightUnitChangeTest.kt
- [X] T073 [P] [US2] Write the category repository tests (unique name per data-model.md Category.name, `sort_order` rules per data-model.md Category.sort_order, alphabetical mode ignores letter case (FR-024), delete cascade in one transaction, orphan audit) in shared/src/commonTest/kotlin/app/ironindex/core/data/CategoryRepositoryTest.kt
- [X] T074 [P] [US2] Write the search tests (every word must appear, any order, case-insensitive, scoped to a category when inside one) in shared/src/commonTest/kotlin/app/ironindex/core/domain/exercises/ExerciseSearchTest.kt

### Implementation for User Story 2

- [X] T075 [P] [US2] Implement the exercise repository in shared/src/commonMain/kotlin/app/ironindex/core/data/ExerciseRepository.kt
- [X] T076 [P] [US2] Implement the category repository in shared/src/commonMain/kotlin/app/ironindex/core/data/CategoryRepository.kt
- [X] T077 [P] [US2] Implement exercise search with match ranges for bolding in shared/src/commonMain/kotlin/app/ironindex/core/domain/exercises/ExerciseSearch.kt
- [X] T078 [US2] Implement the type change and weight unit change operations in shared/src/commonMain/kotlin/app/ironindex/core/domain/exercises/TypeChange.kt and WeightUnitChange.kt
- [X] T079 [US2] Extend the exercise list in androidApp/src/main/kotlin/app/ironindex/android/ui/exercises/ExerciseListScreen.kt: search with bold matches, Favourites chip only once a favourite exists, row menu (Edit, Delete, Favourite / Unfavourite, History), New exercise, no-results state offering to create
- [X] T080 [US2] Implement the add / edit exercise screen (New Exercise / Update Exercise, Save and New, discard prompt, type and unit confirm dialogs with an example) in androidApp/src/main/kotlin/app/ironindex/android/ui/exercises/ExerciseEditScreen.kt; validation per data-model.md exercise.name, exercise.exercise_type_id, exercise.weight_unit_id
- [X] T081 [US2] Implement exercise delete listing what else it removes (workouts, routines, goals, graph favourites; only the counts above 0) with a required checkbox whenever any count is above 0 (Detail §5) in androidApp/src/main/kotlin/app/ironindex/android/ui/exercises/DeleteExerciseDialog.kt
- [X] T082 [US2] Implement the categories screen (alphabetical or manual order, reorder, Colours toggle, edit, and delete listing what it removes (exercises, workouts, routines, goals, graph favourites; only the counts above 0) with a required checkbox when the category has exercises; Detail §5) in androidApp/src/main/kotlin/app/ironindex/android/ui/categories/CategoryListScreen.kt
- [X] T083 [US2] Implement the category edit dialog with the 20-colour picker shown in display colours, near-duplicate hint, default to the first unused colour per data-model.md Category.colour, in androidApp/src/main/kotlin/app/ironindex/android/ui/categories/CategoryEditDialog.kt
- [X] T084 [US2] Implement the exercise notes dialog (notes, weight increment, default rest time per data-model.md exercise.default_rest_time; default graph hidden until Update A; Detail §4.7) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/ExerciseNotesDialog.kt
- [X] T085 [P] [US2] Write the Compose UI tests for User Story 2 acceptance scenarios 1–5 in androidApp/src/androidTest/kotlin/app/ironindex/android/exercises/ManageExercisesTest.kt

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - See personal records and estimated 1RM (Priority: P1)

**Goal**: Correct PR flags after every save, update, delete, move and restore, and estimated 1RM values.

**Independent Test**: Log a known sequence of sets, delete and move some, and compare PR flags and estimated 1RM with
hand-calculated results (spec US3).

### Tests for User Story 3 (write first) ⚠️

- [X] T086 [P] [US3] Write the PR detection tests (eligibility including `is_pending_update = 0` and the exercise types with records per data-model.md training_log "PR-eligible set", greater weight at 2 decimals, tie goes to the earlier set, a new PR clears dominated flags; single-field types: best value ever, distance compared in metres, at most one flag per exercise; no records for the other two-field types; Detail §12) in shared/src/commonTest/kotlin/app/ironindex/core/domain/records/PersonalRecordsTest.kt
- [X] T087 [P] [US3] Write the recompute tests against a reference data set with expected flags (SC-005) covering weight-and-reps and each single-field type, including after delete, move and an exercise type change, in shared/src/commonTest/kotlin/app/ironindex/core/domain/records/RecomputeTest.kt and shared/src/commonTest/resources/records/reference.csv
- [X] T088 [P] [US3] Write the estimated 1RM tests (Brzycki for reps ≤ 10, Epley above, 0 for non-positive input, inverse weight-for-reps, rep table 1–15 in 0.5 steps, `estimated_1rm_max_reps_to_include` cap) in shared/src/commonTest/kotlin/app/ironindex/core/domain/records/EstimatedOneRepMaxTest.kt

### Implementation for User Story 3

- [X] T089 [P] [US3] Implement PR detection in shared/src/commonMain/kotlin/app/ironindex/core/domain/records/PersonalRecords.kt
- [X] T090 [P] [US3] Implement PR recompute per exercise and for all exercises in shared/src/commonMain/kotlin/app/ironindex/core/domain/records/Recompute.kt
- [X] T091 [P] [US3] Implement estimated 1RM and the rep table in shared/src/commonMain/kotlin/app/ironindex/core/domain/records/EstimatedOneRepMax.kt
- [X] T092 [US3] Call PR detection on save and update, and recompute after deleting a PR set, inside the same transaction, in shared/src/commonMain/kotlin/app/ironindex/core/domain/logging/SetLifecycle.kt
- [X] T093 [US3] Add estimated 1RM to the History tab's set detail and Best est. 1RM to day statistics in androidApp/src/main/kotlin/app/ironindex/android/ui/training/HistoryTab.kt
- [X] T094 [US3] Implement Settings › Track Personal Records (turning on offers to calculate) and the Calculate Personal Records screen (Tap To Calculate, progress, Records Calculated) in androidApp/src/main/kotlin/app/ironindex/android/ui/settings/RecalculateRecordsScreen.kt
- [X] T095 [P] [US3] Write the Compose UI test for User Story 3 scenarios 1–3 and 5 (PR row shows trophy and "PR" label) in androidApp/src/androidTest/kotlin/app/ironindex/android/records/PersonalRecordsUiTest.kt

**Checkpoint**: User Stories 1–3 work; PR flags are correct.

---

## Phase 6: User Story 4 - Browse history, copy and move workouts (Priority: P2)

**Goal**: Month calendar and list, filters, read-only workout detail, copy and move between dates, delete history.

**Independent Test**: Log workouts on several dates, filter the calendar, copy one day to today and move another to a
new date; sets, comments and times end where expected and PRs are recalculated (spec US4).

### Tests for User Story 4 (write first) ⚠️

- [X] T096 [P] [US4] Write the copy workout tests (rows appended as pending with `timer_auto_start = 1`, PR cleared then recomputed, optional set comments, workout comment replacing the target's per data-model.md WorkoutComment.date, workout time replacing per data-model.md WorkoutTime.workout_date; Detail §7) in shared/src/commonTest/kotlin/app/ironindex/core/domain/history/CopyWorkoutTest.kt
- [X] T097 [P] [US4] Write the move workout tests (ids kept, new date, PR recompute; a partial move leaves the workout comment and time on the source date; a full move carries them and replaces any on the target per data-model.md WorkoutComment.date and WorkoutTime.workout_date; Detail §7) in shared/src/commonTest/kotlin/app/ironindex/core/domain/history/MoveWorkoutTest.kt
- [X] T098 [P] [US4] Write the delete history tests (all or date range × all or selected exercises; comment and time removed only under the FR-052 rule; orphan audit) in shared/src/commonTest/kotlin/app/ironindex/core/domain/history/DeleteHistoryTest.kt
- [X] T099 [P] [US4] Write the calendar query tests (category match any / all, exercise filter with exactly / at least / at most / any on the same row, dots for every category on a matching day, workout count rules; Detail §7.1) in shared/src/commonTest/kotlin/app/ironindex/core/domain/history/CalendarQueryTest.kt

### Implementation for User Story 4

- [X] T100 [P] [US4] Implement copy workout in shared/src/commonMain/kotlin/app/ironindex/core/domain/history/CopyWorkout.kt
- [X] T101 [P] [US4] Implement move workout in shared/src/commonMain/kotlin/app/ironindex/core/domain/history/MoveWorkout.kt
- [X] T102 [P] [US4] Implement delete history in shared/src/commonMain/kotlin/app/ironindex/core/domain/history/DeleteHistory.kt
- [X] T103 [P] [US4] Implement calendar queries and filters in shared/src/commonMain/kotlin/app/ironindex/core/domain/history/CalendarQueries.kt
- [X] T104 [US4] Implement the month view (endless months, weekday columns from `first_day_of_week`, bold today, filled selected day, category dots in display colours or an outline ring when dots are off, previous / next workout pill with `N workouts`, optional workout panel, Today action) in androidApp/src/main/kotlin/app/ironindex/android/ui/calendar/CalendarScreen.kt and CalendarViewModel.kt
- [X] T105 [US4] Implement the list view with its Category dots, Category names and Show sets toggles in androidApp/src/main/kotlin/app/ironindex/android/ui/calendar/CalendarListView.kt
- [X] T106 [US4] Implement the filter sheet (modal bottom sheet, categories with match any / all, exercise criteria, Reset, active state shown by more than colour) in androidApp/src/main/kotlin/app/ironindex/android/ui/calendar/FilterSheet.kt
- [X] T107 [US4] Implement workout detail (swipe between dates with events, comment and time at the top, sets grouped by exercise, OK / Go to / Select by mode) in androidApp/src/main/kotlin/app/ironindex/android/ui/calendar/WorkoutDetailScreen.kt
- [X] T108 [US4] Implement the calendar picking modes (copy to, copy from, move to, select) with the notice line and the copy and move confirmations (remembered copy options; the move confirmation shows the comment and time checkboxes only when the source day has one and every set is being moved; Detail §7) in androidApp/src/main/kotlin/app/ironindex/android/ui/calendar/CalendarModes.kt
- [X] T109 [US4] Add Copy to Home's ⋮ menu (Copy this workout, Move this workout, Copy previous workout) and wire the empty-day Copy Previous Workout button in androidApp/src/main/kotlin/app/ironindex/android/ui/home/DayMenu.kt
- [X] T110 [US4] Implement Settings › Delete Workout History (range, exercises, required checkbox, offer PR recalculation) in androidApp/src/main/kotlin/app/ironindex/android/ui/settings/DeleteHistoryScreen.kt
- [X] T111 [P] [US4] Write the Compose UI tests for User Story 4 scenarios 1–4 in androidApp/src/androidTest/kotlin/app/ironindex/android/calendar/HistoryTest.kt
- [X] T194 [US4] Decide the copy, move and routine-apply set selection dialogs' *Edit* button. Decided 2026-12-06: dropped. The dialogs keep Cancel and the action; Detail §7 and spec.md record why, and the designs are updated to match. No code change

**Checkpoint**: User Stories 1–4 work independently.

---

## Phase 7: User Story 5 - Protect data with local backup, restore and export (Priority: P2)

**Goal**: Save or share a full backup, restore safely, and export workouts as CSV.

**Independent Test**: Log varied data, back it up, wipe the app, restore, and confirm every record and setting is back;
export to CSV and open it in a spreadsheet (spec US5).

### Tests for User Story 5 (write first) ⚠️

- [X] T112 [P] [US5] Write the backup round-trip test (every row and every preference equal after restore onto a fresh database; SC-004) in shared/src/commonTest/kotlin/app/ironindex/core/backup/BackupRoundTripTest.kt
- [X] T113 [P] [US5] Write the restore validation tests from contracts/backup-file.md (not SQLite, missing core tables, newer version refused with live bytes unchanged, older version migrated in a copy, migration failure leaves live data and deletes the copy, a running workout timer is stopped with no `WorkoutTime` row saved) in shared/src/commonTest/kotlin/app/ironindex/core/backup/RestoreValidationTest.kt
- [X] T114 [P] [US5] Write the settings snapshot tests (built only in the copy, unknown keys ignored, missing keys reset to defaults, first-run flags off, no `android_metadata` in the copy) in shared/src/commonTest/kotlin/app/ironindex/core/backup/SettingsSnapshotTest.kt
- [X] T115 [P] [US5] Write the CSV export tests from contracts/csv-export.md (leading UTF-8 BOM, quoting of `,` `"` and line breaks, `de-DE` still writes `62.5`, constant column count, Comment column only when enabled) in shared/src/commonTest/kotlin/app/ironindex/core/export/CsvExportTest.kt

### Implementation for User Story 5

- [X] T116 [P] [US5] Implement backup creation (WAL checkpoint, copy with writes blocked, `settings` table built in the copy, `android_metadata` excluded, file naming) in shared/src/commonMain/kotlin/app/ironindex/core/backup/BackupCreator.kt and shared/src/commonMain/kotlin/app/ironindex/core/backup/SettingsSnapshot.kt
- [X] T117 [US5] Implement restore (validate, refuse newer, migrate older in a temporary copy, swap, restore preferences, stop a running workout timer through `WorkoutTimerStore.clear()` and `WorkoutTimerNotifier.clear()` without saving a `WorkoutTime` row (Detail §13.2), recompute PRs, restart; data-model.md Restore states). Make it crash-safe: swap the database by atomic file rename, and write a recovery marker before the swap so that on the next launch an interrupted restore either finishes (preferences, PR recompute) or rolls back to the old database (SC-007) in shared/src/commonMain/kotlin/app/ironindex/core/backup/RestoreService.kt
- [X] T118 [P] [US5] Implement the workout CSV exporter in shared/src/commonMain/kotlin/app/ironindex/core/export/CsvExporter.kt
- [X] T119 [P] [US5] Implement `FileGateway`, `DatabaseFiles` and `AppRestarter` for Android (FileProvider share URIs, Storage Access Framework save and open, private export folder emptied first; the `IronIndex/` folder lives in the cache directory so Android backup excludes it, research R14; `DatabaseFiles.withWritesBlocked` begins an IMMEDIATE transaction on the live driver, `DatabaseFiles.open` opens a copy as is without adding `android_metadata`, and `RestoreService.recover()` runs at launch before the database opens; until T139 a no-op `WorkoutTimerNotifier` is bound) in androidApp/src/main/kotlin/app/ironindex/android/platform/FilesPlatform.kt and androidApp/src/main/res/xml/file_paths.xml
- [X] T120 [US5] Implement Settings › Backup (Save and Share, both showing the personal-data notice; FR-080) in androidApp/src/main/kotlin/app/ironindex/android/ui/backup/BackupScreen.kt
- [X] T121 [US5] Implement Settings › Restore (pick file, confirm, clear error messages, restart) in androidApp/src/main/kotlin/app/ironindex/android/ui/backup/RestoreFlow.kt
- [X] T122 [US5] Implement Settings › Spreadsheet Export (workout data, include comments and timestamp options; the Workout Data / Body Tracker Data choice arrives with T164) in androidApp/src/main/kotlin/app/ironindex/android/ui/backup/ExportScreen.kt
- [X] T123 [P] [US5] Write the instrumented test for User Story 5 scenarios 1–4, including a newer-version file refused, in androidApp/src/androidTest/kotlin/app/ironindex/android/backup/BackupRestoreTest.kt

**Checkpoint**: User Stories 1–5 work; data can be protected.

---

## Phase 8: User Story 6 - Train from routines (Priority: P2)

**Goal**: Build routines of days and exercises, apply a day or one exercise, and log against the pending sets.

**Independent Test**: Create a routine with one day holding one exercise of each populate type, apply it, and confirm
the pending sets created match the rules (spec US6).

### Tests for User Story 6 (write first) ⚠️

- [X] T124 [P] [US6] Write the apply-routine tests (predefined sets fill empty values from the latest log of the same routine set; distance unit fallback; copy previous workout copies the latest day or one empty row; none creates nothing; rows inserted pending per data-model.md training_log.is_pending_update; predefined with no sets refused; LOG ALL on an empty day refused; Detail §6) in shared/src/commonTest/kotlin/app/ironindex/core/domain/routines/ApplyRoutineTest.kt
- [X] T125 [P] [US6] Write the routine repository tests (unique name per data-model.md Routine.name, deep copy, cascades, `sort_order` rules, one exercise per section per data-model.md RoutineSectionExercise.populate_sets_type and the unique pair, Move Day refused when the target has the exercise, Add from workout) in shared/src/commonTest/kotlin/app/ironindex/core/data/RoutineRepositoryTest.kt

### Implementation for User Story 6

- [X] T126 [P] [US6] Implement the routine repository in shared/src/commonMain/kotlin/app/ironindex/core/data/RoutineRepository.kt
- [X] T127 [P] [US6] Implement apply routine (pending rows, PR recompute, first exercise to open; applying never starts the workout timer, decided 2026-12-06) in shared/src/commonMain/kotlin/app/ironindex/core/domain/routines/ApplyRoutine.kt
- [X] T128 [US6] Implement the routine list (A–Z ignoring case, empty state, New routine, row menu Edit / Copy / Delete; not reordered by hand, Detail §6) in androidApp/src/main/kotlin/app/ironindex/android/ui/routines/RoutineListScreen.kt
- [X] T129 [US6] Implement the routine screen view mode (days with Log all, exercise subtitles `N sets` / `Copy previous sets` / none, tap to apply one exercise, History menu, Notes and Edit actions) in androidApp/src/main/kotlin/app/ironindex/android/ui/routines/RoutineScreen.kt
- [X] T130 [US6] Implement edit mode (saved on Done, ✕ discards; Add day, day menu with Add From Workout / Edit Day / Move up / Move down / Delete Day, exercise drag and Move up / down, remove, routine name and notes, routine menu Copy / Delete) in androidApp/src/main/kotlin/app/ironindex/android/ui/routines/RoutineEditMode.kt
- [X] T131 [US6] Implement Edit sets (populate type choice, planned sets with stacked weight and reps steppers, add / edit / reorder / delete, Move to another day) in androidApp/src/main/kotlin/app/ironindex/android/ui/routines/EditSetsScreen.kt
- [X] T132 [US6] Wire applying through the set selection dialog (exercise headings show only the name, no text below; Detail §6), and add Routines to Home's ⋮ menu as the only entry point to routines (FR-010a) in androidApp/src/main/kotlin/app/ironindex/android/ui/routines/ApplyRoutineFlow.kt
- [X] T133 [P] [US6] Write the Compose UI tests for User Story 6 scenarios 1–5 in androidApp/src/androidTest/kotlin/app/ironindex/android/routines/RoutinesTest.kt

**Checkpoint**: User Stories 1–6 work independently.

---

## Phase 9: User Story 7 - Time rests and workouts (Priority: P2)

**Goal**: A rest timer that keeps counting in the background and alerts at zero, and a workout timer that can start
and stop automatically.

**Independent Test**: Start a rest timer, leave the app, and confirm the notification counts down and alerts at zero;
turn on workout-timer auto-start and auto-stop, log a session, and confirm the duration is saved (spec US7).

### Tests for User Story 7 (write first) ⚠️

- [X] T134 [P] [US7] Write the rest timer state machine tests (1–3600 s, a second start is ignored, default from the exercise per data-model.md exercise.default_rest_time else `rest_timer_seconds` 180, last manual duration becomes the global default, cancel makes no sound) in shared/src/commonTest/kotlin/app/ironindex/core/domain/timers/RestTimerTest.kt
- [X] T135 [P] [US7] Write the workout timer tests (auto-start conditions, auto-stop needs Mark Sets Complete, stop upserts the date's row per data-model.md WorkoutTime.workout_date, Cancel Timer saves nothing; Detail §4.6) in shared/src/commonTest/kotlin/app/ironindex/core/domain/timers/WorkoutTimerTest.kt

### Implementation for User Story 7

- [X] T136 [P] [US7] Implement the rest timer state machine in shared/src/commonMain/kotlin/app/ironindex/core/domain/timers/RestTimer.kt
- [X] T137 [P] [US7] Implement the workout timer state machine (running state in `shared/.../prefs/WorkoutTimerStore.kt`, outside every backup) and WorkoutTime persistence; only a real save auto-starts it, never applying a routine (decided 2026-12-06) in shared/src/commonMain/kotlin/app/ironindex/core/domain/timers/WorkoutTimer.kt
- [X] T138 [US7] Implement `TimerHost` as a foreground service, replacing the no-op `NoTimerHost` bound until then (countdown notification on a silent channel, Cancel action, tap opens the exercise, vibration pattern and beep at `rest_timer_volume`) in androidApp/src/main/kotlin/app/ironindex/android/service/RestTimerService.kt
- [X] T139 [P] [US7] Implement `WorkoutTimerNotifier` (chronometer notification opening the workout time dialog; replaces `NoWorkoutTimerNotifier`, and launch calls `WorkoutTimer.resume()` so a timer running when the process ended shows again) and `PermissionGate` in androidApp/src/main/kotlin/app/ironindex/android/service/WorkoutTimerNotifier.kt and androidApp/src/main/kotlin/app/ironindex/android/platform/PermissionGateAndroid.kt
- [X] T140 [US7] Implement the rest timer dialog (seconds with − / + by 10, Start, Cancel, banner when notifications are off) and the app-bar countdown in androidApp/src/main/kotlin/app/ironindex/android/ui/training/RestTimerDialog.kt
- [X] T141 [US7] Implement the workout time dialog (start and end pickers, duration, Start / Stop Timer, Delete, Save; overflow Settings with auto start / stop and the Mark Sets Complete banner, Cancel Timer) and add it to Home's ⋮ menu in androidApp/src/main/kotlin/app/ironindex/android/ui/home/WorkoutTimeDialog.kt
- [X] T142 [US7] Start the rest timer after a save when `rest_timer_auto_start` is on (`RestTimer.start` with `StartedBy.AUTOMATIC`), and run workout-timer auto-start after saves (`WorkoutTimer.afterSave`) and auto-stop after a set is ticked complete (`WorkoutTimer.afterCompletionChanged`), in androidApp/src/main/kotlin/app/ironindex/android/ui/training/TrainingViewModel.kt
- [X] T143 [US7] Add the rest timer settings (auto start, vibrate, sound, volume) to androidApp/src/main/kotlin/app/ironindex/android/ui/settings/SettingsScreen.kt
- [X] T144 [P] [US7] Write the instrumented test for User Story 7 scenarios 1–3, including background countdown, in androidApp/src/androidTest/kotlin/app/ironindex/android/timers/TimersTest.kt

**Checkpoint**: User Stories 1–7 are complete.

---

## Phase 10: User Story 12 - Switch from FitNotes, and the restore choices (Priority: P2)

**Goal**: Settings › Restore / Import accepts IronIndex and FitNotes backups and offers *Add workouts* or *Replace all
data* for either (US5 scenarios 5–6, US12; FR-081, FR-085–FR-087; Detail §13.2, §13.5).

**Independent Test**: On a fresh install, import a FitNotes backup with *Replace all data* and compare every set,
comment, workout time and measurement record with the source. Log some sets, then add the same file twice: the first
adds only what is missing, the second adds nothing (spec US12).

**Design**: boards "Settings › Data — dark", "Restore / Import — states 1" and "Restore / Import — states 2" on the
IronIndex screens page; dialog rules in docs/design/tokens.md ("Option cards, scrolling and progress").

### Tests for User Story 12 (write first) ⚠️

- [X] T195 [P] [US12] Write the FitNotes fixture builder. It creates a FitNotes v22 database at test time from the DDL in contracts/fitnotes-import.md (appendix) with synthetic rows that plant every conversion rule: `unit` 0 sets, `routine_section_exercise_set_id` 0, a comment on a missing set, two comments on one set, two workout comments and two workout times on one date, a `BodyWeight` row, a workout group, an empty `rep_counts`, out-of-range enums, an empty and a duplicate exercise name, a lbs Bodyweight measurement, and a `settings` row. Add one row that breaks each IronIndex schema constraint (every `CHECK`, `UNIQUE` and foreign key), for example a goal with `unit` 0 and one with a target before its start, two bars for one exercise and unit, a `weight_increment` of 0, a blank routine name, a negative weight and a malformed date. Also add variants with an optional column missing and with each required column missing. Never commit a real user's backup. In shared/src/commonTest/kotlin/app/ironindex/core/backup/FitNotesFixture.kt (moved by T209 to shared/src/commonFixtures/kotlin/app/ironindex/core/backup/FitNotesFixture.kt, its file writers to FitNotesFixtureFiles.kt in commonTest)
- [X] T196 [P] [US12] Write the identification tests from contracts/fitnotes-import.md "Identification" and contracts/backup-file.md: IronIndex (has `Category.builtin_key`), FitNotes, neither; a FitNotes file missing a required column is refused naming it; the live database's bytes are unchanged and the staging copy is deleted on every refusal and on *Cancel*, in shared/src/commonTest/kotlin/app/ironindex/core/backup/BackupIdentifierTest.kt
- [X] T197 [P] [US12] Write the FitNotes conversion tests (SC-011): every row of the conversion table in contracts/fitnotes-import.md, the dropped counts per kind, every row of the settings mapping including out-of-range values, a missing optional column taking the IronIndex default, kept `_id`s, PRs recomputed only when the mapped `track_personal_records` is on, and *Replace all data* ending with the mapped preferences. Add the constraint-coverage test from the contract: read every `CHECK`, `UNIQUE` and foreign key from a fresh database's `sqlite_master`, require a planted fixture row for each, and assert that the conversion fixes or drops it and still succeeds, in shared/src/commonTest/kotlin/app/ironindex/core/backup/FitNotesConverterTest.kt
- [X] T198 [P] [US5] Write the *Add workouts* merge tests from contracts/backup-file.md "Add Workouts", for IronIndex and FitNotes sources: categories and exercises matched by exact name; same name and different type created as "Name (2)" with the first free number; duplicate pairing per exercise and date (rounding, a pending set not equal to a logged one, two identical sets onto one live set leave one added); all-zero sets skipped; a paired set's comment moved only onto a live set without one; existing workout comment and time kept; measurements matched by `builtin_key` or name, records converted lbs → kg, a unit-type clash created as "Name (2)"; settings, routines, goals, favourites, plates, bars and the running workout timer untouched; PRs recomputed only for touched exercises and only when tracking is on; the summary counts; a forced failure leaves every table row-identical; adding twice adds nothing, and adding to a fresh install matches *Replace all data* by date, exercise name and values (SC-012), in shared/src/commonTest/kotlin/app/ironindex/core/backup/MergeImporterTest.kt
- [X] T199 [P] [US12] Write the progress tests: *Replace all data* and *Add workouts* each report progress from 0 to 1 that never goes backwards and ends at 1 only on success, through staging, migration or conversion, record recompute and the swap or merge (merge progress follows rows processed), in shared/src/commonTest/kotlin/app/ironindex/core/backup/RestoreProgressTest.kt

### Implementation for User Story 12

- [X] T200 [US12] Implement file identification and the staging step (Detail §13.2 *Identify*): copy the picked file next to the database, decide IronIndex or FitNotes by contents, and return the kind and file name before any change; add `RestoreResult` cases for a FitNotes file missing a column and for a failed merge, in shared/src/commonMain/kotlin/app/ironindex/core/backup/BackupIdentifier.kt and shared/src/commonMain/kotlin/app/ironindex/core/backup/RestoreService.kt
- [X] T201 [P] [US12] Implement the FitNotes converter from contracts/fitnotes-import.md: create the current schema unseeded in the staging copy, attach the FitNotes file, copy each table with `INSERT … SELECT` keeping `_id` and applying the conversion rules, map the settings row, and count dropped rows by kind. No single row may fail the conversion. Each of these data-model.md constraints is met by a stated rule or by dropping the row: `Category.name`, `exercise.name`, `Routine.name` and `Measurement.name` (trimmed, non-empty, unique); `exercise.exercise_type_id`, `weight_unit_id`, `default_graph_id`, `default_rest_time` and `weight_increment`; `training_log.unit`, `date`, `routine_section_exercise_set_id` and its values ≥ 0; `Comment` (one per set, not blank); `WorkoutComment.date` and `WorkoutTime.workout_date` (one per date); `RoutineSectionExercise` (unique per section and exercise) and `populate_sets_type`; `RoutineSectionExerciseSet.unit` and values; `Goal.type_id`, `unit`, values, shown fields and `target_date` ≥ `start_date`; `MeasurementUnit.type`; `Measurement.goal_type`; `MeasurementRecord.value` and `date`; `Plate` (ranges, one per weight and unit); `Barbell` (weight 0–1000, one per exercise and unit); `ExerciseGraphFavourite.graph_type_id` and `time_period`; every 0/1 flag. In shared/src/commonMain/kotlin/app/ironindex/core/backup/FitNotesConverter.kt and shared/src/commonMain/kotlin/app/ironindex/core/backup/FitNotesSettings.kt
- [X] T202 [US5] Implement *Add workouts*: one transaction on the live database reading the staging copy, with the matching, duplicate and conversion rules of contracts/backup-file.md "Add Workouts", the PR recompute for touched exercises when the live `track_personal_records` is on, and a `MergeSummary` with the counts the summary dialog shows. Rows it creates must meet data-model.md: `Category.name` and `exercise.name` unique ("Name (2)"), `exercise.builtin_key` copied only when no live row has it, `Comment` at most one per set, `WorkoutComment.date` and `WorkoutTime.workout_date` one per date, and `Measurement` created with `builtin_key` copied only when free (else NULL and `custom` 1), its unit, goal and `enabled`, and `sort_order` = MAX + 1. Delete the staging copy afterwards in shared/src/commonMain/kotlin/app/ironindex/core/backup/MergeImporter.kt
- [X] T203 [US12] Change `RestoreService` to the data-model.md "Restore and import" states. After the choice, prepare the staging copy (migrate an older IronIndex file or convert a FitNotes file). Then either *Replace all data* (the existing swap, now also for a converted FitNotes copy) or *Add workouts* (T202, no marker, no restart). Expose a progress `StateFlow` (T199), and check that `recover()` deletes a staging copy without a marker. This amends T117 in shared/src/commonMain/kotlin/app/ironindex/core/backup/RestoreService.kt
- [X] T204 [US12] Reword the existing restore text to the comps (amends T121), in androidApp/src/main/res/values/strings.xml and androidApp/src/main/kotlin/app/ironindex/android/ui/settings/SettingsScreen.kt:
  - The Settings › Data rows take the titles, subtitles and icons from "Settings › Data — dark": *Restore / Import* with "Replace or add to your data from an IronIndex or FitNotes backup", and Delete Workout History in error colour with the trash icon.
  - The confirmation becomes *Restore backup?* / *Import FitNotes backup?* with "Everything in IronIndex, settings included, will be replaced with **file**. This can't be undone." and a *Restore* / *Import* button.
  - The refusals become "This file isn't an IronIndex or FitNotes backup. Nothing was changed.", the missing-column message and the failed-add message.
- [X] T205 [P] [US12] Add the shared dialog parts from docs/design/tokens.md: the `dialog.optionMain`, `dialog.optionDestructive`, `progress.track` and `progress.indicator` tokens in androidApp/src/main/kotlin/app/ironindex/android/ui/theme/IronTokens.kt, plus an `OptionCard` (one target, label reading title and text, chevron option) and a non-dismissable `ProgressDialog` (6 dp determinate bar, percentage, progress-bar semantics announced by TalkBack) in androidApp/src/main/kotlin/app/ironindex/android/ui/components/Dialogs.kt
- [X] T206 [US12] Implement the choice dialog: kind-specific title, the file name wrapped under it, the *Add workouts* and *Replace all data* option cards, "Neither choice can be undone.", and *Cancel* deleting the staging copy. *Replace all data* opens the reworded confirmation, and *Add workouts* starts at once. Replace the indeterminate `RestoringDialog` with `ProgressDialog` using the titles and lines of Detail §13.2. In androidApp/src/main/kotlin/app/ironindex/android/ui/backup/RestoreFlow.kt
- [X] T207 [US12] Implement the *Add workouts* summary dialog per "Restore / Import — states 2":
  - *Workouts added* with the non-zero counts, the "Name (2)" line when it applies, and the *Not imported* group.
  - *Nothing to add* with the skipped count.
  - The list scrolls between dividers and *OK* stays pinned at 200% text.

  In androidApp/src/main/kotlin/app/ironindex/android/ui/backup/ImportSummaryDialog.kt
- [X] T208 [P] [US12] Add quickstart.md scenarios 18 (import a FitNotes backup with *Replace all data* on a fresh install, compare counts with `sqlite3`) and 19 (add the same file twice: the second summary says *Nothing to add*), and change "Scenarios 1–17" to 1–19 in specs/001-ironindex-v1/quickstart.md
- [X] T209 [P] [US12] Write the instrumented test for User Story 12 scenarios 1–6 and User Story 5 scenarios 5–6, using a FitNotes file from T195's builder (share it with androidTest through a common test source or a generated asset), including the choice, confirmation, progress and summary dialogs, in androidApp/src/androidTest/kotlin/app/ironindex/android/backup/ImportTest.kt

**Checkpoint**: Release 1 stories (1–7 and 12) are complete. Run the Phase 15 release gates before shipping.

---

## Phase 11: User Story 8 - Analyse progress and set goals (Priority: P3, Update A)

**Goal**: Graphs, breakdown, rep-max grid, statistics and goals.

**Independent Test**: With a known data set, open each analysis tab and goal type and compare values with
hand-calculated totals, maxima and percentages (spec US8).

### Tests for User Story 8 (write first) ⚠️

- [ ] T145 [P] [US8] Write the aggregation tests (counted sets, volume, per-workout and week / month / year buckets with empty buckets as 0, `first_day_of_week`; Detail §8) in shared/src/commonTest/kotlin/app/ironindex/core/domain/stats/AggregatesTest.kt
- [ ] T146 [P] [US8] Write the exercise graph tests (best set per day, Max Weight for Reps series, Personal Records graph carrying earlier records in, speed and pace units, y-axis rule from Detail §8.1) in shared/src/commonTest/kotlin/app/ironindex/core/domain/stats/ExerciseGraphTest.kt
- [ ] T147 [P] [US8] Write the rep-max grid tests (exact PRs, carry-down from higher rep counts, `_ _` above the highest, filters) in shared/src/commonTest/kotlin/app/ironindex/core/domain/stats/RepMaxGridTest.kt
- [ ] T148 [P] [US8] Write the goal tests (validation per data-model.md Goal.type_id, and every field the goal type shows is > 0 per data-model.md Goal.metric_weight, Goal.reps, Goal.distance, Goal.duration_seconds with Goal.unit, target ≥ start, progress truncated to 0–100, exercise change limited by type; Detail §9) in shared/src/commonTest/kotlin/app/ironindex/core/domain/goals/GoalsTest.kt

### Implementation for User Story 8

- [ ] T149 [P] [US8] Implement aggregates and breakdown in shared/src/commonMain/kotlin/app/ironindex/core/domain/stats/Aggregates.kt
- [ ] T150 [P] [US8] Implement exercise graph series in shared/src/commonMain/kotlin/app/ironindex/core/domain/stats/ExerciseGraph.kt
- [ ] T151 [P] [US8] Implement the rep-max grid and its favourites per data-model.md RepMaxGridFavourite.exercise_ids in shared/src/commonMain/kotlin/app/ironindex/core/domain/stats/RepMaxGrid.kt
- [ ] T152 [P] [US8] Implement goals in shared/src/commonMain/kotlin/app/ironindex/core/domain/goals/Goals.kt
- [ ] T153 [US8] Implement the Canvas graph component (points, trend line, goal line, up to 10 series with dash patterns, tap detail panel, TalkBack summary; research R7) in androidApp/src/main/kotlin/app/ironindex/android/ui/analysis/LineGraph.kt
- [ ] T154 [US8] Implement the Progress screen with Workouts, Breakdown, Exercises, Goals and Records tabs, periods, custom range, full screen and graph favourites per data-model.md ExerciseGraphFavourite.time_period in androidApp/src/main/kotlin/app/ironindex/android/ui/analysis/ProgressScreen.kt
- [ ] T155 [US8] Implement the training screen Graph tab and the ⋮ Stats screen (Records, Stats, Goals) in androidApp/src/main/kotlin/app/ironindex/android/ui/training/GraphTab.kt and androidApp/src/main/kotlin/app/ironindex/android/ui/analysis/ExerciseStatsScreen.kt
- [ ] T156 [US8] Implement share graph as PNG with optional details header (Detail §8) in androidApp/src/main/kotlin/app/ironindex/android/ui/analysis/GraphShare.kt
- [ ] T157 [US8] Turn on the Progress navigation item, Graph tab and Stats menu for Update A in androidApp/src/main/kotlin/app/ironindex/android/ReleaseFeatures.kt
- [ ] T158 [P] [US8] Add a Macrobenchmark for graphs, breakdown and rep-max grid under 1.5 s (SC-003) in benchmark/src/main/kotlin/app/ironindex/benchmark/AnalysisBenchmark.kt

**Checkpoint**: Update A is complete.

---

## Phase 12: User Story 9 - Track body measurements (Priority: P3, Update B)

**Goal**: Record body measurements with goals, coloured changes, history and a graph.

**Independent Test**: Enable a few measurements, add records over several dates, set goals, and confirm colours,
history, graph and unit conversion (spec US9).

- [ ] T159 [P] [US9] Write first: measurement tests (good / bad / neutral by goal type, Specific compares the previous value, unit change with Convert rescales records and `goal_value`, unit in use can't be deleted per data-model.md Measurement.unit_id, record value per data-model.md MeasurementRecord.value) in shared/src/commonTest/kotlin/app/ironindex/core/domain/body/MeasurementsTest.kt
- [ ] T160 [P] [US9] Implement the measurement repository and rules in shared/src/commonMain/kotlin/app/ironindex/core/data/MeasurementRepository.kt
- [ ] T161 [P] [US9] Implement the body tracker CSV export per contracts/csv-export.md in shared/src/commonMain/kotlin/app/ironindex/core/export/CsvExporter.kt
- [ ] T162 [US9] Implement the Body screen (enable, reorder, create and delete measurements and custom units, records with comments, change shown with ▲ / ▼, sign and colour, graph) in androidApp/src/main/kotlin/app/ironindex/android/ui/body/BodyScreen.kt
- [ ] T163 [US9] Show measurement records on Home's day view when enabled (FR-073) in androidApp/src/main/kotlin/app/ironindex/android/ui/home/HomeScreen.kt
- [ ] T164 [US9] Turn on the Body navigation item and body tracker export for Update B in androidApp/src/main/kotlin/app/ironindex/android/ReleaseFeatures.kt

**Checkpoint**: Update B is complete.

---

## Phase 13: User Story 10 - Calculate plates and working weights (Priority: P3, Update C)

**Goal**: Plate calculator, set calculator, 1RM calculator, and plate and bar management.

**Independent Test**: With default and custom plate sets, enter loadable and unloadable targets and confirm the
loading and messages (spec US10).

- [ ] T165 [P] [US10] Write first: plate search tests (heaviest loadable at or below the target with a message, tie goes to heavier plates first, target at or below the bar is an error, per-exercise bar falls back to the default per data-model.md Barbell.exercise_id; Detail §11) in shared/src/commonTest/kotlin/app/ironindex/core/domain/plates/PlateSearchTest.kt
- [ ] T166 [P] [US10] Write first: set calculator tests (percentage, rounding intervals, halves round up, Add To Workout fills a placeholder; Detail §4.7) in shared/src/commonTest/kotlin/app/ironindex/core/domain/plates/SetCalculatorTest.kt
- [ ] T167 [P] [US10] Implement plate search in shared/src/commonMain/kotlin/app/ironindex/core/domain/plates/PlateSearch.kt
- [ ] T168 [P] [US10] Implement the set calculator in shared/src/commonMain/kotlin/app/ironindex/core/domain/plates/SetCalculator.kt
- [ ] T169 [US10] Implement the plate calculator, set calculator and 1RM calculator screens in androidApp/src/main/kotlin/app/ironindex/android/ui/plates/CalculatorsScreen.kt
- [ ] T170 [US10] Implement plate and bar management per unit with validation per data-model.md Plate.weight, Plate.count, Plate.width_ratio, Plate.height_ratio, Barbell.weight in androidApp/src/main/kotlin/app/ironindex/android/ui/plates/PlatesAndBarsScreen.kt
- [ ] T171 [US10] Turn on the calculators menu for Update C in androidApp/src/main/kotlin/app/ironindex/android/ReleaseFeatures.kt

**Checkpoint**: Update C is complete.

---

## Phase 14: User Story 11 - Automatic backup to Google Drive (Priority: P3, Update D)

**Goal**: Automatic backups to the Drive app-data folder, keeping the five newest, with failure reporting.

**Independent Test**: Enable automatic backup, make changes, wait for the job and confirm a backup appears; make six
backups and confirm five remain; restore one onto a fresh install (spec US11).

- [ ] T172 [P] [US11] Write first: scheduling and retention tests from contracts/drive-backup.md (one enqueue per hour, unique replacing work, Backup Now refused within 10 minutes, trim to the newest 4 before upload, no upload when trimming fails, error types; six or more uploads in a row against the fake `DriveStore` leave exactly five files; the first database write schedules a backup whose earliest run, with the 2 h initial delay and the one-enqueue-per-hour limit, is within 4 hours (SC-008)) in shared/src/commonTest/kotlin/app/ironindex/core/backup/DriveBackupTest.kt
- [ ] T173 [P] [US11] Implement the Drive backup orchestration in shared/src/commonMain/kotlin/app/ironindex/core/backup/DriveBackup.kt
- [ ] T174 [P] [US11] Implement `GoogleAuthorizer` with the Identity Services Authorization API (only the `drive.file` and `drive.appdata` scopes) in androidApp/src/main/kotlin/app/ironindex/android/drive/GoogleAuthorizerAndroid.kt
- [ ] T175 [P] [US11] Implement `DriveStore` with Ktor against Drive REST v3 (`files.list`, multipart `files.create`, `files.get?alt=media`, `files.delete` in `appDataFolder`) in androidApp/src/main/kotlin/app/ironindex/android/drive/DriveStoreKtor.kt
- [ ] T176 [US11] Implement `BackupScheduler` and the worker (network required, 2 h initial delay, exponential backoff from 10 min, 5 attempts) in androidApp/src/main/kotlin/app/ironindex/android/work/AutoBackupWorker.kt
- [ ] T177 [US11] Implement Settings › Automatic Backup (enable only after authorisation, Retry / Cancel on failure, Backup Now, list, download, delete, restore, disable keeps uploads; Settings › Restore / Import, which opens the file picker straight away since T121, becomes the *Select Backup* / *Select Automatic Backup* choice; a picked Drive backup continues with the restore and import flow of Detail §13.2, including the *Add workouts* / *Replace all data* choice) and the Home failure banner in androidApp/src/main/kotlin/app/ironindex/android/ui/backup/AutoBackupScreen.kt
- [ ] T178 [US11] Turn on automatic backup for Update D in androidApp/src/main/kotlin/app/ironindex/android/ReleaseFeatures.kt
- [ ] T179 [US11] Check on a real device with a network that the first backup appears on Drive within 4 hours of the first change and that no more than five backups remain after repeated changes (SC-008), and record the result in specs/001-ironindex-v1/checklists/update-d.md

**Checkpoint**: Update D is complete.

---

## Phase 15: Polish & Release Gates

**Purpose**: Performance and accessibility gates for release 1, and release readiness.

- [X] T180 [P] Implement the reference history generator (10 years, about 100,000 sets, written as a `.ironindex` backup and, from the same data, as a FitNotes v22 `.fitnotes` file for SC-003b's import timing; report the database size against Android backup's 25 MB per-app limit, research R14) in tools/refdata/src/main/kotlin/app/ironindex/refdata/Main.kt
- [ ] T181 Implement Macrobenchmarks for cold start under 2 s (SC-002), day switch / exercise open / set save under 300 ms (SC-003a), and backup, restore, FitNotes import with *Replace all data*, and *Add workouts* of a reference-size file onto the reference history, each under 15 s (SC-003b) in benchmark/src/main/kotlin/app/ironindex/benchmark/Release1Benchmarks.kt
- [ ] T182 [P] Generate a baseline profile for Home and the training screen in benchmark/src/main/kotlin/app/ironindex/benchmark/BaselineProfileGenerator.kt
- [ ] T183 Fix any query or composition hot spot the benchmarks expose (indexes per research R4) in shared/src/commonMain/sqldelight/app/ironindex/db/TrainingLog.sq
- [X] T184 [P] Add 200% font-scale screenshot tests for Home, the training screen, Calendar, Routines, Settings, and the restore choice and summary dialogs in androidApp/src/androidTest/kotlin/app/ironindex/android/a11y/LargeTextTest.kt (found: long exercise and routine names were cut off in the top app bar; those screens now use ui/components/WrappingTopAppBar.kt)
- [X] T185 [P] Add the end-to-end TalkBack-style tests (semantics-only navigation) for User Stories 1, 2 and 5 (SC-010), including US5 scenarios 5–6: the restore choice option cards, the announced progress and the *Add workouts* summary, in androidApp/src/androidTest/kotlin/app/ironindex/android/a11y/ScreenReaderJourneyTest.kt (found: Move up / Move down sat on a wrapper TalkBack never focuses, now on each row's own node through ReorderableList's `moveActions`; the extended FABs had no spoken label)
- [X] T186 [P] Add the airplane-mode check for logging, history, routines and timers (SC-006) in androidApp/src/androidTest/kotlin/app/ironindex/android/OfflineTest.kt
- [X] T187 [P] Audit for hard-coded strings and locale formatting (FR-005) and fix them in androidApp/src/main/res/values/strings.xml (joins and numbers now come from string resources and the locale; `Units.parseDecimal` reads native digits such as Arabic-Indic; androidApp/src/test/kotlin/app/ironindex/android/ui/HardcodedTextTest.kt guards against regressions)
- [ ] T188 [P] Write the privacy policy page linked from Settings › Other in docs/privacy-policy.md. Include that app data (the database and preferences) is part of Android cloud backup and device transfer, end-to-end encrypted when the device has a screen lock, and can be turned off in system settings (research R14)
- [ ] T189 Confirm the final product name and application id with the owner, then update the application id, launcher label and store listing name (research R13) in androidApp/build.gradle.kts. "IronIndex" is a working title: no build may be uploaded to Google Play, on any track including internal testing, and no Google Cloud OAuth client may be registered for Drive (US11), until this task is done
- [X] T190 [P] Write the atomicity tests with the harness for every multi-step operation (copy, move, exercise reorder, set reorder, replace exercise, delete set, delete exercise, delete category, delete history, exercise type and unit change, apply routine, copy routine, restore, add workouts): a forced failure partway through leaves every table row-identical (SC-007) in shared/src/commonTest/kotlin/app/ironindex/core/db/AtomicityTest.kt
- [X] T191 Write the instrumented process-kill tests: kill the app at each step of restore (after validation, after the swap, after preferences) and during backup creation and *Add workouts* (mid-merge: the relaunch shows the data unchanged and no staging copy), relaunch, and assert the app holds either the complete old data or the complete restored data with matching preferences, never a mix, and that no partial backup file is left (SC-007) in androidApp/src/androidTest/kotlin/app/ironindex/android/backup/ProcessKillTest.kt (found: a killed backup or FitNotes conversion left its working copy in `databases/`, which Android backup would upload; IronIndexApplication now deletes both at launch)
- [ ] T192 Validate CSV exports in real spreadsheet apps (SC-009). Create the fixture backup tools/refdata/fixtures/csv-edge-cases.ironindex with exercise, category and comment text containing `,`, `"`, a line break, non-ASCII letters (`é`, `ß`, `ü`) and an emoji, plus decimal weights and distances. Restore it, export workout data with comments on, and open the file in Excel (Windows and macOS), Google Sheets and Apple Numbers, with at least Excel and Sheets set to the `de-DE` locale. Check that every row has the header's column count, that text appears unaltered in the right column (line breaks shown as a space, per contracts/csv-export.md), that non-ASCII text is not garbled, and that `62.5` reads as sixty-two and a half. If an app fails (for example Numbers or Sheets showing the BOM as stray characters in the `Date` header), update contracts/csv-export.md, T115 and the exporter before release. Record results in specs/001-ironindex-v1/checklists/release-1.md
- [ ] T193 Run every quickstart.md scenario on both emulators and the benchmarks on the reference phone, and record results in specs/001-ironindex-v1/checklists/release-1.md

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup. Blocks every user story.
- **Release 1 stories (Phases 3–10)**: depend on Foundational.
- **Release gates (Phase 15)**: depend on Phases 3–10. The refdata generator can start any time after Phase 2.
- **Later updates (Phases 11–14)**: depend on release 1 being shipped. Each update is independent of the others.

### User Story Dependencies

- **US1 (P1)**: after Phase 2. No story dependencies. This is the MVP.
- **US2 (P1)**: after Phase 2. Extends US1's exercise list screen (same file), so finish US1's list task first.
- **US3 (P1)**: after Phase 2. Its UI tasks extend US1's set lifecycle and History tab, so they follow US1.
- **US4 (P2)**: after Phase 2. Uses PR recompute from US3 for copy and move. Its Home menu task extends US1's menu.
- **US5 (P2)**: after Phase 2. Restore calls PR recompute from US3.
- **US6 (P2)**: after Phase 2. Add From Workout uses US4's calendar select mode. Apply calls PR recompute from US3.
- **US7 (P2)**: after Phase 2. Its save hooks extend US1's training view model.
- **US12 (P2)**: after US5, whose `RestoreService`, `RestoreFlow` and strings it changes. Uses PR recompute from US3.
- **US8–US11 (P3)**: after release 1. US8 needs US3. US9 extends US5's CSV exporter. US11 needs US5's backup creator.

### Within Each User Story

- Tests marked "write first" fail before their implementation tasks.
- Repositories and domain logic before view models, view models before screens.
- A story's UI test task comes last.

### Parallel Opportunities

- Phase 1: every [P] task after the module setup.
- Phase 2: the six `.sq` schema tasks, enums, seed test, orphan audit, units, date titles, fakes and UI components.
- Inside each story, all "write first" tests run in parallel, then the [P] shared-module implementations.
- With more than one developer, US2, US3, US5 and US7 can run alongside US1 once Phase 2 is done, keeping to the
  same-file notes above.

---

## Parallel Example: User Story 1

```bash
# All US1 tests first, together:
Task: "Write the set lifecycle tests in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/SetLifecycleTest.kt"
Task: "Write the ordering tests in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/OrderingTest.kt"
Task: "Write the comment and cascade tests in shared/src/commonTest/kotlin/app/ironindex/core/data/CommentRepositoryTest.kt"
Task: "Write the counted-set and day-summary tests in shared/src/commonTest/kotlin/app/ironindex/core/domain/logging/DaySummaryTest.kt"
Task: "Write golden share-text tests in shared/src/commonTest/kotlin/app/ironindex/core/export/ShareTextTest.kt"

# Then the independent shared-module pieces together:
Task: "Implement the training log repository in shared/src/commonMain/kotlin/app/ironindex/core/data/TrainingLogRepository.kt"
Task: "Implement the comment repository in shared/src/commonMain/kotlin/app/ironindex/core/data/CommentRepository.kt"
Task: "Implement the share-text formatter in shared/src/commonMain/kotlin/app/ironindex/core/export/ShareTextFormatter.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (Setup) and Phase 2 (Foundational).
2. Complete Phase 3 (User Story 1).
3. **Stop and validate**: run User Story 1's independent test on both emulators.
4. Use it in the gym before going further.

### Release 1

1. Add US2 and US3 (the rest of P1), validating each on its own.
2. Add US4, US5, US6, US7 and US12 (P2).
3. Run Phase 15: benchmarks on the reference phone, accessibility checks, quickstart scenarios 1–19.
4. Confirm the final product name and application id (T189), then ship.

### Later Updates

Ship US8 (Update A), US9 (Update B), US10 (Update C) and US11 (Update D) in any order the owner chooses. Each turns on
its own entry points in `ReleaseFeatures.kt` and needs no schema change.
