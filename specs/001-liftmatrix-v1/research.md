# Research: Lift Matrix v1

Phase 0 decisions for [plan.md](plan.md). Every unknown in the Technical Context is resolved here. Library versions are
pinned in `gradle/libs.versions.toml` at project setup to the latest stable releases; this document fixes the
*choice*, not the patch number.

## R1. Cross-platform approach

- **Decision**: Kotlin Multiplatform. The shared module holds the database, domain rules, backup and export, with a
  native Jetpack Compose UI on Android.
- **Rationale**:
  - The constitution requires the database, backup format and business rules to stay platform-neutral, and iOS comes
    later. KMP shares exactly those layers while keeping native UI and native services.
  - The rest timer is a foreground service, backup is scheduled work, and notifications are platform-specific. These
    are first-class on Android with no bridge.
  - The user chose this option on 2026-11-24.
- **Alternatives considered**:
  - **Native Android with Room:** simplest, but iOS would rewrite all the logic.
  - **Flutter:** one UI codebase, but a non-native UI, with plugins for the service, notifications and Drive.
  - **React Native:** heavy native modules for timers and backup, and more risk for the 300 ms targets.

## R2. Database access and migrations

- **Decision**: SQLDelight 2.x, using `AndroidSqliteDriver` now and `NativeSqliteDriver` later.
  - The schema lives in `.sq` files and migrations in numbered `.sqm` files.
  - `deriveSchemaFromMigrations` is off: the `.sq` files are the current schema, and the migrations are verified
    against them.
- **Rationale**:
  - SQL-first, so the detail spec's tables map one to one.
  - It generates type-safe Kotlin for every platform.
  - The schema version is written to `PRAGMA user_version`, which is what Constitution II and the restore contract use.
  - `verifySqlDelightMigration` checks that migrations reproduce the schema.
- **Alternatives considered**:
  - **Room (KMP):** good, but entity-first, and less direct control over raw SQL for aggregate queries.
  - **Raw SQLite per platform:** duplicated code.

## R3. Referential integrity

- **Decision**: turn on `PRAGMA foreign_keys = ON` for every connection, and use `ON DELETE CASCADE` for owner/child
  links. Three references can't be foreign keys:
  - `Comment.owner_id`, which is polymorphic
  - `Barbell.exercise_id = 0`, which is the sentinel for the default bar
  - `RepMaxGridFavourite.exercise_ids`, which is comma-joined

  The repository delete functions clean these up in the same transaction. A shared `OrphanAudit` query set runs in
  tests after every destructive operation.
- **Rationale**: this enforces "no orphaned rows" (FR-090) in the database where possible, and covers the remaining
  cases with tests, without changing the file format the detail spec defines.
- **Alternatives considered**:
  - **Triggers for the polymorphic cases:** they hide behaviour from the code and complicate restore of old files.
  - **Changing those columns to proper foreign keys:** this changes the documented format. It's possible later through
    a migration.

## R4. Performance with 100,000 sets

- **Decision**: add secondary indexes for the hot paths: `training_log(date)`, `training_log(exercise_id, date)`,
  `training_log(exercise_id, is_personal_record)`, `Comment(owner_type, owner_id)` and
  `MeasurementRecord(measurement_id, date)`. Beyond that:
  - **Stored PR flags.** PRs are updated incrementally on save, with a full recompute only after bulk operations.
  - **Lazy Home pager.** Each page loads one date.
  - **The day arrows jump when animations are off** (T302, found by T193). This covers Home's arrows, Home's
    long-press jump in skip mode, and workout detail's arrows. They go through `stepToPage`
    (ui/components/PagerSteps.kt): it slides with `animateScrollToPage`, unless the coroutine's `MotionDurationScale`
    is 0, and then it jumps with `scrollToPage`.
    - **The cause:** at scale 0 (*Accessibility › Remove animations*), the slide moves the whole page in one step.
      Compose's pager (foundation 1.13.0) keeps its last scroll step (`PagerState.previousPassDelta`) and never resets
      it, so every later layout pass reuses it to prefetch one more page.
    - **What it did:** one tap went on composing pages, about one a frame, to the end of the pager. Home has 1,000
      pages, and each one listens to the database. On Android 10's 48 MB heap, 4 or 5 taps ran the app out of memory.
    - **Why only at scale 0:** a slide at any other scale ends in sub-pixel steps, which the pager's prefetch ignores
      (0.5 px or less), and swipes end in the same way. A jump records no step.
    - **Prefetch logic:** turning off the pager's new prefetch window
      (`ComposeFoundationFlags.isCacheWindowForPagerEnabled`) only made it rarer, so the fix is in the app's arrows.
    - **Measured** with temporary logging on `ci_29`. Before the fix, one Next tap composed every page from 501 to 999.
      After it, 20 taps each way composed 21 Home pages and disposed 20. On the 100,000-set history, workout detail
      composed and disposed 20 pages for 20 taps, and the heap stayed at 15–20 MB. On the release build, 40 Home taps
      kept the heap at 5–6 MB.
  - **Baseline Profiles** generated by the `benchmark` module (T182). `BaselineProfileGenerator` records a cold start
    into Home, a day switch each way, and opening an exercise, saving a set and its History tab, on the reference
    history. The `androidx.baselineprofile` plugin runs it on a non-minified build and saves the profile in
    `androidApp/src/release/generated/baselineProfiles/`, which the release and benchmark builds include. It is
    regenerated when Home or the training screen changes much, and before a release.
  - **Off the main thread.** All database work runs on `Dispatchers.IO`, and the UI observes Flows.
