---

description: "Task list for Lift Matrix v1"
---

# Tasks: Lift Matrix v1

**Input**: Design documents from `specs/001-liftmatrix-v1/`: [plan.md](plan.md), [spec.md](spec.md),
[research.md](research.md), [data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md).
Exact behaviour is in [`docs/liftmatrix-spec.md`](../../docs/liftmatrix-spec.md) (cited as "Detail §n") and
[`docs/seed-data.md`](../../docs/seed-data.md). Visual design is the Claude Design canvas "Lift Matrix"
(<https://claude.ai/artifact/GAM6zgdahUvRgHm6tD7GuP>; read `project/canvas.json`, then each board's
`project/<Board>.dc.html`). Use its **Lift Matrix screens** page (`ironindex2`) for screens and its **Lift Matrix tokens**
page (`tokens`) for tokens and its **Lift Matrix logo** page for the app icon; ignore the **IronIndex v1** page (early drafts). PNG exports of the screens are in
`docs/design/LiftMatrix-png/`, for anyone who can't open the canvas. The detail spec decides behaviour, the comps decide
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
| shared main | `shared/src/commonMain/kotlin/app/liftmatrix/core/` |
| shared tests | `shared/src/commonTest/kotlin/app/liftmatrix/core/` |
| schema | `shared/src/commonMain/sqldelight/app/liftmatrix/db/` |
| android main | `androidApp/src/main/kotlin/app/liftmatrix/android/` |
| android tests | `androidApp/src/androidTest/kotlin/app/liftmatrix/android/` |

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
- [X] T003 Configure the `shared` module in shared/build.gradle.kts: targets `android` (AGP 9 `com.android.kotlin.multiplatform.library` plugin, with host tests in `androidHostTest`) and `jvm`, SQLite 3.18 dialect (API 29 ships SQLite 3.22), SQLDelight database `LiftMatrixDb` (package `app.liftmatrix.db`, `verifyMigrations = true`, schema output directory), and no Android dependencies in `commonMain` (contracts/platform-interfaces.md, Rules)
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

- [X] T010 [P] Write shared/src/commonMain/sqldelight/app/liftmatrix/db/Category.sq: table, CRUD and ordering queries; constraints per data-model.md Category.name, Category.builtin_key, Category.colour, Category.sort_order
- [X] T011 [P] Write shared/src/commonMain/sqldelight/app/liftmatrix/db/Exercise.sq: table with **FK ↓ Category**, CRUD, search and favourite queries; constraints per data-model.md exercise.name, exercise.builtin_key, exercise.category_id, exercise.exercise_type_id, exercise.notes, exercise.weight_increment, exercise.default_graph_id, exercise.default_rest_time, exercise.weight_unit_id, exercise.is_favourite
- [X] T012 [P] Write shared/src/commonMain/sqldelight/app/liftmatrix/db/TrainingLog.sq: table with indexes `(date)`, `(exercise_id, date)`, `(exercise_id, is_personal_record)` and day, exercise-history and counted-set queries; constraints per data-model.md training_log.exercise_id, training_log.date, training_log.metric_weight, training_log.reps, training_log.unit, training_log.distance, training_log.duration_seconds, training_log.routine_section_exercise_set_id, training_log.timer_auto_start, training_log.is_personal_record, training_log.is_complete, training_log.is_pending_update
- [X] T013 [P] Write shared/src/commonMain/sqldelight/app/liftmatrix/db/Comment.sq, WorkoutComment.sq and WorkoutTime.sq with index `(owner_type_id, owner_id)` and upsert-by-date queries; constraints per data-model.md Comment.date, Comment.owner_type_id, Comment.owner_id, Comment.comment, WorkoutComment.date, WorkoutComment.comment, WorkoutTime.workout_date, WorkoutTime.start_date_time, WorkoutTime.end_date_time
- [X] T014 [P] Write shared/src/commonMain/sqldelight/app/liftmatrix/db/Routine.sq covering Routine, RoutineSection, RoutineSectionExercise and RoutineSectionExerciseSet with their cascades and the unique `(routine_section_id, exercise_id)`; constraints per data-model.md Routine.name, Routine.notes, RoutineSection.routine_id, RoutineSection.name, RoutineSection.sort_order, RoutineSectionExercise.routine_section_id, RoutineSectionExercise.exercise_id, RoutineSectionExercise.sort_order, RoutineSectionExercise.populate_sets_type, RoutineSectionExerciseSet.routine_section_exercise_id, RoutineSectionExerciseSet.metric_weight, RoutineSectionExerciseSet.reps, RoutineSectionExerciseSet.sort_order, RoutineSectionExerciseSet.distance, RoutineSectionExerciseSet.duration_seconds, RoutineSectionExerciseSet.unit
- [X] T015 [P] Write the later-release tables so schema version 1 is complete: shared/src/commonMain/sqldelight/app/liftmatrix/db/Goal.sq, Measurement.sq (Measurement, MeasurementRecord, MeasurementUnit with **FK ✕**), Plate.sq, Barbell.sq, ExerciseGraphFavourite.sq and RepMaxGridFavourite.sq; constraints per data-model.md Goal.type_id, Goal.exercise_id, Goal.metric_weight, Goal.reps, Goal.unit, Goal.distance, Goal.duration_seconds, Goal.start_date, Goal.target_date, Goal.sort_order, MeasurementUnit.type, MeasurementUnit.long_name, MeasurementUnit.short_name, Measurement.name, Measurement.builtin_key, Measurement.unit_id, Measurement.goal_type, Measurement.goal_value, Measurement.custom, Measurement.enabled, Measurement.sort_order, MeasurementRecord.measurement_id, MeasurementRecord.date, MeasurementRecord.time, MeasurementRecord.value, MeasurementRecord.comment, Plate.weight, Plate.unit, Plate.count, Plate.enabled, Plate.colour, Plate.width_ratio, Plate.height_ratio, Barbell.weight, Barbell.unit, Barbell.exercise_id, ExerciseGraphFavourite.group_id, ExerciseGraphFavourite.exercise_id, ExerciseGraphFavourite.graph_type_id, ExerciseGraphFavourite.sort_order, ExerciseGraphFavourite.is_default, ExerciseGraphFavourite.time_period, ExerciseGraphFavourite.custom_start_date, ExerciseGraphFavourite.custom_end_date, RepMaxGridFavourite.exercise_ids, RepMaxGridFavourite.rep_counts, RepMaxGridFavourite.is_default, RepMaxGridFavourite.sort_order
- [X] T016 Implement the database factory in shared/src/commonMain/kotlin/app/liftmatrix/core/db/DatabaseFactory.kt: `PRAGMA foreign_keys = ON` on every connection, WAL mode, `user_version` from the SQLDelight schema version (Detail §3.5), database file in the default databases directory (`Context.getDatabasePath`) so Android backup includes it (research R14), plus the Android driver in shared/src/androidMain/kotlin/app/liftmatrix/core/db/AndroidDriver.kt. For tests, declare `expect fun createTestDriver(): SqlDriver` (plus `createTestDatabase()` on top of it; the atomicity harness wraps the raw driver) in shared/src/commonTest/kotlin/app/liftmatrix/core/db/TestDatabase.kt, with `actual` implementations using the in-memory sqlite-jdbc driver (same pragmas as the factory) in shared/src/jvmTest/kotlin/app/liftmatrix/core/db/TestDatabase.jvm.kt and shared/src/androidHostTest/kotlin/app/liftmatrix/core/db/TestDatabase.android.kt, so every `commonTest` database test runs on both JVM-based targets
- [X] T017 Implement the transaction helper used by every multi-row write (Constitution II) in shared/src/commonMain/kotlin/app/liftmatrix/core/db/Transactions.kt
- [X] T018 Write the atomicity harness (after T017, because it adds the fault hook to shared/src/commonMain/kotlin/app/liftmatrix/core/db/Transactions.kt) in shared/src/commonTest/kotlin/app/liftmatrix/core/db/AtomicityHarness.kt: a test-only fault hook in the transaction helper that throws after the Nth statement, and a row-for-row snapshot comparison of every table; include a test that a forced failure inside the helper leaves the database unchanged (SC-007)
- [X] T019 [P] Implement the enumerations from Detail §3.3 (ten exercise types with their fields, distance units, populate types, graph types, goal types) in shared/src/commonMain/kotlin/app/liftmatrix/core/model/Enums.kt

### Seed data and integrity tooling