- **Rationale**: the detail spec says indexes are not *required*, but SC-002 and SC-003a need indexed date and exercise
  lookups at this scale. Indexes don't change the file's meaning or its portability.
- **Validation**: Macrobenchmark runs cold start, day switch, exercise open, set save, backup, restore, FitNotes import
  and *Add workouts* against the `tools/refdata` history on the reference phone. A reference emulator profile is used
  in CI, and the physical phone before release. How it is measured (T181):
  - **Own build.** The benchmark builds have their own id, `app.liftmatrix.benchmark` (owner, 2026-12-24), so they
    install beside the tester build and a run never touches the owner's data. They are the baseline profile plugin's
    `benchmarkRelease` (minified, for the timings) and `nonMinifiedRelease` (for the profile), both declared in
    androidApp so the plugin can't make them with the tester build's id and key.
  - **Bundled data.** It carries the reference histories as assets, generated with the build. A benchmark-only
    activity runs backup, *Replace all data* and *Add workouts* on them, so no run goes through the system file picker
    or share sheet.
  - **Trace sections.** The app wraps each timed interaction in an async trace section (`LiftMatrix.daySwitch`, …),
    from the tap until the result is drawn. It writes them only while a trace is being recorded. `TraceSectionMetric`
    reads them, and `StartupTimingMetric` times cold start to Home's first workout (`ReportDrawnWhen`).
  - **Report, not assert.** The benchmarks report timings and don't fail on them. The gate is the median on the
    reference phone (T193).

## R5. Preferences

- **Decision**: AndroidX DataStore Preferences (multiplatform), with a typed key and default registry in
  `shared/.../prefs` that mirrors Detail §14.
- **Rationale**: settings live outside the database (Detail §2). DataStore is asynchronous, transactional per write,
  and available in common code. The backup snapshot reads the key registry to build the `settings` row.
- **Alternatives considered**:
  - **SharedPreferences:** Android-only and synchronous.
  - **multiplatform-settings:** fine, but a third-party wrapper when DataStore now covers KMP.

## R6. Dependency injection and concurrency

- **Decision**: Koin for DI in shared and Android code; kotlinx-coroutines and Flow for asynchronous work;
  kotlinx-datetime for dates and times. Domain functions take a `Clock` interface so time can be faked in tests.
- **Rationale**: these are lightweight, multiplatform and widely used. Dates are stored as `yyyy-MM-dd` text, as the
  spec requires, and parsed at the repository edge.

## R7. UI toolkit, graphs and accessibility

- **Decisions**:
  - **UI:** Jetpack Compose with Material 3 and Navigation Compose.
  - **Graphs and pie:** drawn with Compose `Canvas`. They ship in a later release, but the drawing code is designed
    now.
  - **Accessible reorder:** a shared `ReorderableList` component offers both drag handles and *Move up / Move down*
    accessibility actions (FR-096).
  - **Non-colour signals:** status chips and icons carry text or a content description (FR-099).
  - **Theme:** contrast-checked light and dark colour schemes.
- **Rationale**:
  - The spec fixes exact chart rules: y-axis padding, goal line, trend line, tap-to-inspect, and PNG export with a
    header. Custom drawing meets them exactly with no chart dependency.
  - Semantics on a `Canvas` give the TalkBack summary the spec asks for.
- **Alternatives considered**:
  - **Vico or MPAndroidChart:** less control over the specified rendering, and an extra dependency.
- **Validation**: the Accessibility Test Framework checks run in Compose instrumented tests on every screen (SC-010).
  Font-scale 200% screenshot tests cover the main screens. Category dots on the violet selected-chip container are an
  accepted contrast exception (about 2.7:1, Detail §5): if an image-contrast check flags them, suppress that check for
  the dot only, with a comment pointing to the spec.

## R8. Rest timer and workout timer

- **Decisions**:
  - **Rest timer:** a foreground service with a once-a-second update, on a channel with no sound or vibration. The
    channel is at the default level, so Android 17 shows its icon in the status bar (T304; it was silent before). The finish sound uses
    `MediaPlayer` and the vibration uses `VibratorManager` / `Vibrator`. On Android 14+ the service declares a
    foreground-service type.
  - **Workout timer:** state is stored in preferences (`workout_date`, `start_millis`), shown as an ongoing chronometer
    notification. It needs no service.
  - **Timer logic:** the state machines live in `shared/domain/timers`. Android drives them through the `TimerHost`
    platform interface.
- **Foreground-service type**: `specialUse`, decided by the owner on 2026-12-29 (T310). It was `mediaPlayback`.
  - **Why:** Google Play describes `mediaPlayback` as continuing audio or video in the background, and its declaration
    video must show the user starting playback. The countdown is silent until its finish alert. `specialUse` covers
    valid uses no other type does. `shortService` stops after about 3 minutes, and a rest can last 60.
  - **Play's criteria** (Device and Network Abuse policy): the user starts the rest, sees it and can cancel it, a late
    alert would defeat its purpose, and it ends by itself. Google's pages don't mention countdowns, so approval isn't
    certain. Google reviews the reason in the manifest property and the App content declaration (T312).
  - **Android 17's background audio limits** (target SDK 37): sound from the background needs a foreground service, not
    `shortService`, with while-in-use access. The service gets that access by starting while the app is on screen.
  - **Sources**, read 2026-12-29: support.google.com/googleplay/android-developer/answer/13392821 and 13315670;
    developer.android.com/develop/background-work/services/fgs/service-types and /about/versions/17/changes/bg-audio.
- **Notifications**: request `POST_NOTIFICATIONS` on Android 13+ when the rest timer or backup notifications are first
  used. When it is denied, show the in-dialog banner that opens system settings (Detail §4.5).

## R9. Files: save, share, restore

- **Decision**:
  - **Save Backup / Save Export:** the Storage Access Framework (`ACTION_CREATE_DOCUMENT`).
  - **Share:** a `FileProvider` URI from the private `LiftMatrix/` cache folder, which is emptied before each new file.
  - **Restore:** `ACTION_OPEN_DOCUMENT`.
- **Rationale**: Android 10+ scoped storage needs no storage permissions with this approach. It matches Detail §2 and
  §13.

## R10. Google authorisation and Drive (later release, designed now)

- **Decision**: the Google Identity Services Authorization API (`AuthorizationClient`), requesting only `drive.file`
  and `drive.appdata` plus the email address. Drive REST v3 calls (list, upload with multipart, download, delete) are
  made through a small Ktor client against the `appDataFolder` space. Scheduling uses WorkManager unique work with a
  network constraint, a 2 h initial delay, exponential backoff starting at 10 min, and up to 5 attempts.
- **Rationale**:
  - The legacy `GoogleSignIn` API is deprecated.
  - A REST client in Ktor can move into shared code for iOS later.
  - WorkManager survives reboots, as the spec requires.
- **Alternatives considered**:
  - **The Google API Java client for Drive:** heavy, and Android or JVM only.
  - **Android Auto Backup:** not user-visible and not restorable on demand.

## R11. Built-in names and locale