- [X] T020 [P] Write first: seed test in shared/src/commonTest/kotlin/app/liftmatrix/core/db/SeedTest.kt asserting 11 categories with their colours (Abs #F1C40F), 102 exercises with category, type and `builtin_key`, 15 measurements with their `builtin_key` per data-model.md Measurement.builtin_key, 6 measurement units, plates and bars exactly as docs/seed-data.md
- [X] T021 Implement seeding at version-1 creation only (never in migrations, data-model.md Migration policy) in shared/src/commonMain/kotlin/app/liftmatrix/core/db/Seed.kt
- [X] T022 [P] Implement the orphan audit (polymorphic comments, default-bar sentinel, comma-joined grid favourites, research R3) as a test utility in shared/src/commonTest/kotlin/app/liftmatrix/core/db/OrphanAudit.kt
- [X] T023 [P] Set up the migration harness: export the version-1 schema, create shared/src/jvmTest/resources/fixtures/v1.db, and add shared/src/jvmTest/kotlin/app/liftmatrix/core/db/MigrationTest.kt that opens each fixture with the current code (Constitution, migration test per schema change) and asserts the upgrade adds, renames and removes no built-in row (rows with a `builtin_key` are unchanged; FR-020a)

### Preferences, units and formatting

- [X] T024 Implement the typed preference registry with every key and default from Detail §14 (including `rest_timer_seconds` 180) in shared/src/commonMain/kotlin/app/liftmatrix/core/prefs/PrefKeys.kt, the DataStore-backed store in shared/src/commonMain/kotlin/app/liftmatrix/core/prefs/PreferenceStore.kt, and its file location in shared/src/androidMain/kotlin/app/liftmatrix/core/prefs/DataStoreLocation.kt (under `files/datastore/`, the path Android backup includes; research R14)
- [X] T025 [P] Write first: unit conversion tests (kg↔lbs with 2.20462 and 0.45359…, distance units, 2-decimal storage, locale decimal parsing so `62,5` reads 62.5) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/units/UnitConversionTest.kt
- [X] T026 Implement unit conversion and locale number parsing in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/units/Units.kt
- [X] T027 [P] Write first: date title tests (Today, Yesterday, Tomorrow, `EEEE, MMMM d` with the year when not this year) in shared/src/commonTest/kotlin/app/liftmatrix/core/format/DateTitleTest.kt, then implement shared/src/commonMain/kotlin/app/liftmatrix/core/format/DateTitle.kt

### Platform interfaces

- [X] T028 Declare every interface in contracts/platform-interfaces.md (Clock, NameResolver, NumberFormatter, TimerHost, WorkoutTimerNotifier, BackupScheduler, FileGateway, DatabaseFiles, GoogleAuthorizer, DriveStore, AppRestarter, PermissionGate) in shared/src/commonMain/kotlin/app/liftmatrix/core/platform/PlatformInterfaces.kt
- [X] T029 [P] Add a fake for each platform interface in shared/src/commonTest/kotlin/app/liftmatrix/core/platform/Fakes.kt
- [X] T030 [P] Implement `Clock`, `NumberFormatter` and `NameResolver` for Android in androidApp/src/main/kotlin/app/liftmatrix/android/platform/BasicPlatform.kt. In v1 `NameResolver` returns the stored English name (FR-020b, research R11); no `builtin_*` string resources are needed yet
- [X] T031 Wire dependency injection: shared modules in shared/src/commonMain/kotlin/app/liftmatrix/core/di/CoreModule.kt and Android modules in androidApp/src/main/kotlin/app/liftmatrix/android/di/AppModule.kt

### Theme, shell and shared components

- [X] T032 Transcribe the Claude Design tokens page (all Material 3 colour roles for dark and light, IronIndex tokens, type scale and numeral styles, shapes, spacing, elevation, icon list, motion) into docs/design/tokens.md, so the values are versioned in the repo
- [X] T033 Implement the Compose theme from docs/design/tokens.md in androidApp/src/main/kotlin/app/liftmatrix/android/ui/theme/ (Color.kt, Type.kt with Roboto Flex numeral styles, Shape.kt, IronTokens.kt, Theme.kt). Light theme uses Volt only as a fill: override components that draw `primary` as text or lines (text buttons, focus ring, switch, radio, slider, text field focus, date and time pickers) to `onSurface`
- [X] T034 [P] Write first: category display colour tests (keep hue, mix toward white in dark or black in light in 2% steps until 3:1 against `surfaceContainerHighest`; colours that pass are unchanged; Detail §5) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/colour/DisplayColourTest.kt, then implement shared/src/commonMain/kotlin/app/liftmatrix/core/domain/colour/DisplayColour.kt
- [X] T035 Implement the app shell in androidApp/src/main/kotlin/app/liftmatrix/android/MainActivity.kt and androidApp/src/main/kotlin/app/liftmatrix/android/ui/AppNavHost.kt: bottom navigation bar with Today, Calendar and Settings on top-level screens only, hidden on detail screens (FR-010a, Detail §4.1)
- [X] T036 [P] Implement release gating (Progress, Body, Graph tab, Stats, calculators, Drive backup hidden in release 1) in androidApp/src/main/kotlin/app/liftmatrix/android/ReleaseFeatures.kt
- [X] T037 [P] Implement the accessible reorderable list (drag handle plus Move up / Move down custom accessibility actions, FR-096) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/ReorderableList.kt
- [X] T038 [P] Implement the number stepper (− / + by increment, locale input, restacks below the number at large font scale) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/NumberStepper.kt
- [X] T039 [P] Implement the set row (number, weight, reps or distance and time, PR trophy plus "PR" label, comment button, optional complete checkbox, planned styling) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetRow.kt
- [X] T040 [P] Implement the set selection dialog (all ticked, exercise heading toggles its sets, select all, Cancel / Edit / action; Detail §7) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetSelectionDialog.kt
- [X] T041 [P] Implement shared dialogs (confirm, confirm with required checkbox, discard changes) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/Dialogs.kt
- [X] T042 [P] Add the instrumented accessibility check helper that runs Accessibility Test Framework checks on a composable (SC-010) in androidApp/src/androidTest/kotlin/app/liftmatrix/android/a11y/AccessibilityChecks.kt

**Checkpoint**: the app launches to an empty shell with seeded data; all foundational tests pass.

---

## Phase 3: User Story 1 - Log today's workout (Priority: P1) 🎯 MVP

**Goal**: Page through days, pick an exercise, log, edit, delete, comment, reorder and share sets, with prefill from
the last real session.

**Independent Test**: On a fresh install, choose a unit system, log three exercises with several sets each, edit one
set, delete one, add comments, reorder, restart, and confirm everything shows exactly as entered (spec US1).

### Tests for User Story 1 (write first) ⚠️

- [X] T043 [P] [US1] Write the set lifecycle tests in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/SetLifecycleTest.kt: all-zero form refused; save target order (sole placeholder, then first pending by lowest id, then insert) per data-model.md training_log "Save target"; Update clears `is_pending_update`; prefill rules including pending prefill (Detail §4.2, FR-042)
- [X] T044 [P] [US1] Write the ordering tests in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/OrderingTest.kt: exercise reorder rewrites the day's rows with new ids and re-points comments per data-model.md Comment.owner_id; set reorder keeps the id sequence (Detail §4.3)
- [X] T045 [P] [US1] Write the comment and cascade tests in shared/src/commonTest/kotlin/app/liftmatrix/core/data/CommentRepositoryTest.kt: one comment per set, deleting a set deletes its comment, workout comment is one row per date per data-model.md WorkoutComment.date; run the orphan audit after each delete
- [X] T046 [P] [US1] Write the counted-set and day-summary tests (pending and all-zero rows excluded, FR-061) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/DaySummaryTest.kt
- [X] T047 [P] [US1] Write the replace-exercise tests (fields the new type lacks are zeroed, PR flags cleared; Detail §14.1) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/ReplaceExerciseTest.kt
- [X] T048 [P] [US1] Write golden share-text tests (all options off, each option on its own, all on) with a fixed locale and clock (contracts/share-text.md), in shared/src/commonTest/kotlin/app/liftmatrix/core/export/ShareTextTest.kt

### Implementation for User Story 1

- [X] T049 [P] [US1] Implement the training log repository (day sets, exercise history, insert, update, delete in one transaction with comment cleanup) in shared/src/commonMain/kotlin/app/liftmatrix/core/data/TrainingLogRepository.kt; field rules per data-model.md training_log.metric_weight, training_log.unit, training_log.is_pending_update
- [X] T050 [P] [US1] Implement the comment repository (set comments, workout comment upsert per date) in shared/src/commonMain/kotlin/app/liftmatrix/core/data/CommentRepository.kt; rules per data-model.md Comment.comment, WorkoutComment.date
- [X] T051 [US1] Implement the set lifecycle (validation, prefill, save target, select / update / delete, `timer_auto_start` handling) in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/logging/SetLifecycle.kt
- [X] T052 [US1] Implement exercise and set ordering in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/logging/Ordering.kt
- [X] T053 [P] [US1] Implement the day summary (exercise count, counted sets, total weight) in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/logging/DaySummary.kt
- [X] T054 [P] [US1] Implement day-summary actions (delete exercises from the day, replace exercise) in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/logging/DayActions.kt
- [X] T055 [P] [US1] Implement the share-text formatter per contracts/share-text.md in shared/src/commonMain/kotlin/app/liftmatrix/core/export/ShareTextFormatter.kt
- [X] T056 [US1] Implement the welcome dialog (unit system required before OK; also sets built-in measurement units; FR-101, Detail §10) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/welcome/WelcomeDialog.kt
- [X] T057 [US1] Implement Home in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeScreen.kt and HomeViewModel.kt: 1000-page day pager with optional skip-empty-dates, date title that returns to today, previous / next arrows (long press jumps 7 days), summary row, one card per exercise showing its name and every set (no category, count or "+N more"), the whole card opens the exercise, Add exercise button, empty-day Start New Workout
- [X] T058 [US1] Implement Home selection mode (long press, Delete, Replace exercise, Select all, reorder by drag or Move up / down) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeSelectionMode.kt
- [X] T059 [US1] Implement Home's ⋮ day menu (Add, Workout comment, Share, plus slots that US4, US6 and US7 fill) and the workout comment dialog in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/DayMenu.kt and androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/WorkoutCommentDialog.kt
- [X] T060 [US1] Implement the share workout dialog (set selection, Options, share sheet) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/ShareWorkoutDialog.kt
- [X] T061 [US1] Implement the basic exercise picker (A–Z list, category chips, last-performed detail line, tap opens the training screen for the viewed date) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/ExerciseListScreen.kt
- [X] T062 [US1] Implement the training screen shell (app bar with notes and rest-timer slots, Track and History tabs, no ⋮ in release 1) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/TrainingScreen.kt and TrainingViewModel.kt
- [X] T063 [US1] Implement the Track tab in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/TrackTab.kt: fields by exercise type, unit shown as a label only, steppers by the exercise increment, Save / Clear swapping to Update / Delete when a set is selected, set list with comment buttons, drag and Move up / down, scroll to the saved row, toast
- [X] T064 [US1] Implement Mark Sets Complete and Auto-Select Next Set on the Track tab (checkbox per row, completed / pending counts, Next Exercise prompt; FR-015, Detail §4.2) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/CompletionFlow.kt
- [X] T065 [US1] Implement the set comment dialog (read-only for an existing comment, edit, delete with confirm; Detail §4.4) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/SetCommentDialog.kt
- [X] T066 [US1] Implement the workout bar and sheet (bar shows `Workout · n of m` with no date; sheet shows the date, the day's exercises with set counts, tap to switch, Add exercise, Go to day view; FR-010b) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/WorkoutSheet.kt
- [X] T067 [US1] Implement the History tab (all sets newest first, sticky date headers, day statistics dialog, set detail dialog with volume or speed and pace, Edit sets, Copy sets, Edit set, Copy set creating pending sets on the viewed date; Detail §5) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/HistoryTab.kt
- [X] T068 [US1] Implement the Settings screen with the General section (theme, unit system, week start, default weight increment, Home Screen Settings, Mark Sets Complete, Auto-Select Next Set, Keep Screen On; Detail §14.1) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/SettingsScreen.kt
- [X] T069 [P] [US1] Write the Compose UI tests for acceptance scenarios 1–8 of User Story 1 with accessibility checks, plus SC-001: with history, opening an exercise and tapping Save logs a copy of last session's first set in two taps, in androidApp/src/androidTest/kotlin/app/liftmatrix/android/home/LogWorkoutTest.kt

**Checkpoint**: User Story 1 works on its own and is the MVP.

---

## Phase 4: User Story 2 - Manage exercises and categories (Priority: P1)

**Goal**: Search, favourite, create, edit and delete exercises and categories, with safe type and unit changes.

**Independent Test**: On a fresh install, confirm the seeded lists, create a custom exercise, log a set, change its
weight unit with each option, change its type, and delete it; history is converted, zeroed or removed as described
(spec US2).

### Tests for User Story 2 (write first) ⚠️

- [X] T070 [P] [US2] Write the exercise repository tests (unique trimmed name per data-model.md exercise.name, rename clears `builtin_key`, list order is alphabetical ignoring letter case (FR-024), delete cascades to sets, comments, routine entries, goals, graph favourites and bars, and removes the id from grid favourites per data-model.md RepMaxGridFavourite.exercise_ids; orphan audit after each) in shared/src/commonTest/kotlin/app/liftmatrix/core/data/ExerciseRepositoryTest.kt
- [X] T071 [P] [US2] Write the exercise type change tests (zeroes fields the new type lacks in training_log and RoutineSectionExerciseSet, deletes invalid goals and graph favourites; Detail §5) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/exercises/TypeChangeTest.kt
- [X] T072 [P] [US2] Write the weight unit change tests (Convert Existing Values vs Just Change Unit across training_log, RoutineSectionExerciseSet and Goal; per data-model.md exercise.weight_unit_id) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/exercises/WeightUnitChangeTest.kt
- [X] T073 [P] [US2] Write the category repository tests (unique name per data-model.md Category.name, `sort_order` rules per data-model.md Category.sort_order, alphabetical mode ignores letter case (FR-024), delete cascade in one transaction, orphan audit) in shared/src/commonTest/kotlin/app/liftmatrix/core/data/CategoryRepositoryTest.kt
- [X] T074 [P] [US2] Write the search tests (every word must appear, any order, case-insensitive, scoped to a category when inside one) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/exercises/ExerciseSearchTest.kt

### Implementation for User Story 2

- [X] T075 [P] [US2] Implement the exercise repository in shared/src/commonMain/kotlin/app/liftmatrix/core/data/ExerciseRepository.kt
- [X] T076 [P] [US2] Implement the category repository in shared/src/commonMain/kotlin/app/liftmatrix/core/data/CategoryRepository.kt
- [X] T077 [P] [US2] Implement exercise search with match ranges for bolding in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/exercises/ExerciseSearch.kt
- [X] T078 [US2] Implement the type change and weight unit change operations in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/exercises/TypeChange.kt and WeightUnitChange.kt
- [X] T079 [US2] Extend the exercise list in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/ExerciseListScreen.kt: search with bold matches, Favourites chip only once a favourite exists, row menu (Edit, Delete, Favourite / Unfavourite, History), New exercise, no-results state offering to create
- [X] T080 [US2] Implement the add / edit exercise screen (New Exercise / Update Exercise, Save and New, discard prompt, type and unit confirm dialogs with an example) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/ExerciseEditScreen.kt; validation per data-model.md exercise.name, exercise.exercise_type_id, exercise.weight_unit_id
- [X] T081 [US2] Implement exercise delete listing what else it removes (workouts, routines, goals, graph favourites; only the counts above 0) with a required checkbox whenever any count is above 0 (Detail §5) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/DeleteExerciseDialog.kt
- [X] T082 [US2] Implement the categories screen (alphabetical or manual order, reorder, Colours toggle, edit, and delete listing what it removes (exercises, workouts, routines, goals, graph favourites; only the counts above 0) with a required checkbox when the category has exercises; Detail §5) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/categories/CategoryListScreen.kt
- [X] T083 [US2] Implement the category edit dialog with the 20-colour picker shown in display colours, near-duplicate hint, default to the first unused colour per data-model.md Category.colour, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/categories/CategoryEditDialog.kt
- [X] T084 [US2] Implement the exercise notes dialog (notes, weight increment, default rest time per data-model.md exercise.default_rest_time; default graph hidden until Update A; Detail §4.7) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/ExerciseNotesDialog.kt
- [X] T085 [P] [US2] Write the Compose UI tests for User Story 2 acceptance scenarios 1–5 in androidApp/src/androidTest/kotlin/app/liftmatrix/android/exercises/ManageExercisesTest.kt

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - See personal records and estimated 1RM (Priority: P1)

**Goal**: Correct PR flags after every save, update, delete, move and restore, and estimated 1RM values.

**Independent Test**: Log a known sequence of sets, delete and move some, and compare PR flags and estimated 1RM with
hand-calculated results (spec US3).

### Tests for User Story 3 (write first) ⚠️

- [X] T086 [P] [US3] Write the PR detection tests (eligibility including `is_pending_update = 0` and the exercise types with records per data-model.md training_log "PR-eligible set", greater weight at 2 decimals, tie goes to the earlier set, a new PR clears dominated flags; single-field types: best value ever, distance compared in metres, at most one flag per exercise; no records for the other two-field types; Detail §12) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/records/PersonalRecordsTest.kt
- [X] T087 [P] [US3] Write the recompute tests against a reference data set with expected flags (SC-005) covering weight-and-reps and each single-field type, including after delete, move and an exercise type change, in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/records/RecomputeTest.kt and shared/src/commonTest/resources/records/reference.csv
- [X] T088 [P] [US3] Write the estimated 1RM tests (Brzycki for reps ≤ 10, Epley above, 0 for non-positive input, inverse weight-for-reps, rep table 1–15 in 0.5 steps, `estimated_1rm_max_reps_to_include` cap) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/records/EstimatedOneRepMaxTest.kt

### Implementation for User Story 3

- [X] T089 [P] [US3] Implement PR detection in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/records/PersonalRecords.kt
- [X] T090 [P] [US3] Implement PR recompute per exercise and for all exercises in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/records/Recompute.kt
- [X] T091 [P] [US3] Implement estimated 1RM and the rep table in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/records/EstimatedOneRepMax.kt
- [X] T092 [US3] Call PR detection on save and update, and recompute after deleting a PR set, inside the same transaction, in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/logging/SetLifecycle.kt
- [X] T093 [US3] Add estimated 1RM to the History tab's set detail and Best est. 1RM to day statistics in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/HistoryTab.kt
- [X] T094 [US3] Implement Settings › Track Personal Records (turning on offers to calculate) and the Calculate Personal Records screen (Tap To Calculate, progress, Records Calculated) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/RecalculateRecordsScreen.kt
- [X] T095 [P] [US3] Write the Compose UI test for User Story 3 scenarios 1–3 and 5 (PR row shows trophy and "PR" label) in androidApp/src/androidTest/kotlin/app/liftmatrix/android/records/PersonalRecordsUiTest.kt

**Checkpoint**: User Stories 1–3 work; PR flags are correct.

---

## Phase 6: User Story 4 - Browse history, copy and move workouts (Priority: P2)

**Goal**: Month calendar and list, filters, read-only workout detail, copy and move between dates, delete history.

**Independent Test**: Log workouts on several dates, filter the calendar, copy one day to today and move another to a
new date; sets, comments and times end where expected and PRs are recalculated (spec US4).

### Tests for User Story 4 (write first) ⚠️

- [X] T096 [P] [US4] Write the copy workout tests (rows appended as pending with `timer_auto_start = 1`, PR cleared then recomputed, optional set comments, workout comment replacing the target's per data-model.md WorkoutComment.date, workout time replacing per data-model.md WorkoutTime.workout_date; Detail §7) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/history/CopyWorkoutTest.kt
- [X] T097 [P] [US4] Write the move workout tests (ids kept, new date, PR recompute; a partial move leaves the workout comment and time on the source date; a full move carries them and replaces any on the target per data-model.md WorkoutComment.date and WorkoutTime.workout_date; Detail §7) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/history/MoveWorkoutTest.kt
- [X] T098 [P] [US4] Write the delete history tests (all or date range × all or selected exercises; comment and time removed only under the FR-052 rule; orphan audit) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/history/DeleteHistoryTest.kt
- [X] T099 [P] [US4] Write the calendar query tests (category match any / all, exercise filter with exactly / at least / at most / any on the same row, dots for every category on a matching day, workout count rules; Detail §7.1) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/history/CalendarQueryTest.kt

### Implementation for User Story 4

- [X] T100 [P] [US4] Implement copy workout in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/history/CopyWorkout.kt
- [X] T101 [P] [US4] Implement move workout in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/history/MoveWorkout.kt
- [X] T102 [P] [US4] Implement delete history in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/history/DeleteHistory.kt
- [X] T103 [P] [US4] Implement calendar queries and filters in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/history/CalendarQueries.kt
- [X] T104 [US4] Implement the month view (endless months, weekday columns from `first_day_of_week`, bold today, filled selected day, category dots in display colours or an outline ring when dots are off, previous / next workout pill with `N workouts`, optional workout panel, Today action) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/CalendarScreen.kt and CalendarViewModel.kt
- [X] T105 [US4] Implement the list view with its Category dots, Category names and Show sets toggles in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/CalendarListView.kt
- [X] T106 [US4] Implement the filter sheet (modal bottom sheet, categories with match any / all, exercise criteria, Reset, active state shown by more than colour) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/FilterSheet.kt
- [X] T107 [US4] Implement workout detail (swipe between dates with events, comment and time at the top, sets grouped by exercise, OK / Go to / Select by mode) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/WorkoutDetailScreen.kt
- [X] T108 [US4] Implement the calendar picking modes (copy to, copy from, move to, select) with the notice line and the copy and move confirmations (remembered copy options; the move confirmation shows the comment and time checkboxes only when the source day has one and every set is being moved; Detail §7) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/CalendarModes.kt
- [X] T109 [US4] Add Copy to Home's ⋮ menu (Copy this workout, Move this workout, Copy previous workout) and wire the empty-day Copy Previous Workout button in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/DayMenu.kt
- [X] T110 [US4] Implement Settings › Delete Workout History (range, exercises, required checkbox, offer PR recalculation) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/DeleteHistoryScreen.kt
- [X] T111 [P] [US4] Write the Compose UI tests for User Story 4 scenarios 1–4 in androidApp/src/androidTest/kotlin/app/liftmatrix/android/calendar/HistoryTest.kt
- [X] T194 [US4] Decide the copy, move and routine-apply set selection dialogs' *Edit* button. Decided 2026-12-06: dropped. The dialogs keep Cancel and the action; Detail §7 and spec.md record why, and the designs are updated to match. No code change

**Checkpoint**: User Stories 1–4 work independently.

---

## Phase 7: User Story 5 - Protect data with local backup, restore and export (Priority: P2)

**Goal**: Save or share a full backup, restore safely, and export workouts as CSV.

**Independent Test**: Log varied data, back it up, wipe the app, restore, and confirm every record and setting is back;
export to CSV and open it in a spreadsheet (spec US5).

### Tests for User Story 5 (write first) ⚠️

- [X] T112 [P] [US5] Write the backup round-trip test (every row and every preference equal after restore onto a fresh database; SC-004) in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/BackupRoundTripTest.kt
- [X] T113 [P] [US5] Write the restore validation tests from contracts/backup-file.md (not SQLite, missing core tables, newer version refused with live bytes unchanged, older version migrated in a copy, migration failure leaves live data and deletes the copy, a running workout timer is stopped with no `WorkoutTime` row saved) in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/RestoreValidationTest.kt
- [X] T114 [P] [US5] Write the settings snapshot tests (built only in the copy, unknown keys ignored, missing keys reset to defaults, first-run flags off, no `android_metadata` in the copy) in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/SettingsSnapshotTest.kt
- [X] T115 [P] [US5] Write the CSV export tests from contracts/csv-export.md (leading UTF-8 BOM, quoting of `,` `"` and line breaks, `de-DE` still writes `62.5`, constant column count, Comment column only when enabled) in shared/src/commonTest/kotlin/app/liftmatrix/core/export/CsvExportTest.kt (changed 2026-12-28 by T192, decided by the owner: a comma-decimal phone such as `de-DE` now writes `62,5` with `;` between cells, and a dot-decimal one `62.5` with `,`)

### Implementation for User Story 5

- [X] T116 [P] [US5] Implement backup creation (WAL checkpoint, copy with writes blocked, `settings` table built in the copy, `android_metadata` excluded, file naming) in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/BackupCreator.kt and shared/src/commonMain/kotlin/app/liftmatrix/core/backup/SettingsSnapshot.kt
- [X] T117 [US5] Implement restore (validate, refuse newer, migrate older in a temporary copy, swap, restore preferences, stop a running workout timer through `WorkoutTimerStore.clear()` and `WorkoutTimerNotifier.clear()` without saving a `WorkoutTime` row (Detail §13.2), recompute PRs, restart; data-model.md Restore states). Make it crash-safe: swap the database by atomic file rename, and write a recovery marker before the swap so that on the next launch an interrupted restore either finishes (preferences, PR recompute) or rolls back to the old database (SC-007) in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/RestoreService.kt
- [X] T118 [P] [US5] Implement the workout CSV exporter in shared/src/commonMain/kotlin/app/liftmatrix/core/export/CsvExporter.kt
- [X] T119 [P] [US5] Implement `FileGateway`, `DatabaseFiles` and `AppRestarter` for Android (FileProvider share URIs, Storage Access Framework save and open, private export folder emptied first; the `IronIndex/` folder lives in the cache directory so Android backup excludes it, research R14; `DatabaseFiles.withWritesBlocked` begins an IMMEDIATE transaction on the live driver, `DatabaseFiles.open` opens a copy as is without adding `android_metadata`, and `RestoreService.recover()` runs at launch before the database opens; until T139 a no-op `WorkoutTimerNotifier` is bound) in androidApp/src/main/kotlin/app/liftmatrix/android/platform/FilesPlatform.kt and androidApp/src/main/res/xml/file_paths.xml
- [X] T120 [US5] Implement Settings › Backup (Save and Share, both showing the personal-data notice; FR-080) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/BackupScreen.kt
- [X] T121 [US5] Implement Settings › Restore (pick file, confirm, clear error messages, restart) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/RestoreFlow.kt
- [X] T122 [US5] Implement Settings › Spreadsheet Export (workout data, include comments and timestamp options; the Workout Data / Body Tracker Data choice arrives with T164) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/ExportScreen.kt
- [X] T123 [P] [US5] Write the instrumented test for User Story 5 scenarios 1–4, including a newer-version file refused, in androidApp/src/androidTest/kotlin/app/liftmatrix/android/backup/BackupRestoreTest.kt

**Checkpoint**: User Stories 1–5 work; data can be protected.

---

## Phase 8: User Story 6 - Train from routines (Priority: P2)

**Goal**: Build routines of days and exercises, apply a day or one exercise, and log against the pending sets.

**Independent Test**: Create a routine with one day holding one exercise of each populate type, apply it, and confirm
the pending sets created match the rules (spec US6).

### Tests for User Story 6 (write first) ⚠️

- [X] T124 [P] [US6] Write the apply-routine tests (predefined sets fill empty values from the latest log of the same routine set; distance unit fallback; copy previous workout copies the latest day or one empty row; none creates nothing; rows inserted pending per data-model.md training_log.is_pending_update; predefined with no sets refused; LOG ALL on an empty day refused; Detail §6) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/routines/ApplyRoutineTest.kt
- [X] T125 [P] [US6] Write the routine repository tests (unique name per data-model.md Routine.name, deep copy, cascades, `sort_order` rules, one exercise per section per data-model.md RoutineSectionExercise.populate_sets_type and the unique pair, Move Day refused when the target has the exercise, Add from workout) in shared/src/commonTest/kotlin/app/liftmatrix/core/data/RoutineRepositoryTest.kt

### Implementation for User Story 6

- [X] T126 [P] [US6] Implement the routine repository in shared/src/commonMain/kotlin/app/liftmatrix/core/data/RoutineRepository.kt
- [X] T127 [P] [US6] Implement apply routine (pending rows, PR recompute, first exercise to open; applying never starts the workout timer, decided 2026-12-06) in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/routines/ApplyRoutine.kt
- [X] T128 [US6] Implement the routine list (A–Z ignoring case, empty state, New routine, row menu Edit / Copy / Delete; not reordered by hand, Detail §6) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/RoutineListScreen.kt
- [X] T129 [US6] Implement the routine screen view mode (days with Log all, exercise subtitles `N sets` / `Copy previous sets` / none, tap to apply one exercise, History menu, Notes and Edit actions) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/RoutineScreen.kt
- [X] T130 [US6] Implement edit mode (saved on Done, ✕ discards; Add day, day menu with Add From Workout / Edit Day / Move up / Move down / Delete Day, exercise drag and Move up / down, remove, routine name and notes, routine menu Copy / Delete) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/RoutineEditMode.kt
- [X] T131 [US6] Implement Edit sets (populate type choice, planned sets with stacked weight and reps steppers, add / edit / reorder / delete, Move to another day) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/EditSetsScreen.kt
- [X] T132 [US6] Wire applying through the set selection dialog (exercise headings show only the name, no text below; Detail §6), and add Routines to Home's ⋮ menu as the only entry point to routines (FR-010a) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/ApplyRoutineFlow.kt
- [X] T133 [P] [US6] Write the Compose UI tests for User Story 6 scenarios 1–5 in androidApp/src/androidTest/kotlin/app/liftmatrix/android/routines/RoutinesTest.kt

**Checkpoint**: User Stories 1–6 work independently.

---

## Phase 9: User Story 7 - Time rests and workouts (Priority: P2)

**Goal**: A rest timer that keeps counting in the background and alerts at zero, and a workout timer that can start
and stop automatically.

**Independent Test**: Start a rest timer, leave the app, and confirm the notification counts down and alerts at zero;
turn on workout-timer auto-start and auto-stop, log a session, and confirm the duration is saved (spec US7).

### Tests for User Story 7 (write first) ⚠️

- [X] T134 [P] [US7] Write the rest timer state machine tests (1–3600 s, a second start is ignored, default from the exercise per data-model.md exercise.default_rest_time else `rest_timer_seconds` 180, last manual duration becomes the global default, cancel makes no sound) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/timers/RestTimerTest.kt
- [X] T135 [P] [US7] Write the workout timer tests (auto-start conditions, auto-stop needs Mark Sets Complete, stop upserts the date's row per data-model.md WorkoutTime.workout_date, Cancel Timer saves nothing; Detail §4.6) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/timers/WorkoutTimerTest.kt

### Implementation for User Story 7

- [X] T136 [P] [US7] Implement the rest timer state machine in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/timers/RestTimer.kt
- [X] T137 [P] [US7] Implement the workout timer state machine (running state in `shared/.../prefs/WorkoutTimerStore.kt`, outside every backup) and WorkoutTime persistence; only a real save auto-starts it, never applying a routine (decided 2026-12-06) in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/timers/WorkoutTimer.kt
- [X] T138 [US7] Implement `TimerHost` as a foreground service, replacing the no-op `NoTimerHost` bound until then (countdown notification on a silent channel, Cancel action, tap opens the exercise, vibration pattern and beep at `rest_timer_volume`) in androidApp/src/main/kotlin/app/liftmatrix/android/service/RestTimerService.kt
- [X] T139 [P] [US7] Implement `WorkoutTimerNotifier` (chronometer notification opening the workout time dialog; replaces `NoWorkoutTimerNotifier`, and launch calls `WorkoutTimer.resume()` so a timer running when the process ended shows again) and `PermissionGate` in androidApp/src/main/kotlin/app/liftmatrix/android/service/WorkoutTimerNotifier.kt and androidApp/src/main/kotlin/app/liftmatrix/android/platform/PermissionGateAndroid.kt
- [X] T140 [US7] Implement the rest timer dialog (seconds with − / + by 10, Start, Cancel, banner when notifications are off) and the app-bar countdown in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/RestTimerDialog.kt
- [X] T141 [US7] Implement the workout time dialog (start and end pickers, duration, Start / Stop Timer, Delete, Save; overflow Settings with auto start / stop and the Mark Sets Complete banner, Cancel Timer) and add it to Home's ⋮ menu in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/WorkoutTimeDialog.kt
- [X] T142 [US7] Start the rest timer after a save when `rest_timer_auto_start` is on (`RestTimer.start` with `StartedBy.AUTOMATIC`), and run workout-timer auto-start after saves (`WorkoutTimer.afterSave`) and auto-stop after a set is ticked complete (`WorkoutTimer.afterCompletionChanged`), in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/TrainingViewModel.kt
- [X] T143 [US7] Add the rest timer settings (auto start, vibrate, sound, volume) to androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/SettingsScreen.kt
- [X] T144 [P] [US7] Write the instrumented test for User Story 7 scenarios 1–3, including background countdown, in androidApp/src/androidTest/kotlin/app/liftmatrix/android/timers/TimersTest.kt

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

- [X] T195 [P] [US12] Write the FitNotes fixture builder. It creates a FitNotes v22 database at test time from the DDL in contracts/fitnotes-import.md (appendix) with synthetic rows that plant every conversion rule: `unit` 0 sets, `routine_section_exercise_set_id` 0, a comment on a missing set, two comments on one set, two workout comments and two workout times on one date, a `BodyWeight` row, a workout group, an empty `rep_counts`, out-of-range enums, an empty and a duplicate exercise name, a lbs Bodyweight measurement, and a `settings` row. Add one row that breaks each IronIndex schema constraint (every `CHECK`, `UNIQUE` and foreign key), for example a goal with `unit` 0 and one with a target before its start, two bars for one exercise and unit, a `weight_increment` of 0, a blank routine name, a negative weight and a malformed date. Also add variants with an optional column missing and with each required column missing. Never commit a real user's backup. In shared/src/commonTest/kotlin/app/liftmatrix/core/backup/FitNotesFixture.kt (moved by T209 to shared/src/commonFixtures/kotlin/app/liftmatrix/core/backup/FitNotesFixture.kt, its file writers to FitNotesFixtureFiles.kt in commonTest)
- [X] T196 [P] [US12] Write the identification tests from contracts/fitnotes-import.md "Identification" and contracts/backup-file.md: IronIndex (has `Category.builtin_key`), FitNotes, neither; a FitNotes file missing a required column is refused naming it; the live database's bytes are unchanged and the staging copy is deleted on every refusal and on *Cancel*, in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/BackupIdentifierTest.kt
- [X] T197 [P] [US12] Write the FitNotes conversion tests (SC-011): every row of the conversion table in contracts/fitnotes-import.md, the dropped counts per kind, every row of the settings mapping including out-of-range values, a missing optional column taking the IronIndex default, kept `_id`s, PRs recomputed only when the mapped `track_personal_records` is on, and *Replace all data* ending with the mapped preferences. Add the constraint-coverage test from the contract: read every `CHECK`, `UNIQUE` and foreign key from a fresh database's `sqlite_master`, require a planted fixture row for each, and assert that the conversion fixes or drops it and still succeeds, in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/FitNotesConverterTest.kt
- [X] T198 [P] [US5] Write the *Add workouts* merge tests from contracts/backup-file.md "Add Workouts", for IronIndex and FitNotes sources: categories and exercises matched by exact name; same name and different type created as "Name (2)" with the first free number; duplicate pairing per exercise and date (rounding, a pending set not equal to a logged one, two identical sets onto one live set leave one added); all-zero sets skipped; a paired set's comment moved only onto a live set without one; existing workout comment and time kept; measurements matched by `builtin_key` or name, records converted lbs → kg, a unit-type clash created as "Name (2)"; settings, routines, goals, favourites, plates, bars and the running workout timer untouched; PRs recomputed only for touched exercises and only when tracking is on; the summary counts; a forced failure leaves every table row-identical; adding twice adds nothing, and adding to a fresh install matches *Replace all data* by date, exercise name and values (SC-012), in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/MergeImporterTest.kt
- [X] T199 [P] [US12] Write the progress tests: *Replace all data* and *Add workouts* each report progress from 0 to 1 that never goes backwards and ends at 1 only on success, through staging, migration or conversion, record recompute and the swap or merge (merge progress follows rows processed), in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/RestoreProgressTest.kt

### Implementation for User Story 12

- [X] T200 [US12] Implement file identification and the staging step (Detail §13.2 *Identify*): copy the picked file next to the database, decide IronIndex or FitNotes by contents, and return the kind and file name before any change; add `RestoreResult` cases for a FitNotes file missing a column and for a failed merge, in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/BackupIdentifier.kt and shared/src/commonMain/kotlin/app/liftmatrix/core/backup/RestoreService.kt
- [X] T201 [P] [US12] Implement the FitNotes converter from contracts/fitnotes-import.md: create the current schema unseeded in the staging copy, attach the FitNotes file, copy each table with `INSERT … SELECT` keeping `_id` and applying the conversion rules, map the settings row, and count dropped rows by kind. No single row may fail the conversion. Each of these data-model.md constraints is met by a stated rule or by dropping the row: `Category.name`, `exercise.name`, `Routine.name` and `Measurement.name` (trimmed, non-empty, unique); `exercise.exercise_type_id`, `weight_unit_id`, `default_graph_id`, `default_rest_time` and `weight_increment`; `training_log.unit`, `date`, `routine_section_exercise_set_id` and its values ≥ 0; `Comment` (one per set, not blank); `WorkoutComment.date` and `WorkoutTime.workout_date` (one per date); `RoutineSectionExercise` (unique per section and exercise) and `populate_sets_type`; `RoutineSectionExerciseSet.unit` and values; `Goal.type_id`, `unit`, values, shown fields and `target_date` ≥ `start_date`; `MeasurementUnit.type`; `Measurement.goal_type`; `MeasurementRecord.value` and `date`; `Plate` (ranges, one per weight and unit); `Barbell` (weight 0–1000, one per exercise and unit); `ExerciseGraphFavourite.graph_type_id` and `time_period`; every 0/1 flag. In shared/src/commonMain/kotlin/app/liftmatrix/core/backup/FitNotesConverter.kt and shared/src/commonMain/kotlin/app/liftmatrix/core/backup/FitNotesSettings.kt
- [X] T202 [US5] Implement *Add workouts*: one transaction on the live database reading the staging copy, with the matching, duplicate and conversion rules of contracts/backup-file.md "Add Workouts", the PR recompute for touched exercises when the live `track_personal_records` is on, and a `MergeSummary` with the counts the summary dialog shows. Rows it creates must meet data-model.md: `Category.name` and `exercise.name` unique ("Name (2)"), `exercise.builtin_key` copied only when no live row has it, `Comment` at most one per set, `WorkoutComment.date` and `WorkoutTime.workout_date` one per date, and `Measurement` created with `builtin_key` copied only when free (else NULL and `custom` 1), its unit, goal and `enabled`, and `sort_order` = MAX + 1. Delete the staging copy afterwards in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/MergeImporter.kt
- [X] T203 [US12] Change `RestoreService` to the data-model.md "Restore and import" states. After the choice, prepare the staging copy (migrate an older IronIndex file or convert a FitNotes file). Then either *Replace all data* (the existing swap, now also for a converted FitNotes copy) or *Add workouts* (T202, no marker, no restart). Expose a progress `StateFlow` (T199), and check that `recover()` deletes a staging copy without a marker. This amends T117 in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/RestoreService.kt
- [X] T204 [US12] Reword the existing restore text to the comps (amends T121), in androidApp/src/main/res/values/strings.xml and androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/SettingsScreen.kt:
  - The Settings › Data rows take the titles, subtitles and icons from "Settings › Data — dark": *Restore / Import* with "Replace or add to your data from an IronIndex or FitNotes backup", and Delete Workout History in error colour with the trash icon.
  - The confirmation becomes *Restore backup?* / *Import FitNotes backup?* with "Everything in IronIndex, settings included, will be replaced with **file**. This can't be undone." and a *Restore* / *Import* button.
  - The refusals become "This file isn't an IronIndex or FitNotes backup. Nothing was changed.", the missing-column message and the failed-add message.
- [X] T205 [P] [US12] Add the shared dialog parts from docs/design/tokens.md: the `dialog.optionMain`, `dialog.optionDestructive`, `progress.track` and `progress.indicator` tokens in androidApp/src/main/kotlin/app/liftmatrix/android/ui/theme/IronTokens.kt, plus an `OptionCard` (one target, label reading title and text, chevron option) and a non-dismissable `ProgressDialog` (6 dp determinate bar, percentage, progress-bar semantics announced by TalkBack) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/Dialogs.kt
- [X] T206 [US12] Implement the choice dialog: kind-specific title, the file name wrapped under it, the *Add workouts* and *Replace all data* option cards, "Neither choice can be undone.", and *Cancel* deleting the staging copy. *Replace all data* opens the reworded confirmation, and *Add workouts* starts at once. Replace the indeterminate `RestoringDialog` with `ProgressDialog` using the titles and lines of Detail §13.2. In androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/RestoreFlow.kt
- [X] T207 [US12] Implement the *Add workouts* summary dialog per "Restore / Import — states 2":
  - *Workouts added* with the non-zero counts, the "Name (2)" line when it applies, and the *Not imported* group.
  - *Nothing to add* with the skipped count.
  - The list scrolls between dividers and *OK* stays pinned at 200% text.

  In androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/ImportSummaryDialog.kt
- [X] T208 [P] [US12] Add quickstart.md scenarios 18 (import a FitNotes backup with *Replace all data* on a fresh install, compare counts with `sqlite3`) and 19 (add the same file twice: the second summary says *Nothing to add*), and change "Scenarios 1–17" to 1–19 in specs/001-liftmatrix-v1/quickstart.md
- [X] T209 [P] [US12] Write the instrumented test for User Story 12 scenarios 1–6 and User Story 5 scenarios 5–6, using a FitNotes file from T195's builder (share it with androidTest through a common test source or a generated asset), including the choice, confirmation, progress and summary dialogs, in androidApp/src/androidTest/kotlin/app/liftmatrix/android/backup/ImportTest.kt

**Checkpoint**: Release 1 stories (1–7 and 12) are complete. Run the Phase 15 release gates before shipping.

---

## Phase 11: User Story 8 - Analyse progress and set goals (Priority: P3, Update A)

**Goal**: Graphs, breakdown, rep-max grid, statistics and goals.

**Independent Test**: With a known data set, open each analysis tab and goal type and compare values with
hand-calculated totals, maxima and percentages (spec US8).

### Tests for User Story 8 (write first) ⚠️

- [ ] T145 [P] [US8] Write the aggregation tests (counted sets, volume, per-workout and week / month / year buckets with empty buckets as 0, `first_day_of_week`; Detail §8) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/stats/AggregatesTest.kt
- [ ] T146 [P] [US8] Write the exercise graph tests (best set per day, Max Weight for Reps series, Personal Records graph carrying earlier records in, speed and pace units, y-axis rule from Detail §8.1) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/stats/ExerciseGraphTest.kt
- [ ] T147 [P] [US8] Write the rep-max grid tests (exact PRs, carry-down from higher rep counts, `_ _` above the highest, filters) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/stats/RepMaxGridTest.kt
- [ ] T148 [P] [US8] Write the goal tests (validation per data-model.md Goal.type_id, and every field the goal type shows is > 0 per data-model.md Goal.metric_weight, Goal.reps, Goal.distance, Goal.duration_seconds with Goal.unit, target ≥ start, progress truncated to 0–100, exercise change limited by type; Detail §9) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/goals/GoalsTest.kt

### Implementation for User Story 8

- [ ] T149 [P] [US8] Implement aggregates and breakdown in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/stats/Aggregates.kt
- [ ] T150 [P] [US8] Implement exercise graph series in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/stats/ExerciseGraph.kt
- [ ] T151 [P] [US8] Implement the rep-max grid and its favourites per data-model.md RepMaxGridFavourite.exercise_ids in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/stats/RepMaxGrid.kt
- [ ] T152 [P] [US8] Implement goals in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/goals/Goals.kt
- [ ] T153 [US8] Implement the Canvas graph component (points, trend line, goal line, up to 10 series with dash patterns, tap detail panel, TalkBack summary; research R7) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/analysis/LineGraph.kt
- [ ] T154 [US8] Implement the Progress screen with Workouts, Breakdown, Exercises, Goals and Records tabs, periods, custom range, full screen and graph favourites per data-model.md ExerciseGraphFavourite.time_period in androidApp/src/main/kotlin/app/liftmatrix/android/ui/analysis/ProgressScreen.kt. Graph periods are 3 months, 6 months, 1 year, All and Custom, with 3 months the default and a stored 0 shown as 3 months (Detail §8). They are picked in T275's connected button group, and an empty graph uses `EmptyState` (design review 2026-12-17)
- [ ] T155 [US8] Implement the training screen Graph tab and the ⋮ Stats screen (Records, Stats, Goals) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/GraphTab.kt and androidApp/src/main/kotlin/app/liftmatrix/android/ui/analysis/ExerciseStatsScreen.kt. Design review 2026-12-17:
  - the periods as in T154, in T275's connected button group;
  - the ⋮ items with icons (bar_chart for Stats, calculate for Calculators);
  - no records shown as `EmptyState`: *Show all time* when older records are outside the period, otherwise *Go to Track*;
  - an exercise never logged: the line-chart tile, *No history yet*, "Log a set of <exercise> and its graph appears here." and *Go to Track*, with the type picker, share button and periods hidden (Detail §8);
  - the title in titleLarge.
- [ ] T156 [US8] Implement share graph as PNG with optional details header (Detail §8) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/analysis/GraphShare.kt. Its action uses ic_share, the app's one share glyph (tokens.md Icons)
- [ ] T157 [US8] Turn on the Progress navigation item, Graph tab and Stats menu for Update A in androidApp/src/main/kotlin/app/liftmatrix/android/ReleaseFeatures.kt
- [ ] T158 [P] [US8] Add a Macrobenchmark for graphs, breakdown and rep-max grid under 1.5 s (SC-003) in benchmark/src/main/kotlin/app/liftmatrix/benchmark/AnalysisBenchmark.kt

**Checkpoint**: Update A is complete.

---

## Phase 12: User Story 9 - Track body measurements (Priority: P3, Update B)

**Goal**: Record body measurements with goals, coloured changes, history and a graph.

**Independent Test**: Enable a few measurements, add records over several dates, set goals, and confirm colours,
history, graph and unit conversion (spec US9).

- [ ] T159 [P] [US9] Write first: measurement tests (good / bad / neutral by goal type, Specific compares the previous value, unit change with Convert rescales records and `goal_value`, unit in use can't be deleted per data-model.md Measurement.unit_id, record value per data-model.md MeasurementRecord.value) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/body/MeasurementsTest.kt
- [ ] T160 [P] [US9] Implement the measurement repository and rules in shared/src/commonMain/kotlin/app/liftmatrix/core/data/MeasurementRepository.kt
- [ ] T161 [P] [US9] Implement the body tracker CSV export per contracts/csv-export.md in shared/src/commonMain/kotlin/app/liftmatrix/core/export/CsvExporter.kt
- [ ] T162 [US9] Implement the Body screen (enable, reorder, create and delete measurements and custom units, records with comments, change shown with ▲ / ▼, sign and colour, graph) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/body/BodyScreen.kt
- [ ] T163 [US9] Show measurement records on Home's day view when enabled (FR-073) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeScreen.kt
- [ ] T164 [US9] Turn on the Body navigation item and body tracker export for Update B in androidApp/src/main/kotlin/app/liftmatrix/android/ReleaseFeatures.kt

**Checkpoint**: Update B is complete.

---

## Phase 13: User Story 10 - Calculate plates and working weights (Priority: P3, Update C)

**Goal**: Plate calculator, set calculator, 1RM calculator, and plate and bar management.

**Independent Test**: With default and custom plate sets, enter loadable and unloadable targets and confirm the
loading and messages (spec US10).

- [ ] T165 [P] [US10] Write first: plate search tests (heaviest loadable at or below the target with a message, tie goes to heavier plates first, target at or below the bar is an error, per-exercise bar falls back to the default per data-model.md Barbell.exercise_id; Detail §11) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/plates/PlateSearchTest.kt
- [ ] T166 [P] [US10] Write first: set calculator tests (percentage, rounding intervals, halves round up, Add To Workout fills a placeholder; Detail §4.7) in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/plates/SetCalculatorTest.kt
- [ ] T167 [P] [US10] Implement plate search in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/plates/PlateSearch.kt
- [ ] T168 [P] [US10] Implement the set calculator in shared/src/commonMain/kotlin/app/liftmatrix/core/domain/plates/SetCalculator.kt
- [ ] T169 [US10] Implement the plate calculator, set calculator and 1RM calculator screens in androidApp/src/main/kotlin/app/liftmatrix/android/ui/plates/CalculatorsScreen.kt
- [ ] T170 [US10] Implement plate and bar management per unit with validation per data-model.md Plate.weight, Plate.count, Plate.width_ratio, Plate.height_ratio, Barbell.weight in androidApp/src/main/kotlin/app/liftmatrix/android/ui/plates/PlatesAndBarsScreen.kt
- [ ] T171 [US10] Turn on the calculators menu for Update C in androidApp/src/main/kotlin/app/liftmatrix/android/ReleaseFeatures.kt

**Checkpoint**: Update C is complete.

---

## Phase 14: User Story 11 - Automatic backup to Google Drive (Priority: P3, Update D)

**Goal**: Automatic backups to the Drive app-data folder, keeping the five newest, with failure reporting.

**Independent Test**: Enable automatic backup, make changes, wait for the job and confirm a backup appears; make six
backups and confirm five remain; restore one onto a fresh install (spec US11).

- [ ] T172 [P] [US11] Write first: scheduling and retention tests from contracts/drive-backup.md (one enqueue per hour, unique replacing work, Backup Now refused within 10 minutes, trim to the newest 4 before upload, no upload when trimming fails, error types; six or more uploads in a row against the fake `DriveStore` leave exactly five files; the first database write schedules a backup whose earliest run, with the 2 h initial delay and the one-enqueue-per-hour limit, is within 4 hours (SC-008)) in shared/src/commonTest/kotlin/app/liftmatrix/core/backup/DriveBackupTest.kt
- [ ] T173 [P] [US11] Implement the Drive backup orchestration in shared/src/commonMain/kotlin/app/liftmatrix/core/backup/DriveBackup.kt
- [ ] T174 [P] [US11] Implement `GoogleAuthorizer` with the Identity Services Authorization API (only the `drive.file` and `drive.appdata` scopes) in androidApp/src/main/kotlin/app/liftmatrix/android/drive/GoogleAuthorizerAndroid.kt
- [ ] T175 [P] [US11] Implement `DriveStore` with Ktor against Drive REST v3 (`files.list`, multipart `files.create`, `files.get?alt=media`, `files.delete` in `appDataFolder`) in androidApp/src/main/kotlin/app/liftmatrix/android/drive/DriveStoreKtor.kt
- [ ] T176 [US11] Implement `BackupScheduler` and the worker (network required, 2 h initial delay, exponential backoff from 10 min, 5 attempts) in androidApp/src/main/kotlin/app/liftmatrix/android/work/AutoBackupWorker.kt
- [ ] T177 [US11] Implement Settings › Automatic Backup (enable only after authorisation, Retry / Cancel on failure, Backup Now, list, download, delete, restore, disable keeps uploads; Settings › Restore / Import, which opens the file picker straight away since T121, becomes the *Select Backup* / *Select Automatic Backup* choice; a picked Drive backup continues with the restore and import flow of Detail §13.2, including the *Add workouts* / *Replace all data* choice) and the Home failure banner in androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/AutoBackupScreen.kt
- [ ] T178 [US11] Turn on automatic backup for Update D in androidApp/src/main/kotlin/app/liftmatrix/android/ReleaseFeatures.kt. First update docs/privacy-policy.md (T188): Google sign-in, the Drive access the app asks for, backups sent to the user's Drive, and internet access. Then remove `:androidApp:checkNoInternetPermission` from androidApp/build.gradle.kts and its CI step, which fail while the policy says the app has no internet access
- [ ] T179 [US11] Check on a real device with a network that the first backup appears on Drive within 4 hours of the first change and that no more than five backups remain after repeated changes (SC-008), and record the result in specs/001-liftmatrix-v1/checklists/update-d.md

**Checkpoint**: Update D is complete.

---

## Phase 15: Polish & Release Gates

**Purpose**: Performance and accessibility gates for release 1, and release readiness.

- [X] T180 [P] Implement the reference history generator (10 years, about 100,000 sets, written as a `.ironindex` backup and, from the same data, as a FitNotes v22 `.fitnotes` file for SC-003b's import timing; report the database size against Android backup's 25 MB per-app limit, research R14) in tools/refdata/src/main/kotlin/app/liftmatrix/refdata/Main.kt
- [X] T181 Implement Macrobenchmarks for cold start under 2 s (SC-002), day switch / exercise open / set save under 300 ms (SC-003a), and backup, restore, FitNotes import with *Replace all data*, and *Add workouts* of a reference-size file onto the reference history, each under 15 s (SC-003b) in benchmark/src/main/kotlin/app/liftmatrix/benchmark/Release1Benchmarks.kt (done 2026-12-24. **Decided by the owner:** the speed tests get their own application id, so they run beside the tester build: the `benchmark` build type adds `applicationIdSuffix = ".benchmark"` (`app.liftmatrix.benchmark`, launcher label *Lift Matrix Benchmark* from src/benchmark). It stays release-like (minified, not debuggable, profileable) and debug-signed. The benchmark module's namespace moved to `app.liftmatrix.benchmark.test` so it doesn't collide. **Reference data:** tools/refdata gained `benchmarkFiles` (seed 1 as `.liftmatrix` and `.fitnotes`, seed 2 as `.liftmatrix`), which regenerates them when the date changes, since the histories end today. androidApp packs them as assets of the benchmark build only (the `ReferenceFiles` task), so benchmark.yml's separate generate step is gone. **How each is timed:** the app writes async trace sections, only while a trace is recording (perf/Interactions.kt). Day switch runs from the Previous or Next tap until the target day's page first draws with its data. Exercise open runs from the card tap until the training screen draws with the exercise, its sets and the filled fields (`TrainingViewModel.opened`). Set save runs from the Save tap until the list first draws with the saved set. Backup, *Replace all data* and *Add workouts* are timed around the work itself in BenchmarkActivity (src/benchmark, exported, benchmark build only), which runs them on the bundled files without the file picker or share sheet; *Replace all data* ends as TaskRestarter restarts the app. Cold start is StartupTimingMetric's time to full display, which Home reports through `ReportDrawnWhen` once the day has loaded. UiAutomator finds controls by test tag: AppNavHost turns on `testTagsAsResourceId`, and perf/BenchmarkTags.kt tags the previous and next day arrows, the exercise card and Save. **The benchmarks** (Release1Benchmarks.kt, with helpers in LiftMatrixApp.kt and ReferenceFiles.kt): coldStart, daySwitch (three switches back per run, reporting the average and the slowest), exerciseOpen and setSave run 10 times each; backup, restore, importFitNotes and addWorkouts run 5 times each, and addWorkouts reloads the reference history before every run. Each test starts by replacing the data with the reference history. The tests report timings and assert none: the gate is the median on the reference phone (T193). **Emulator results** (ci_37 on an Apple-silicon Mac, medians, not the release gate): cold start 330 ms to full display (253 ms to first frame); day switch 28 ms average, 40 ms slowest; exercise open 72 ms; set save 34 ms; backup 100 ms; restore 633 ms; FitNotes import 886 ms; *Add workouts* 2.47 s. All 8 in one run: 8 passed in about 4 minutes. **Found and fixed:** after *Replace all data*, starting BenchmarkActivity only brought the app's task to the front, because that task began with BenchmarkActivity, so the action silently never ran. Starts now clear the task, and fail if Android reports the activity wasn't started. **Checks:** lint (the 3 known warnings), detekt, :shared:jvmTest, :androidApp:testDebugUnitTest, and the forbidden-dependency and internet-permission checks pass. Full instrumented suite on ci_37 and ci_29: 130 tests each, 0 failures, 16 skipped. **Docs:** running-tests.md › Benchmarks (commands, a table of metrics and limits, the results file, and the midnight problem), quickstart.md device checks, research R4, R12 and R13, spec.md Session 2026-12-24, and notes on T182 and T193. **Not checked:** the reference phone (T193), and the nightly workflow on GitHub's x86 emulator. A run that crosses midnight fails because today has no workout; the next build regenerates the files)
- [X] T182 [P] Generate a baseline profile for Home and the training screen in benchmark/src/main/kotlin/app/liftmatrix/benchmark/BaselineProfileGenerator.kt (done 2026-12-25. **Generator:** BaselineProfileGenerator.kt loads the reference history through BenchmarkActivity before collection starts, so the restore isn't in the profile. It then records a cold start into Home with today's workout, a day back and forward, and, on the training screen, opening an exercise, saving a set and opening its History tab (new tag `training_history_tab` in perf/BenchmarkTags.kt). **Plugin:** androidApp and benchmark both apply `androidx.baselineprofile`. `./gradlew :androidApp:generateBaselineProfile` runs the generator on a non-minified build and saves androidApp/src/release/generated/baselineProfiles/baseline-prof.txt, which the release and benchmark builds include. It holds 24,745 rules: 2,584 on the app's own classes, mostly the training screen and Home, and the rest Compose, coroutines, DataStore and Navigation. **Kept beside the tester build:** the plugin makes `nonMinifiedRelease` and `benchmarkRelease` from release. Those would carry the tester build's id and key, install over it, and be uninstalled with its data after the run, so androidApp declares both with `.benchmark` and the debug key. T181's `benchmark` build type became the plugin's `benchmarkRelease`, so the benchmarks now run with `:benchmark:connectedBenchmarkReleaseAndroidTest` (benchmark.yml, the guide, quickstart.md and Release1Benchmarks updated), and the results are under `benchmarkRelease/`. The plugin also gives both build types release's manifest, which dropped BenchmarkActivity, so its files moved to src/benchmarkShared and are added per variant, like the reference files. The release build is unchanged apart from the profile: `app.liftmatrix`, no BenchmarkActivity, no reference files. **Checked:** read back with profgen, the release APK's compiled profile grew from 11,262 to 15,188 rules (8,818 to 11,764 methods), and after R8, 1,082 rules point at the app's classes. Generation on ci_37 was stable from the sixth run, about 2 minutes of runs. Benchmarks with the profile on ci_37 (emulator medians, T181's without it in brackets): cold start 320 ms (330), day switch 29 ms (28), exercise open 70 ms (72), set save 42 ms (34), backup 94 ms (100), restore 617 ms (633), FitNotes import 852 ms (886), *Add workouts* 2.54 s (2.47). That is no change beyond noise: on a fast Mac little time goes to interpreting code, so the gain is for older phones. Lint (the 3 known warnings), detekt, the unit tests, and the dependency and permission checks pass. Full instrumented suite on ci_37 and ci_29: 130 tests each, 0 failures, 16 skipped. **Docs:** running-tests.md › Benchmarks › Baseline profile, quickstart.md (regenerate before a release), and research R4 and R13. **Not checked:** the gain on the reference phone (T193))
- [X] T183 Fix any query or composition hot spot the benchmarks expose (indexes per research R4) in shared/src/commonMain/sqldelight/app/liftmatrix/db/TrainingLog.sq (done 2026-12-28, nothing to fix: on the owner's Pixel 9 Pro XL every benchmark median is well under its limit, the closest being exercise open at 109 ms against 300 ms; results in checklists/release-1.md. **Decided by the owner:** the Pixel results are accepted as the gate, though the phone is faster than the spec's reference phone)
- [X] T184 [P] Add 200% font-scale screenshot tests for Home, the training screen, Calendar, Routines, Settings, and the restore choice and summary dialogs in androidApp/src/androidTest/kotlin/app/liftmatrix/android/a11y/LargeTextTest.kt (found: long exercise and routine names were cut off in the top app bar; those screens now use ui/components/WrappingTopAppBar.kt)
- [X] T185 [P] Add the end-to-end TalkBack-style tests (semantics-only navigation) for User Stories 1, 2 and 5 (SC-010), including US5 scenarios 5–6: the restore choice option cards, the announced progress and the *Add workouts* summary, in androidApp/src/androidTest/kotlin/app/liftmatrix/android/a11y/ScreenReaderJourneyTest.kt (found: Move up / Move down sat on a wrapper TalkBack never focuses, now on each row's own node through ReorderableList's `moveActions`; the extended FABs had no spoken label)
- [X] T186 [P] Add the airplane-mode check for logging, history, routines and timers (SC-006) in androidApp/src/androidTest/kotlin/app/liftmatrix/android/OfflineTest.kt
- [X] T187 [P] Audit for hard-coded strings and locale formatting (FR-005) and fix them in androidApp/src/main/res/values/strings.xml (joins and numbers now come from string resources and the locale; `Units.parseDecimal` reads native digits such as Arabic-Indic; androidApp/src/test/kotlin/app/liftmatrix/android/ui/HardcodedTextTest.kt guards against regressions)
- [X] T188 [P] Write the privacy policy page linked from Settings › Other in docs/privacy-policy.md. Include that app data (the database and preferences) is part of Android cloud backup and device transfer, end-to-end encrypted when the device has a screen lock, and can be turned off in system settings (research R14) (done 2026-12-24. **Decided by the owner:** the page is docs/privacy-policy.md on GitHub's main branch, `https://github.com/cfbauer/ironindex/blob/main/docs/privacy-policy.md`, which is also the address for Google Play's listing; it names Chris Bauer as the developer and sends questions to the repo's issues page, with no email address. **The policy** says: what the app keeps, on the phone only; no account, no internet access, no ads, analytics or crash reporting; what each permission is for (notifications, vibration, the foreground service and wake lock for the timers); files go only where the user sends them (backup, spreadsheet export, share), and Restore / import reads only the picked file; Android backup and device transfer as the task asks, with share files and the running workout timer left out; how to remove data; the GPL source as a way to check; and that a later version, such as one with Drive backup, updates the page first. Row names match the app's sentence-case text. **In the app:** Settings › Other has a *Privacy policy* row above About (ui/settings/PrivacyPolicy.kt holds `PRIVACY_POLICY_URL` and `openLink`), with a new privacy_tip icon (Material Symbols Rounded, weight 500, like the Data rows), the summary "What the app keeps and where it goes", and the TalkBack click label "Open in browser" (DataRow gained `onClickLabel`). With no app to open the page, a toast says "No app on this phone can open the page." **Keeping it true:** the release manifest asks for no internet permission, and the new `:androidApp:checkNoInternetPermission` (a CI step after the forbidden-dependency check) fails the build if it ever does; it was tried with INTERNET added (fails) and on the real manifest (6 permissions, passes). T178 now says to update the policy and remove the check before Drive backup ships; T299 now says to change the address and the policy's links after the repo rename. **Tests:** PrivacyPolicyUrlTest (unit) checks the address names a file in this repo and that the policy links to the same repo and its issues; PrivacyPolicyTest (instrumented) checks the row's text, click label and place above About, and that a tap sends ACTION_VIEW with the address, with the browser stubbed. Lint: the 3 known warnings; detekt clean; :shared:jvmTest and :androidApp:testDebugUnitTest pass. Full suite on ci_37 and ci_29: 130 tests each, 0 failures, 16 skipped. LargeTextTest `settings` at 200 % shows the row whole. **Docs:** Detail §2 (outbound links) and §14.1, Session 2026-12-24 in both specs, tokens.md (icon table, Settings rows), running-tests.md and quickstart.md (the new check). **Not checked:** a real tap on an emulator or phone, and the no-browser toast. The link works only once this branch is merged to main; until then it is a 404, including in tester builds)
- [X] T189 Confirm the final product name and application id with the owner, then update the application id, launcher label and store listing name (research R13) in androidApp/build.gradle.kts. "IronIndex" is a working title: no build may be uploaded to Google Play, on any track including internal testing, and no Google Cloud OAuth client may be registered for Drive (US11), until this task is done (confirmed 2026-12-24: **Lift Matrix**, `app.liftmatrix`. Phase 15k does the rename; T298 ticks this task. Until T298 is done, builds still carry `app.ironindex`, so the upload and OAuth ban stands until then) (done 2026-12-24 by T298: the build carries `app.liftmatrix` and the label "Lift Matrix", and research R13 records the decision. Google Play uploads and the Drive OAuth client are now allowed. There is no store listing yet: the first upload names it "Lift Matrix", with T300's 512 px icon)
- [X] T190 [P] Write the atomicity tests with the harness for every multi-step operation (copy, move, exercise reorder, set reorder, replace exercise, delete set, delete exercise, delete category, delete history, exercise type and unit change, apply routine, copy routine, restore, add workouts): a forced failure partway through leaves every table row-identical (SC-007) in shared/src/commonTest/kotlin/app/liftmatrix/core/db/AtomicityTest.kt
- [X] T191 Write the instrumented process-kill tests: kill the app at each step of restore (after validation, after the swap, after preferences) and during backup creation and *Add workouts* (mid-merge: the relaunch shows the data unchanged and no staging copy), relaunch, and assert the app holds either the complete old data or the complete restored data with matching preferences, never a mix, and that no partial backup file is left (SC-007) in androidApp/src/androidTest/kotlin/app/liftmatrix/android/backup/ProcessKillTest.kt (found: a killed backup or FitNotes conversion left its working copy in `databases/`, which Android backup would upload; LiftMatrixApplication now deletes both at launch)
- [X] T192 Validate CSV exports in real spreadsheet apps (SC-009). Create the fixture backup tools/refdata/fixtures/csv-edge-cases.liftmatrix with exercise, category and comment text containing `,`, `"`, a line break, non-ASCII letters (`é`, `ß`, `ü`) and an emoji, plus decimal weights and distances. Restore it, export workout data with comments on, and open the file in Excel (Windows and macOS), Google Sheets and Apple Numbers, with at least Excel and Sheets set to the `de-DE` locale. Check that every row has the header's column count, that text appears unaltered in the right column (line breaks shown as a space, per contracts/csv-export.md), that non-ASCII text is not garbled, and that `62.5` reads as sixty-two and a half. If an app fails (for example Numbers or Sheets showing the BOM as stray characters in the `Date` header), update contracts/csv-export.md, T115 and the exporter before release. Record results in specs/001-liftmatrix-v1/checklists/release-1.md (done 2026-12-28. **Decided by the owner:** only Google Sheets and Apple Numbers are checked for now; the owner has no Excel. **Found:** Numbers passed. Google Sheets set to German put every row and text right, but turned `27.5` and `3.1` into dates and left `62.5` as text. **Decided by the owner:** the export follows the phone's number format: `;` between cells and `62,5` on a comma-decimal phone, otherwise `,` and `62.5`. Done: the fixture and its generator (`./gradlew :tools:refdata:csvEdgeCases`), CsvExporter takes the `NumberFormatter`, CsvExportTest has the comma-decimal tests, and contracts/csv-export.md, Detail §13.4, Session 2026-12-28 in both specs and quickstart scenario 14 are updated. **Checked by the owner:** a German phone's export in Google Sheets set to German passes: the decimals are numbers with a comma, and none became a date. Not checked: Excel on Windows and macOS)
- [X] T193 Run every quickstart.md scenario on both emulators and the benchmarks on the reference phone, and record results in specs/001-liftmatrix-v1/checklists/release-1.md (benchmarks: the command, the metric for each criterion and where the results are, in docs/guides/running-tests.md › Benchmarks. Record each median against its limit. They install as *Lift Matrix Benchmark* and leave the tester build's data alone) (benchmarks done 2026-12-28: all 8 pass on the owner's Pixel 9 Pro XL, accepted by the owner as the reference phone for release 1; recorded in checklists/release-1.md. Quickstart scenarios 1–19 run 2026-12-28 to 2026-12-29 on `ci_29` and `ci_37`, release build from b9fb5ce, recorded in checklists/release-1.md: 18 pass on both; scenario 6 through the menu, not TalkBack (adb can't drive it; ScreenReaderJourneyTest covers the action). **Open:** scenario 15 fails at 200% text: Home's day title breaks mid-word ("Yesterd / ay"). **Found:** on `ci_29` with animations off, Home's previous and next day arrows leave about 166 day pages composed per tap, and 4 or 5 taps run the app out of memory at its 48 MB heap limit. **Decided by the owner (2026-12-29):** both are fixed before release, by T302 (memory) and T303 (title). Scenario 6 as checked is accepted. Scenario 15 was rerun on both by T303's recheck, 2026-12-29, and passes. **Done 2026-12-29:** scenarios 8 and 16 rerun on both emulators with the release build from b797539, animations off throughout: both pass, with no crash or out-of-memory, and the heap on `ci_29` at 8–10 MB. All 19 scenarios now pass on both; recorded in checklists/release-1.md › Rerun after the fixes. **Noticed:** at 100% text on a 360 dp screen, the long date under *Today*, *Yesterday* or *Tomorrow* wraps ("Wednesday, December / 30"). It was the same before T303 and isn't part of any scenario. **Decided by the owner (2026-12-29):** show the short date when the long one won't fit; T305 does it)

---

## Phase 15c: Design Review Against the Comps

**Purpose**: Check every release-1 screen against the design comps and list each difference as a task. The comps
decide layout, wording and look; the detail spec decides behaviour; the canvas wins over a PNG. Where a comp and the
spec disagree, the task says so and the owner decides; nothing is guessed.

**Method**:
1. Capture the app in each comp state with the comps' own data:
   `ANDROID_SERIAL=<ci_29 emulator> ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.liftmatrix.android.design.DesignReviewCapture -Pandroid.testInstrumentationRunnerArguments.designReview=true`.
   The PNGs land in `androidApp/build/outputs/connected_android_test_additional_output/…/design-review/`.
   ci_29 is 360 × 640 dp at 1 px per dp, so a pixel read off a capture is a dp and an exact colour.
2. Compare each capture with the board's source on the canvas (`project/<Board>.dc.html`: exact sizes, weights,
   colours and spacing), not only with the PNG. The comps are 390 dp wide; the emulators are 360 dp.
3. Add one task per difference group to this phase, naming the comp values and the token from docs/design/tokens.md.
4. After a screen's fixes, re-capture it and tick its review row below.

**Inventory** (release-1 boards on the "IronIndex screens" page; later-release boards are out of scope):

| Board | States in the comp | Captured | Reviewed |
|-------|--------------------|----------|----------|
| Logging — dark; Logging — light, editing, rest timer, workout sheet, distance + time | light track; dark editing set 2; dark rest timer running; dark set rest timer; light workout sheet open; dark and light distance + time (the "later release · Graph tab + ⋮" frame is out of scope) | yes, both themes | yes: T211–T219, fixed and re-captured |
| Logging at 200% text | dark 100 %; dark 200 % full scroll length | yes | yes: T216, T218, fixed and re-captured |
| Set list — Mark sets complete on + routine | dark and light | yes, both themes, plus the list scrolled to the planned sets | yes: T220; fixes T228–T229 |
| Home — dark; Home — light, day options, empty day, selection mode | light today; light day options (⋮); dark and light empty day; dark selection mode | yes, every state in both themes, plus selection mode with the selected card in view | yes: T221; fixes T230–T240 |
| Selection — dark; Selection — light, search, no results, row menu | light browse; dark search "bench inc"; light no results; dark row menu | yes, every state in both themes | yes: T222; fixes T241–T246 |
| History tab — dark; History — light, day stats, set detail, empty | light history; dark day statistics; light set detail (1RM + volume); dark never logged | yes, every state in both themes | yes: T223; fixes T241–T243, T247 |
| Calendar month — dark; Calendar — states | light month; dark workout panel on; light category dots off (rings); dark list view, sets on; light filter sheet; dark copy: pick a date; light workout detail; dark set selection dialog; light new user, no workouts | yes, all nine in both themes, plus the filter sheet scrolled to its conditions and the filtered month | yes: T224; fixes T241–T243, T248–T253 |
| Routine view mode — dark; Routines — states 1 and 2 | no routines yet; routine list; row menu; view mode; view mode, no days; routine notes; edit mode (and at 360 dp); edit mode day menu; delete day confirmation (both themes); new routine; edit sets (predefined, set selected, copy previous, no sets); move to another day; log all set selection | yes, every state in both themes (the emulator is 360 dp wide) | yes: T225; fixes T241–T243, T252, T254–T256 |
| Settings › Data — dark; Restore / Import — states 1 and 2 | settings › data; choice for an IronIndex and a FitNotes backup; choice at 200 %; replace confirmation (both kinds); progress; summary (typical, nothing new, 200 %); refusal | yes, every state in both themes; the 200 % frames in dark at the system font scale | yes: T226; fixes T241, T243, T257–T259 |
| Color roles, Tokens — both themes | the palette and tokens | n/a | checked against docs/design/tokens.md in each screen's review |

- [X] T210 [P] Add the design-review capture test: it seeds the comps' day (Barbell Squat 8 sets; Barbell Flat Bench Press 80 × 3, 90 × 3 with a comment, 100 × 2 PR, 100 × 2; Cable Rope Pushdown 3 sets; Treadmill Running 1.00 km 6:30 and 5.00 km 27:30), opens each comp state in light and dark, and saves a whole-screen capture (dialogs, sheets and status bar included). It asserts nothing, and it runs only with the runner argument `designReview=true`, so CI's full run skips it. In androidApp/src/androidTest/kotlin/app/liftmatrix/android/design/DesignReviewCapture.kt (T220–T221 added `setListMarks()` and `home()`, and set the Squat and Pushdown sets to the Home comp's)

### Logging (LogScreen.dc.html, LogStates.dc.html, LargeText.dc.html)

- [X] T211 Put each training-screen field in its own card, as the comp does, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/NumberStepper.kt and SetFields.kt (done: ui/components/FieldCard.kt holds the card, its label and the value box; Edit sets uses the same fields):
  - The card: `ironCard` fill (surfaceContainer dark, surfaceContainerLowest light), 24 dp corners, padding 8 dp top and 12 dp at the sides and bottom. Cards are 8 dp apart, and the first starts 12 dp below the tabs.
  - The label: start-aligned (now centred), uppercase, with the unit in brackets (`WEIGHT (KG)`, `WEIGHT (LBS)`, `REPS`), labelMedium (12 sp, 700, 0.6 tracking) in onSurfaceVariant, with 6 dp of padding and 8 dp below it. Add the bracket pattern as a string resource (FR-005).
  - The value: in a filled box of the screen's background colour (surface), 12 dp corners, about 62 dp tall (1.4 × the 44 sp stepper numeral), filling the space between − and +.
  - No unit after the number: the label now carries it. The unit text that drifts to the right of the number (the `kg` / `lbs` in the screenshot) goes. TalkBack keeps "Weight, kg".
  - − and + stay 64 dp wide but stretch to the row's height (at least 56 dp); 16 dp corners, surfaceVariant fill, 26 dp icons.
- [X] T212 Show weights in the training screen's fields as the comp does, with at least one decimal (`100.0`, `102.5`, matching the set rows), both when prefilled and after − / +. Distance shows two decimals (`5.00`), in the field and in the set rows (`1.00 km`, now `1.0 km`). Reps stay whole. Use the locale's separator (FR-092). In androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetFields.kt, NumberStepper.kt and ui/format/Formats.kt. Before changing the set-row format, check that the Home and History comps show distance the same way. (done: `fill` and the steppers use `WEIGHT_MIN_DECIMALS` and `DISTANCE_MIN_DECIMALS`; the History stats and calendar filter keep their own formats until their reviews)
- [X] T213 Redraw the distance and time fields to the "distance + time" frames, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetFields.kt (done: minutes also show two digits, `06`, to match `MM`):
  - Distance card: the label row reads `DISTANCE (KM)`, with the unit picker at its end as an outlined pill: 36 dp tall in a 48 dp target, 18 dp corners, 1 dp `outline` border, 14 sp 700 onSurface, an 18 dp chevron. It replaces the Volt (dark) / black (light) text button under the stepper.
  - Time card: `TIME · H : MM : SS`. Three filled boxes like T211's value box (40 sp numerals, 800, width 62), each with a caption under it (`h`, `min`, `s`, 12 sp onSurfaceVariant), and `:` separators (32 sp, 800, onSurfaceVariant). These replace the outlined text fields with floating labels and the round-dot colons.
  - Hours shows `0` as in the comp, not an empty field with a `Hours` placeholder.
- [X] T214 Match Save / Clear to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/TrackTab.kt:
  - Save takes two thirds of the row and Clear one third (now half each). The gap is 8 dp (now 12), and the row sits 10 dp below the last card.
  - Clear's border is 1 dp `outline` (#6E7581 dark, #737A86 light). It is now outlineVariant (#2D323A / #DCE0E6, measured), which tokens.md keeps for decorative dividers and which fails the 3 : 1 that a button edge needs.
  - While a set is selected, Delete's border and text are both `error` (ember). Today only the text is.
- [X] T215 Match the Track tab's set list to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/TrackTab.kt, ui/components/SetRow.kt and ui/components/ReorderableList.kt (done: ReorderableList has a `dragOnLongPress` mode; LogWorkoutTest.pressAndHoldDragsASet covers the drag):
  - No visible drag handle. Detail §4.2 says "Press and hold drags a row to reorder sets", and the comp shows no handle. Give ReorderableList a long-press-to-drag mode for rows without a handle, and keep Move up / Move down on the row's own node (FR-096, T185).
  - A 1 dp outlineVariant divider 12 dp below Save / Clear, then the list: 4 dp top, 8 dp at the sides, 16 dp at the bottom, with 4 dp between rows. Rows run the full width (the PR fill now starts after the handle) and keep 12 dp of inset at the start.
  - Set number: 13 sp, 800, at least 1.2 em wide. It is now the 19 sp set-row numeral in a 32 dp column. Colour stays secondary, and onSecondaryContainer on a PR row.
  - The selected row also fills with surfaceContainerHigh behind its 2 dp outline (tokens.md: "Selected set row"). It is transparent now.
- [X] T216 Set the training screen's title to the comp's 19 sp, weight 650, line height 1.2. It is now titleLarge, 22 sp / 600. At 200 % text the title moves to its own full-width line under the back button and actions, with 12 dp padding at the sides and 10 dp below, instead of wrapping into three lines between them. In androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/WrappingTopAppBar.kt (only the training screen; other screens' titles are checked in their own reviews) and ui/training/TrainingScreen.kt. (done: WrappingTopAppBar takes `titleStyle` and `titleBelowAtLargeText`; other screens are unchanged)
- [X] T217 Match the workout sheet to the "workout sheet open" frame, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/WorkoutSheet.kt (done: the sheet header for today keeps the full date for TalkBack, "Today, Tuesday, December 15"; LogWorkoutTest now expects the date, not "Yesterday"):
  - The sheet opens fully expanded (`skipPartiallyExpanded`). On the 360 × 640 dp emulator it now opens part way and cuts off *Add exercise* and *Go to day view* at the bottom of the screen.
  - The two actions are 48 dp pills that share the row (each at least 140 dp, stacking only when narrower), in 15 sp. They now wrap their labels onto two lines.
  - Each row is 64 dp, 12 dp from the sheet's sides, with 16 dp corners. Under the exercise name it shows the category: a 10 dp dot in the display-adjusted category colour (as on Home) and the name in 13 sp onSurfaceVariant. The set count is 13 sp, 700.
  - The current exercise is marked with a surfaceContainerHighest fill and a 2 dp `row.selectedOutline`, not the secondaryContainer (lavender) fill.
  - The header is one line (headlineSmall). On today it reads only "Today", with no date under it (now "Tuesday, December 15" is added below). On any other day it reads that day's date in the Home title's date format (`EEEE, MMMM d`, with the year when not the current year), so yesterday and tomorrow show their dates, not "Yesterday" / "Tomorrow" (owner decision, spec.md Session 2026-12-15; Detail §4.1).
- [X] T218 Restack the steppers and the buttons at 200 % text as the "Logging at 200% text" board shows, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/NumberStepper.kt and ui/training/TrackTab.kt:
  - The number takes the card's full width, with − and + side by side beneath it, each half the card's width. They are now two fixed 64 dp buttons in the centre, and the unit floats at the far right.
  - Save and Clear stack full width.
  - Re-run LargeTextTest (T184) afterwards.
- [X] T219 Draw every AlertDialog on the dialog container from tokens.md, surfaceContainer (#1B1E23) in dark and surfaceContainerLow (#F7F8FA) in light, as the rest timer comp shows. They now use Material's default surfaceContainerHigh (#23272E / #E6E9EE, measured on the rest timer dialog). Set it once in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/Dialogs.kt and use that in each of the 22 files that call AlertDialog. App-wide; found on the logging screen. (done: 27 AlertDialogs, plus the History statistics and restore choice dialogs, which used Material's default container; full-screen dialogs and the date picker keep their own colours)

### Set list with Mark sets complete (SetListMarks.dc.html)

- [X] T228 Move the completion checkbox to the start of the logging set row and draw it as the comp does, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetRow.kt (and a new `TickBox` in ui/components; other screens' checkboxes are checked in their own reviews):
  - Order: checkbox, set number, values, comment button. The checkbox's 48 dp target takes the row's start, replacing the 12 dp inset. It is now the last thing in the row, after the comment button.
  - The box: 22 dp, 6 dp corners. Ticked: `tick.fill` with a 1.5 dp `tick.outline` edge (Volt in dark, #172000 in light) and a 16 dp `tick.check` mark. Unticked: a 2 dp `tick.unticked` edge. It is now Material's Checkbox: a 20 dp box with 2 dp corners and no edge when ticked. In light, the ticked box is Volt on #EFF1F4, 1.15 : 1; tokens.md gives light the dark edge to reach 3 : 1.
  - TalkBack keeps the checkbox's own "Set complete" node, and the row still reads "complete" (FR-099).
  - (done: `TickBox` is in ui/components/TickBox.kt, a toggleable with the Checkbox role and the comp's check path. Measured: a 22 dp box with a #172000 edge in light and Volt in dark, and a 2 dp #737A86 / #6E7581 edge unticked)
- [X] T229 Fix the planned row's dashed edge and label, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetRow.kt:
  - The 1.5 dp dash is drawn centred on the row's edge, so half of it is cut off. It measures #565C65 on #0D0E11 (2.9 : 1) and #9297A1 on #EFF1F4 (2.6 : 1), short of `planned.outline`'s 3 : 1. Inset the stroke by half its width so the full `planned.outline` colour shows (#6E7581 / #737A86, 4.2 / 3.8 : 1).
  - "PLANNED" sits right after the values, 10 dp from the reps, as part of the same line. It is now pushed to the row's end beside the comment button. Draw it in labelSmall, now weight 800 (owner decision, spec.md Session 2026-12-16): update the style in androidApp/src/main/kotlin/app/liftmatrix/android/ui/theme/Type.kt, which raises every labelSmall use.
  - (done: the dash now measures #737A86 / #6E7581. PLANNED is the last item of the values' line. labelSmall is 800; PLANNED is its only use)

### Home (HomeScreen.dc.html, HomeStates.dc.html)

- [X] T230 Lay out Home's set rows on the comp's grid, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetRow.kt (the `compact` row; the Calendar workout detail uses it too and is checked again in T224):
  - Four columns with 4 dp gaps and 10 dp padding at the sides (now 8): the set number in 22 dp, the weight right-aligned in the flexible column, the reps right-aligned in 78 dp, and 52 dp at the end for the comment and trophy icons. The values now flow left-aligned with 12 dp between them, so the numbers don't line up from row to row.
  - Set number: 13 sp, 800 (the `setNumber` style), `uv.text`, and `pr.text` on a PR row. It is now the 19 sp set-row numeral in a 32 dp column.
  - Comment: a 16 dp filled bubble in the row's text colour (onSurface, or `pr.text` on a PR row). It is now 18 dp in `comment.filled` (ultraviolet). Trophy: 18 dp.
  - At 150 % text and above, keep the current wrapping row so nothing clips (FR-097).
  - A PR row shows the trophy alone, with no "PR" text (owner decision, spec.md Session 2026-12-16; T239 does the same on the logging rows).
  - (done: the row's cells moved to ui/components/SetRowCells.kt, since SetRow.kt was at detekt's function limit. The last value always takes the 78 dp column, so a type with one value lines up there. Columns grow rather than clip a long value. On a Home row, PLANNED goes in the end column)
- [X] T231 Match the summary tiles to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeDayContent.kt:
  - A 1 dp outlineVariant border on each tile. Today they have none. The comp draws #23272E / #E1E4E9, which aren't tokens; outlineVariant is tokens.md's decorative edge.
  - Three equal tiles. Total weight is now 1.4 × wider. Its unit still wraps below a number too long for the tile (FR-097).
  - The label in 12 sp, weight 400, onSurfaceVariant. It is now labelMedium (12 sp, 700, 0.6 tracking). No existing style matches: add one to Type.kt and tokens.md.
  - (done: `SummaryLabelStyle`, label.summary in tokens.md. Measured: 1 dp #DCE0E6 / #2D323A borders on three 104 dp tiles. At 360 dp, "kg" wraps below 4,560, so the row gives all three tiles the tallest one's height)
- [X] T232 Set the Home bars' type as the comp does, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeScreen.kt and HomeSelectionMode.kt:
  - Date title: 20 sp, 700. It is now titleLarge (22 sp, 600).
  - Selection title ("1 selected"): 20 sp, 600. It is now titleLarge.
  - (done: `DayTitleStyle` and `SelectionTitleStyle` in Type.kt; title.day and title.selection in tokens.md)
- [X] T233 Match the empty day to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeDayContent.kt:
  - "Nothing logged": 20 sp, 700. It is now headlineSmall (24 sp, 600).
  - Spacing: 14 dp between the icon, the title and the date. The date now sits right under the title. Then 26 dp before *Start New Workout*, and 14 dp between the two buttons (now 12).
  - *Copy Previous Workout*: at least 64 dp tall. Its title is 16 sp, 700, with a 20 dp icon (now titleMedium and an 18 dp icon), and its detail line is 13 sp, bodySmall (now bodyMedium, 14 sp). For its border, see T234.
  - (done: "Nothing logged" uses `DayTitleStyle`, and the Copy Previous title `CopyPreviousTitleStyle`, label.copyPrevious in tokens.md)
- [X] T234 Draw every outlined button's border in `outline` (#6E7581 dark, #737A86 light), as tokens.md gives for "chip and button borders" and for a dialog's middle action. Material's default is outlineVariant: *Copy Previous Workout* measures #2D323A / #DCE0E6 (1.5 / 1.2 : 1). Add one border helper next to `dialogContainerColor()` in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/Dialogs.kt and use it in each of the 9 OutlinedButtons that use the default: CalendarScreen, WorkoutDetailScreen, Dialogs, ExerciseEditScreen, HomeDayContent, EditSetsScreen, RecalculateRecordsScreen and HistoryTab (2). Clear (T214) and the workout sheet (T217) already set it. App-wide; found on Home. (done: `outlinedButtonBorder()` is in ui/components/OutlinedButtonBorder.kt, since Dialogs.kt was at detekt's function limit; the workout sheet uses it too, and Clear keeps its own because it turns `error` while editing. *Copy Previous Workout* now measures #747B86 in light)
- [X] T235 Draw every dropdown menu as tokens.md and the "day options" frame do. Today all 13 menus, in 12 files, use Material's defaults. Add one `IronDropdownMenu` (and a menu-item helper) in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/ and use it everywhere:
  - Container: surfaceContainerHighest (#2D323A) in dark and surfaceContainerLowest (#FFFFFF) in light, 16 dp corners (shapes.large), level 2 shadow. It is now surfaceContainer (#1B1E23 / #ECEEF1, measured) with 4 dp corners.
  - Items: 48 dp tall, 15 sp, weight 400, onSurface, with 20 dp icons (tokens.md: 18–20 dp inside menus). They are now labelLarge (16 sp, 700, 0.6 tracking) with 24 dp icons. Add the item style to Type.kt and tokens.md.
  - While its menu is open, the ⋮ button that opened it sits on a surfaceContainerHighest circle (Day options, selection mode's ⋮). Today it doesn't change.
  - Remove *Add exercise* from the Day options menu, leaving Routines, Workout comment, Workout time, Share and Copy, as the comp shows (owner decision; Detail §4.1 updated). Delete `DayMenuAction.ADD`, its branch in DayMenu.kt and the `day_menu_add` string if nothing else uses it.
  - Selection mode's ⋮ menu is text only: drop the arrows on Move up and Move down (owner decision; tokens.md updated).
  - (done: ui/components/Menus.kt has `IronDropdownMenu`, `IronExposedDropdownMenu` for the three picker fields, `IronMenuItem` and `MoreButton`. Every ⋮ that opens a menu uses `MoreButton`, not only Home's, and its circle fills the 48 dp target as the comp draws it. Measured: #FFFFFF / #2D323A menus with 16 dp corners, a #DCE0E6 circle in light. Type.kt has `MenuItemStyle`; tokens.md has label.menuItem and the menu corners. The `day_menu_add` string is gone)
- [X] T236 Draw drag handles at 20 dp inside their 48 dp target, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/ReorderableList.kt. The icon is now sized to the whole 48 dp target, so its six dots fill it: on Home's selection-mode cards they are larger than the card title. The comp draws a 20 dp onSurfaceVariant glyph. This applies to every list with handles (Home, routine exercises, Edit sets). (done: the handle is a 48 dp box holding a 20 dp icon; its glyph now measures 8 × 14 dp)
- [X] T237 Set the navigation bar's labels as the comp does: 12 sp, weight 700 for the current destination and 500 for the others, with no tracking. In androidApp/src/main/kotlin/app/liftmatrix/android/ui/AppNavHost.kt. All three are now labelMedium (700, 0.6 tracking). `fontWeight = Bold` has no effect on a Roboto Flex style (see Type.kt), so add two styles. (done: `NavLabelSelectedStyle` and `NavLabelStyle` in Type.kt; label.nav in tokens.md)
- [X] T238 Owner decision first: the Home comp draws the Today tab's icon and the empty day's icon as a horizontal barbell, and the Settings tab's as sliders (`tune`). The tokens board's icon list names fitness_center (a diagonal dumbbell) and settings (a gear), which the app uses. (done: the owner kept fitness_center and the gear, as the tokens board names them, spec.md Session 2026-12-16; the app already uses them, so nothing changes. The updated comps draw them by hand in the boards' stroke style; the app keeps the real Material Symbols)
- [X] T240 Remove Home's app bar and IRONINDEX badge and move ⋮ into the date bar, as the updated Home comp does (owner decision, spec.md Session 2026-12-16; Detail §4.1), in androidApp/src/main/kotlin/app/liftmatrix/android/ui/home/HomeScreen.kt and DayMenu.kt:
  - One row, at least 64 dp, 4 dp padding all round, five columns: an empty 48 dp slot, ‹ (48 dp), the date (the rest, centred), › (48 dp), ⋮ Day options (48 dp). The empty slot balances ⋮ so the date stays centred between the arrows. Today the badge and ⋮ sit in a 64 dp bar above a separate 56 dp date bar.
  - The day options menu opens just below ⋮ (60 dp from the row's top, 8 dp from the screen's right edge).
  - The date becomes the screen's heading for TalkBack: the badge was the only heading on Home.
  - At 150 % text and above, the date wraps and is never cut short (FR-097); check it in LargeTextTest.
  - Delete `Wordmark`, the `wordmark` string and the `wordmarkFill` / `wordmarkInk` colours if nothing else uses them; tokens.md keeps them for the foundation boards.
  - Selection mode keeps its own 64 dp bar.
  - (done: the date bar takes the day menu as its last column, and the date node is also a heading. `TopBarMenuOffset` in Menus.kt opens the menu 4 dp below ⋮ and 8 dp from the edge, measured. The selection menu uses it too, as the comp places it in the same spot. `Wordmark`, the `wordmark` string and the two colours are gone. LargeTextTest passes. At 360 dp, the date column is 160 dp wide, against 190 dp in the 390 dp comp, so a long date's second line wraps: "Wednesday, December 16" takes two lines and the row grows to 76 dp. Short ones, such as "Thursday, December 17", fit)
- [X] T239 Remove the "PR" text from every set row, leaving the trophy (owner decision, spec.md Session 2026-12-16; Detail §12 and tokens.md updated), in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/SetRow.kt. The row keeps the PR fill and "personal record" in its spoken description (FR-099). Update the tests that look for the text: PersonalRecordsUiTest (line 195) and RoutinesTest (lines 179 and 183) should find the row by its description instead. Delete the `set_row_pr` string if nothing else uses it.
  - (done: every row shows the trophy alone. PersonalRecordsUiTest and RoutinesTest find a record by "personal record" in its description. `set_row_pr` is deleted)

### App-wide (found in T222–T226)

- [X] T241 Set every dialog's type as the comps do, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/components/Dialogs.kt and in each dialog that sets its own: HistoryTab's day and set dialogs, SetSelectionDialog, RoutineParts' Notes dialog, the Delete day and Move dialogs, RestoreFlow, ImportSummaryDialog, TransferDialogs, WorkoutTimeDialog, WorkoutCommentDialog and SetCommentDialog:
  - Title: 22 sp, 600 (titleLarge). Most are now headlineSmall (24 sp, 600). Three keep 24 sp because their comps draw it: the rest timer, the restore choice ("Restore backup") and the import summary.
  - Body text: 15 sp, line height 1.5, no tracking, onSurfaceVariant. It is now bodyMedium (14 sp, 20 sp line height, 0.25 tracking). Add the style to Type.kt and tokens.md.
  - Buttons: 15 sp with no tracking. Text and outlined buttons are 700 (`SheetActionStyle`); the filled one is 800 (`SheetMainActionStyle`). They are now labelLarge (16 sp, 700, 0.6 tracking), the filled one at 800 (T243).
  - Text buttons are onSurface. History's *Close* uses `IronComponentColors.textButton()`, which is Volt in dark; the other dialogs' *Cancel* is already onSurface.
  - The rest timer's −10 and +10: 14 sp, 800 (now labelLarge at 800, 16 sp). Found in T243.
  - History's three buttons fit on one row at 360 dp, as in the comp: 8 dp apart, with 12, 14 and 16 dp side padding on *Close*, *Edit* and *Copy*. Today *Copy sets* wraps to a second row. Keep the FlowRow so the buttons still wrap at large text (FR-097).
  - (done:
    - Every AlertDialog in the app is now `IronAlertDialog` (ui/components/IronAlertDialog.kt), which gives the title titleLarge and the body `DialogBodyStyle` (body.dialog in tokens.md). Dialogs without a comp follow it too, so they all match.
    - The rest timer, the restore choice and the import summary keep 24 sp titles.
    - The dialog buttons in Dialogs.kt use `ActionStyle` and `MainActionStyle`. These are the renamed `SheetActionStyle` and `SheetMainActionStyle` (label.action), now that dialogs and empty states use them as well as the workout sheet.
    - The comment and time dialogs' *Delete*, and the rest timer's notifications button, are 15 sp, 700.
    - −10 / +10 use `TimerStepStyle`.
    - History's dialog uses the shared buttons, with a padding argument, so *Close* is onSurface. Its three buttons fit on one row at 360 dp.
    - Messages that set bodyMedium or bodyLarge now take the body style. A person's own notes and comments (routine notes, workout and set comments) are onSurface, as the Notes comp draws them.
    - Captured: History's day and set dialogs, Delete day, Notes, the rest timer, Restore backup?, the progress and *Nothing to add* dialogs.)
- [X] T242 Match the four empty states to the comps: Selection's *No matches*, History's *No history yet*, Routines' *No routines yet* and Calendar's *No workouts yet*. In ExerciseListScreen.kt, HistoryTab.kt, RoutineListScreen.kt and CalendarScreen.kt, through one shared `EmptyState` in ui/components so they stay alike:
  - Title: 20 sp, 700 (`DayTitleStyle`). Calendar's card title is 18 sp, 700. Today the titles are headlineSmall (24 sp, 600) in Selection and History; in Routines, titleLarge at 700 (22 sp; T243); in Calendar, titleLarge.
  - Message: 14 sp, line height 1.5, no tracking, onSurfaceVariant. It is now bodyMedium (20 sp line height, 0.25 tracking).
  - Spacing: 12 dp between the icon tile, the title, the message and the button, plus 8 dp more above the button. Today the message sits right under the title.
  - Buttons:
    - Selection's *Create "…"*: 56 dp, 16 sp 800, a 22 dp icon, 28 dp side padding.
    - History's *Go to Track*: outlined, 48 dp, 15 sp 700, 24 dp side padding.
    - Routines' *New routine*: 16 sp 800.
    - Calendar's *Go to Today*: filled, 48 dp, 15 sp 800, 24 dp side padding.
  - Selection hides *New exercise* while nothing matches: the comp shows the FAB only over a list.
  - Calendar's card goes below the month, 16 dp under it: 24 dp corners, 20 dp padding, 10 dp gaps. At 640 dp it now covers the grid's last two weeks.
  - (done:
    - `EmptyState`, `EmptyStateButton` and `EmptyStateOutlinedButton` are in ui/components/EmptyState.kt. Their type is `DayTitleStyle`, `EmptyMessageStyle`, `EmptyCardTitleStyle` and `LargeMainActionStyle` (tokens.md has the styles and an "Empty states" section).
    - Every title is a heading now; before, History's and Routines' weren't.
    - The outer padding follows each comp: Selection 48 dp above and below and 24 dp at the sides; History 40 dp below.
    - Calendar's card is part of today's month in the month list, via `MonthGrid`'s new `belowToday`, so the months keep their indexes. No day is covered, and the navigation pill still hides for a new user.
    - HistoryTest's `aNewUsersCardSitsUnderTodaysMonth` checks the card is below the month's last week. ManageExercisesTest checks *New exercise* is hidden while nothing matches.
    - Captured: all four, in both themes.)
- [X] T243 Make every weight change real. Each Roboto Flex style carries a one-font family at its own weight (Type.kt), so `.copy(fontWeight = …)`, `fontWeight =` on a Text and `SpanStyle(fontWeight = …)` don't move the weight axis. On a style of 600 or more they change nothing; below 600, Compose fakes bold by thickening the glyphs.
  - Where: 18 uses in 13 files. Dialogs.kt (3), RestTimerDialog.kt (2), RoutineListScreen.kt (2) and RoutineEditMode.kt (2); one each in RoutineScreen.kt, RoutineParts.kt, EditSetsScreen.kt, MonthGrid.kt, WorkoutTimeDialog.kt, WorkoutCommentDialog.kt and SetCommentDialog.kt; ExerciseListScreen.kt (the search matches) and RestoreFlow.kt (the file name in the confirm text).
  - The fix: add `TextStyle.withWeight(weight)` and `weightSpan(weight)` to Type.kt; both swap in the family for the new weight too. Use them, or a named style, at each site. The screen tasks below give each site's comp weight.
  - Say in Type.kt's header comment that a bare weight copy does nothing.
  - (done:
    - `withWeight` and `weightSpan` in Type.kt take a `FontWeight` and bring the family for it, keeping the style's width. Families are shared, one per weight and width.
    - There were 21 uses in 14 files: Dialogs.kt had four, MonthGrid.kt two, and TrainingScreen.kt's tab labels one more.
    - Each site now draws the comp's weight; the comps for the four without a screen task (option cards, tabs, −10 / +10, the file name) agree with what the code asked for.
    - Copies that asked for the style's own weight are gone: the dialogs' *Cancel*, *Edit* and *Delete*, *Add day*, Edit sets' section labels, and the notifications banner's button.
    - Now really heavier: dialog confirm buttons, the option cards' titles (800, or 700 when destructive), Track or History's current tab (700), the month title and today's number, day headers, *Log all*, *Done*, *New routine* and −10 / +10 (800), and the routines empty title (700).
    - No longer faux bold: the search matches (800) and the restore file name (600).
    - Captured: selection search, the calendar month and workout detail.)

### Selection (SelectScreen.dc.html, SelectStates.dc.html)

- [X] T244 Match the search field and the category chips to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/ExerciseListScreen.kt:
  - Search field:
    - 4 dp above and below (now 8). The 56 dp pill, its 20 dp start padding and 16 sp text already match.
    - Search and clear icons 22 dp (now 24).
    - Fill: keep surfaceContainerHigh. The comp draws #23272E in dark, which is surfaceContainerHigh, and #E1E4E9 in light, which isn't a token; surfaceContainerHigh (#E6E9EE) is the nearest. Correct tokens.md's role table, which lists the search bar under surfaceVariant.
  - Chips: a 36 dp chip centred in its 48 dp target, with 14 dp side padding, 10 dp corners, 14 sp at 600, and 8 dp between the dot or star and the label.
    - Unselected: transparent, with a 1 dp `outline` border and an onSurface label.
    - Selected: a secondaryContainer fill and border with an onSecondaryContainer label, as now.
    - Today they are Material's FilterChip defaults: 32 dp, 8 dp corners, an outlineVariant border, labelLarge (16 sp, 700, 0.6 tracking) and an onSurfaceVariant label.
  - The chip row: 8 dp between chips, 16 dp at the ends, 4 dp below (now 8).
  - The divider under the chips: draw it in the rows' divider colour (surfaceContainer), since the comp uses one colour for both. It is now outlineVariant.
  - (done:
    - Search field: 4 dp above and below, 22 dp icons, the clear icon in onSurface. tokens.md lists the search bar under surfaceContainerHigh now, not surfaceVariant.
    - Chips: Material's FilterChip is gone. A 48 × 48 dp box is the radio button (the row is a selectable group, one choice at a time); the 36 dp chip and its ripple sit inside. Text is label.compact (14 sp, 600).
    - Kept, against the comp: a target at least 48 dp wide. The comp sets only a minimum height, so *All* would be a 45 dp target; its chip still draws at 45 dp.
    - Divider: changed since this task was written. The comps now draw every edge in outlineVariant (`line`), so the chip divider stays outlineVariant and the row dividers change to it (T245's rows), instead of both becoming surfaceContainer.
    - ManageExercisesTest's `theCategoryChipsAreOneChoiceAndTouchTargets` checks the role, the selection moving from *All* and the 48 dp targets.)
- [X] T245 Match the exercise rows and the section header to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/exercises/ExerciseListScreen.kt:
  - Name: 16 sp, 500, no tracking. It is now bodyLarge (400, 0.5 tracking).
  - While searching, the matched letters are 800 and the rest 400. The matches are already 800 (T243).
  - Favourite star: 18 dp (now 20).
  - Section header ("ALL EXERCISES · A–Z", "3 MATCHES"): 12 sp, 700, 0.8 tracking, ultraviolet. It is now labelMedium, with 0.6 tracking. Its padding already matches.
  - (done: new styles `ExerciseNameStyle` (list.exerciseName) and `SectionLabelStyle` (label.section) in Type.kt and tokens.md. While searching, the name is at 400 with the matches at 800, as the comp draws it; otherwise 500. The 18 dp star keeps its tint. Row dividers are outlineVariant, matching the comp's `line`; see T244.)
- [X] T246 Show "Never logged" for an exercise never logged, in place of "Never" (the `last_used_never` string, used by `relativeAge` in ui/format/Formats.kt; check its other callers read well with it). Owner decision, spec.md Session 2026-12-16: keep the spec's detail line, take only the comp's wording; Detail §5 updated. Background:
  - The comp: category · date of the last log · that day's top set ("Quads · Nov 24 · 160 kg × 1"), or "Never logged".
  - Detail §5: an optional detail chosen by the `exercise_list_show_details_type` preference (workout count, last used or both, joined with " • "). Last used is *Never* or a relative date. The app shows the category and the relative date ("Quads · 3 days ago").
  - Decided: keep the spec's detail; it carries over FitNotes' preference, and a relative date reads faster in a long list.
  - (done: "Chest · Never logged". `relativeAge` has no other caller.)

### History (HistoryScreen.dc.html, HistoryStates.dc.html)

- [X] T247 Match the History tab to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/training/HistoryTab.kt (T241 covers the dialogs' type and buttons; T242 the empty state):
  - Day header: the date at 15 sp, 700. It is now titleSmall (14 sp, 600, 0.1 tracking). The set count and the padding already match.
  - Dialog spacing: 16 dp between the heading, the tiles, the note and the buttons (now 12).
  - Tiles:
    - Fill: surfaceContainerHigh (#23272E / #E6E9EE) in both themes. Today they are surfaceContainerHighest in dark and surfaceContainerLowest (white) in light.
    - Unit: 13 sp, 500 (now bodySmall, 400).
    - Label: 12 sp, 400, no tracking (`SummaryLabelStyle`). It is now labelMedium (700, 0.6 tracking).
    - The 26 sp value numeral already matches.
  - Note: 12 sp with a 1.45 line height (now bodySmall, 13 sp). The comp's wording is "Copy sets adds these as planned sets on the day being logged." (now "Copy adds…"; `history_copy_note`).
  - Set detail title: "Set 3 · 100.0 kg × 2", with no "reps" (now "… × 2 reps"). TalkBack still says reps.
  - (done:
    - New styles `ListHeadingStyle` (15 sp, 700), `StatUnitStyle` (13 sp, 500) and `NoteStyle` (12 sp, line 17.4) in
      Type.kt; tokens.md has list.heading, num.statUnit and body.note.
    - `setValues(…, repsUnit = false)` leaves the reps bare. The title's TalkBack label is `spokenSet` ("Set 3,
      100.0 kg, 2 reps"); `setLabel` moved from ui/home to ui/format/Formats.kt.
    - Checked in the design-review captures, both themes.)

### Calendar (CalendarScreen.dc.html, CalendarStates.dc.html)

- [X] T248 Redraw the month grid to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/MonthGrid.kt:
  - Weekday letters: 12 sp, 700, onSurfaceVariant, 12 dp side padding, 6 dp below. They are now labelLarge (16 sp, 700, 0.6 tracking), with 8 dp above and below.
  - Month title ("DECEMBER 2026"): 13 sp, 800, 1 sp tracking, with 12 dp above and 6 dp at the sides and below. It is now titleSmall at 800 (14 sp; T243), with 20 dp above and 8 dp below.
  - Cells: at least 52 dp, with 2 dp between weeks: a 54 dp pitch, against 56 dp now. Each cell has a 34 dp day circle (now 38), its number at 14 sp, 400 (now bodyLarge, 16 sp), and 3 dp between the circle and the dots.
  - Today: the number at 800 (done in T243), underlined 2 dp thick and 3 dp below it. It is now a separate 18 × 2 dp bar.
  - Selected day: a 1.5 dp edge (now 1 dp) in `calSelectedEdge`.
  - The Calendar title starts 20 dp from the edge (now 16), in CalendarScreen.kt. T258 does the same for Settings.
  - (done:
    - New styles `WeekdayStyle`, `MonthTitleStyle` and `CalendarDayStyle` (tabular) in Type.kt; tokens.md has cal.weekday, cal.monthTitle and cal.day, and the grid's measures under "Spacing and size".
    - The grid's sides went from 8 to 12 dp, as drawn, so at 360 dp the columns are exactly 48 dp; HistoryTest's touch-target checks pass. At 320 dp they are about 42 dp (was 43); spec.md says "about 44".
    - Today's underline is drawn under the text's baseline, as wide as the number; a font underline can't be set to 2 dp at 3 dp below.
    - The day cell moved to DayCell.kt (MonthGrid.kt reached detekt's 11-function limit).
    - The 20 dp title is `IronTheme.spacing.topLevelTitleInset` (4 dp added to Material's 16).)
- [X] T249 Match the workout strip, the day panel, the list view and the filtered chip to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/CalendarScreen.kt and CalendarListView.kt:
  - Strip (‹ 16 workouts ›):
    - 52 dp tall (now 48), in the menu colours: surfaceContainerHighest (#2D323A) in dark, surfaceContainerLowest (#FFFFFF) in light.
    - A 1 dp `outline` border and a level 2 shadow.
    - Label: 14 sp, 700.
    - Today: a surfaceContainerHigh fill, a 1 dp outlineVariant border, and a titleSmall label.
  - Day panel:
    - Card: 14 dp padding top and bottom, 16 dp at the sides (now 16 all round).
    - Date: 16 sp, 700 (now titleMedium, 17 sp, 650).
    - Rows: 14 sp with an 8 dp dot 8 dp from the name. They are now bodyLarge with a 10 dp dot 10 dp away.
    - *Go to selected date*: 15 sp, 700.
  - List view day cards:
    - The card: 12 dp padding top and bottom, 16 dp at the sides, 10 dp apart.
    - The date at 16 sp, 700, with the time range on the same baseline at 12 sp in onSurfaceVariant.
    - Each exercise at 14 sp, 600, after an 8 dp dot.
    - Its sets on a line below at 13 sp, onSurfaceVariant, indented 16 dp.
    - Today the cards use titleMedium, bodyLarge names and bodyMedium sets.
  - Filtered chip ("Filtered · Barbell Squat · weight ≥ 150 kg"):
    - At least 36 dp tall, with 8 dp corners.
    - 13 sp, 650.
    - Padding: 12 dp at the start, 6 dp at the end.
    - The clear button: a full 48 × 48 dp target with a 16 dp ×, centred. The comp (updated 2026-12-17, see T260) lets it overhang the 36 dp chip by 6 dp above and below and 8 dp into the chip's end padding, so the chip still looks 36 dp tall. Keep the chip's look and the 48 dp target. The old note, a 32 dp button inside a 48 dp target, no longer applies.
    - Today: labelLarge, shapes.medium and a full 48 dp IconButton (24 dp icon), which makes the chip 48 dp tall.
  - (done:
    - New styles in Type.kt: `CompactLabelStyle` (14 sp, 600; 700 for the strip), `ChipLabelStyle` (13 sp, 600; 650 for the filtered chip). `CopyPreviousTitleStyle` is now `CardTitleStyle` (16 sp, 700), shared with the panel and list view dates. tokens.md updated.
    - The filtered chip draws its 36 dp fill behind a 48 dp row, so the clear button keeps a whole 48 dp target; a long filter wraps inside the chip.
    - Also from the comp, not listed above: the panel and list view cards use the 24 dp `ironCard` corners (were 20 dp), and *Go to selected date* is label.action.
    - The list view's sets sit under the exercise name, so with category dots off they start at the edge.
    - Checked in the design-review captures, both themes. The seeded list view has no workout times, so the time's baseline wasn't seen.)
- [X] T250 Match the filter sheet to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/FilterSheet.kt:
  - Sheet: 8 dp padding at the top, 16 dp at the sides and 20 dp at the bottom, 10 dp between sections. The title is 22 sp, 600 (now headlineSmall).
  - Section labels (CATEGORIES, EXERCISE): 12 sp, 700, 0.6 tracking (labelMedium). They are now labelLarge (16 sp).
  - Category chips:
    - Size: a 32 dp chip in a 48 dp target (the comp draws 44 dp; see T260), with 10 dp side padding and 8 dp corners. Rows wrap with 6 dp between chips and no gap between rows.
    - Label: 13 sp, 600, 6 dp from an 8 dp dot.
    - A selected chip is secondaryContainer with a tick.
    - Today they are FilterChips about 47 dp tall in labelLarge, so the 11 categories take five rows at 360 dp.
  - Match any / Match all: 48 dp tall (the comp draws 44 dp; see T260), with a 1 dp `outline` border and 24 dp corners. The selected half is secondaryContainer at 14 sp, 700; the other is 14 sp, 600.
  - Exercise: a 48 dp field with a 1 dp `outline` border and 12 dp corners, 15 sp, 600. Its section label names it, so it has no floating label (now a 56 dp outlined field labelled "Exercise").
  - Condition rows: a 72 dp name column (14 sp, 600; now bodyLarge), then the condition menu (48 dp, 12 dp corners), then a 90 dp value box. The box is 48 dp tall with 12 dp corners, 15 sp, 700. Today they are 56 dp outlined fields with floating labels ("Weight value").
  - (done:
    - Chips: a 48 dp box is the toggle (a checkbox to TalkBack), with the 32 dp chip and its ripple inside. Material's `Surface` reports only the 32 dp chip to TalkBack and the touch-target checks.
    - *Match any* / *Match all*: two selectable halves (radio buttons) in a 48 dp outlined pill.
    - Exercise field: a 48 dp outlined box, read as "Exercise, Barbell Squat".
    - Condition menu: a 48 dp outlined box, read as "Weight comparison, at least".
    - Value box: a `BasicTextField` on surfaceContainerHigh, with the number and unit centred. It reads as "Weight value"; a value that can't be read gets a 2 dp error edge and the new `filter_value_invalid` message.
    - Also from the comp: *Show N workouts* is label.actionLarge (16 sp, 800).
    - Kept, against the comp: Material's drag handle (22 dp above and below its 4 dp bar), so the title row starts 48 dp below the sheet's top edge, 14 dp lower than drawn. *Reset* now matches the comp too: 15 sp, 700, underlined, onSurface, 12 dp at the sides, at least 48 dp tall.
    - DesignReviewCapture finds the condition menu and value box by their new labels.)
- [X] T260 Make every touch target in Calendar's filter sheet at least 48 dp, in the comp and the app. The constitution and spec.md require 48 dp targets with no exception; the comp draws 44 dp for the category chips and *Match any* / *Match all*. The comp's set selection rows (Calendar and Routines' *Log all*) had the same problem; they are already 48 dp in the app (T252) and the comp brief covered them.
  - Comp: in CalendarScreen.dc.html, state "filter", the category chip button and both *Match any* / *Match all* buttons go from `min-height: 44px` to `48px`. The chip itself stays 32 dp, centred in its target. Re-export "Calendar — states" to docs/design/LiftMatrix-png/.
    - (comp done 2026-12-17, checked against the source and the PNG: the chips and both Match buttons are 48 dp. The filtered chip's clear button also went from 32 to 48 dp; T249 builds it. The set selection rows are 48 dp, with "60.0 kg"-style weights, in Calendar and Routines' *Log all*.)
  - App: built by T250, which now asks for 48 dp. Check that both meet 48 dp, with the chip rows wrapping on a 48 dp pitch.
  - Done when the comp and the app agree and FoundationAccessibilityTest or an accessibility check covers the filter sheet's targets.
  - (done: HistoryTest's `theFilterSheetsTargetsAreAtLeast48Dp` checks that every category chip, both *Match* options, the exercise field, the condition menu, the value box and the filtered chip's clear button are at least 48 × 48 dp. HistoryTest's accessibility checks also run on each step.)
- [X] T251 Match the workout detail to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/WorkoutDetailScreen.kt:
  - Title: 19 sp, 650 (`TrainingTitleStyle`), as the training screen's title is.
  - Time and comment cards: 14 dp corners, 14 dp side padding, a 10 dp gap after the icon, and text at 14 sp (now bodyLarge, 16 sp). The duration is in onSurfaceVariant. Fill and height already match.
  - Both cards are one target, as the comp draws them: the pencil is decorative and the label ends in the action ("Workout comment: Grip held on the 180s. Edit"). Today the pencil is a second button with the same action; T253 gave the time card the comment card's form.
  - Gaps: 10 dp between the cards (now 12).
  - Exercise card: 8 dp padding. The title is 16 sp, 650 in a 40 dp row with 10 dp side padding (now titleMedium, 17 sp). The set rows already match T230's grid.
  - Bottom bar: 12 dp padding at the top, 16 dp at the sides and 20 dp at the bottom, with a 1 dp divider above. The labels are 16 sp, no tracking: *OK* at 700, *Go to* at 800.
  - (done:
    - Cards: `IronTheme.shapes.notice`, 18 dp icons, bodyMedium text; the time card's duration ("· 1 h 8 min") in onSurfaceVariant. Each card is one button with a decorative pencil, read as "Workout time 6:02 PM to 7:10 PM, 1 hour 8 minutes. Edit" or "Workout comment: …. Edit" (new `workout_detail_comment`; `workout_detail_edit_time` and `workout_detail_edit_comment` are gone). An empty comment reads "Add a comment", as Detail §7.1 words it.
    - Also from the comp: 4 dp above the first card, 24 dp exercise card corners (`ironCard`), 8 dp between the bottom buttons.
    - Exercise names use title.card at 650. New `LargeActionStyle` (16 sp, 700) for *OK* and *Cancel*; label.actionLarge in tokens.md now covers both weights.
    - HistoryTest's `theWorkoutTimeCardOpensTheWorkoutTimeDialog` checks the new label, the button role and that the pencil is no second target.)
- [X] T252 Match the copy flow to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/CalendarModes.kt and ui/components/SetSelectionDialog.kt. Routines' *Log all* uses the same dialog.
  - The "Choose a date…" notice: 14 sp text in a surfaceContainerHigh card, 48 dp tall, with 14 dp corners, 14 dp side padding and 10 dp after the icon.
  - Set selection dialog:
    - Padding: 20 dp at the top, 8 dp at the sides, 16 dp at the bottom, 6 dp gaps. The heading is indented 12 dp, with a 13 sp subtitle.
    - Ticks: the 22 dp `TickBox` (T228) for Select all, each exercise and each set, in place of Material's checkboxes.
    - *Select all · 15 sets*: 48 dp, 15 sp, 700, with a 1 dp divider below. It is now titleSmall.
    - Exercise rows: 48 dp, 15 sp, 650 (now titleSmall).
    - Set rows: at least 44 dp, indented 44 dp. The set number is 13 sp, 800 in ultraviolet, then "60 kg × 5" at 15 sp, 650, with no "reps". Today: "1. 60.0 kg × 5 reps" in bodyMedium. TalkBack still says reps.
    - Footer: a 1 dp divider above, 8 dp padding. *Cancel* is 15 sp, 700; *Copy* is 15 sp, 800, with 22 dp side padding.
  - (done:
    - The notice uses the new `IronTheme.shapes.notice` (14 dp), which T251's cards can share.
    - SetSelectionDialog.kt draws its own frame (`BasicAlertDialog`, 20 dp from the screen's edges); *Select all*
      sits above the scrolling list, as in the comp.
    - `TickMark` (TickBox.kt) is the 22 dp box alone, with a dash for a part-ticked heading; the rows stay one toggle
      each.
    - `selectableSet` builds each row: its number, "60.0 kg × 5" and the spoken "Set 1, 60.0 kg, 5 reps". The four
      callers use it; `numberedSet` and the `numbered_set` string are gone.
    - New styles `ListHeadingStyle` and `ListItemStyle` (15 sp, 700 and 650).
    - Kept as they were, against the comp:
      - Set rows stay 48 dp, not 44: the constitution and spec.md ask for 48 dp targets.
      - Weights keep the app's format ("60.0 kg"), as every other comp draws them; this comp alone shows "60 kg".
    - RoutinesTest found the set by its old "2." prefix; it now finds it by its weight.)
- [X] T253 Add a pencil to the workout detail's time card that opens the workout time dialog for that date, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/calendar/WorkoutDetailScreen.kt. Its label reads as the comp's ("Workout time 18:02 to 19:10, 1 hour 8 minutes. Edit"). Owner decision, spec.md Session 2026-12-16; Detail §7.1 updated. Background:
  - The comp: a trailing pencil, with the label "Workout time 18:02 to 19:10, 1 hour 8 minutes. Edit".
  - The detail spec's clarifications, Session 2026-12-04 (Q: "Can the workout time be edited in workout detail?"): the time stays read-only "until the workout timer (4.6) adds editing".
  - The workout time dialog now exists (T141).
  - Decided: add the pencil.
  - (done:
    - The time card takes the comment card's form: the card and its pencil open `WorkoutTimeDialog` for the page's date.
    - TalkBack reads "Workout time, 6:02 PM to 7:10 PM, 1 hour 8 minutes", then "Edit workout time". `workoutTimeSpoken` in Times.kt gives the spoken form, with hours and minutes in words.
    - HistoryTest's `theWorkoutTimeCardOpensTheWorkoutTimeDialog` checks the label and opens the dialog.
    - The comp's single target per card is in T251, for both cards.)

### Routines (RoutinesScreen.dc.html, RoutinesStates.dc.html, RoutinesStates2.dc.html)

- [X] T254 Match the routine list and view mode to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/RoutineListScreen.kt, RoutineScreen.kt and RoutineParts.kt:
  - Screen titles below the top level ("Meet Prep · Block 2", "Edit routine", "Barbell Squat · Edit sets"): 20 sp, 600, line height 1.2 (`SelectionTitleStyle`). They are now titleLarge (22 sp).
  - Routine rows: the name at 16 sp, 650 (now titleMedium, 17 sp).
  - Day headers: 13 sp, 800, 0.8 tracking, ultraviolet. They are now labelLarge at 800 (16 sp; T243).
  - Exercise rows: the name at 15 sp, 600 (now titleSmall, 14 sp).
  - *Log all*:
    - At least 40 dp tall with a 4 dp margin, so the target is 48 dp.
    - 14 dp side padding and 20 dp corners.
    - The label: 14 sp, 800. It is now labelLarge at 800 (16 sp; T243).
  - The view with no days: "No days yet. Tap the pencil to add one." at 15 sp with a 1.5 line height (now bodyMedium).
  - (done:
    - The routine, edit mode and Edit sets titles use `SelectionTitleStyle`. So does the Routines list title, which the
      comp gives the same 20 sp, 600 header.
    - Routine names are `CardTitleStyle` at 650 and exercise names `ListItemStyle` at 600. Day headers use the new
      `RoutineDayStyle` (13 sp, 800, 0.8 tracking).
    - *Log all* is a tonal button with 20 dp corners and 14 dp side padding, its label `CompactLabelStyle` at 800.
      Material's 40 dp button keeps its 48 dp target.
    - The no-days text is `DialogBodyStyle` (15 sp, 1.5), with 20 dp at the sides and 16 dp above and below. The day
      header row has 2 dp above and below. Both spacings are from the comp.)
- [X] T255 Match edit mode to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/RoutineEditMode.kt and EditSetsScreen.kt:
  - Name and notes:
    - Each label sits above its field: ROUTINE NAME, NOTES; 12 sp, 700, 0.6 tracking, onSurfaceVariant.
    - Fields: 52 dp, with 12 dp corners and a 1 dp `outline` border.
    - Text: 16 sp with 14 dp padding; the notes field has a 22 sp line height.
    - Today they are outlined fields with floating labels.
  - *Done*: 15 sp, 800 (now labelLarge at 800, 16 sp; T243).
  - *Add exercise*: 14 sp, 700, with 14 dp side padding and 10 dp after the icon (now labelLarge).
  - *Add day*: 15 sp, 700 (now labelLarge, 16 sp).
  - Delete day: the title is centred under its icon, as now; the type is T241's.
  - Move to another day: each day's name is 16 sp, 650 (now bodyLarge, 400). Its note ("Already has this exercise") is 13 sp, onSurfaceVariant.
  - (done:
    - `LabelledField` (RoutineParts.kt) draws the name and notes fields. The label sits above in labelMedium (12 sp,
      700, 0.6 tracking). The field is a `BasicTextField` at least 52 dp tall with 12 dp corners, a 1 dp outline
      border and 14 dp padding. Notes have a 22 sp line height and show up to 4 lines.
    - An empty name draws a 2 dp error border with the message below it. TalkBack reads each field by its label, and
      the error through the field's `error` semantics.
    - *Done* uses `MainActionStyle` (15 sp, 800) with 18 dp side padding, from the comp. *Add exercise* uses
      `CompactLabelStyle` at 700, with 14 dp side padding and 10 dp after the icon. *Add day* uses `ActionStyle`
      (15 sp, 700).
    - The move dialog's day names are `CardTitleStyle` at 650. Its note was already 13 sp in onSurfaceVariant.
      Delete day is unchanged.
    - RoutineEditingTest's `theNameFieldsAreLabelledAndAnEmptyNameIsAnError` checks the labels and the error.)
- [X] T256 Match Edit sets to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/routines/EditSetsScreen.kt and SetsEditor.kt:
  - When applied:
    - Each option's radio is onSurface, not Volt (`IronComponentColors.radioButton()`).
    - Its label is 15 sp, 600 (now titleSmall, 14 sp).
    - Its description is 12 sp (now bodySmall, 13 sp).
  - Field cards (WEIGHT (KG), REPS) are compact. Today they are the training screen's full stepper: 64 dp buttons, a 62 dp box and the 44 sp numeral.
    - The card: 20 dp corners, 8 dp padding, 6 dp gaps.
    - The label: 11 sp, 700, 0.6 tracking, indented 4 dp.
    - − and +: 48 × 48 dp, with 14 dp corners, in surfaceContainerHighest.
    - The value: in a box at least 48 dp tall with 10 dp corners, filled in surface, at 30 sp, 800, 62 % width.
  - No planned sets:
    - The message sits under PLANNED SETS in a card: 20 dp corners, 14 dp padding top and bottom and 16 dp at the sides, 14 sp with a 1.5 line height, onSurfaceVariant.
    - The error follows it: an error icon, then the text in `error` at 14 sp with a 1.4 line height, 8 dp after the icon.
    - Today the error sits above PLANNED SETS without an icon, and the message is plain text.
  - The section labels already match (T243 removed their Bold copy).
  - (done:
    - `IronComponentColors.radioButton()` is now onSurface when chosen and outline when not, in both themes. This
      changes every radio in dark, not only Edit sets: Settings, Delete history, the completion flow, Welcome and the
      exercise dialogs. The Routines comp is the only comp that draws a radio, and it draws it in onSurface.
      tokens.md's radio rule is updated.
    - Option labels are `ListItemStyle` at 600. Their descriptions are `SummaryLabelStyle` (12 sp).
    - Compact cards come from `FieldCard`, `NumberStepper` and `SetFields` with `compact = true`, which covers the
      time field too. New styles: `CompactFieldLabelStyle` (11 sp, 700, 0.6 tracking) and `IronNumerals.stepperCompact`
      (30 sp, 800, 62 % width). The training screen keeps the full stepper.
    - `NoPlannedSets` puts the message (`EmptyMessageStyle`) in a 20 dp card. The error sits under it with the new
      18 dp `ic_error` icon, and TalkBack announces it as an assertive live region.
    - The footer has 10 dp gaps, and *Move to another day* uses `ActionStyle` (15 sp, 700), both from the comp.
    - SetsEditor.kt needed no change.)

### Settings › Data and Restore / Import (RestoreScreen.dc.html, RestoreStates.dc.html, RestoreStates2.dc.html)

- [X] T257 Match the restore dialogs to the comp, in androidApp/src/main/kotlin/app/liftmatrix/android/ui/backup/RestoreFlow.kt and ImportSummaryDialog.kt (T241 covers type and buttons; this task covers the rest):
  - Replace confirmation (both kinds), progress and refusal: titles at 22 sp. The confirmation's title stays centred under its icon. Body text is 15 sp with a 1.5 line height.
  - Progress: *Cancel* is 15 sp, 700.
  - Summary rows: labels at 15 sp, 400, no tracking (now bodyLarge, 16 sp, 0.5 tracking).
  - Nothing new: the message at 15 sp with a 1.5 line height (now bodyLarge).
  - The confirm text's file name is already 600, through `weightSpan` (T243).
  - (done:
    - The confirmation, progress, refusal and *Nothing to add* titles and body text were already as drawn: T241 made
      them `IronAlertDialog` (titleLarge, `DialogBodyStyle`).
    - The progress dialog has no *Cancel*, in the comp or in the app: Detail §13.1/§13.2 say it can't be dismissed
      until the work ends. The confirmation's *Cancel* is already 15 sp, 700 (T241).
    - The import summary draws its own frame, as the comp does, instead of Material's 24 dp padding on every side:
      - 24 dp above the title and 12 dp below *OK*, with 12 dp gaps.
      - The list inset 24 dp, and *OK* 16 dp from the side.
      - When the list scrolls, its dividers run the dialog's full width.
    - The summary's counts:
      - Labels use the new `CountLabelStyle` (15 sp, 400, no tracking).
      - Numbers sit on the label's first baseline, so a wrapped label keeps its number on its first line, as at 200 %
        in the comp.
      - *Not imported* rows use the new `SmallBodyStyle` (14 sp), with numbers at 17 sp, 750.
      - The *Not imported* heading is `CompactLabelStyle` at 700.
    - The rest of the comp, beyond the task text:
      - The summary's notes and the choice dialog's file name and "Neither choice can be undone." use the new
        `DialogDetailStyle` (13 sp, line height 1.45, no tracking), where bodySmall had 0.25 sp tracking.
      - Option card text is `SmallBodyStyle`, and option card titles drop titleMedium's tracking.
      - The progress percentage is `num.sheetCount` (13 sp, 700, tabular), where labelMedium was 12 sp with tracking.
    - tokens.md has the three new body styles and an "Import summary" entry.)
- [X] T258 Inset the Settings title 20 dp from the edge (now 16), as Calendar's (T248), in androidApp/src/main/kotlin/app/liftmatrix/android/ui/settings/SettingsScreen.kt. (done: `topLevelTitleInset`, as Calendar; checked in the restore capture.)

### Tests

- [X] T259 Run LargeTextTest's dialogs at 200 % for real. `DeviceConfigurationOverride.FontScale` reaches only the activity's content: a dialog opens its own window, so `restoreChoiceAndSummaryDialogs` (T184) checks the restore choice and the summary at 100 %. The same applies to every LargeTextTest check that opens a dialog.
  - Set the system font scale instead (`settings put system font_scale 2.0`, put back to 1.0 afterwards), as DesignReviewCapture's `SystemFontScale` rule does. Move that rule to a shared test utility.
  - Assert that the dialog's title, every choice and every button can be reached by scrolling. In androidApp/src/androidTest/kotlin/app/liftmatrix/android/a11y/LargeTextTest.kt.
  - (done:
    - `SystemFontScale` is in testing/ and puts back the scale it found. LargeTextTest runs every test at the system font scale, so menus and sheets are at 200 % too. DesignReviewCapture uses the same rule.
    - Each text's layout must be at 200 %. Run the old way, the choice dialog fails on every line ("laid out at 100.0 % text").
    - `assertReachable` scrolls to the choice's title, both options and *Cancel*, then the summary's title and *OK*, and checks each one shows whole.
    - The review pages are now whole-screen shots: `captureToImage` on a dialog's root had saved the activity's pixels.
    - All six pass on ci_29.)

### Still to review

- [X] T220 [P] Review the set list with *Mark sets complete* on and the routine's planned sets (SetListMarks.dc.html) in both themes. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done: `setListMarks()` captures the Track tab and its set list scrolled to the planned sets; differences in T228–T229. Rows, gaps, the set number, values and the comment button already match. The comp board shows only the list, so the "1 of 4 complete · 2 planned" line, from Detail §4.2, stays.)
- [X] T221 [P] Review Home (HomeScreen.dc.html, HomeStates.dc.html): light today, light day options, dark and light empty day, dark selection mode. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - `home()` captures each state in both themes, plus the selected card scrolled into view, since the 640 dp screen can't show it under the 8-set Squat card.
  - The comps' day is now seeded exactly: Squat 60–160 kg, Pushdown 25 kg, 4,560 kg in all. Last week's sets leave only the comp's two PRs.
  - Differences are in T230–T240.
  - Already matching: the date subtitle rules, card fill and corners, the card title (titleMedium is the comp's 17 sp / 650), the FAB, the selection bar's fill (surfaceContainerHigh), its hint line, the selected card's outline and tick, and the navigation bar's fill, height and top edge.)
- [X] T222 [P] Review exercise selection (SelectScreen.dc.html, SelectStates.dc.html): light browse, dark search, light no results, dark row menu. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - `selection()` seeds the comp's 16 exercises, with their last logs and two favourites. It captures browse, search "bench inc", no results ("cable incline fly") and Squat's row menu, in both themes.
  - Differences are in T241–T246; T246 needs the owner's decision.
  - Already matching: the app bar, the search pill's height, shape and dark fill, the category dots, the section header's padding, the row's height and padding, the row menu (T235), the no-matches icon tile, and the wording.)
- [X] T223 [P] Review the History tab (HistoryScreen.dc.html, HistoryStates.dc.html): light list, dark day statistics, light set detail, dark never logged. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - `history()` adds Bench days 4, 7, 11 and 362 days ago to the comps' day. It captures the list, today's statistics, set 3's detail and a never-logged exercise, in both themes.
  - Differences are in T241–T243 and T247.
  - Already matching:
    - The day cards: 20 dp corners, 4 dp padding, 2 dp between rows.
    - The set rows (T211–T219, T228) and the sticky day header's padding.
    - The tiles' 26 sp numeral and the stat names ("Best est. 1RM").
    - The empty state's tile and wording.)
- [X] T224 [P] Review Calendar (CalendarScreen.dc.html, CalendarStates.dc.html): all nine states in the inventory. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - Tests, each capturing both themes:
    - `calendar()`: the month, the panel, rings, the list view with sets, the filter sheet (top, then Quads, Barbell Squat and weight ≥ 150 kg), the filtered month, and a workout detail with a time and a comment.
    - `calendarEmpty()`: a new user with no workouts.
    - `calendarCopy()`: picking a date, then the set selection dialog.
  - Differences are in T241–T243 and T248–T253; T253 needs the owner's decision.
  - Not differences:
    - The first day of the week comes from the `first_day_of_week` setting, whose default is the device locale's (Detail §7.1, §14): Sunday in en-US, where the comp draws Monday.
    - The strip shows while the panel is open, as the spec says.
    - The workout time uses the locale's clock (6:02 PM in en-US).
    - 1RM uses the spec's formula.
  - Already matching:
    - The info cards' fill and height (surfaceContainerLow, 48 dp).
    - The detail's set rows (T230).
    - The 5 dp category dots.
    - *Show N workouts*.)
- [X] T225 [P] Review Routines (RoutinesScreen.dc.html, RoutinesStates.dc.html, RoutinesStates2.dc.html): all eighteen states in the inventory, including edit mode at 360 dp. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - Tests, each capturing both themes:
    - `routines()` seeds the comp's four routines, with Meet Prep · Block 2's notes and three days. It captures no routines, the list, the row menu, view mode, the notes, Log all, a routine with no days, and a new routine.
    - `routineEditing()` captures edit mode, the day menu, the delete-day confirmation, Move to another day, and Edit sets: predefined, a set selected, copy previous, and no sets with its error.
  - The emulator is 360 dp wide, so every capture is the comp's 360 dp frame.
  - Differences are in T241–T243 and T252–T256.
  - Already matching: the day cards, drag handles (T236), menus (T235), the row actions, and the wording.)
- [X] T226 [P] Review Settings › Data and Restore / Import (RestoreScreen.dc.html, RestoreStates.dc.html, RestoreStates2.dc.html): all eleven states in the inventory, including the two 200 % frames. Add its states to DesignReviewCapture.kt and its differences as tasks here. (done:
  - Tests:
    - `restoreLight()` and `restoreDark()` capture Settings › Data, then both backups' choice and confirmation, Add with nothing new, the progress dialog, the summary and the refusal (a .txt file). The progress dialog is held open by a pausable file source.
    - `restoreAtDoubleText()` captures the choice and the summary at 200 %, at the system font scale (see T259).
  - Differences are in T241, T243 and T257–T259.
  - Already matching:
    - The choice dialog's 24 sp title, its two option cards and the Volt *Add workouts* card.
    - The summary's 24 sp title and numbers.
    - The refusal's icon and wording.
    - At 200 %, both dialogs scroll and nothing is cut off.)
- [ ] T227 Once T211–T226 and the fix tasks they add (T228 onward) are done, turn the reviewed captures into reference screenshots that fail a test when a screen's look changes, so the app can't drift from the comps again. Pick the tool (Compose screenshot testing or Roborazzi) and run it in CI on one emulator. (Parked 2026-12-18, nothing kept: Robolectric 4.18.1 with Roborazzi 1.82.0 drew the boards well on the JVM, with today fixed to the comps' Tuesday, but runs froze at random for 10 minutes or more, with the test's main thread at 100 % CPU inside the Compose test rule's frame loop (idling, `waitUntil` or a capture). It froze on Java 21 and 25, with hardware or software pixel copy, and with only the C1 compiler, and no stack dump could be taken. Also found: Robolectric needs Java 21 for SDK 36, but CI's checks job runs Java 17. Next options: the older (non-v2) Compose test rule or a newer Robolectric, or compare the emulator captures on CI's API 29 job.)


## Phase 15d: Design Review Decisions (2026-12-17)

**Purpose**: Build what the owner decided after reviewing the comps against each other and Material 3 Expressive
(2026-12-17). The decisions are recorded in three places: spec.md Session 2026-12-17, the detail spec, and
docs/design/tokens.md (Conventions and the rows that cite the review). docs/design-brief-round-6.md asks for the
matching comp changes. Tasks marked "after the comp" need the round 6 boards for exact sizes and wording; the rest can
start from tokens.md now.
Paths that start with `ui/` are under androidApp/src/main/kotlin/app/liftmatrix/android/. Test files are under
androidApp/src/androidTest/kotlin/app/liftmatrix/android/.

**No code change needed**: the app already does what these comp fixes ask.
- History's date header is already centred in its row (ui/training/HistoryTab.kt).
- *Create "…"* already has no spaces inside its quotes and capitalises each word, keeping the rest as typed
  (ui/exercises/ExerciseListScreen.kt `NoMatches`).
- The progress dialog's titles already use the … character (`restore_adding`, `restore_working`, `import_working`).
- Home's day menu already uses the `share` glyph (ui/home/DayMenuAction.kt).
- The unit picker is already a pill (ui/components/SetFields.kt).
- Home's circled chevrons stay, by decision.

- [X] T261 Use sentence case for every button, menu item, row, tab and title (spec.md Session 2026-12-17, tokens.md Conventions):
  - Rewrite the Title Case strings in androidApp/src/main/res/values/strings.xml. Examples:
    - `home_start_new_workout`, `home_copy_previous`;
    - the `settings_*` rows (*Unit system*, *Calendar week start*, *Default weight increment*, *Home screen settings*, *Skip empty dates*, *Confirm exit*, *Mark sets complete*, *Auto-select next set*, *Keep screen on*, *Track personal records*, *Rest timer*, *Auto start*, *Calculate personal records*, *Restore / import*, *Spreadsheet export*);
    - `delete_history_title`, `backup_save`, `backup_share`, `export_title`, `export_save`, `export_share`, `records_tap_to_calculate`, `records_calculated`;
    - `exercise_new`, `exercise_update`, `exercise_save_and_new`, `type_change_title`, `unit_change_*`;
    - the `calendar_*` menu items, `workout_time_*_timer`, `workout_timer_auto_*`, `welcome_unit_system` and the `share_option_*` labels.
  - Search for any others. Keep IronIndex, FitNotes, Google Drive and the tab names (*Go to Track*, *Go to Today*).
  - Drop `.uppercase()` from the training screen's *Save*, *Clear*, *Update* and *Delete* (ui/training/TrackTab.kt:192, 210) and from Edit sets' *Add set* and *Update set* (ui/routines/EditSetsScreen.kt:142). Labels that are uppercase by style keep it: section headings, field labels, a routine day's heading, the month grid's titles.
  - ui/theme/Type.kt: labelLarge and `IronNumerals.saveLabel` lose their 0.6 sp tracking.
  - Update the tests that build a label with `.uppercase()`: OfflineTest.kt, home/LogWorkoutTest.kt, records/PersonalRecordsUiTest.kt, timers/TimersTest.kt, design/DesignReviewCapture.kt, and routines/RoutineEditingTest.kt (`routine_add_set`; its `routine_day_default_name` heading stays uppercase).
  - (done:
    - 53 strings rewritten, plus the sentence "Auto stop needs Mark sets complete, which is off." No others were found; the spreadsheet export's column names keep their capitals, as they are a file format, not the app's words.
    - Also updated: RoutinesTest.kt, LargeTextTest.kt, and ScreenReaderJourneyTest.kt, whose `trackLabel` helper is gone.
    - LogWorkoutTest and PersonalRecordsUiTest now tap the dialog's *Save* and *Delete* through `hasAnyAncestor(isDialog())`. The training screen's buttons now have the same labels, where the capitals used to tell them apart.)
- [X] T262 After the comp: show the rest's progress inside the timer pill (spec.md Session 2026-12-17, Detail §4.5, tokens.md `timer.elapsed`):
  - Remove `RestTimerProgress` (ui/training/RestTimerDialog.kt) and its call at ui/training/TrainingScreen.kt:123, and the KDoc that mentions the line (TrainingScreen.kt:47).
  - In `RunningPill`, draw a bar from the start edge across (total − remaining) ÷ total of the pill in `timer.elapsed`, so it fills up as the rest runs, with the rest of the pill in primaryContainer, clipped to the pill's shape. Text and icon stay onPrimaryContainer. In a right-to-left layout the bar starts at the right.
  - Add `timerElapsed` to ui/theme/IronTokens.kt and Color.kt: `#4F6117` dark, `#A6CC1F` light, or the comp's values if it changes them.
  - The bar moves once a second with the text. TalkBack's label is unchanged.
  - (done: `RunningPill` draws the bar with `drawBehind` over primaryContainer, inside the pill's clip, from the end edge in a right-to-left layout. `timerElapsed` is in IronTokens.kt only: Color.kt holds just the Material scheme, and the other IronIndex colours live in IronTokens.kt. `RestTimerProgress` and its call are gone, and the app bar no longer needs the Box around it. The ci_29 captures at 0:29, 0:14 and 0:02 of 0:30 match the board.)
- [X] T263 Give the Calendar list view's Month view toggle the calendar_view_month glyph. Add androidApp/src/main/res/drawable/ic_calendar_view_month.xml (Material Symbols Rounded, weight 500, like the other drawables) and use it in place of ic_calendar_month in ui/calendar/CalendarScreen.kt:253 (tokens.md Icons). (done: the upstream wght500 file with its tint removed, as docs/licenses/MaterialSymbols.md describes. The list view's toggle now shows the grid, so it no longer looks like *Today*'s calendar beside it.)
- [X] T264 [P] Draw the filled comment bubble in violet on Home's and workout detail's rows. In ui/components/SetRowCells.kt `HomeMarks`, tint it `IronTheme.colors.commentFilled` in place of the row's text colour, on PR rows too (tokens.md `comment.filled`). (done: `HomeMarks` no longer takes the row's colours. The ci_29 captures show the violet bubble on Home and on workout detail's PR rows.)
- [X] T265 Draw section headings in `uv.text` (tokens.md Conventions):
  - The filter sheet's CATEGORIES, in ui/calendar/FilterSheet.kt `SectionLabel`. EXERCISE is a field label and stays onSurfaceVariant, so give the two kinds separate composables.
  - Edit sets' WHEN APPLIED and PLANNED SETS, in ui/routines/EditSetsScreen.kt `SectionLabel`.
  - (done: FilterSheet.kt has `SectionHeading` (CATEGORIES, uv.text) and `FieldLabel` (EXERCISE, onSurfaceVariant, still a heading to TalkBack as before). Edit sets' `SectionLabel` is uv.text.)
- [X] T266 [P] Lead each selected chip in Selection with a ✓, before its dot or icon, as the filter sheet's chips do (FilterSheet.kt:285). In ui/exercises/ExerciseListScreen.kt `Chip`, at 16 dp unless the comp says otherwise. TalkBack already reads the selection (radio role). (done: a 16 dp ic_check in the chip's content colour, 8 dp before the dot or star, as the comp draws it. The selected *All* reads "✓ All".)
- [X] T267 Fill Home's summary tiles: ironCard, no border, 16 dp corners. They are now surfaceContainerLow with an outlineVariant border, in ui/home/HomeDayContent.kt `SummaryTile` (tokens.md Elevation, Number tiles).
  - Also check the total-weight tile at 360 dp. In the ci_29 capture home-light-day, "kg" wraps under "4,560", where the 390 dp comp keeps them on one line.
  - (done: ironCard, no border, `shapes.large` (16 dp). The wrap at 360 dp stays. The comp's own sizes need about 82 dp for "4,560 kg" and a 360 dp tile has 76 dp inside its padding, so the comp would wrap there too. Wrapping the unit under the number is the FR-097 fallback the tile already has.)
- [X] T268 Put an icon on every action-menu item (spec.md Session 2026-12-17, tokens.md Icons):
  - Selection mode's ⋮ (ui/home/HomeSelectionMode.kt:137–160): select_all (new ic_select_all.xml), arrow_upward and arrow_downward. Remove the comment there that cites Session 2026-12-16.
  - The workout time dialog's ⋮ (ui/home/WorkoutTimeDialog.kt:304, 312): settings, and timer_off (new ic_timer_off.xml).
  - The category list's ⋮ (ui/categories/CategoryListScreen.kt:154): palette (new ic_palette.xml).
  - After the comp: the Calendar ⋮ (ui/calendar/CalendarScreen.kt:302), with the icons the round 6 Calendar ⋮ frame names.
  - Choice lists stay text only: FilterSheet.kt:470 (comparisons), SetFields.kt:235 (units), ExerciseEditScreen.kt:293, and ExerciseNotesDialog.kt:168 and 176.
  - The training screen's later ⋮ (Stats, Calculators) is in T155.
  - (done:
    - Eight new drawables, taken from the upstream repo as docs/licenses/MaterialSymbols.md describes: ic_select_all, ic_timer_off, ic_palette, ic_bottom_panel_open, ic_more_horiz, ic_arrow_range, ic_label and ic_format_list_bulleted.
    - The Calendar ⋮ uses the icons the tokens board names: bottom_panel_open for *Workout panel*, more_horiz for *Category dots*, arrow_range for *Navigation bar*, label for *Category names* and format_list_bulleted for *Show sets*. tokens.md's icon list now has them too.
    - Only the five choice lists above are still text only.)
- [X] T269 Close Edit sets with ✕ in ui/routines/EditSetsScreen.kt:89–91: use ic_close with "Close without saving" (`routine_close_without_saving`), keeping the same discard-and-ask (Detail §6). DesignReviewCapture.kt:648 taps Edit sets' `action_back`; make it tap the new label. (done: ic_close with `routine_close_without_saving`, the same discard-and-ask. RoutineEditingTest already used that label for edit mode's ✕.)
- [X] T270 Remove workout detail's *OK* (Detail §7.1). In ui/calendar/WorkoutDetailScreen.kt `DetailButtons`:
  - The plain view (`WorkoutDetailMode.OK`, renamed `VIEW`) shows no button row and no divider above it.
  - Go to mode shows one full-width Volt *Go to this day* (`workout_detail_go_to`).
  - Select mode keeps *Cancel* and *Select*.
  - Update the KDoc. DesignReviewCapture.kt:752, 777 and 782 tap `action_ok`; make them use the back arrow.
  - (done:
    - `VIEW` shows no divider or buttons; its last card keeps clear of the system navigation bar. Go to mode shows one 56 dp Volt *Go to this day*; Select mode keeps *Cancel* and *Select*.
    - The capture lines above tap the restore dialogs' *OK*, not workout detail's, and no test tapped workout detail's *OK*, so no test changed.
    - Nothing opens workout detail in `VIEW` yet: it is the route's default, and Calendar opens Go to mode and the pick screens Select mode.)
- [X] T271 After the comp: show the shared empty state for a routine with no days (Detail §6):
  - In ui/routines/RoutineScreen.kt, replace the `routine_no_days` line with `EmptyState`: the comp's icon, *No days yet*, the comp's message, and a 56 dp Volt *Add day* with ic_add. Split `routine_no_days` into a title and a message.
  - *Add day* opens edit mode with its Add day dialog showing (RoutineEditMode.kt `EditDialog.AddDay`), for example through a start argument on the edit route (ui/RoutineRoutes.kt).
  - Tests: update DesignReviewCapture.kt:592. Add a test that *Add day* opens the dialog prefilled "Day 1" and that *Done* saves the new day.
  - (done:
    - The comp's icon is view_agenda (two stacked cards): new ic_view_agenda.xml and a tokens.md Icons row. `routine_no_days` is now `routine_no_days_title` and `routine_no_days_message`.
    - The edit route takes `addDay`. Edit mode opens its Add day dialog once the routine has loaded, and only once: a saveable flag stops a rotation from reopening it.
    - RoutineEditingTest `aRoutineWithNoDaysOffersAddDayWhichAsksForTheFirstDay`: the dialog shows "Day 1", its *Save* adds the day, and *Done* saves it to the routine.)
- [X] T272 Use two date formats (spec.md Session 2026-12-17, tokens.md Conventions). Add `shortDate(date, includeYear)` beside `longDate` in ui/format/Dates.kt, and switch:
  - ui/calendar/WorkoutDetailScreen.kt:90 (`EEEEMMMdy`): long, with the year only when it isn't this year.
  - ui/calendar/CalendarScreen.kt:428 (the workout panel, `EEEEMMMd`): long, with the same year rule.
  - ui/calendar/CalendarModes.kt:233 and 247, and TransferDialogs.kt:79 and 81: short, now with the year when it isn't this year.
  - TransferDialogs.kt:243: add the year when it isn't this year (now when it differs from the source date's year).
  - ui/settings/DeleteHistoryScreen.kt:253 (`EEEMMMdy`): short, with the year rule.
  - ui/home/HomeDayContent.kt:313: use `shortDate`.
  - Unchanged: MonthGrid.kt's `MONTH yyyy`, the `MMM d` after a time on another day (ui/format/Times.kt, WorkoutTimeDialog.kt:363) and ShareWorkoutDialog's text.
  - Unit tests for both helpers: this year, another year, and a locale with another order (de-DE).
  - (done:
    - `shortDate` and `formatShortDate` (for toasts) are beside `longDate`. Every site in the list uses one of them, with the year only when it isn't this year. Today comes from the screen's view model, or from `CurrentDay` in the transfer dialogs.
    - The transfer dialog's target date now compares its year with this year, not with the source date's.
    - The tests are androidTest/…/format/DatesTest.kt: instrumented, because `getBestDateTimePattern` needs Android and the project has no Robolectric. HistoryTest's expected date uses the same rule.)
- [X] T273 Use titleLarge for every app bar title except Home's date (tokens.md Type):
  - ui/training/TrainingScreen.kt:106 and ui/calendar/WorkoutDetailScreen.kt:91 use `TrainingTitleStyle` (19 sp, 650).
  - ui/routines/RoutineListScreen.kt:68, RoutineScreen.kt:92, RoutineEditMode.kt:145, EditSetsScreen.kt:88 and ui/home/HomeSelectionMode.kt:112 use `SelectionTitleStyle` (20 sp, 600).
  - Delete both styles from ui/theme/Type.kt once nothing uses them.
  - Long exercise names now wrap sooner: check LargeTextTest and the 360 dp captures of the training screen.
  - Wrap titles evenly, as the comps do with `text-wrap: balance` ("Barbell Flat / Bench Press"): give the titleLarge app bar titles `lineBreak = LineBreak.Heading` (in the style in ui/theme/Type.kt, so every title gets it).
  - (done:
    - `WrappingTopAppBar` already defaults to titleLarge, so the four `titleStyle =` arguments are gone. The routine list, edit mode and selection mode use titleLarge, and both old styles are deleted.
    - titleLarge carries `LineBreak.Heading`, so dialog titles and the workout sheet header, which use it too, also wrap evenly.
    - At 360 dp *Barbell Squat · Edit sets* wrapped before the dot, starting its second line with "·". `routine_edit_sets_title` now has a no-break space before the dot, so it wraps as "Barbell Squat · / Edit sets".
    - LargeTextTest passes on ci_29. The ci_29 captures show "Barbell Flat / Bench Press" on the training screen.)
- [X] T274 After the comp: move the filter sheet's *Reset* to the bottom row and outline its value boxes (Detail §7.1, tokens.md Spacing). In ui/calendar/FilterSheet.kt:
  - Move *Reset* from the header (around line 175) to the pinned bottom row. It is an outlined 56 dp pill (label.actionLarge at 700, onSurface, 1 dp `outline`) at the start, with *Show N workouts* filling the rest, 8 dp apart.
  - *Reset* shows only while a filter is applied; otherwise *Show N workouts* spans the row.
  - `ValueBox` (around line 490): 1 dp `outline` border, 12 dp corners, no fill (now surfaceContainerHigh).
  - DesignReviewCapture.kt:452 waits for *Reset*, and still finds it by its text.
  - (done: *Reset* is an `OutlinedButton` with `outlinedButtonBorder()`, 24 dp at the sides, 56 dp, 16 sp at 700, and *Show N workouts* takes the rest of the row. The header is the title alone. The value box has a 1 dp outline that turns into the 2 dp error edge for an unreadable value.)
- [X] T275 Make *Match any* / *Match all* a connected button group (tokens.md Spacing, Button group):
  - Replace `MatchToggle` (ui/calendar/FilterSheet.kt:295) with Material 3's `ButtonGroup` and two `ToggleButton`s using `ButtonGroupDefaults.connectedLeadingButtonShapes()` and `connectedTrailingButtonShapes()`. These are stable in material3 1.5.0, which BOM 2026.11.01 brings.
  - The chosen button is secondaryContainer with a ✓ before its label; the other is outlined; both 48 dp. TalkBack keeps radio semantics.
  - Graph's periods use the same component (T154, T155).
  - (done:
    - A `Row` spaced by `ButtonGroupDefaults.ConnectedSpaceBetween` (2 dp) holding the two `ToggleButton`s, as Google's single-select connected sample does. `ButtonGroup` itself is the standard group, with an overflow menu, which this doesn't need.
    - The chosen button is secondaryContainer, fully rounded (M3's checked shape), with an 18 dp ✓ 6 dp before its label at 700. The other is transparent with `outlinedButtonBorder()` and its label at 600. Both are 48 dp.
    - Each button has `Role.RadioButton` in a `selectableGroup()` Row, and tapping the chosen one changes nothing.)
- [X] T276 [P] Switch to the 64 dp navigation bar (Detail §4.1, tokens.md):
  - In ui/AppNavHost.kt `IronNavigationBar`, replace `NavigationBar` and `NavigationBarItem` with `ShortNavigationBar` and `ShortNavigationBarItem` (material3 1.5.0).
  - Keep surfaceContainerLow, the 1 dp outlineVariant top edge, the Volt indicator with an onVolt icon, and the 700 / 500 labels.
  - Check the bottom padding above it (Home's FAB, Calendar's strip), and LargeTextTest at 200 %.
  - (done:
    - `ShortNavigationBar` takes no `fillMaxWidth()`: its Surface passes the minimum width on, and the equal-weight layout then measures every item at the full width, which leaves only *Today* on screen. The bar fills the width by itself.
    - `IronSpacing.navigationBar` is 64 dp (it wasn't used).
    - The ci_29 captures show Home's FAB and Calendar's strip sitting above the bar, which is 64 dp. LargeTextTest passes.)
- [X] T277 [P] Draw progress bars in the current style (tokens.md `progress.*`):
  - In ui/components/Dialogs.kt `ProgressDialog` (line 339), remove `gapSize = 0.dp` and `drawStopIndicator = {}`, so Compose draws its 4 dp gap and stop dot. Keep the 6 dp height and the tokens.
  - Give ui/settings/RecalculateRecordsScreen.kt:134 and 136 the same colours, height and gap as the dialog's bar.
  - (done: both of Calculate personal records' bars are 6 dp with round ends and the progress.* colours. The one shown before the count is known is indeterminate, so Compose draws no stop dot on it.)
- [X] T278 After the round 6 comps are drawn, check the app against them:
  - Add the new states to DesignReviewCapture.kt: the timer pill near the start, halfway and near the end, the Calendar ⋮ in both views, the filter sheet without a filter, and the routine with no days.
  - First fix `loggingDistanceAndTime`: on ci_29 it times out in `openFromHome(TREADMILL_NAME)` waiting for *Save*. It fails the same way at commit 8d4eb8c, before Phase 15d.
  - Re-capture every board in both themes and compare each with its new board. Add any difference as a task here.
  - Then do T227.
  - (done:
    - `loggingDistanceAndTime`: the treadmill is the day's last card, and scrolled into view it sits under Home's FAB, so the tap at the card's centre opened *Add exercise*. `openFromHome` now taps the exercise's name.
    - New captures: `restTimerPill` (a 30 s rest caught at 0:29, 0:14 and 0:02, the same share gone as the board's 2:55, 1:24 and 0:12 of 3:00) and Calendar's ⋮ in both views. The filter sheet without a filter and the routine with no days were already captured.
    - All 16 capture tests pass on ci_29. 22 boards compared; Color roles is a reference board, and Graph is a later release. T279–T285 are the differences.
    - Not app differences: the comp's filter sheet with no filter shows Weight and Reps under *Any exercise*, but criteria need a chosen exercise (Detail §7), so the app is right. Differences that come from the capture data (workout times, seeded categories, sort order) or from 360 dp against the comps' 390 dp aren't listed. At 200 % text, large numerals grow less than small text: that is Compose's nonlinear font scaling, which the app doesn't cap.)
- [X] T279 After the comp: mark Calendar ⋮'s options with a plain ✓, not a checkbox (Calendar states 2, CalendarScreen.dc.html). In ui/calendar/CalendarScreen.kt:336, replace the `Checkbox` with a 20 dp ic_check in onSurface in a 24 dp slot at the item's end while the option is on, and an empty slot while it is off. TalkBack keeps reading each item as a checkbox and its state. (done: a 24 dp slot holds a 20 dp on-surface ic_check when the option is on and is empty when it's off; the row keeps its checkbox role and on/off state for TalkBack. Recaptured in both views and themes.)
- [X] T280 Let the training screen's tab row grow at large text (Logging at 200 % text). In ui/training/TrainingScreen.kt:183, `height(IronTheme.spacing.tabRow)` fixes the row at 48 dp; at 200 % the tabs are taller, so the indicator and divider land below the row and the content paints over them. Use `heightIn(min = …)`, then check LargeTextTest and the 200 % captures. (done: `heightIn(min = …tabRow)`; at 200 % the row grows and the indicator and divider show again.)
- [X] T281 After the comp: put the trophy right after the values on the logging set rows (Track and History), 10 dp after the reps in the same wrapping line, as PLANNED is (Logging boards, History boards). In ui/components/SetRowCells.kt:50 `LoggingCells`, move `Trophy` into the `FlowRow`; it now sits at the row's end, beside the comment button. Home's grid keeps its end column. (done: the trophy moved into the values' FlowRow after PLANNED, so it follows the reps and wraps with them; Track and History.)
- [X] T282 After the comp: give Selection's no-results tile the zoom_out glyph, a magnifier with a minus (Selection board, SelectScreen.dc.html), in place of ic_search in ui/exercises/ExerciseListScreen.kt:406. Add ic_zoom_out.xml as docs/licenses/MaterialSymbols.md describes, and a tokens.md Icons row. (done: res/drawable/ic_zoom_out.xml, Material Symbols Rounded weight 500; listed in docs/design/tokens.md.)
- [X] T283 After the comp: give the routine day menu's *Add from workout* the content_copy glyph (Routines states 1, RoutinesScreen.dc.html), in place of ic_history in ui/routines/RoutineEditMode.kt:393. Add the tokens.md Icons use. (done: ic_content_copy, already used for Copy; tokens.md's content_copy row names both uses.)
- [X] T284 Wrap long file names at their separators (Restore / import boards). At 360 dp the replace confirmation breaks "IronIndex_Backup_2026_12_01.ironinde / x.", and at 200 % the choice dialog breaks "IronIndex_Backup_20 / 26_12_01.ironindex"; the comp breaks after an underscore. In ui/backup/RestoreFlow.kt, show the name with a zero-width space after each `_` and `.`, so a line breaks there before it splits a word. Keep the name TalkBack reads unchanged. (done: both dialogs draw the name with a zero-width space after each `_` and `.`; their text for TalkBack and tests is the plain name, through `clearAndSetSemantics` and ConfirmDialog's new `spokenMessage`. The confirmation now breaks "…_12_01. / ironindex.")
- [X] T285 Keep a title's middle dot with the word before it. At 360 dp the routine "Meet Prep · Block 2" wraps as "Meet Prep / · Block 2" in view mode (T273 fixed only Edit sets' own string). In ui/components/WrappingTopAppBar.kt, replace the space before each " · " with a no-break space, so a wrapped title never starts a line with the dot. (done: a no-break space before each " · " in the drawn title; the title TalkBack reads is unchanged. View mode wraps "Meet Prep · / Block 2".)

## Phase 15e: Phone Testing (2026-12-19)

**Purpose**: Fix what the owner found using the app on their phone. The owner chose each design (2026-12-19): no comp
change is needed. Record each decision in spec.md under a Session 2026-12-19 clarification.

- [X] T286 Drop the "Tap the title to return to Today" hint from Home's title (owner: unneeded, and the tap is easy to find), and show a date as the weekday over the date. On a day that isn't Today, Yesterday or Tomorrow the title is now the full date ("Wednesday, September 30") in DayTitleStyle (20 sp, 700), which often wraps to two lines (about 136 dp between the arrows at 360 dp), with "Tap the title to return to Today" under it. Show the weekday ("Wednesday") as the title and the date without it ("September 30"; "September 30, 2025" when not the current year) as the second line, as Today, Yesterday and Tomorrow already put their word over the date. In ui/format/Formats.kt (`dayTitle`, the `DateTitle.Date` case) and ui/format/Dates.kt (a `MMMM d` skeleton beside `longDate`). Delete the `home_title_hint` string. TalkBack still reads the full date (`DayTitleText.spoken`), and tapping the title still returns to today (`home_date_description`). Update the Home date bar line in docs/liftmatrix-spec.md §4.1 and the date list in docs/design/tokens.md (Conventions, Dates), and add the new format to DatesTest. (done: Dates.kt has `formatWeekday` and `formatMonthDay`, and `dayTitle` shows "Wednesday" over "December 16". `DayTitleText.inSentence` keeps the full date where the day sits in a sentence, so Log all's "Adds planned sets to Wednesday, December 16" is unchanged. `home_title_hint` is deleted. DatesTest covers the new formats, and the docs and spec.md's Session 2026-12-19 are updated. Checked on ci_29.)
- [X] T287 Select a number box's whole value when a tap puts the cursor in it, so typing replaces it. Weights often jump (45 → 135 → 225), and today each change means deleting every digit first. Every number box does it: weight, reps and distance (ui/components/NumberStepper.kt, its `BasicTextField`) and the time parts (ui/components/SetFields.kt, `TimeField`), on the training screen's Track tab and in Edit sets. A second tap while the box has the cursor places the cursor at the tap, as now, for a small edit. The tap that gives the box focus also places the cursor, so select all after that tap has been handled, not in the focus callback alone; check on a phone. − and + are unchanged. Add an instrumented test: tap the weight box holding 45, type 135, and the box reads 135. (done: ui/components/SelectAllOnFocus.kt selects the value when the box gains focus. If the focusing tap then moves the cursor within 500 ms and the text hasn't changed, it selects the value again; typing ends that window. NumberStepper's field and every TimePart use it. LogWorkoutTest `tappingANumberBoxSelectsItsValue` taps 45, types 135 and reads 135, then checks that a later tap leaves a cursor, not a selection. That check needs the test clock moved past the double-tap timeout, because two quick taps select the word. Full suite on ci_29: 112 tests, 0 failures. Not yet tried on a real phone.)

## Phase 15f: Calendar Simplification (2026-12-19)

**Purpose**: Make the Calendar screen simpler. Remove the workout strip, and the ⋮ menu with its five display settings,
and fix the behaviour those settings controlled. The owner decided each change (2026-12-19). The canvas and the PNGs in
docs/design/LiftMatrix-png already show the result:

- Calendar month (dark): day 19 is selected and its panel shows.
- Calendar states: the light month selects day 18, which has no workout, so there is no panel.
- The rings frame and both ⋮ menu frames are gone, and Calendar states 2 holds only the filter sheet with no filter.

The owner added the panel's two buttons, *Details* and *Go to date* (T290), on 2026-12-19. They are in
CalendarScreen.dc.html and the re-exported Calendar month (dark) PNG.

This undoes T279 and the strip and menu parts of earlier tasks. Record the decisions in spec.md under the Session
2026-12-19 clarification.

- [X] T288 Remove the workout strip, the floating "‹ N workouts ›" pill below the month grid. Nothing replaces it.
  - ui/calendar/CalendarScreen.kt: delete `NavigationPill`, `STRIP_HEIGHT`, `WorkoutsDialog` with its `workoutsOpen` state, and `MonthContent`'s `onStep` and `onOpenWorkouts`. The grid takes the space the strip held.
  - ui/calendar/CalendarViewModel.kt: delete `selectPrevious`, `selectNext`, `CalendarData.workoutCount` and `eventDates`, and the `queries.workoutCount(categoryOnly)` call in `load`. Keep `workoutCount(filter)`, which the filter sheet's *Show N workouts* uses.
  - Delete the strings `calendar_previous_workout`, `calendar_next_workout`, `calendar_no_more` and `calendar_workouts_title`, and the plurals `calendar_workouts`. Only the strip uses them.
  - (done: the pill, the *Workouts* dialog, `selectPrevious` / `selectNext`, `CalendarData.workoutCount` and its query call, and the five strings are gone. `eventDates` stays, because the list view lists those dates.)
- [X] T289 Remove Calendar's ⋮ menu in both views, and its five settings: Workout panel, Category dots, Navigation bar, Category names and Show sets. Nothing in Settings replaces them. The app bar becomes the title *Calendar*, then *Go to today*, the Month / List toggle and *Filter*, last at the right.
  - CalendarScreen.kt: delete `CalendarOverflow`, `ViewOption`, `CHECK_SLOT` and `CHECK_ICON`.
  - CalendarViewModel.kt: delete the six setters and the matching `CalendarSettings` fields, keeping the week start. Drop `@Suppress("TooManyFunctions")` if detekt allows it.
  - Category dots always show under workout days. Remove the `categoryDots` switch from `MonthGridStyle` (MonthGrid.kt), `DayCell` (DayCell.kt) and `PickSettings` (CalendarModes.kt). `PickSettings` then observes only `FIRST_DAY_OF_WEEK`.
  - Remove the 1.5 dp ring around workout days (`ring` in DayCell.kt) and `calWorkoutRing` from ui/theme/IronTokens.kt, in both themes.
  - The list view always shows each exercise's sets and category dot, and never its category name. Remove `CalendarListView`'s three settings checks.
  - Delete the strings `calendar_more`, `calendar_workout_panel`, `calendar_category_dots`, `calendar_navigation_bar`, `calendar_category_names` and `calendar_show_sets`. Delete the drawables ic_bottom_panel_open, ic_more_horiz, ic_arrow_range, ic_label and ic_format_list_bulleted. Only the menu uses them.
  - Preferences: remove these keys from shared/.../prefs/PrefKeys.kt and from `PrefKeys.all`:
    - `CALENDAR_DETAIL_VISIBLE`
    - `CALENDAR_CATEGORY_DOTS_VISIBLE`
    - `CALENDAR_NAVIGATION_BAR_VISIBLE`
    - `CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE`
    - `CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE`
    - `CALENDAR_HISTORY_SETS_VISIBLE`

    Keep `CALENDAR_CATEGORY_FILTER_MATCH_ALL`.
  - Old backups still restore. `SettingsSnapshot` reads only keys in `PrefKeys.all`, so it skips the six. Add a test that restores a snapshot holding them. Nothing ever reads the values left in DataStore on an installed phone, so no migration is needed.
  - FitNotes import:
    - Drop the six from `SAME_NAME_FLAGS` in shared/.../backup/FitNotesSettings.kt.
    - In contracts/fitnotes-import.md, move them from the same-name row to *Not mapped* (IronIndex has no such setting).
    - FitNotesConverterTest (lines 377–382 and 463–465) checks that they are ignored.
    - FitNotesFixture keeps its columns and values, because real FitNotes files have them.
  - Drop the three lines in FreshInstall.kt (63–65) that set these keys.
  - (done: the ⋮ menu, its option rows and the six keys are gone. `CalendarSettings` and `PickSettings` became a `firstDayOfWeek` flow, and `MonthGridStyle`'s `categoryDots` became the day cell's TalkBack action label. The ring, `calWorkoutRing`, the six strings, `list_category_suffix` and the five drawables are deleted. FitNotes now lists the six switches under *Not mapped*. SettingsSnapshotTest `theRemovedCalendarSwitchesInAnOlderBackupAreIgnored` restores a backup holding them.)
- [X] T290 Show the workout panel by a fixed rule, give it a *Details* button, and make a day tap only select the day.
  - In month view, the panel shows whenever the selected day has a workout, meaning counted sets (Detail §7). It is hidden when the day has none. A date with only a comment or a workout time gets no panel.
  - With a filter applied, the panel shows only when the selected day passes the filter.
  - The panel never shows in the list view, in a picking calendar (copy, move or select), or on the new user's *No workouts yet* screen.
  - It keeps the long date and each exercise with its category dot and *N sets*. It stays below the grid in portrait and beside it in landscape. In portrait it is pinned to the bottom, just above the navigation bar, and the months scroll above it, as now (Calendar month (dark), redrawn 2026-12-19).
  - Its last line becomes two buttons side by side, replacing the full-width *Go to selected date* (owner, 2026-12-19):
    - *Details* opens workout detail for the selected date in Go to mode (`actions.onOpenDay(viewModel.selected)`), as the list view's day cards do. Add a `calendar_workout_details` string.
    - *Go to date* opens Home on that date, as *Go to selected date* did. Change `calendar_go_to_selected`'s text to "Go to date".
    - Both stay outlined, as the button is now: ActionStyle (15 sp, 700) labels, 12 dp side padding. They are equal in width, 8 dp apart, and each at least 48 dp tall. *Details* comes first and *Go to date* at the end.
    - TalkBack reads each button with its date, as the canvas labels them: "Details, workout on Thursday, November 19" and "Go to Thursday, November 19". Put the long date into both spoken strings, with the year when it isn't the current year, as the panel's title does.
    - At large text, if either label won't fit on one line, stack the buttons full width, with *Details* on top.
  - Limit the panel's height so the grid keeps room, because the panel now shows on every workout day. In portrait the panel takes at most 40 % of the height below the weekday header. Beyond that, its exercise list scrolls inside the panel, and the date and the buttons stay in place. In landscape, the list scrolls when the panel would be taller than the screen.
  - Base the rule on the calendar data. Add `hasSets` to `CalendarDay` (shared/.../history/CalendarQueries.kt), and show the panel when `data.days[selected]?.hasSets == true`. `data.days` already holds only the dates that pass the filter.
  - While browsing, `onDayClick` in CalendarScreen.kt only selects the date (`viewModel.select(date)`). It no longer opens workout detail, which opens from the panel's *Details* and from the list view's day cards. The picking modes keep their taps.
  - While browsing, the day cell's TalkBack action reads *Select*, from a new `calendar_select_day` string. In the picking modes it stays *Open*, because a tap there still opens something.
  - The grid gets shorter when the panel appears in portrait. If the selected day's week would end up under the panel, scroll the grid so that week stays in view.
  - Update `WorkoutPanel`'s KDoc, which names `calendar_detail_visible`.
  - (done: `CalendarDay.hasSets` is derived from `categoryIds`, because every exercise has a category. `PanelButtons` puts the buttons side by side, or stacks them when a label is wider than half. `PanelColumn` measures the date and buttons first and gives the exercise list what's left of the limit (at least 48 dp). Without that, at 200 % the date overlapped *Details* (LargeTextTest). The selected cell scrolls clear of the panel through `MonthGridStyle.revealRequest` and a BringIntoViewRequester, acting only on a change. On ci_29 the list already keeps a tapped day in view when it gets shorter, so the request covers selections made without tapping the day.)
- [X] T291 Update the tests and captures for T288–T290.
  - In HistoryTest, `theWorkoutTimeCardOpensTheWorkoutTimeDialog` opens workout detail from the panel's *Details*, because a day tap no longer opens it.
  - Add instrumented tests to HistoryTest:
    - Selecting a workout day shows the panel with its exercises.
    - The panel's *Details* opens workout detail on that date, and *Go to date* opens Home on it.
    - Both buttons are at least 48 dp tall.
    - With more exercises than fit, the panel stops at its height limit and its exercise list scrolls.
    - Selecting an empty day, or a date with only a comment, shows no panel.
    - With a filter applied, selecting a day that fails it shows no panel.
    - The list view shows no panel.
    - The app bar has no `calendar_more` button.
  - In DesignReviewCapture.kt `calendar()`:
    - Delete the `month-menu`, `list-menu` and `rings` captures, and the `captureCalendarMenu` and `calendarOption` helpers.
    - Capture the month as the canvas draws it: dark with a workout day selected, so the panel shows, and light with an empty day selected, so there is none.
    - Capture workout detail by opening it from the panel's *Details*.
    - Update the test's KDoc.
  - LargeTextTest `calendar()` selects a workout day, so the panel's buttons are checked at 200 % text.
  - Run the unit tests, the full instrumented suite on ci_29, lint and detekt. Then recapture the calendar boards and compare them with Calendar month (dark), Calendar states and Calendar states 2.
  - (done: HistoryTest gained `thePanelShowsOnlyForAWorkoutDay`, `aDayTheFilterHidesHasNoPanel`, `aLongWorkoutScrollsInsideThePanel` and `theSelectedWeekIsScrolledClearOfThePanel`. Its two filter tests now tap the picker's row inside the dialog, since the panel may show the same exercise behind it. The "no `calendar_more`" check is the string's deletion: nothing can refer to it. The captures `calendar-*-month` (empty day selected) and `calendar-*-panel` match the boards, and the list view shows dots and sets with no category names. Full suite on ci_29: 116 tests, 0 failures. Shared JVM tests, lint (the 4 known warnings) and detekt are clean. Landscape wasn't checked.)
- [X] T292 [P] Update the docs for T288–T290.
  - In docs/liftmatrix-spec.md:
    - The clarifications at lines 76, 83 and 84.
    - §7's month and list view line (573–575): no optional navigation bar or workout panel, and no list view toggles.
    - Delete "Previous / next move through the dates the calendar shows" (584).
    - The picking calendar's "or navigation bar" (590).
    - *Day tap* (648–650) and *Action bar* (651–654, which loses the overflow).
    - *Workout Panel* (655–657): the fixed rule, the *Details* and *Go to date* buttons, and the height limit.
    - Delete *Navigation bar* (658–663). First move its count rule into *Filter sheet*: *Show N workouts* counts every date that has sets and passes the whole filter; dates with only a comment, a time or a measurement don't count.
    - *Month grid* (674–679): dots always, and no outline circle.
    - §14's Calendar defaults (1092–1094): only `calendar_category_filter_match_all` is left.
    - §16 Terminology (1146): drop "not the calendar's date navigation bar in section 7".
  - In specs/001-liftmatrix-v1/spec.md, update the clarifications at lines 75–76, 86 (now *Details* and *Go to date* at the bottom of the panel) and 88, and add the 2026-12-19 decisions.
  - In docs/design/tokens.md:
    - Delete the cal.workoutRing row (line 96) and the Workout strip Spacing row (264).
    - Delete "the workout strip's count (700)" from label.compact's uses (199).
    - Delete the Icons rows bottom_panel_open, more_horiz, arrow_range, label and format_list_bulleted (472–476).
    - In Conventions › Paging buttons (321), "workout detail's and the Calendar strip's are bare" becomes "workout detail's are bare".
  - (done: docs/liftmatrix-spec.md has a Session 2026-12-19 for the Calendar, and §7, §14 and §16 are updated; the count rule moved into *Filter sheet*. spec.md and tokens.md are updated as listed.)

## Phase 15g: About Screen (2026-12-19)

**Purpose**: Show what the app is and which version is installed. Testers now sideload release builds (signed with the
tester key, see androidApp/build.gradle.kts), and a bug report needs the version. Detail §12 already lists About under
Settings › Other; no Other section is built yet. There is no comp: build it from the existing Settings patterns, and if
the owner wants a comp, the design agent draws it before this task starts.

- [X] T293 Add an About screen, opened from a new *Other* section at the end of Settings (after *Data*) holding one row, *About*, in the same row style as *Data*'s rows (ui/settings/SettingsRows.kt). The screen is a sub-screen with a back arrow and the title *About*, like Delete workout history, and shows, top to bottom:
  - The app name, from `app_name`, so the rename in T189 carries through (the debug build shows "IronIndex Debug").
  - The version as "Version 0.1.0 (1)": `versionName` with `versionCode` in brackets, read from `PackageManager.getPackageInfo` (don't turn on BuildConfig for this). The debug build shows "0.1.0-debug". Tapping the version copies "IronIndex 0.1.0 (1)" to the clipboard for a bug report; on API 33+ the system shows its own copy confirmation, below that show a snackbar "Version copied". Its TalkBack action label is "Copy version".
  - One sentence on what the app is: "A simple workout log for lifting and cardio and stays out of your way, kept on your phone."
  - The licence: "Free software under the GNU General Public License, version 3" (LICENSE at the repo root).
  - No links yet: the privacy policy (T188), help, feedback and change log rows join Settings › Other when their pages exist. Third-party licence notices are out of scope unless the owner asks for them.
  - Strings in strings.xml; text in the screen's existing styles (title, body, label), 48 dp targets, and it fits at 200% text (add the screen to LargeTextTest).
  - Add an instrumented test (SettingsTest or a new AboutTest): Settings › About shows the app name and a version matching `PackageInfo.versionName` and `longVersionCode`, and tapping the version puts that text on the clipboard.
  - Docs: in docs/liftmatrix-spec.md §12, say what About shows and that Other holds only About for now; add the decision to spec.md's Session 2026-12-19.
  - (done: ui/settings/AboutScreen.kt, opened from Settings › Other (route `settings/about`). Its row has the ic_info icon and shows "Version 0.1.0 (1)" as its summary. The screen is one card: the name as a heading (titleLarge), the version (a 48 dp row that copies on tap), a divider, the description (bodyLarge) and the licence (bodySmall). The version comes from ui/settings/AppVersion.kt (`PackageManager`, no BuildConfig). Below API 33 the copy is confirmed by a toast, not a snackbar: the app has no snackbars, and every other confirmation is a toast. AboutTest checks the row, the screen, the click label and the clipboard; LargeTextTest `about` passes at 200 %. Full suite on ci_29: 118 tests, 0 failures. Detail §14.1 (the task said §12) and Session 2026-12-19, and spec.md, are updated.)

## Phase 15h: Keyboard Covers Text Fields (2026-12-20)

**Purpose**: Fix a bug the owner found on their phone: on *New exercise*, tapping *Notes* opens the keyboard over the
field, so what they type is hidden. Reproduced on ci_37 (2026-12-20). The same cause hides fields, results and *Save*
on other full screens. No comp change is needed.

- [X] T294 Keep the focused text field, and the screen's own actions, scrollable above the keyboard on every full screen with a text field.
  - **Why it happens**: MainActivity calls `enableEdgeToEdge()`, and targetSdk 37 makes edge-to-edge mandatory on Android 15 and later anyway. An edge-to-edge window no longer shrinks for the keyboard: the manifest's `adjustResize` only reports it as an inset (`WindowInsets.ime`), which each screen has to apply itself. None of the full screens do. AppNavHost's Scaffold has zero `contentWindowInsets`, and each screen's own Scaffold uses the default, which covers the system bars but not the keyboard. Compose does scroll a focused field into view, but only within its scroll container, and that container still reaches down under the keyboard. So the field counts as visible and nothing moves. On *New exercise* the screen scrolled 23 dp to show *Notes* in full, but behind the keyboard. Only the two full-screen exercise pickers (Delete workout history's and the Calendar filter's) pad their lists with `imePadding()`, which is why their results stay reachable.
  - **Where** (reproduced on ci_37 unless marked):
    - *New exercise* / *Update exercise* (ui/exercises/ExerciseEditScreen.kt): *Notes*, *Save* and *Save and new* are behind the keyboard. This is the bug report.
    - The exercise picker's search (ui/exercises/ExerciseListScreen.kt): "run" finds 6 matches, 2 show, and the other 4 can't be scrolled above the keyboard. Tapping where the third one is drawn types a letter instead. This breaks the rule in Detail §7.1 that the keyboard never hides the results.
    - The training screen's Track tab (ui/training/TrackTab.kt in TrainingScreen.kt): a cardio exercise's time boxes are half hidden, and *Save* is behind the keyboard for every exercise type, so saving a typed set means closing the keyboard first.
    - Routine *Edit sets* (ui/routines/EditSetsScreen.kt), not reproduced: the set fields and *Add set* sit below the planned sets, so after a few planned sets they are under the keyboard.
    - Routine edit mode's name and notes (ui/routines/RoutineEditMode.kt): at the top of the list, so not hidden in practice. Apply the same fix so the screen behaves like the others.
    - Not affected: every dialog (workout and set comments, exercise notes, category, routine name, rest timer), because Android moves a dialog window above the keyboard (checked with *Workout comment* on ci_37). Also not affected: the two full-screen pickers that already pad.
  - **Fix**:
    - On each screen above, pad the scrolling container for the keyboard after the Scaffold's own padding: `Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()`. Consuming first keeps the navigation bar or the workout bar from being counted twice.
    - The container then ends at the keyboard's top, and Compose's own bring-into-view lifts the focused field above it, including a multi-line *Notes* field's cursor line as it grows. The screen's actions (*Save*, *Add set*) can then be scrolled to while the keyboard is open.
    - Put it in one small helper in ui/components (for example `Modifier.keyboardPadding(innerPadding)`), with a KDoc saying why, so new screens get it right.
    - Bottom bars stay behind the keyboard: the training screen's workout bar must not ride up over the Track tab, where it would take 56 dp of a small screen.
    - Don't change `windowSoftInputMode`, and don't turn edge-to-edge off.
  - **Test**: add an instrumented KeyboardTest, run on both ci emulators (they have a soft keyboard, `hw.keyboard=no`). After each tap, wait until the keyboard shows (`WindowInsetsCompat.isVisible(ime())` on the activity's root view). If it never shows, fail and say so; don't skip. Then check, against the keyboard's top (the root's height minus the `ime` bottom inset):
    - *New exercise*: tap *Notes*. Its bottom edge is at or above the keyboard's top, and *Save* can be scrolled to above it.
    - The picker: search for something with more matches than fit. The last match can be scrolled to above the keyboard.
    - The Track tab of a cardio exercise: tap *Seconds*. The time row is fully above the keyboard, and *Save* can be scrolled to above it.
  - Check on the owner's phone after ci_37.
  - **Docs**: in docs/liftmatrix-spec.md, add the general rule beside the picker's "the keyboard never hides the results" clarification (Session 2026-12-20): a focused text field and its screen's actions can always be scrolled above the keyboard, and bottom bars stay behind it. Record the decision in spec.md's Session 2026-12-20 too.
  - (done: ui/components/KeyboardPadding.kt has two helpers.
    - `keyboardPadding(innerPadding)` (padding, then `consumeWindowInsets`, then `imePadding`) is on the content of ExerciseEditScreen, ExerciseListScreen, TrainingScreen, EditSetsScreen and RoutineEditMode. On the training screen the tabs end at the keyboard and the workout bar stays behind it.
    - It wasn't enough alone: Compose brings only a text field's cursor line into view, so *Notes* showed just its first line and the time boxes' bottoms and units stayed hidden. `keepAboveKeyboard()` brings the whole field or card into view each time the keyboard moves while focus is inside. It's on New exercise's *Notes*, `LabelledField` (routine name and notes) and every `FieldCard` (the set form on the Track tab and Edit sets). The time card has a test tag (`TIME_FIELD_TAG`), since its label and units have no semantics.
    - KeyboardTest runs in MainActivity, so the window is edge to edge with `adjustResize`, and fails if no keyboard shows. It passes on ci_37 and ci_29; with both helpers turned off, all three of its tests fail on ci_37. In the picker test only placed rows count: rows scrolled off the top stay composed at stale positions.
    - Checked by hand on ci_37: *Notes* while typing, the search results, the Track tab's time card and *Save*, Edit sets with five planned sets (the Reps card and *Add set*), and routine notes.
    - Full suite on ci_29: 121 tests, 0 failures. Detail §4.1 has the rule, and both specs have Session 2026-12-20.
    - Found during T295: the full suite on ci_37 (soft keyboard) had 10 failures that ci_29 (no keyboard) hides. Tests that typed and then tapped *Save*, *Clear* or *Create "…"* without scrolling missed it, now that the screen ends at the keyboard's top (LogWorkoutTest's all-zero test passed only because its tap missed). They now scroll to the button first, as a person would. ScreenReaderJourneyTest's `reach()` scrolls a lazy list to a row it hasn't composed, as TalkBack does: with the keyboard open the Track tab composes only the set form. One was a real bug: the picker's no-match state didn't scroll, so its title and *Create "…"* were cut off above the keyboard. It scrolls now (ExerciseListScreen's `NoMatches`).
    - Checked on the owner's phone 2026-12-24: works.)

## Phase 15i: Simpler Rest Timer Dialog (2026-12-20)

**Purpose**: The owner simplified the rest timer dialog. The summary line goes, the −10 and +10 text becomes − and +
icons, and one Volt play/pause circle replaces the text buttons. The canvas (LogScreen, and the Tokens board's Dialog
buttons › Rest timer) and the logging PNG ("Dark · set rest timer") draw the dialog with no rest running. The dialog
during a rest has no comp: it follows the owner's decisions of 2026-12-20, recorded below.

- [X] T295 Rebuild the rest timer dialog (ui/training/RestTimerDialog.kt) as the comp draws it.
  - **Layout**: the title *Rest timer* (headlineSmall, unchanged), then − / seconds / +, then one centred 64 dp circle. There's no button row: Cancel, Start, Stop and Close all go. Tapping outside the dialog or Back closes it, as now. The notifications-off banner stays above the steppers. The dialog still closes by itself when a rest ends or is cancelled from the notification.
  - **Seconds**: only the number (`IronTheme.numerals.timerDialog`, 48 / width 62), with no "seconds · 3:00" or "seconds left · 2:53" line under it.
    - It can no longer be typed (owner decision): the text field, `SecondsInput` and the "Enter 1–3600 seconds" error go, and only − and + change the number, so it can't leave 1–3600.
    - It still opens on the exercise's default rest time, else the global one. An exercise's default is still typed in the exercise notes dialog, so the dialog can open on 75 and step to 65 or 85.
    - TalkBack reads it as "180 seconds" (a plural). While no rest runs it's a polite live region, so each step is announced. It must not be one during a rest, or TalkBack would speak every second.
  - **Steppers**: − and + become the `remove` and `add` icons (ic_remove and ic_add, 26 dp) in place of the "−10" and "+10" text. They keep the same 64 × 56 dp surfaceVariant blocks. TalkBack still reads "10 seconds less" and "10 seconds more".
    - `RestTimer.step` is unchanged: 10 s steps, kept within 1–3600. With typing gone, − is disabled at 1 and + at 3600, so a tap that would do nothing looks it.
    - During a rest both stay disabled, as now (owner decision: they don't adjust a running rest).
    - At large font sizes they still restack below the number (FR-097).
  - **Play / pause**: a 64 dp circle in Volt (primary), with a 30 dp icon in onPrimary, the colours the Save button uses.
    - With no rest running, the icon is play_arrow (FILL 1). TalkBack reads "Start rest timer, 180 seconds", as a button.
      - Tapping it does what *Start* does now: it starts the rest from the seconds shown and closes the dialog (owner decision). The pill then shows the countdown.
      - As now, the start saves the global default when the exercise has none, and on Android 13+ asks for notification permission.
    - While a rest runs (the dialog opened from the pill), the icon is pause (FILL 1). TalkBack reads "Pause rest timer, 53 seconds left".
      - Tapping it does what *Stop* does now: it stops the rest silently and keeps the seconds left in the dialog. The icon turns back to play and − / + come back on; play carries on from those seconds.
      - This stays the light pause (owner decision). Closing the dialog while paused drops those seconds, so the pill and notification go and the next open shows the default.
  - **Cleanup**:
    - Add ic_play_arrow and ic_pause (Material Symbols Rounded, FILL 1), drawn like the other drawables.
    - Remove what nothing uses any more: rest_timer_start, rest_timer_stop, rest_timer_minus_ten, rest_timer_plus_ten, rest_timer_seconds_summary, rest_timer_seconds_left_summary, rest_timer_out_of_range and rest_timer_seconds_label (replaced by the new plural), and `TimerStepStyle` (label.timerStep).
  - **Tests**:
    - Update the tests that type into the dialog. TimersTest (`startRestFromDialog`, and the global-default scenario), OfflineTest and DesignReviewCapture find the field by `rest_timer_seconds_label`, type a duration and tap *Start*.
      - Reach durations with − and +, or set `rest_timer_seconds` before the dialog opens. The global-default scenario steps 180 to 170 instead of typing 75. The finish scenario needs a 3 s rest, so it sets the preference to 3 first.
      - Tap the play button by its full label inside the dialog: the app bar's timer button is also labelled "Start rest timer".
    - Add a TimersTest scenario for the pause:
      - Open the dialog during a rest. The circle reads "Pause rest timer, N seconds left", and − and + are disabled.
      - Pause. The rest stops with no sound, the number keeps those seconds, the circle reads "Start rest timer, N seconds", and − and + are enabled.
      - Play. The rest carries on from N, and the dialog closes.
    - Also cover the steppers: stepping down to 1 disables −, and the number can't be focused or typed into.
    - Add the dialog to LargeTextTest at 200 % (nothing covers it now) and run assertAccessible on it.
    - Compare DesignReviewCapture's `log-*-rest-timer-dialog` screenshots with the comp.
  - **Docs**:
    - docs/liftmatrix-spec.md §4.5: replace "the dialog shows the seconds left with Stop and Close, and Stop leaves those seconds in the dialog for Start". The new text says the dialog has − / seconds / + and a play/pause button, the number is stepped only, and pause works as Stop did.
    - In the same file, rewrite the clarification "What does the rest timer dialog show while a rest runs?". Then add the four decisions to Session 2026-12-20: Play closes the dialog, the light pause, steppers only, and − / + disabled during a rest.
    - spec.md: update "How is a rest paused?" (*Stop* becomes the pause button) and record the same decisions in Session 2026-12-20.
    - docs/design/tokens.md, to match the canvas's Tokens board:
      - Drop label.timerStep.
      - Add "the rest timer's + (10 seconds more)" to `add` and "the rest timer's − (10 seconds less)" to `remove`.
      - Add icon rows for play_arrow (FILL 1, Start in the rest timer dialog) and pause (FILL 1, Pause in the rest timer dialog). pause isn't on the canvas yet, because the dialog during a rest has no comp.
      - Under Dialog buttons, add the rest timer's exception: no text buttons, and no Cancel.
  - (done: RestTimerDialog is a `BasicAlertDialog` and `Surface`, like the four dialogs with their own frame, since it has no button row: the title, the banner, − / seconds / + and the circle, 24 dp padding and 20 dp apart, in a scrolling column so everything can be reached at 200 %.
    - The seconds are an Int, stepped by `RestTimer.step`. The number's semantics are cleared and set to the new plural `rest_timer_seconds`, a polite live region only while no rest runs. − is off at 1 and + at 3600, both during a rest. Pause keeps the seconds left (stop, then those seconds); play starts, asks for notification permission as before, and closes the dialog.
    - New drawables ic_play_arrow_filled and ic_pause_filled (Material Symbols Rounded, weight 500, FILL 1, from material-design-icons, tint removed), named with `_filled` as docs/licenses/MaterialSymbols.md has it. New plurals rest_timer_seconds, rest_timer_play ("Start rest timer, N seconds") and rest_timer_pause ("Pause rest timer, N seconds left"). The eight old strings, `SecondsInput` and `TimerStepStyle` are gone; Dialogs.kt's note names the rest timer as the dialog with no text buttons.
    - Tests: TimersTest sets `rest_timer_seconds` before opening the dialog and taps play by its full label in the dialog. The global-default scenario steps 180 to 170. New: `pauseKeepsTheSecondsLeftAndPlayCarriesOn` (waits for a tick, then checks the pause label, − / + off and no live region; pause keeps N with − / + on; play restarts from N and closes) and `theStepsStayWithinRangeAndTheNumberCantBeTyped` (15 → 5 → 1 with − off, + to 11; Back closes; 3595 → 3600 with + off; the number has no SetText or RequestFocus). OfflineTest and DesignReviewCapture tap play. LargeTextTest's `restTimerDialog` checks the dialog at 200 %, with the banner on ci_37, and that the title, −, + and play can be reached.
    - Full suite: ci_37 124 tests, 0 failures; ci_29 124 tests, 0 failures (16 skipped on each). Lint has only the 4 known warnings; detekt and the shared tests are clean. Fixing the ci_37 run turned up T294's test fallout; see T294's note.
    - DesignReviewCapture `log-*-rest-timer-dialog` on ci_29 matches the comp: 235 dp tall (comp 236), 64 × 56 steppers, 20 dp above the circle, 24 dp below. Material Symbols' − / + and play are a little lighter than the comp's drawn strokes. On ci_37 the capture stops after play: the capture doesn't grant notification permission, so the system prompt covers the app (Start did the same). Checked by hand on ci_29: pause shows during a rest with − / + greyed, and after pause 147 stays, play returns and the pill goes.
    - Docs: Detail §4.5 has the dialog paragraph, and its clarifications say play and pause. Session 2026-12-20 in both specs has the owner's change and four decisions. tokens.md: label.timerStep dropped, add / remove name the rest timer, play_arrow and pause rows, the Rest timer note under Dialog buttons and its row among the dialogs with their own frame.
    - Checked on the owner's phone 2026-12-24: good. The owner then asked for the time as M:SS, which T301 does.)

## Phase 15j: Comment Dialogs Open the Keyboard (2026-12-24)

**Purpose**: The owner asked that a comment dialog put the cursor in its text box and open the keyboard, so a comment
can be typed straight away. Today the field has to be tapped first: nothing has focus when the dialog opens. No comp
change is needed.

- [X] T296 Focus the comment text box and open the keyboard whenever a comment dialog shows the text box.
  - **Where**: change the two dialogs, so every place that opens them gets it.
    - SetCommentDialog (ui/training/SetCommentDialog.kt), opened from the Track tab, the History tab and workout detail.
    - WorkoutCommentDialog (ui/home/WorkoutCommentDialog.kt), opened from the day menu and workout detail.
  - **When**:
    - A new comment opens in edit mode. The text box has focus and the keyboard opens with the dialog.
    - An existing comment still opens read-only (Detail §4.4), with no text box and no keyboard. Tapping *Edit* focuses the text box with the cursor after the last character, and opens the keyboard.
  - **How**:
    - Put a `FocusRequester` on the OutlinedTextField and request focus when edit mode starts (`LaunchedEffect(editing)`). FilterSheet.kt's exercise picker already requests focus this way when it opens.
    - On its first frame a dialog's window may not have window focus yet, so the field takes focus but no keyboard shows. If that happens on ci_37, wait for `LocalWindowInfo.current.isWindowFocused` before requesting, or show the keyboard with `LocalSoftwareKeyboardController`.
    - The text is held as a String, and a field focused from code may put the cursor at the start. If it does, hold a `TextFieldValue` (or `TextFieldState`) and move the selection to the end when edit mode starts.
    - T294 found that Android moves a dialog above the keyboard, so *Cancel* and *Save* stay on screen.
  - **Test**: run on ci_37 (soft keyboard) and ci_29. Add these to KeyboardTest, which fails if no keyboard shows. Its check reads the activity's root view; with a dialog focused it may need the dialog's own window.
    - Track tab, a set with no comment: tap its comment icon. The text box has focus and the keyboard shows.
    - A set with a comment: the dialog opens read-only with no keyboard. Tap *Edit*. The text box has focus, the cursor is after the last character (`TextSelectionRange`), and the keyboard shows.
    - The day menu's *Workout comment* on a day with none: the text box has focus and the keyboard shows.
    - At 200 % (LargeTextTest), a new set comment's text box, *Cancel* and *Save* can be reached with the keyboard open.
    - Run the full suite on ci_37 too. Tests that open a comment dialog will now have the keyboard up.
  - Check on the owner's phone after ci_37.
  - **Docs**: in docs/liftmatrix-spec.md §4.4, the comment dialog paragraph: edit mode (a new comment, or after *Edit*) puts the cursor at the end of the text box and opens the keyboard. Record the owner's request in a Session 2026-12-24 in both specs.
  - (done: ui/components/KeyboardPadding.kt has two more helpers. `focusWhenShown()` requests focus for a text field when it enters composition. `cursorAtEnd(text)` is a `TextFieldValue` with the cursor after the last character.
    - Both dialogs hold their text as a `TextFieldValue` (saved with `TextFieldValue.Saver`) that starts at `cursorAtEnd`, and put `focusWhenShown()` on the text box. The box shows only in edit mode, so a new comment and *Edit* both focus it.
    - The plain request was enough: the keyboard opened with the dialog on ci_37 and ci_29 with no wait for window focus. Checked by hand on both with *Workout comment*; `dumpsys input_method` reports `mInputShown=true`. Before the change the box had no focus, and as a String it held its cursor at 0 even with "Paused at the chest" in it.
    - Tests: the keyboard wait moved from KeyboardTest to testing/SoftKeyboard.kt, so LargeTextTest can use it. Android moves a dialog's window above the keyboard, so the keyboard covers none of it and its `ime` inset is 0. `awaitShown` reads the window's `isVisible(ime)` from Android 11. Before that it asks the input method service (`mInputShown=true`), because on API 29 WindowInsetsCompat can only tell how much of a window the keyboard covers.
    - KeyboardTest has three new tests, which failed before the change (no focus) and pass after on both emulators:
      - `aNewSetCommentOpensWithTheKeyboard`: the box has focus, and the keyboard shows.
      - `editingASetCommentPutsTheCursorAtTheEnd`: read-only, with no box, and the keyboard stays closed. After *Edit*, the box has focus, the cursor is at 19 of 19, and the keyboard shows.
      - `aNewWorkoutCommentOpensWithTheKeyboard`: from the day menu, the box has focus and the keyboard shows.
    - LargeTextTest's `newSetCommentWithTheKeyboardOpen` checks set 2's new comment at 200 % with the keyboard up. Everything fits, and the title, box, *Cancel* and *Save* can be reached. The calendar test's KDoc, which T295 had left above the rest timer test, is back above it.
    - Full suite: ci_37 128 tests, 0 failures; ci_29 128 tests, 0 failures (16 skipped on each). KeyboardTest and the 200 % test were rerun on ci_37 after the API 29 change to SoftKeyboard. Lint has only the 4 known warnings; detekt and the shared tests are clean.
    - Docs: Detail §4.4 has the rule, and both specs have Session 2026-12-24.
    - Checked on the owner's phone 2026-12-24: works.)

---

## Phase 15k: Lift Matrix (2026-12-24)

**Purpose**: The owner settled T189 on 2026-12-24. The product is **Lift Matrix** and the application id is
`app.liftmatrix`. The owner chose to rename everything: the code, the name people see, the names of files the app
writes, and the project's own names. Do it in three tasks, one commit each, so the mechanical rename stays apart from
the changes people see.

Where the old name stays:

- **Records:** the design briefs (docs/design-brief*.md), done notes in this file and earlier Session entries in the specs keep "IronIndex". They describe what was true at the time.
- **Paths:** a path in them (`app/ironindex/…`, `001-ironindex-v1`, `ironindex-spec.md`, `IronIndex-png`) is updated wherever it appears, so links keep working.

- [X] T297 Rename the code from `app.ironindex` to `app.liftmatrix`, with no change in behaviour. Leave the application id, the strings, the names of stored files and the project paths: T298 and T299 change those.
  - **Where**:
    - Move each `kotlin/app/ironindex` folder to `kotlin/app/liftmatrix` with `git mv`, so history follows the files. That means androidApp (main, debug, test, androidTest), shared (commonMain, androidMain, commonTest, commonFixtures, jvmTest, androidHostTest), benchmark and tools/refdata. Move shared's `sqldelight/app/ironindex/db` to `sqldelight/app/liftmatrix/db`.
    - Change every `package` and `import` line.
    - Change the Gradle namespaces to `app.liftmatrix.android`, `app.liftmatrix.core` and `app.liftmatrix.benchmark`.
    - In shared/build.gradle.kts, SQLDelight's `packageName` becomes `app.liftmatrix.db`.
    - In tools/refdata, `mainClass` becomes `app.liftmatrix.refdata.MainKt`.
    - In settings.gradle.kts, `rootProject.name` becomes `liftmatrix`.
  - **Names** (also update their KDoc links and `@see`s):
    - SQLDelight database `IronIndexDb` → `LiftMatrixDb`
    - `IronIndexApplication` → `LiftMatrixApplication`, plus `android:name` in the manifest
    - `IronIndexTheme` → `LiftMatrixTheme`
    - tools/refdata `IronIndexBackupWriter` → `LiftMatrixBackupWriter`
    - `BackupKind.IRONINDEX` → `BackupKind.LIFT_MATRIX`, and BackupIdentifier's `ironIndex()` → `liftMatrix()`
    - Test helpers `ironIndexBackup()` and `ironIndexFile`
    - The Gradle property `ironindex.fixtureOut` → `liftmatrix.fixtureOut`
    - Test names that say "IronIndex", such as `anIronIndexBackupIsIdentifiedByItsBuiltinKeyColumn`
  - **Paths in docs**: replace the package in every spec, contract, guide and tasks.md entry, done ones included: `app/ironindex/…` paths and `app.ironindex.<subpackage>` names. Leave the application id where docs give it (`app.ironindex`, `app.ironindex.debug`, as in running-tests.md's adb commands and research R13): T298 changes it.
  - **Test**:
    - Run the checks and :shared:jvmTest.
    - Run the full instrumented suite on ci_37 and ci_29. Both should match the last run: 128 tests, 0 failures, 16 skipped.
    - Afterwards, `git grep -i "app\.ironindex\|app/ironindex\|IronIndexDb"` finds only the application id (`applicationId` and the docs that give it), which T298 changes.
  - **Docs**: research R13 says the Kotlin package didn't need to change. Note that it changed anyway, by the owner's choice.
  - (done:
    - **Moves:** `git mv` moved the 12 package folders (296 files, sqldelight included). It also renamed IronIndexApplication.kt and refdata's IronIndexBackupWriter.kt to their new class names.
    - **One script over every tracked text file:** about 2,640 replacements in 294 files.
      - Package paths and names, including the intent actions (`app.liftmatrix.action.*`).
      - The Gradle namespaces and SQLDelight's `LiftMatrixDb` in `app.liftmatrix.db`.
      - refdata's `mainClass`, `liftmatrix.fixtureOut` and `rootProject.name = "liftmatrix"`.
      - Code names containing the old name. Test names read "a Lift Matrix …", e.g. `aLiftMatrixBackupIsIdentifiedByItsBuiltinKeyColumn`.
      - `BackupKind.LIFT_MATRIX`. No stored value holds a `BackupKind` by name.
      - It left alone this phase's own text, the application id, prose and file names.
    - **By hand:** refdata's FitNotes export attaches the backup `AS liftmatrix`, and two test temp-file prefixes say `liftmatrix-`. Two shifted comment columns in plan.md and running-tests.md are realigned. R13 says the package changed by the owner's choice.
    - **Results:**
      - The checks ran after `./gradlew clean`, plus the benchmark and refdata compiles: lint has the same 4 known warnings, detekt is clean, and :shared:jvmTest has 474 tests, 0 failures.
      - Full suite: ci_37 and ci_29 each 128 tests, 0 failures, 16 skipped, as before, with every class under `app.liftmatrix`.
      - `./gradlew :tools:refdata:run` writes both reference files.
    - **Left for T298:** `git grep -i "app\.ironindex\|app/ironindex\|IronIndexDb"` finds only the application id and this phase's text. The `IronIndex` words in prose, strings, KDoc, capture names (`restore-…-ironindex`), the wake-lock tag `IronIndex:RestTimer` and the written file names wait for T298.)

- [X] T298 Put the name Lift Matrix and the application id `app.liftmatrix` in the app (T189).
  - **Application id**:
    - In androidApp/build.gradle.kts, `applicationId = "app.liftmatrix"`.
    - Debug builds become `app.liftmatrix.debug`, labelled "Lift Matrix Debug" in androidApp/src/debug/res/values/strings.xml.
    - `app_name` becomes "Lift Matrix". Remove the working-title comment above it.
  - **Strings**: every "IronIndex" in strings.xml becomes "Lift Matrix": `settings_restore_summary`, `restore_replace_text`, `restore_confirm_message`, `restore_working_message`, `restore_not_a_backup`, `restore_newer_version`, `restore_migration_failed` and `import_not_imported_note`.
    - Mind the article: "an IronIndex" becomes "a Lift Matrix". The comps say "Replace or add to your data from a Lift Matrix or FitNotes backup" and "This file isn't a Lift Matrix or FitNotes backup. Nothing was changed."
    - The canvas's screens page has the new wording (checked 2026-12-24). Its restore boards show `LiftMatrix_Backup_2026_12_01.liftmatrix`.
  - **Stored names**: change these only in this task, together with the application id.
    - The new id makes a new app with no data, so the new names cost nothing.
    - On the old id, a new database name would open an empty database and hide the log.
    - The names:
      - `DatabaseFactory.DATABASE_NAME` → `liftmatrix.db`
      - The DataStore files → `liftmatrix.preferences_pb` and `liftmatrix_workout_timer.preferences_pb` (DataStoreLocation.kt)
      - The private share folder → `LiftMatrix/` (FilesPlatform's `FOLDER` and res/xml/file_paths.xml)
      - The comments in the manifest, backup_rules.xml and data_extraction_rules.xml
    - The backup rules include whole domains, so they need no other change.
  - **Backup and export files**: these files leave the phone.
    - The extension becomes `.liftmatrix` (`FileNames.BACKUP_EXTENSION`).
    - The names become `LiftMatrix_Backup[_ts].liftmatrix`, `LiftMatrix_Automatic_Backup_<ts>.liftmatrix`, `LiftMatrix_Export[_ts].csv` and `LiftMatrix_BodyTracker_Export[_ts].csv`, without a space, like FitNotes' names.
    - tools/refdata writes `.liftmatrix`, and T192's fixture becomes `csv-edge-cases.liftmatrix`.
    - The file's contents and schema don't change.
  - **Old backups still restore**: an existing `.ironindex` file must restore. That should need no code, because identification reads the contents, never the name (BackupIdentifier), and the picker asks for `*/*`.
  - **Words in code**: KDoc and comments that name the product ("Opens the IronIndex database", "every IronIndex screen test") say Lift Matrix. Capture names such as `restore-…-choice-ironindex` become `…-liftmatrix`.
  - **Test** (write first where it can fail):
    - FileNames and CSV export tests expect the new names.
    - BackupRestoreTest gets a new test: a backup saved as `IronIndex_Backup.ironindex` restores with *Replace all data* and with *Add workouts*.
    - Run the checks and :shared:jvmTest. Run the full suite on ci_37 and ci_29, where the app now installs beside the old `app.ironindex.debug`. Uninstall the old one from both emulators.
    - By hand on ci_37:
      - The launcher and About show "Lift Matrix Debug".
      - *Save Backup* offers `LiftMatrix_Backup_….liftmatrix`.
      - A backup made by the old build restores.
  - **The owner's phone and testers**: the new build installs as a separate app, with no data, beside "IronIndex Debug".
    - Move the data: in IronIndex Debug, *Save Backup*. In Lift Matrix Debug, *Restore / Import*, then *Replace all data*. Check the log, then uninstall IronIndex Debug.
    - Anyone with the tester APK does the same. Bump `versionCode` before building it (tester-apk signing note).
    - Never run instrumented tests on the phone.
  - **Docs**:
    - Replace "IronIndex" with "Lift Matrix" in the living docs:
      - docs/liftmatrix-spec.md
      - spec.md (outside past sessions)
      - plan.md, data-model.md and quickstart.md
      - contracts/: backup-file.md's title, extension and names; drive-backup.md; csv-export.md; fitnotes-import.md; platform-interfaces.md
      - docs/guides/running-tests.md and docs/seed-data.md
      - docs/design/tokens.md: the title, the canvas page (now *Lift Matrix tokens*) and the "Names keep their capitals" line.
      - checklists/requirements.md
    - In tokens.md, replace the IRONINDEX badge rows (`wordmark.fill`, `wordmark.ink`) with the canvas's Wordmark C6 tokens: `wordmark.letters`, `wordmark.lNear`, `wordmark.lBack`, `wordmark.mNear` and `wordmark.mBack`. Copy their colours and ratios from the Tokens board. They are still for boards and brand only: the app shows no logo on its own screens (Session 2026-12-16), and no code uses them.
    - backup-file.md also says that files named `.ironindex`, from before the rename, restore like any other.
    - Constitution: change the title, Principle I and Principle III's `.liftmatrix`. This is a PATCH amendment (1.1.3, Last Amended 2026-12-24).
    - Rewrite research R13's decision: the name is final and the id is `app.liftmatrix`. Google Play uploads and the Drive OAuth client (US11) are allowed once this task is done. Register the client against `app.liftmatrix` and the release key's SHA-1.
    - Add the owner's decision to Session 2026-12-24 in both specs (T296 created it).
    - Implementation Strategy step 4 no longer waits on the name.
    - Tick T189, with a done note pointing here. There is no store listing yet: the first upload names it "Lift Matrix".
  - (done:
    - **Id and label:** `applicationId = "app.liftmatrix"` (debug `app.liftmatrix.debug`), `app_name` "Lift Matrix" and "Lift Matrix Debug". The working-title comment is gone. The 8 strings say Lift Matrix, with "a Lift Matrix" where the comps have it.
    - **Stored names:** `liftmatrix.db`, `liftmatrix.preferences_pb`, `liftmatrix_workout_timer.preferences_pb` and the `LiftMatrix/` share folder (FilesPlatform and file_paths.xml), with the manifest and backup-rule comments.
    - **File names:** `.liftmatrix`, `LiftMatrix_Backup…`, `LiftMatrix_Automatic_Backup…`, `LiftMatrix_Export…` and `LiftMatrix_BodyTracker_Export…`. refdata writes `LiftMatrix_Reference.liftmatrix`.
    - **Words in code:** one script made 154 replacements in 47 code files: KDoc and comments, test file names, capture names (`restore-…-liftmatrix`), the wake-lock tag `LiftMatrix:RestTimer` and the restore marker's text. The marker is only written, never compared. The comps-folder path stays for T299. One comment was rewrapped to fit 120 columns.
    - **Tests first:**
      - BackupRoundTripTest's and CsvExportTest's name tests expected the new names and failed (2 of 2) before the change. CsvExportTest now also checks the body tracker export name, which no test covered.
      - The old-name test went into ImportTest, not BackupRestoreTest, because ImportTest already drives *Add workouts*. `aBackupNamedBeforeTheRenameStillAddsAndRestores` saves a backup as `IronIndex_Backup.ironindex`, adds it onto other data (2 sets added), then restores it with *Replace all data* and compares every row. `liftMatrixFile()` takes a name for it.
    - **Results:**
      - Checks: lint has the same 4 known warnings, detekt is clean, and :shared:jvmTest has 474 tests, 0 failures. The benchmark and refdata compiles pass.
      - Full suite: ci_37 and ci_29 each 129 tests, 0 failures, 16 skipped (128 plus the new test).
      - Uninstalled an old `app.ironindex` build from ci_29. ci_37 had none.
    - **By hand on ci_37:**
      - The launcher and About show "Lift Matrix Debug".
      - *Save backup*'s system picker offered `LiftMatrix_Backup.liftmatrix`.
      - Through the real picker, *Replace all data* restored an `IronIndex_Backup.ironindex` from Dec 4, made by an old build, and then `IronIndex_Reference.ironindex` (100,000 sets). Both used the new wording. Afterwards `databases/liftmatrix.db` was 11.3 MB, and Today and Calendar showed the history.
    - **Docs:**
      - The living docs and the constitution (1.1.3, 2026-12-24) say Lift Matrix. The two specs' past sessions, spec.md's quoted input, the design briefs and done notes keep IronIndex.
      - Detail §13.2 and backup-file.md say an `IronIndex_Backup….ironindex` restores like any other backup.
      - Home has "no Lift Matrix wordmark".
      - tokens.md has the five Wordmark C6 rows in place of the badge rows, and the shape row no longer lists the badge.
      - R13 is rewritten as decided, with the rename and package notes.
      - Session 2026-12-24 in both specs records the decision.
      - The tasks.md header names the canvas's Lift Matrix pages, T192's fixture is `csv-edge-cases.liftmatrix`, and Implementation Strategy step 4 no longer waits.
    - **Since:** the owner moved their data on the phone (2026-12-24, works). Tester APK versionCode 2, the first `app.liftmatrix` build, was built and tried on ci_29 (2026-12-24).)

- [X] T299 Rename the project's own names. Do it last, between commits, with no other work open: spec-kit finds the specs folder from the branch name. (done 2026-12-29, except the owner's last step, the local folder. **In the repo:** `git mv` of the three paths, and 41 lines updated in 9 files: the constitution, plan, spec, tasks, the requirements checklist, running-tests.md, seed-data.md, the detail spec's link to the FitNotes contract and DesignReviewCapture's KDoc. `.specify/feature.json` names the new folder. This task's own steps and Phase 15k's rule keep the old paths, since they describe them. **Branch:** with the owner's go-ahead, GitHub's branch rename (gh api, on the renamed repo) made `001-liftmatrix-v1`, then `git branch -m`, `git fetch`, `git branch -u` and `git remote prune origin`. GitHub has only `001-liftmatrix-v1` and `main`, and `check-prerequisites.sh --json` reports specs/001-liftmatrix-v1. **Repo:** the owner renamed it to `cfbauer/liftmatrix`, and `origin` points there. **Privacy policy:** `PRIVACY_POLICY_URL` and the policy's two links name `cfbauer/liftmatrix`. PrivacyPolicyUrlTest failed with only the app's address changed ("The policy has no link to https://github.com/cfbauer/liftmatrix") and passes with the links changed. The policy's *Last updated* date stays, since only the links changed. T188's done note keeps the old address as a record, and GitHub redirects it. If the Play listing already gives the old address, the owner updates it there. **Canvas:** decided by the owner (2026-12-29): the first-round page *IronIndex v1* and the canvas file's own `title` keep the old name as a record. **Keys:** `~/sites/_keys/ironindex` moved to `~/sites/_keys/liftmatrix`, and `storeFile` in keystore.properties follows it. Neither is in git. A release build from the moved keystore is signed with the same certificate as tester APK v2 (SHA-256 0a10bbbe…). The owner's copy in that folder, keystore.properties.bak, still names the old folder. **Memory:** the notes now give the new branch, comps folder, keystore path and repo, and were copied to `~/.claude/projects/-Users-chrisbauer-sites-liftmatrix/memory`. **Checks:** lint (the 3 known warnings), detekt, :shared:jvmTest (476), :shared:testAndroidHostTest (467), the migration check, :androidApp:testDebugUnitTest, the dependency and internet-permission checks, assembleDebug and assembleDebugAndroidTest pass. The instrumented suite wasn't rerun: the only app change is the address string, which PrivacyPolicyTest reads from the constant. `git grep -i "ironindex\|iron index"` finds only records (the design briefs, done notes and done phases' text, past Session entries, spec.md's quoted input, research R13), the canvas page id `ironindex2` and the *IronIndex v1* page's name, and T298's support for old backups: ImportTest, Detail §13.2 and contracts/backup-file.md. **Still to do, the owner:** close VS Code, run `mv ~/sites/ironindex ~/sites/liftmatrix` and reopen the folder. Gradle rebuilds its caches once)
  - **In the repo** (me):
    - `git mv` the specs folder to `specs/001-liftmatrix-v1`, `docs/ironindex-spec.md` to `docs/liftmatrix-spec.md`, and `docs/design/IronIndex-png` to `docs/design/LiftMatrix-png`.
    - Update every reference: `git grep -l "001-ironindex-v1\|ironindex-spec\.md\|IronIndex-png"`. That covers the constitution, plan, spec, tasks, checklists, guides, seed-data and DesignReviewCapture. Also set `feature_directory` in `.specify/feature.json`.
  - **The branch** (me, after the owner's go-ahead at the time, since it changes GitHub):
    - Rename `001-ironindex-v1` to `001-liftmatrix-v1` with GitHub's branch rename (`gh api -X POST repos/cfbauer/<repo>/branches/001-ironindex-v1/rename -f new_name=001-liftmatrix-v1`), which keeps the merged PRs' links.
    - Then run `git branch -m`, `git fetch` and `git branch -u origin/001-liftmatrix-v1`.
    - `.specify/scripts/bash/check-prerequisites.sh --json` must report the new folder.
  - **The owner**:
    - Rename the GitHub repo `cfbauer/ironindex` to `cfbauer/liftmatrix` (Settings › General). GitHub redirects the old URL. Then I run `git remote set-url origin https://github.com/cfbauer/liftmatrix.git`.
    - Then I change the privacy policy's address to the new repo name (T188): `PRIVACY_POLICY_URL` in ui/settings/PrivacyPolicy.kt and the policy's two links in docs/privacy-policy.md (PrivacyPolicyUrlTest checks they match). If the Play listing already gives the old address, the owner updates it there too; builds already out keep working through GitHub's redirect.
    - Rename the Design canvas and its "IronIndex screens" page, and ask the design agent to change the name everywhere it appears in the comps. Then update the canvas and page names in running-tests.md and DesignReviewCapture's KDoc.
      - Done 2026-12-24: the canvas is titled "Lift Matrix", with the pages *Lift Matrix screens*, *Lift Matrix tokens* and a new *Lift Matrix logo*.
      - Still showing the old name: the first-round page *IronIndex v1* (Today, Log, Select and Palette boards, with an IRONINDEX badge), and the canvas file's own `title`. The app doesn't follow that page. The owner decides whether to rename it or keep it as a record.
      - Done 2026-12-24: the owner re-exported the PNGs with the new name into the old folder (5b45289), which this task moves.
  - **Keys**:
    - Move `~/sites/_keys/ironindex` to `~/sites/_keys/liftmatrix`, and update `storeFile` in the gitignored keystore.properties. Never commit either.
    - The key and its alias stay: an alias is only a label, and the new id already makes testers install a new app.
  - **The local folder, last**:
    - I copy my memory folder, `~/.claude/projects/-Users-chrisbauer-sites-ironindex/memory`, to `…-sites-liftmatrix/memory`, and update its notes (comps location, keystore path).
    - Then the owner closes VS Code, runs `mv ~/sites/ironindex ~/sites/liftmatrix` and reopens the folder. Gradle rebuilds its caches once.
  - **Check**:
    - The checks pass.
    - `git grep -i "ironindex\|iron index"` finds only the records named in this phase's purpose, and T298's old-backup test.

---

## Phase 15l: App Icon (2026-12-24)

**Purpose**: The app has no icon. It shows Android's default launcher icon, and lint has carried a
MissingApplicationIcon warning since Phase 1. The canvas's *Lift Matrix logo* page now has the owner's final icon,
chosen on 2026-12-23:

- **The launcher mark:** 8D-4b, three 25 kg plates and a sleeve end, stepping from deep Ultraviolet to Volt, on #0D0E11.
- **The notification icon:** N1 · Stack.

Follow these boards:

- *Final icon — step 1: 8D-4b, the locked mark*: construction, and the colour table with ratios.
- *Final icon — step 2: launcher, store and splash*.
- *Final icon — step 2: notification icon*.

The app still shows no logo on its own screens (Session 2026-12-16).

- [X] T300 Add the launcher icon, the splash screen and the notification icon from the canvas. (done 2026-12-24: `tools/icons/make_icons.py` writes the four vectors from the boards' paths. The monochrome layer and `ic_notification` have their gaps cut by skia-pathops and match the boards' masks except for anti-aliasing. `render_png.py` renders `docs/store/play-icon-512.png` from the background and foreground drawables: 512 × 512, 32-bit RGBA, sRGB, 48 KB. core-splashscreen 1.2.0. `Theme.LiftMatrix.Starting` is on MainActivity, and the light one asks for dark status bar icons: Android 10 shows them, Android 17's system-drawn splash ignores them. MainActivity sets the application night mode from `app_theme` on Android 12 and later, with `configChanges="uiMode"` so a theme change doesn't restart it. It isn't set from the Application, because ImportTest's restore writes `app_theme` and would recreate the test's activity. The notification colour follows `app_theme` (`NotificationAccent`), the owner's choice, because the system's theme reads the same as the app's once the app sets its night mode. Android 17's shade shows the full launcher icon in place of the small icon, so the colour circle only appears on Android 10 to 16. Also fixed the stale placeholder comment above `applicationId`. Lint: 3 known warnings. jvmTest 474, 0 failures; ci_37 and ci_29 129 tests each, 0 failures, 16 skipped. By hand on ci_37: the icon in the launcher and drawer, the themed icon on the home screen, a cold start's splash in Dark and Light and with the system the other way (it follows the app), and the notification with the system dark and light. By hand on ci_29: the icon, the backported splash (it follows the system: a dark splash, then the Light app), and the notification in the shade header and status bar. The owner exported the three *Final icon* boards to the comps' PNG folder on 2026-12-24. On the owner's phone 2026-12-24: the splash screen, the launcher icon and the notification icon work. To see the status bar icon the owner moved the rest timer's channel from Silent to Default in system settings, since Android 17 shows no status bar icon for a silent notification. **Decided by the owner (2026-12-29):** the icon shows by default; T304 does it)
  - **Launcher icon (adaptive)**:
    - Add `res/mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml`. minSdk is 29, so no PNG fallbacks or `-v26` folder are needed. Set `android:icon` and `android:roundIcon` on the manifest's `<application>`.
    - **Background layer:** solid #0D0E11, fully opaque (`ic_launcher_background`).
    - **Foreground layer:** a 108 × 108 dp vector with the mark inside the 66 dp safe zone (`ic_launcher_foreground`).
      - The board draws the mark with paths made of arcs only, so its `d` attributes go straight into `pathData`.
      - Its gaps are 1.8 dp strokes in #0D0E11, which a vector drawable can draw.
      - Leave out the board's 72 dp preview clip circle: the launcher applies its own mask.
    - **Monochrome layer** (`ic_launcher_monochrome`), for themed icons on Android 13 and later: one colour, with the gaps as real holes.
      - The board cuts them with an SVG `<mask>`, which vector drawables don't support. Subtract the stroked gap shapes from the plates instead, with Inkscape (*Stroke to Path*, then *Difference*) or `skia-pathops` in a scratchpad venv. Painting them in a colour doesn't work: Android tints the whole layer.
  - **Notification icon** (N1 · Stack):
    - A 24 × 24 dp vector, white on transparent, in `res/drawable/ic_notification.xml`. The artwork stays inside the 20 dp live area, and the gaps are at least 1 dp, cut as real holes like the monochrome layer.
    - Use it as the small icon in RestTimerService (now `ic_timer`) and WorkoutTimerNotifier (now `ic_schedule`).
    - Set the notification colour to Volt #C5F23A in dark and Ultraviolet #5B3FD6 in light, so the circle behind the icon matches.
    - "Dark" means the app's theme, `app_theme` (the owner's choice, 2026-12-24). The plan was the shade's theme, the system's, read from `Resources.getSystem().configuration`. But on Android 12 and later that follows the app's own night mode below.
  - **Splash screen**:
    - Android 12 and later draw it from the icon, centred on the window background. Add `androidx.core:core-splashscreen` so Android 10 and 11 show the same thing. Call `installSplashScreen()` in MainActivity before `super.onCreate`.
    - Add a starting theme in `res/values/themes.xml` with parent `Theme.SplashScreen` and `postSplashScreenTheme` set to today's `@android:style/Theme.Material.NoActionBar`. Point the manifest's `<application>` or `<activity>` theme at it.
    - **Dark** (`values-night`): the foreground alone on #0D0E11, with no icon background. The icon is 288 dp and the mark sits in its 192 dp circle.
    - **Light**: window #EFF1F4, with `windowSplashScreenIconBackgroundColor` #0D0E11. The icon is 240 dp and the mark sits in its 160 dp circle.
    - A static vector is enough; it doesn't need to animate.
    - **Match the app's theme, not the system's:** the app follows `app_theme` (Light by default, Detail §14).
      - On Android 12 and later, call `UiModeManager.setApplicationNightMode` with the preference at startup and whenever it changes. Android then draws the next splash in the app's theme.
      - On Android 10 and 11 the backport resolves the theme from the system's dark mode. Accept that unless it looks wrong, and raise it with the owner rather than adding a blocking preference read.
    - MainActivity draws nothing until `app_theme` is read. Use `setKeepOnScreenCondition { theme not yet read }`, so the splash covers that moment instead of an empty window.
  - **Google Play icon**:
    - Write `docs/store/play-icon-512.png`: 512 × 512, a full square with no rounded corners and no shadow, 32-bit PNG, sRGB, at most 1 MB.
    - Render it from the same background and foreground vectors, not redrawn, with the 72 dp visible area scaled to fill 512 px.
    - Nothing uploads it until the first Play release (T189, T298).
  - The debug build uses the same icon. Its label ("Lift Matrix Debug") tells the two apart.
  - **Test**:
    - Lint no longer reports MissingApplicationIcon, leaving 3 known warnings. It reports no new icon warnings, such as MonochromeLauncherIcon or IconLauncherShape.
    - Run the checks and :shared:jvmTest.
    - TimersTest: the rest timer and workout timer notifications have `ic_notification` as their small icon, and the colour for the app's theme. TimersTest already reads `activeNotifications`. Run the full suite on ci_37 and ci_29.
    - By hand on ci_37, compared with the boards:
      - The icon in the launcher and the app drawer.
      - Themed icons on (*Wallpaper & style › Themed icons*).
      - A cold start's splash with `app_theme` Dark and Light, and with the system's theme set the other way.
      - The rest timer notification in the status bar and the shade, with the system in dark and in light.
    - By hand on ci_29: the icon, the backported splash and the notification.
    - Check the Play PNG's size, colour space and file size with `sips -g all`.
    - Check on the owner's phone.
  - **Docs**:
    - docs/design/tokens.md gets an *App icon* section:
      - the layer colours from the step 1 colour table, with their ratios;
      - the background #0D0E11;
      - the splash sizes and colours;
      - the notification accent.
    - Detail spec §2 gets a short paragraph on the launcher icon, the splash screen and the notification icon.
    - Add the owner's choice of 8D-4b on dark and N1 (2026-12-23) to Session 2026-12-24 in both specs.
    - Ask the owner to export the three *Final icon* boards to the comps' PNG folder.

---

## Phase 15m: Rest Timer Shows M:SS (2026-12-24)

**Purpose**: On the phone the owner found the simpler rest timer dialog (T295) good, but asked for its time as minutes
and seconds, M:SS, in place of a count of seconds. The canvas has it: LogScreen's dialog shows `3:00`, the Tokens
board's Dialog buttons › Rest timer says "the time, shown as M:SS (3:00, 1:30) in num.timer at 48 / width 62", and the
logging PNG ("Dark · set rest timer") is re-exported with `3:00`. The comp's TalkBack labels change with it.

- [X] T301 Show the rest timer dialog's time as M:SS (ui/training/RestTimerDialog.kt). (done 2026-12-24: the dialog's number is `minutesSecondsText` (ui/format/Times.kt, beside `clockText`): `%d:%02d` of whole minutes and seconds in the locale's digits, so 3600 is `60:00`. TalkBack's reading is `minutesSecondsSpoken`, built from `duration_minutes_spoken`, the new `duration_seconds_spoken` and `duration_minutes_seconds_spoken` ("%1$s %2$s"), leaving out a zero part.
    - Strings: the plurals `rest_timer_play` and `rest_timer_pause` became strings that take the spoken time ("Start rest timer, %1$s", "Pause rest timer, %1$s left"). `rest_timer_seconds` is gone; its words are now `duration_seconds_spoken`.
    - `SecondsPicker` and `SecondsValue` became `RestTimeStepper` and `RestTimeValue`. The number's cleared semantics now also carry its shown text (`text = "3:00"`) beside the description, so tests can find the M:SS. TalkBack speaks a node's description in preference to its text, so it still reads only "3 minutes". This wasn't checked by ear with TalkBack on.
    - Tests: TimersTest's `waitForTime(seconds, shown)` waits for the dialog's node to show the M:SS and read the minutes and seconds. `timeValue()` finds the node by its M:SS, and `shownSeconds()` reads the seconds back from it. Scenario 2 checks `3:00` then `2:50`. The pause test checks that the time counts down as M:SS and that the pause label agrees with it, then that the paused time and the play label agree. The range test goes `0:15`, `0:05`, `0:01`, `0:11`, then `59:55` and `60:00` with + off. OfflineTest taps "Start rest timer, 1 minute"; LargeTextTest and DesignReviewCapture match the play label's start. New androidApp unit test MinutesSecondsTextTest: `3:00`, `1:15`, `0:05`, `59:55`, `60:00`, nothing below `0:00`, and Arabic-Indic digits.
    - Results: lint has only the 3 known warnings, detekt is clean, :shared:jvmTest has 474 tests, 0 failures, and the androidApp unit tests pass. Full suite: ci_37 and ci_29 each 129 tests, 0 failures, 16 skipped. The first TimersTest run failed 5 of 8: the cleared semantics hid the shown text, fixed as above.
    - DesignReviewCapture `log-dark-rest-timer-dialog` on ci_29 matches the comp's "Dark · set rest timer": `3:00` between − and +, the play circle below. By hand on ci_29 at font scale 1.3, the largest before − and + restack: `60:00` fits on one line between them, with + off, read as "60 minutes" and "Start rest timer, 60 minutes".
    - Docs: Detail §4.5 and its clarification say M:SS. Session 2026-12-24 in both specs has the owner's change. tokens.md's num.timer row, the Rest timer note and its frame row, and the play_arrow and pause rows say M:SS and the new readings.
    - Still to do: the check on the owner's phone.
    - **Decided by the owner (2026-12-29):** a full hour shows as `60:00`, so the dialog keeps M:SS at the top of the range. The running pill and the notification follow it: T306.)
  - **The number**: M:SS in place of the whole number: `3:00`, `1:15`, `0:05`. The minutes have no leading zero; the seconds always have two digits. The style (`IronTheme.numerals.timerDialog`, 48 / width 62), colour and place stay.
    - With no rest running it shows the time play starts: the exercise's default, else the global one. − and + still step 10 seconds within 1–3600, so 75 steps to `1:05` or `1:25`.
    - During a rest it counts down as `2:53`, the pill's reading.
    - 3600, the top of the range, shows as `60:00`, the comp's M:SS. The pill shows `1:00:00` there, through `clockText` (ui/format/Times.kt), so the dialog needs its own minutes-and-seconds format. Its digits follow the locale, as `clockText`'s do.
    - Nothing else changes: the range, the steps, what is disabled when, play, pause and closing stay as T295 left them.
  - **TalkBack**, as the comp reads it: minutes and seconds, leaving out a part that is zero. Build it from plurals, not by joining English words.
    - The number: "3 minutes", "1 minute 15 seconds", "50 seconds", "60 minutes". It stays a polite live region only while no rest runs.
    - Play: "Start rest timer, 3 minutes" (the comp's `Start rest timer, {{dlgSpoken}}`).
    - Pause, during a rest: "Pause rest timer, 2 minutes 53 seconds left". The dialog during a rest has no comp, so this follows play's reading.
    - − and + stay "10 seconds less" and "10 seconds more". The pill's "Rest timer, N seconds left. Open timer" stays, as the comp's pill has it.
    - `rest_timer_seconds`, `rest_timer_play` and `rest_timer_pause` change to fit; remove whatever nothing uses afterwards.
  - **Tests**:
    - TimersTest finds the number and reads play and pause by their digits ("reads as N seconds", `shownSeconds`, `secondsText`, `labelPrefix`). Change those helpers to the minutes-and-seconds reading. The scenarios keep their steps: 180 → 170 becomes `3:00` → `2:50`, and `theStepsStayWithinRangeAndTheNumberCantBeTyped` ends at `60:00` with + off.
    - Add a check that the shown text is M:SS: `3:00` when the dialog opens on 180, and `0:05` after stepping down from 15.
    - OfflineTest, LargeTextTest and DesignReviewCapture use the play label; update them where they read seconds. At 200 % `60:00` must still fit between − and +, or the row restacks (FR-097).
    - Compare DesignReviewCapture's `log-*-rest-timer-dialog` screenshots with the comp's `3:00`.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Docs**:
    - docs/liftmatrix-spec.md §4.5: the dialog shows − / time / + with the time as M:SS, and the clarification "What does the rest timer dialog show while a rest runs?" says the time left counts down as M:SS.
    - Add the owner's change to Session 2026-12-24 in both specs: the dialog shows M:SS and TalkBack reads minutes and seconds.
    - docs/design/tokens.md: the num.timer row and the Rest timer note under Dialog buttons say "the time, shown as M:SS", and the play_arrow and pause rows read "Start rest timer, 3 minutes" and "Pause rest timer, 2 minutes 53 seconds left".

---

## Phase 15n: Fixes From the Quickstart Run (2026-12-29)

**Purpose**: Fix the two findings of T193's quickstart run before release 1 (checklists/release-1.md › Quickstart
scenarios). **Decided by the owner (2026-12-29):** both are fixed before release, and T193 is ticked only after
scenarios 8, 15 and 16 pass again on both emulators.

- [X] T302 Stop Home's day arrows from running the app out of memory when animations are off (ui/home/HomeScreen.kt) (done 2026-12-29. **Cause, confirmed with temporary page logging on `ci_29`:** at duration scale 0 `animateScrollToPage` moves the whole page in one step, and Compose's pager (foundation 1.13.0) keeps that step (`PagerState.previousPassDelta`, never reset) and reuses it on every later layout pass to prefetch one more page. One Next tap went on composing pages 501 to 999, about one a frame, and kept them; "166 per tap" was how far it got before the next tap. At any other scale the slide ends in sub-pixel steps, which the prefetch ignores, and so do swipes. Turning off the pager's new prefetch window (`ComposeFoundationFlags.isCacheWindowForPagerEnabled`) only made it rarer (3 to 90 pages per tap). **Workout detail was affected too:** on the 100,000-set history (s18 backup put into the debug app with `run-as`), one Previous tap composed 360 dates in 6 seconds. **Fix:** ui/components/PagerSteps.kt `stepToPage` slides with `animateScrollToPage`, unless the coroutine's `MotionDurationScale` is 0 (where the slide itself reads it), and then jumps with `scrollToPage`, which records no step. Used by Home's arrows, Home's long-press jump in skip mode, and workout detail's arrows. The Today jump and the 7-day long-press jump already used `scrollToPage`. The day switch timing is unchanged. **Test:** home/DayArrowsTest gives the rule an `effectContext` duration scale, since Compose tests don't follow the system's, and counts empty days in the semantics tree, where composed but unplaced pages still show. `arrowsComposeOnlyNearbyDaysWithAnimationsOff` (3 Next, 3 Previous, then a second of real-time frames) composed 55–61 days before the fix and passes after (at most 3). `arrowsStillSlideWithAnimationsOn` checks a day is partway across the screen 50 ms into the slide; it passed before and after. A workout detail version passed even before the fix (the harness doesn't reproduce it there), so it was dropped and workout detail checked by hand. **Recheck on `ci_29`:** release build with animations off, 40 Home taps: heap 5–6 MB throughout, same process. Debug build on the 100,000-set history: 20 taps each on Home and workout detail composed and disposed one page per tap, heap 15–20 MB. **Checks:** lint (the 3 known warnings), detekt, :shared:jvmTest (476), :shared:testAndroidHostTest, the migration check, :androidApp:testDebugUnitTest, and the dependency and internet-permission checks pass. Full suite: ci_37 and ci_29, 132 tests each, 0 failures, 16 skipped. The tester APK is unchanged (the release build was copied out and the tester APK put back). **Docs:** research R4 and checklists/release-1.md › Finding 1. **Not checked:** a real low-memory phone, and the scenario reruns T193 asks for)
  - **Found** (T193, `ci_29`, release build from b9fb5ce):
    - **When**: with the system's animations off, `animator_duration_scale` 0. That is what *Accessibility › Remove animations* sets.
    - **What happens**: each tap on Home's previous or next day arrow leaves about 166 day pages composed. 4 or 5 taps run the app out of memory at Android 10's 48 MB heap limit, and Android kills it.
    - **The memory dump**: debug build, 3 taps, no data. 498 `HomeDay` states, 500 composed pager pages, about 7,500 layout nodes and about 6,000 live SQLDelight query listeners.
    - **On `ci_37`** (192 MB limit): the heap stopped growing at about 56 MB.
    - **Not affected**: swipes, and the arrows with animations on.
  - **Cause**: find it before changing anything.
    - The arrows call `pagerState.animateScrollToPage(currentPage ± 1)`, at lines 128 and 247.
    - With the duration scale at 0, Compose's scroll animation seems to compose every page between the pager's position and the target. The pager has 1,000 pages, and `beyondViewportPageCount` is 0.
    - Each composed page collects `viewModel.day(date)`, and the empty day also collects `transfer.previousWorkout(date)`, so the listeners stay live while the pages are kept.
    - Confirm this with a memory dump or a count of composed pages, rather than assuming it.
  - **Fix**: when animations are off, the arrows jump with `scrollToPage`. Otherwise keep the animated step.
    - Read the scale through Compose's `MotionDurationScale` or the system setting, whichever the cause points to.
    - This also matches tokens.md › Motion and states, where reduced motion turns day paging into a cross-fade; at scale 0 that is an instant change. The app's other reduced-motion cross-fades are not part of this task.
    - The *Today* jump and the long-press jumps (`onJumpBack`, `onJumpForward`) must keep working; check whether they use the same call.
    - ui/calendar/WorkoutDetailScreen.kt lines 98 and 104 page the same way. Check whether workout detail grows too, and fix it the same way if it does.
    - The day switch timing (perf/Interactions.kt, `Interaction.DAY_SWITCH`) must still end when the target day draws. The benchmark runs with animations on, so its numbers should not change.
  - **Tests** (write the test first and see it fail):
    - Add an instrumented test that turns animations off the way the system does, through `UiAutomation.executeShellCommand("settings put global animator_duration_scale 0")`, and restores the old value afterwards.
    - It taps the next day arrow and then the previous day arrow several times, and checks that only a few day pages stay composed, whether through a count the test can read or the live `day()` collectors.
    - Run it on both emulators; only `ci_29` crashed.
    - With animations on, the arrows still animate, and the existing Home and day-switch tests pass.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck**: on `ci_29`, release build, animations off: 20 arrow taps each way, with `dumpsys meminfo app.liftmatrix` before and after. The Java heap should stay flat, within a few MB.
  - **Docs**: record the cause and fix in research.md and the finding's outcome in checklists/release-1.md.
- [X] T303 Keep Home's day title whole at 200% text (ui/home/HomeScreen.kt `DateBar`, FR-097) (done 2026-12-29. **Layout:** the Home board has no large-text state, so the date bar follows the canvas's only large-text rule, "Logging at 200 % text": the title drops under the app bar actions and wraps. The owner confirmed this layout on 2026-12-29. ui/home/DateBar.kt (`DateBar` and `RoundArrow` moved out of HomeScreen.kt) keeps the 100 % layout, and once a word would no longer fit between the arrows it places the date on its own full-width line under them; the arrows and ⋮ stay put. The check measures every title the bar can show (*Today*, *Yesterday*, *Tomorrow* and the seven weekdays in the user's language) and the day's subtitle, so the date doesn't move while paging. On a 360 dp screen, English stays between the arrows at 115 % and 130 % (*Wednesday* 127 dp of 136) and drops from 150 %. Auto-size was not used: tokens.md says nothing shrinks below its size. **Also found by the new tests and fixed:** workout detail's date broke the same way at 200 % ("Wedn / esday,"), so it now uses `titleBelowAtLargeText`, like the training screen; the workout sheet header has the sheet's full width (312 dp, *Wednesday,* about 193 dp at 200 %) and needed nothing. At 200 %, an empty day with an earlier workout pushed *Copy Previous Workout* off the page; HomeDayContent.kt `EmptyDay` now scrolls when it doesn't fit and stays centred when it does. LargeTextTest couldn't see `WrappingTopAppBar` titles, because `clearAndSetSemantics` dropped Text's layout action; the title provides it again. **Tests:** LargeTextTest flags any line that starts inside a word, on every screen it checks, and adds `homeOnOtherDays` (yesterday, tomorrow, the latest Wednesday), `homeInGerman` (*Donnerstag*, through a German `LocalConfiguration`) and `workoutDetail` (on a Wednesday). Before the fix on ci_37, *Yesterday* and *Donnerstag* split and *Copy previous workout* was clipped; after, all 12 pass on both emulators. **LogWorkoutTest:** `deletingSetDeletesItsComment` then failed 4 of 4 on ci_37 (it passes at HEAD): its tap on set 1 came while the keyboard was still closing after the comment dialog. The extra accessibility-check work on the title shifted the timing, and ci_37's animation scales were back at 1 (T193 had left them at 0). It now waits with `SoftKeyboard.awaitHidden`, and passed 3 of 3. LargeTextTest `settings` failed once on ci_37, waiting for the font scale to apply, and passed in every later run. **Checks:** lint (the 3 known warnings), detekt, :shared:jvmTest (476), :shared:testAndroidHostTest, the migration check, :androidApp:testDebugUnitTest, and the dependency and internet-permission checks pass. Full suite: ci_37 and ci_29, 135 tests each, 0 failures, 16 skipped. **Recheck, scenario 15, release build:** ci_29 at 130 % from Android 10's *Font size* slider and at 200 % through adb, ci_37 at 200 % through adb. Home on today, yesterday (scrolled to *Copy previous workout*), tomorrow and a Wednesday, the training screen, Settings, and workout detail on a Wednesday: nothing clipped, overlapping or split. The tester APK is unchanged. **Docs:** tokens.md › Spacing and size (Home date bar), checklists/release-1.md › Finding 2)
  - **Found** (T193, scenario 15, both emulators, 360 dp wide):
    - *Yesterday* and *Tomorrow* break mid-word ("Yesterd / ay", "Tomorro / w").
    - The full date under them breaks before the comma ("Wednesday / , December / 30").
    - *Today* and the training screen and Settings are fine.
  - **Why**: the title sits in the middle of five 48 dp slots (an empty slot, the two arrows and ⋮), so on a 360 dp screen its column is about 136 dp, less the 12 dp padding on each side. At 200% `DayTitleStyle` is 40 sp bold and the subtitle 24 sp, and a word wider than the column can only break inside itself.
  - **Fix**: no word breaks inside itself at any text size up to 200% in English.
    - Check the Home comp first: it decides the layout. The comps are drawn at 100%, so the 100% look must not change.
    - Options, to be chosen against the comp:
      - shrink the title and subtitle just enough to fit, with Compose's text auto-size, never below the 100% size;
      - give the title column the empty slot on the left when the text is large;
      - stack the date above the arrows at large sizes.
    - Long localized words (German *Donnerstag*) need the same treatment: check them too.
    - Check the other headers that use `dayTitle`: workout detail (ui/calendar/WorkoutDetailScreen.kt) and the workout sheet (ui/training/WorkoutSheet.kt).
  - **Tests**:
    - Extend LargeTextTest (T184) so Home is checked on yesterday, tomorrow and a dated day, not only today. Today fits, which is why it missed this.
    - Add a check that no word of the title or subtitle is split across lines, for example with each line's start and end offsets in `TextLayoutResult`.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck**: scenario 15 on both emulators: Android 10's 130% from its slider, and 200% through `adb shell settings put system font_scale 2.0`.
  - **Docs**: the finding's outcome in checklists/release-1.md, and tokens.md if the date bar's layout at large sizes changes.

---

## Phase 15o: Rest Timer and Home's Date Line (2026-12-29)

**Purpose**: Four decisions the owner made on 2026-12-29:

- the rest timer's notification shows its status bar icon without any setting changed (the question left open by
  T300's check on the owner's phone);
- the date under *Today*, *Yesterday* or *Tomorrow* stops wrapping on narrow phones (found in T193's rerun);
- the rest timer's running pill and notification show a full hour as `60:00`, like the dialog (T301);
- the notification's progress bar fills from left to right as the rest runs, like the pill.

- [X] T304 Show the rest timer's icon in the status bar by default (service/TimerNotifications.kt, service/RestTimerService.kt, Detail §4.5) (done 2026-12-29. **Channel:** `rest_timer_countdown` at `IMPORTANCE_DEFAULT`, with no sound, vibration or badge (`TimerNotifications.quietChannel`, shared with the workout timer's channel, which stays `IMPORTANCE_LOW`). Launch deletes the old `rest_timer`; its id must never be reused, because creating a deleted channel again brings back its old settings. **`setSilent(true)` kept:** the icon shows with it on Android 17, where the notification has importance 3 and sits in the shade's alerting section, above *Silent*. The comps agree: the notification icon board draws N1 in the status bar after the clock. **Test:** TimersTest `theRestChannelShowsInTheStatusBarWithoutSoundOrVibration` failed before (importance 2) and passes. **Recheck, release build:** on `ci_37`, the tester APK (versionCode 2) installed fresh put a rest on `rest_timer` at importance 2, with no status bar icon. The new build installed over it deleted `rest_timer`, created `rest_timer_countdown` at importance 3 with no sound or vibration, and a rest showed "Lift Matrix notification" in the status bar. A fresh install was the same, with only the new channel. Starting a rest and counting down made no sound, vibration or pop-up (no notification sound or vibration recorded, flags `ONLY_ALERT_ONCE` and `SILENT`). With Vibrate and Sound on, the finish gave one 4011 ms alarm vibration and one beep from the app's player, nothing from the notification, and the notification went. On `ci_29`, a fresh install: importance 3, in the shade's alerting section above *Silent notifications*, its icon in the status bar; with Sound on, one beep at zero and nothing from the notification. **Checks** (run once for T304, T306 and T307): lint (the 3 known warnings), detekt, :shared:jvmTest (476), :shared:testAndroidHostTest, the migration check, :androidApp:testDebugUnitTest, and the dependency and internet-permission checks pass. Full suite: ci_37 and ci_29, 139 tests each, 0 failures, 16 skipped. LargeTextTest `trainingScreen` failed once on ci_37, with no rest running; it passed when the class was rerun and in a second full run. The tester APK is unchanged (the release build was copied out and the tester APK put back). **Still to do:** the check on the owner's phone with the next tester APK. **Docs:** Detail §4.5 and Session 2026-12-29 in both specs, research R8, the comment on `TimerNotifications`)
  - **Decided by the owner (2026-12-29):** the rest timer's notification shows its icon in the status bar as installed, with no setting changed. The countdown still makes no sound, vibration or pop-up.
  - **Why it doesn't now**: the rest channel is `IMPORTANCE_LOW`, which Android calls *Silent*. Android 17 shows no status bar icon for a silent notification. The owner sees one only because they moved the channel to *Default* in system settings (T300).
  - **Fix**:
    - Give the rest timer an `IMPORTANCE_DEFAULT` channel with no sound and no vibration (`setSound(null, null)`, `enableVibration(false)`) and no badge, as now. The finish beep and vibration stay the app's own (`RestTimerAlert`, following Settings › Rest Timer), so the channel never adds a second one.
    - An app can't raise the importance of a channel that already exists: the phone keeps what was first created. So create the new channel under a new id (for example `rest_timer_countdown`) and delete the old `rest_timer` channel at launch. Only tester builds have the old one; release 1 installs fresh.
    - Keep `setOnlyAlertOnce(true)`, so the updates every second stay quiet.
    - Keep `setSilent(true)` only if the icon still shows with it. On Android 8 and later NotificationCompat silences a notification by putting it in a group that alerts only for its summary, and that must not move it to the silent section. If it does, drop `setSilent` and rely on the channel having no sound.
    - `IMPORTANCE_DEFAULT` never pops up (only `IMPORTANCE_HIGH` does), but check the first post anyway.
    - The workout timer's channel stays silent: the owner's decision covers the rest timer only.
    - The rest timer dialog's "Notifications are off…" line and *Turn on* work as before.
  - **Tests**:
    - Extend TimersTest: the rest channel exists with `IMPORTANCE_DEFAULT`, no sound and no vibration; the old `rest_timer` channel is gone; a running rest's notification is on the new channel and alerts only once.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck** (release build, fresh install, every setting as it comes):
    - ci_37: start a rest. The icon is in the status bar, and nothing sounds, vibrates or pops up when the rest starts or while it counts down. The finish alert follows Settings › Rest Timer as before: with Sound and Vibrate off it is silent; with both on there is one beep and one vibration, not two. `dumpsys notification` shows the channel's importance.
    - ci_29: the same. Android 10 already showed the icon for a low-importance notification, so this checks nothing got worse.
    - Upgrade on ci_37: install the tester APK, start a rest, then install the new build over it. The old channel is gone, and the new one shows the icon.
    - On the owner's phone, with the next tester APK: the icon shows without the setting they changed by hand.
  - **Docs**: Detail §4.5 ("silent channel" becomes a channel with no sound or vibration that shows in the status bar), recorded as a Q and A under Session 2026-12-29 in both specs, as earlier decisions are; the comment on `TimerNotifications`.
- [X] T305 Show the short date under *Today*, *Yesterday* or *Tomorrow* when the long one won't fit on one line (ui/home/DateBar.kt, ui/format/Formats.kt `dayTitle`) (done 2026-12-29. `DayTitleText` has `shortSubtitle`: the short date under a relative word, and `subtitle` under a weekday. `DateTitle` reads the width the date bar gives it with `BoxWithConstraints`, passing the minimum width on so the tap target still spans the column. It measures the long date with the date bar's `TextMeasurer` at that width less 12 dp each side, and shows the short date if the long one takes more than one line. The drop under the arrows is still decided from the long date's words. **Correction:** "Friday, January 1, 2027" under *Tomorrow* on December 31 fits on one line in 136 dp, just (its line is 136 px wide on the 160 dpi emulators), so it stays long. The year is tested with *Yesterday* on January 1, 2027: "Thu, Dec 31, 2026". **Tests:** new DateBarTest, the bar alone at a fixed width with a fixed today, at 100 % text. Four failed before (the long date shown) and pass: *Tomorrow* on December 30 at 360 dp shows "Wed, Dec 30", *Yesterday*, the other year, and German ("Donnerstag, 24. Dezember" won't fit). Three guard what stays: *Today* keeps "Tuesday, December 29" at 360 dp, 412 dp keeps "Wednesday, December 30", and TalkBack's description has the long date, with the accessibility checks. The year test was rewritten after the first green run and checked red without the fix. **Checks:** lint (the 3 known warnings), detekt, :shared:jvmTest (476), :shared:testAndroidHostTest, the migration check, :androidApp:testDebugUnitTest, the dependency and internet-permission checks and assembleDebug pass. Full suite on `ci_37` and `ci_29`: 146 tests each, 0 failures, 16 skipped, LargeTextTest's split-word check included. **Recheck, release build, fresh install, on `ci_37` and `ci_29`** (today Tuesday, December 29): at 100 % *Today* and *Yesterday* keep "Tuesday, December 29" and "Monday, December 28", and *Tomorrow* shows "Wed, Dec 30". At 130 % all three show the short date between the arrows. At 200 % the title is under the arrows and all three long dates fit on one line. Nothing split, clipped or overlapping, the same on both, and no crash. The tester APK is unchanged. **Docs:** tokens.md › Dates, Detail §4.1 (it named only the long date) and Session 2026-12-29 in both specs, checklists/release-1.md › Rerun after the fixes)
  - **Found** (T193's rerun, 2026-12-29, both emulators): at 100% text on a 360 dp screen the long date wraps in the 136 dp column: "Wednesday, December / 30" under *Tomorrow*. Around New Year the year makes it longer ("Friday, January 1, 2027"). The comp is drawn 390 dp wide, where it fits. Other days don't wrap, because their line is only `MMMM d`. Recorded in checklists/release-1.md › Rerun after the fixes.
  - **Decided by the owner (2026-12-29):** show the short date (`EEE, MMM d`: "Wed, Dec 30"; "Fri, Jan 1, 2027") only when the long one won't fit on one line. Where it fits, nothing changes.
  - **Fix**:
    - The choice is made per day. On the same phone *Today* can keep "Tuesday, December 29" while *Tomorrow* shows "Wed, Dec 30".
    - Measure the long date in the subtitle's style against the width it gets: the column between the arrows less 12 dp padding on each side, or the full width once T303 drops the date under the arrows. If it doesn't fit on one line, show `shortDate(date, includeYear)`.
    - Decide T303's drop under the arrows as now, from the long date's words (the short date's words are never wider), then pick the long or short date for the width that gives. So the date still doesn't move as the user pages between days.
    - If the short date doesn't fit either, at very large text, it wraps at a space, which T303 allows. No word breaks inside itself.
    - TalkBack keeps reading the long date (`DayTitleText.spoken` uses `fullDate`), whichever one shows.
    - The subtitle is chosen in composition, but the width is known only in the layout: either compose both and place the one that fits, or read the width with `BoxWithConstraints`. Measure with the `TextMeasurer` that `widestDateWord` already uses.
    - Only Home's date bar. Workout detail's title and the workout sheet's header are not part of this.
  - **Tests** (write them first and see them fail):
    - Compose `DateBar` with a fixed `today`, at 100% text:
      - 360 dp wide, *Tomorrow* on December 30 shows "Wed, Dec 30" on one line.
      - 360 dp wide, a *Today* whose long date fits keeps it.
      - 412 dp wide, "Wednesday, December 30" stays.
      - On December 31, *Tomorrow* shows "Fri, Jan 1, 2027".
      - *Yesterday*, and German.
    - TalkBack's description still has the long date.
    - LargeTextTest's split-word check still passes.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck**: release build on ci_37 and ci_29 at 100%, 130% and 200%. Home on today, yesterday and tomorrow, including a day that gets the short date: nothing split, clipped or overlapping.
  - **Docs**: tokens.md › Dates (the line under *Today*, *Yesterday* or *Tomorrow* is the long date, or the short date when the long one won't fit on one line, 2026-12-29); the outcome in checklists/release-1.md › Rerun after the fixes.
- [X] T306 Show a full hour as `60:00` in the rest timer's running pill and notification, as the dialog does (ui/training/RestTimerDialog.kt, service/RestTimerService.kt) (done 2026-12-29. The pill, the notification's "… left" and the exercise notes dialog's default rest use `minutesSecondsText`; the workout timer and set times keep `clockText`. **For the test:** `RunningPill` is `internal`, and its cleared semantics give back the time's layout action, as `WrappingTopAppBar` does, so a test can read the time shown; TalkBack's label is unchanged. **Tests:** TimersTest `aFullHourShowsAsSixtyMinutesInThePillAndTheNotification` and `theExerciseNotesShowAOneHourDefaultRestAsSixtyMinutes`. Both failed before (the pill showed `1:00:00`, and the notes had no `60:00`) and pass. In place of a real rest, where the first second can pass before the check, the test shows the pill alone at 3600 seconds and drives the timer host directly: `60:00 left`, then `59:59 left`. `leftText` uses `minutesSecondsText`. **Recheck on `ci_37`, release build:** the notes dialog shows `60:00` for a 3600-second default. Starting that rest, a screenshot 0.3 s after Start shows `60:00` in the pill, and the notification read `60:00 left` with its bar at 0 of 3600, then `59:59 left`. **Checks:** with T304's. **Docs:** Detail §4.5 and §4.7, Session 2026-12-29 in both specs, tokens.md's num.timer row)
  - **Decided by the owner (2026-12-29):** the pill and the notification also show `60:00`, not `1:00:00`, so they match the dialog (T301).
  - **Why they differ now**: the pill (RestTimerDialog.kt line 159) and the notification's "… left" (RestTimerService.kt line 221) use `clockText`, which adds an hours part from 3600 seconds. A rest is 1 to 3600 seconds, so only the first second of a one-hour rest shows `1:00:00`. From 59:59 on, all three agree.
  - **Fix**:
    - Both use `minutesSecondsText`. Each keeps the locale it formats with now: the pill `currentLocale()`, the notification the default locale.
    - The exercise notes dialog shows the exercise's default rest with `clockText` as well (ExerciseNotesDialog.kt line 89), so a 3600-second default reads `1:00:00` there. Switch it too, so every rest time reads the same.
    - The workout timer and set times keep `clockText`: they can run past an hour.
  - **Tests**:
    - TimersTest's `leftText` builds the expected notification text with `clockText`; switch it to `minutesSecondsText`.
    - Start a 3600-second rest and check that the pill and the notification show `60:00` or `59:59`, never an hours part (the first second can pass before the check runs).
    - The exercise notes dialog shows `60:00` for a 3600-second default rest.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck**: ci_37, release build. Set the rest to 60:00 and start it; take a screenshot and `dumpsys notification` straight after Start. The pill and the notification show `60:00`, then `59:59`.
  - **Docs**: Detail §4.5 (the pill and the notification count down as M:SS, `60:00` at the top), recorded as a Q and A under Session 2026-12-29 in both specs; tokens.md's num.timer row if its wording needs it.
- [X] T307 Fill the rest timer notification's progress bar from left to right as the rest runs, like the pill (service/RestTimerService.kt) (done 2026-12-29. `AndroidTimerHost.build` sets the bar to the time gone, `total - remaining`, and to `total` once the rest is over, as the pill is full at 0:00. **Comps:** none draws the notification's bar: the notification icon board's notification has none, and TimerStates shows only the pill. So the system draws it, and only its direction changed. **Test:** TimersTest `theNotificationBarFillsAsTheRestRuns` (the host driven directly: 0 of 120 at the start, 30 at 90 left, 120 once over) failed before (120 at the start) and passes. **Recheck, release build:** on `ci_37`, a 30-second rest's shade showed the bar nearly empty at 0:28 left and about three-quarters full at 0:07 left, filling from the left, as the pill does. On `ci_29` it was the same: a short purple segment at the left at 2:44 of 3:00. Not checked: a right-to-left language, where Android's bar fills from the right on its own. **Checks:** with T304's. **Docs:** Detail §4.5 and Session 2026-12-29 in both specs)
  - **Decided by the owner (2026-12-29):** the notification's bar moves the same way as the running pill's.
  - **Now**: the pill's `timer.elapsed` bar grows from the start edge, empty when the rest starts and full at 0:00 (RestTimerDialog.kt `RunningPill`). The notification's bar is set to the time left (`setProgress(total, remaining, false)`, RestTimerService.kt line 225), so it starts full and empties toward the left, the opposite way.
  - **Fix**:
    - Set the bar to the time gone: `setProgress(total, total - remaining, false)`, so it is empty at the start and grows to the right.
    - When the rest is over (the "Rest over" notification shown while the finish alert plays), show it full, as the pill is at 0:00. It is 0 now.
    - Pausing removes the notification as now. A paused rest started again posts a new rest from the seconds left, so its bar starts empty, as the pill's does.
    - In a right-to-left language the bar fills from the right, like the pill. Android's progress bar follows the layout direction on its own; don't reverse it by hand.
    - Check the canvas first for a board that draws the notification; the comps decide its look.
  - **Tests**:
    - Extend TimersTest: read the running rest's notification (`EXTRA_PROGRESS` and `EXTRA_PROGRESS_MAX` from the active notification). Its progress plus the seconds left equals the total, and it grows while the rest runs. Once the rest is over, the progress equals the max.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Recheck**: ci_37 and ci_29, release build. Start a 30-second rest and open the shade near the start and near the end: the bar is nearly empty at the start and nearly full at the end, growing from the left, as the pill does. Take a screenshot of each.
  - **Docs**: Detail §4.5 (the notification's bar fills as the rest runs, like the pill), recorded under Session 2026-12-29 in both specs.

---

## Phase 15p: Publish to Google Play (2026-12-29)

**Purpose**: Ship release 1 on Google Play. The name, application id, icon and privacy policy are ready (T188, T189,
T298, T300), and the release checks pass (T192, T193).

**Decided by the owner (2026-12-29):**

- Google generates the app signing key (Play App Signing), rather than Play using the tester key, whose certificate says
  "IronIndex Testing". The two testers move their data once, with Backup and Restore / import.
- There was no developer account yet, and the owner was considering a new Google account, separate from their personal one. The owner has since created the account (T308).

- [X] T308 (owner) Open the Google Play developer account. (done 2026-12-31: a Personal account; Google approved the owner's documents.)
  - Choose the Google account that will own it, turn on 2-Step Verification, and set a recovery email and phone.
  - Choose Personal or Organization. An organization needs a D-U-N-S number. A personal account created after 13 November 2023 needs T315's closed test before production.
  - Pay the registration fee and finish Google's identity and contact checks. Before confirming, check which contact details Google Play will show publicly.
- [X] T309 Sign and version the Play build in androidApp/build.gradle.kts. (done 2026-12-29. **Key:** `upload.jks` in `~/sites/_keys/liftmatrix` (alias `upload`, CN=Lift Matrix Upload, RSA 4096, valid to 2054, certificate SHA-256 `75:EE:69:25…3E:7C:90`), with its password in `upload-keystore.properties` beside it and in the gitignored keystore.properties. The tester key stays, with `tester-keystore.properties` for a sideloaded build if one is needed before Google Play. The owner still has to back up the upload key and password somewhere else. **Version, confirmed by the owner:** 1.0.0, `versionCode` 3. **Bundle:** `androidApp/build/outputs/bundle/release/androidApp-release.aab`, 7.9 MB, signed with the upload key; bundletool 1.18.3 validates it. It is `app.liftmatrix`, minimum SDK 29, target 37, with 6 permissions and no internet, R8's mapping file and the baseline profile, and its 64-bit native libraries are aligned for 16 KB pages. **Tried** as the split APKs bundletool makes for `ci_29` and `ci_37`, each a fresh install: a set logged and still there after a restart, the rest timer's service in the foreground, About showing "Version 1.0.0 (3)", and no crash. AboutTest passes on both. Over a tester-signed build the install is refused (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), as T314 expects. Research R13 now says the Drive OAuth client needs the SHA-1 of Google's app signing key. **Before T314's upload,** build the bundle again from the merged commit (T313).)
  - Make a new upload key named for Lift Matrix in `~/sites/_keys/liftmatrix`, and point the gitignored keystore.properties at it. It only proves uploads come from the owner; Google's key signs what users install. Keep the tester key, and never commit either. The owner keeps a backup of the upload key and its password.
  - Rename the `tester` signing config and correct its comments, which describe sideloaded builds.
  - Raise `versionCode` to 3 and set `versionName` (suggested 1.0.0; the owner confirms).
  - Build with `./gradlew :androidApp:bundleRelease`. Check the bundle's signature, id, version and permissions (no internet), and try the APKs made from it on ci_29 and ci_37.
- [X] T310 Settle the rest timer's foreground service type before the first upload (service/RestTimerService.kt, AndroidManifest.xml, research R8) (done 2026-12-29. **Decided by the owner:** `specialUse`; research R8 has the reasons and sources. The manifest has the type, its permission and the reason Google reviews, which T312's declaration should match. **Test:** TimersTest `theRestTimerServiceIsDeclaredAsSpecialUse` failed before and passes. TimersTest passes 13 of 13 on `ci_37` and `ci_29`; the first `ci_29` run failed `tickingTheLastSetCompleteStopsTheWorkoutTimerAndSavesTheTime`, which then passed 6 of 6 alone and in the full rerun. That test reads the workout timer straight after the time is saved, without waiting for it to clear, and doesn't use this service. **Recheck, release build on `ci_37`:** a 30-second rest with the screen locked and deep Doze forced ran as type 0x40000000, played the beep at zero with Android's background audio limits enabled, and stopped the service.)
  - It is `mediaPlayback`, which Google Play expects to be playback the user starts. A countdown that plays a sound at the end may be rejected. The alternative is `specialUse` with a written justification.
  - Read Google's current policy, recommend one, and get the owner's decision. If it changes, update the manifest, service, tests, Detail §2 and research R8, then rerun TimersTest on ci_37 and ci_29.
- [X] T311 [P] Write the store listing in docs/store/: app name (30 characters at most), short description (80), full description (4,000), release notes, category and contact details. Describe only release 1's features. Add phone screenshots with sample data and a 1024 × 500 feature graphic, beside the existing play-icon-512.png. The owner approves the text and pictures. (done 2026-12-30. **Text:** docs/store/listing.md, edited and approved by the owner. **Phone screenshots:** six, `phone-1-log.png` to `phone-6-stats.png`, ready to upload (T317, 2026-12-30). **Feature graphic:** the owner's own, checked against Google's rules and advice 2026-12-30: 1024 × 500, 24-bit PNG with no alpha, the name near the centre, no near-black, white or dark grey, and it doesn't repeat the app icon.)
  - **Decided by the owner (2026-12-30):**
    - Pounds in the screenshots.
    - Each phone screenshot is only the app's screen, with no caption, background or frame.
    - The listing doesn't name FitNotes, in its text or its pictures. The app's own import stays as it is.
    - The owner redoes the feature graphic with a design agent.
    - The screenshots' order is log, day, calendar, routine, rest, stats. It replaces T317's, so that the first three are full screens and show both themes, not a dialog over a dimmed screen.
- [X] T312 [P] Draft the App content answers in docs/store/app-content.md: privacy policy address, data safety, ads, app access, target audience, content rating, health apps and the foreground service declaration (after T310). Check each against the manifest and docs/privacy-policy.md. Record the demo video of the rest timer that the declaration asks for. (done 2026-12-31: docs/store/app-content.md. The owner had filled in the forms already, and all of them match the app; Data safety said "shares", and the owner changed it to no data collected or shared the same day. The video is docs/store/rest-timer-demo.mp4, recorded from the release build.)
- [X] T313 Merge this branch to main through a PR (merge commit), once the owner approves, so the public privacy policy and source match the build. Check that the policy's address opens while signed out. (done 2026-12-31. **Merged by the owner:** PR #36, merge commit `e53a88f`. **Policy:** its address opens signed out, and the public text is the same as docs/privacy-policy.md. **Bundle for T314:** `androidApp/build/outputs/bundle/release/androidApp-release.aab`, built from a fresh clone of main at `e53a88f`, which the bundle records as its source; it replaces T309's, which was from before T317. 1.0.0, `versionCode` 3, 7.9 MB, signed with the upload key, SHA-256 `9c0dffbc…e202ad93`, with the same 6 permissions and no internet. bundletool validates it, and the APKs made from it install and start on `ci_37` and `ci_29` with no crash.)
- [ ] T314 (owner, with my drafts) Create the app in Play Console as "Lift Matrix", choose the Google-generated signing key, fill in the listing and App content, and upload the bundle to **internal testing**.
  - Move the two testers. Google's key differs from the tester key, so the Play build can't install over the sideloaded one. Each tester makes a Backup, saves it **outside the app** and checks the file is there, uninstalls, installs from Play, then uses Restore / import. Check the history and settings before deleting the backup.
  - After the upload, fill in the foreground service form from docs/store/app-content.md, with an unlisted YouTube link to the video.
  - From then on testers update through Play. Send no more sideloaded builds.
- [ ] T315 (owner) Run the closed test, which this account needs because it is a new Personal one (T308): at least 12 testers opted in for 14 days in a row. The two current testers count if they join it, so at least 10 more are needed. Internal testing doesn't count. Fix what testers report, then apply for production access.
- [ ] T316 Release to production: the owner sends the release for review and publishes it. Then install it from Play on a phone, tag the commit `v<versionName>`, and record the version, date and review outcome in checklists/release-1.md.
- [X] T317 Group the thousands in History's volumes, as Home's total weight does (ui/training/HistoryTab.kt, ui/format/TextParts.kt) (done 2026-12-30. **Fix:** both *Volume* stats use `volumeText`, which is in TextParts.kt beside `wholeNumber`, because one more function in Formats.kt goes over detekt's limit. **Tests:** VolumeTextTest and `LogWorkoutTest.historyGroupsTheThousandsInVolumes`, both failing before the fix; the full suite passes on ci_37 and ci_29, and all the checks pass. **Screenshots:** six, taken on a temporary ci_37 started with `-skin 1080x1983`, since `wm size` stops at three times its own screen. StoreScreenshots.kt now fails if a picture isn't 1080 × 1920.)
  - **Found** while making T311's screenshots (2026-12-29): Home's total weight reads "8,375 lbs", but the History tab's day stats read "3705 lbs". The comps don't show the difference, because their History volumes are under 1,000.
  - **Now**: Home uses `totalWeight` (Formats.kt), a grouped whole number. History's two *Volume* stats, in the day stats and in the dialog for a tapped set, use `NumberFormatter.format`, which never groups.
  - **Fix**:
    - Add a formatter for these volumes beside `totalWeight`: grouped in the locale's style, with up to 1 decimal as now ("3,705", "3,705.5"; "3.705,5" in German). Use it for both.
    - Leave `NumberFormatter.format` alone. It also fills the number fields, and `parse` must read back what it writes.
    - Leave the rest as it is: set weights, max weight and estimated 1RM, Share Workout's text (contracts/share-text.md) and the CSV export.
  - **Tests**, first:
    - The formatter in en-US and de-DE: under 1,000, over 1,000, and with a decimal.
    - The History tab, with a day whose volume is over 1,000 and a single set over 1,000: both dialogs show the grouped number.
    - Run the checks and the full suite on ci_37 and ci_29.
  - **Docs**: Detail §5, where it describes the History tab's stats, says volumes are grouped, recorded under Session 2026-12-29 in both specs.
  - **Then retake the store screenshots, as the plain app screen** (T311, decided by the owner 2026-12-30), since the stats one shows the old number:
    - **Only the screen:** no caption, background or rounded frame. The status bar is still cropped off.
    - **Format:** exactly 1080 × 1920 after the crop, straight from the emulator and never scaled, as a 24-bit PNG. Android's screenshots carry an alpha channel, which Google Play refuses, so StoreScreenshots.kt drops it (`Bitmap.setHasAlpha(false)`) before saving. Set the emulator's size and density so the bench press record still shows in the logging shot.
    - **Six screens,** in this order, in pounds: log, rest, day, stats, routine, calendar. Leave out the data screen: its *Restore / import* row names FitNotes.
    - **Tidy up:** replace the seven captioned PNGs in docs/store/. Delete tools/store/make_graphics.py, which only added the captions and drew the old feature graphic. Update the pictures table, alt text and captions note in docs/store/listing.md, and the steps in docs/guides/running-tests.md › Google Play screenshots.
    - **Check:** look at every picture at full size, and check its size and that it has no alpha (`sips -g all`). None names FitNotes or shows a debug label.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup. Blocks every user story.
- **Release 1 stories (Phases 3–10)**: depend on Foundational.
- **Release gates (Phase 15)**: depend on Phases 3–10. The refdata generator can start any time after Phase 2.
- **Design review (Phase 15c)**: depends on Phases 3–10. Do its fixes before the benchmarks (T181–T183), since they change the screens being measured.
- **Design review decisions (Phase 15d)**: depends on Phase 15c's fixes. The round 6 comps are drawn (docs/design-brief-round-6.md), so every task can start. Work in groups, one commit each: (1) T261, T273, T265, T276, T277, the app-wide changes (done); (2) T264, T267, T268, T266, Home, menus and shared components (done); (3) T263, T270, T272, T274, T275, Calendar, after group 2 (done); (4) T269, T271, T262, Routines and the timer (done); (5) T278 (done), then T279–T285, its findings (done), then T227 (parked). Tasks that share a file run one after another: FilterSheet.kt (T265, T274, T275), EditSetsScreen.kt (T261, T265, T269, T273), WorkoutDetailScreen.kt (T270, T272, T273), CalendarScreen.kt (T263, T268, T272), HomeSelectionMode.kt (T268, T273) and HomeDayContent.kt (T267, T272). T227's reference screenshots come after T278.
- **Phone testing (Phase 15e)**: no dependencies; T286 and T287 touch different files and can run in parallel. Do them before the benchmarks (T181–T183).
- **Calendar simplification (Phase 15f)**: no dependencies on other open tasks. T288, T289 and T290 share CalendarScreen.kt and CalendarViewModel.kt, so run them in that order, then T291. T292 touches only docs and can run alongside them. Do them before the benchmarks (T181–T183).
- **About screen (Phase 15g)**: no dependencies; T293 touches SettingsScreen.kt and navigation, so don't run it alongside other Settings work. T188 later adds the privacy policy row to the same *Other* section.
- **Keyboard covers text fields (Phase 15h)**: no dependencies. T294 touches ExerciseEditScreen.kt, ExerciseListScreen.kt, TrackTab.kt / TrainingScreen.kt, EditSetsScreen.kt and RoutineEditMode.kt, so don't run it alongside other work on those screens. Do it before the benchmarks (T181–T183).
- **Simpler rest timer dialog (Phase 15i)**: no dependencies. T295 touches RestTimerDialog.kt, strings.xml, tokens.md and the timer, offline, large-text and design-capture tests, none of which T294 touches, so the two can run in parallel. Both add to Session 2026-12-20 in the two specs: whichever runs second adds to the session the first one created.
- **Comment dialogs open the keyboard (Phase 15j)**: no dependencies on open tasks. T296 touches SetCommentDialog.kt, WorkoutCommentDialog.kt, KeyboardTest and LargeTextTest. It adds to T294's KeyboardTest.
- **Lift Matrix (Phase 15k)**: T297, then T298, then T299, one commit each.
  - T297 touches nearly every source file, so start it with no other work open. Work begun before it has to be redone against the moved files.
  - T298 must land before any Google Play upload, any Drive OAuth client (US11) and the next tester APK.
  - T299 changes the branch and specs folder that spec-kit reads, and ends with the local folder rename, so it comes last.
- **App icon (Phase 15l)**: after T297, which moves the files T300 changes (MainActivity, RestTimerService, WorkoutTimerNotifier, TimersTest). Don't run it alongside T298, which also edits the manifest and strings, or T299. The natural order is T297, T298, T300, then T299.
- **Rest timer shows M:SS (Phase 15m)**: no dependencies on open tasks. T301 touches RestTimerDialog.kt, strings.xml, tokens.md and the timer, offline, large-text and design-capture tests. Do it before T299, which moves the specs folder, and before the benchmarks (T181–T183).
- **Fixes from the quickstart run (Phase 15n)**: no dependencies on open tasks. T302 and T303 both edit HomeScreen.kt, so run them one after the other, T302 first. Do both before T299, which moves the specs folder. Then rerun scenarios 8 and 16 on both emulators (T303's recheck reran 15) and tick T193 (done 2026-12-29).
- **Rest timer and Home's date line (Phase 15o)**: no dependencies on open tasks. T304, T306 and T307 all edit RestTimerService.kt, TimersTest and Detail §4.5, so run them one after another. T305 (DateBar.kt, tokens.md › Dates and a new date bar test) shares no files with them and can run alongside. Do all four before T299, which moves the specs folder. All four done 2026-12-29.
- **Publish to Google Play (Phase 15p)**: T308 can start now and blocks T314. T310 comes before T309's final build and T312's foreground service answer. T309–T313 come before T314, then T315 and T316 in order. T311 can run alongside the rest, but T317 comes before its final pictures, and before T313 so the fix is in the build that is uploaded.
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
Task: "Write the set lifecycle tests in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/SetLifecycleTest.kt"
Task: "Write the ordering tests in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/OrderingTest.kt"
Task: "Write the comment and cascade tests in shared/src/commonTest/kotlin/app/liftmatrix/core/data/CommentRepositoryTest.kt"
Task: "Write the counted-set and day-summary tests in shared/src/commonTest/kotlin/app/liftmatrix/core/domain/logging/DaySummaryTest.kt"
Task: "Write golden share-text tests in shared/src/commonTest/kotlin/app/liftmatrix/core/export/ShareTextTest.kt"

# Then the independent shared-module pieces together:
Task: "Implement the training log repository in shared/src/commonMain/kotlin/app/liftmatrix/core/data/TrainingLogRepository.kt"
Task: "Implement the comment repository in shared/src/commonMain/kotlin/app/liftmatrix/core/data/CommentRepository.kt"
Task: "Implement the share-text formatter in shared/src/commonMain/kotlin/app/liftmatrix/core/export/ShareTextFormatter.kt"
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
4. Ship through Phase 15p (T308–T317). The name and application id are final (Lift Matrix, `app.liftmatrix`; T189, T298).

### Later Updates

Ship US8 (Update A), US9 (Update B), US10 (Update C) and US11 (Update D) in any order the owner chooses. Each turns on
its own entry points in `ReleaseFeatures.kt` and needs no schema change.