- **Decision**: seeded exercises, categories and measurements store a stable `builtin_key`. In v1 (English only,
  FR-020b) the display name is the stored English `name`. The shared core still gets display names through a
  `NameResolver` interface, whose v1 implementation returns the stored name, so sorting, search, uniqueness and CSV
  already go through one place. A later translation release can resolve the key from string resources
  (`builtin_exercise_<key>`, `builtin_category_<key>`, `builtin_measurement_<key>`) with the stored name as the
  fallback, without changing callers. Number parsing in `domain/units` accepts the locale's decimal separator and
  always formats `.` in storage and exports.
- **Rationale**: v1 needs no translated text at all, and the key plus the resolver keep translation a later,
  code-local change. Seeded names are data, not interface text (Constitution, Technology & Platform Constraints).

## R12. Quality tooling and CI

- **Decision**:
  - **CI:** GitHub Actions (the repository is on GitHub). Each pull request runs:
    - `:shared:jvmTest`
    - `:shared:verifySqlDelightMigration`
    - Android lint
    - detekt
    - instrumented UI and accessibility tests on emulators at API 29 and the latest API
  - **Benchmarks:** Macrobenchmark runs nightly and before each release, on an emulator in CI
    ([benchmark.yml](../../.github/workflows/benchmark.yml)) and on the reference phone before release (R4).
- **Rationale**: this covers every quality gate: test-first logic, migration tests, lint, accessibility and
  performance. It also covers the FR-004 requirement to test on the oldest and newest supported versions.

## R13. Application identity

- **Decision**: the product is **Lift Matrix** and the application id is `app.liftmatrix`, confirmed by the owner on
  2026-12-24 (T189). Until then "IronIndex" and `app.ironindex` were placeholders, so nothing was uploaded to Google
  Play and no Drive OAuth client was registered. Since T298 the build carries the final id, and both are allowed: the
  first upload, on any track, fixes the id for good, and the Drive OAuth client (US11) is registered against
  `app.liftmatrix` and the SHA-1 of Google Play's app signing key (Play Console › App signing), not the upload key's
  (T309). Debug builds use `applicationIdSuffix = ".debug"` (`app.liftmatrix.debug`) so they install beside release
  builds. The benchmark and baseline profile builds use
  `.benchmark` (`app.liftmatrix.benchmark`, *Lift Matrix Benchmark*) for the same reason, so the speed tests run
  beside the tester build (owner, 2026-12-24, T181, T182).
- **Rename**: a new application id is a new app to Android, so builds with the old id keep their own data. Data moves
  over through *Save Backup* and *Restore / Import*; backups are identified by contents (Detail §13.2), so an
  `.ironindex` file restores. The names of files the app stores (`liftmatrix.db`, the DataStore files, the `LiftMatrix/`
  share folder) changed with the id, never on their own, since on the same id a new database name would open an empty
  database.
- **Package**: the Kotlin package (set by the Gradle `namespace`) is internal and did not need to change with the name.
  The owner chose to rename it anyway, so the source and crash reports match the product: it is `app.liftmatrix.*`
  since T297.

## R14. Android cloud backup and device transfer

- **Decision**: take part in Android cloud backup and device-to-device transfer, using `fullBackupContent` (Android
  10–11) and `dataExtractionRules` (Android 12+) rule files with the same content:
  - **Included:** the database domain (the SQLite file with its `-wal` and `-shm` files) and `files/datastore/` (the
    DataStore preferences). Backing up both keeps data and settings consistent after a restore.
  - **Excluded:** everything else, including the private `LiftMatrix/` export and share folder, which lives in the cache
    directory (research R9), and the workout timer's running state, which lives in its own DataStore file in
    `noBackupFilesDir` (Android never backs that folder up), so a running timer never appears on another install.
- **Rationale**: the user controls both features in system settings, which Constitution 1.1.2 (Principle I) counts as
  a user-enabled backup. Phone upgrades then keep the training history with no extra steps. An OS restore runs at
  install, before first launch, and Android refuses by default to restore data from a newer app version, so the app
  only ever upgrades a restored database through its normal migrations.
- **Constraints**:
  - The database must stay in the default databases directory, and DataStore files under `files/datastore/`, or
    the rules miss them.
  - Android cloud backup allows 25 MB per app. Above that, backups stop without an error the user sees. Check the
    reference history's database size (T180) against this limit.
  - The privacy policy (T188) says that app data is included in Android backup and can be turned off in system
    settings.
