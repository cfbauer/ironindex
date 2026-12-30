# Contract: `.liftmatrix` backup file

The backup file is a stable, versioned format between Lift Matrix versions and platforms (Constitution III). The
behaviour is defined in Detail §13.1–13.2; this contract adds the guarantees that tests check.

## Format

| Property | Value |
|---|---|
| Container | A plain SQLite 3 database file (no encryption in v1) |
| Extension / MIME | `.liftmatrix` / `application/octet-stream` |
| Schema version | `PRAGMA user_version` of the file. It equals the app's schema version at backup time |
| Contents | Every table in [data-model.md](../data-model.md), plus a `settings` table with exactly one row |
| `settings` table | One `TEXT`/`INTEGER`/`REAL` column per preference key in the Detail §14 registry (not the workout timer's running state, Detail §4.6). A key the app doesn't know is ignored on restore. A key missing from the file, or holding a value of the wrong type or outside the key's choices, is reset to that key's defined default, never inherited from live app settings |
| Journal | Self-contained: copied after `PRAGMA wal_checkpoint(TRUNCATE)`, then set to `journal_mode = DELETE`, so it opens with no `-wal`/`-shm` side files |
| Names | Manual: `LiftMatrix_Backup[_yyyy_MM_dd_HH_mm_ss].liftmatrix`. Automatic: `LiftMatrix_Automatic_Backup_<ts>.liftmatrix` |

## Create (guarantees)

1. The copy is taken while no write transaction is open. Writes wait for the copy to finish.
2. `settings` is built in the **copy**, never in the live database.
3. The Save and Share options show the personal-data notice (FR-080) before the file leaves the app.

## Restore (guarantees)

Settings › Restore / Import identifies the picked file by its contents (Detail §13.2). A Lift Matrix backup has
`Category`, `exercise` and `training_log`, and `Category` has a `builtin_key` column. A FitNotes backup follows
[fitnotes-import.md](fitnotes-import.md). A file's name never counts, so a backup from before the rename (Lift Matrix was
called IronIndex until 2026-12-24), named `IronIndex_Backup….ironindex`, is a Lift Matrix backup like any other. Either
kind then offers *Replace all data* or *Add workouts*. The table
below covers preparing the staging copy, which happens after that choice and is the same for both.

| Input file | Result | Live data |
|---|---|---|
| Not SQLite, unreadable, or missing `Category`, `exercise` or `training_log` | Refused: "not a Lift Matrix or FitNotes backup" | Unchanged |
| `user_version` > app version | Refused: "made by a newer Lift Matrix; update the app" | Unchanged |
| `user_version` < app version | Migrated in a temporary copy, then restored | Replaced only after the migration succeeds |
| Migration throws | Refused with the error | Unchanged; the temporary copy is deleted |
| `user_version` = app version | Restored | Replaced |
| Larger than 64 MB, or the picked document can't be opened (Android) | Refused: "couldn't be read" | Unchanged |

*Cancel* in the choice dialog, or in *Replace all data*'s confirmation, deletes the staging copy and changes nothing.

### Replace all data

The red confirmation is shown first. After the swap:

- Preferences present in `settings` are restored exactly. Missing preferences use their defined defaults. Live
  preferences are not consulted or preserved. Unknown keys are ignored. First-run tutorial flags are turned off.
- A running workout timer is stopped without saving a `WorkoutTime` row. Its state is never in the file.
- PRs were recomputed in the copy before the swap, when the file's `track_personal_records` is on. The app restarts.

### Add workouts

The merge reads the staging copy and writes to the live database in **one transaction**. It starts without a further
confirmation and does not restart the app. Rows are taken in staging `_id` order.

| Data | Rule (Detail §13.2) |
|---|---|
| `Category` | Matched by exact name, else created (`sort_order` = MAX + 1, colour as in the file). `builtin_key` copied only when no live row has it |
| `exercise` | Matched by exact name and same `exercise_type_id`, keeping the live row's settings and category. Same name, different type → a live "Name (n)" of the same type takes the sets (the lowest n), else created as "Name (2)" (first free number). Otherwise created. `builtin_key` copied only when no live row has it. Every exercise in the file is matched or created, with or without sets |
| `training_log` | Per (exercise, date), each staging set is paired with at most one unpaired live set whose rounded weight and distance (2 decimals), reps, unit, duration and `is_pending_update` are equal. Paired and all-zero sets are skipped. Added sets: `routine_section_exercise_set_id` NULL, `is_personal_record` 0 |
| `Comment` | Follows its set. A paired set's comment goes onto the live set only when that set has none |
| `WorkoutComment`, `WorkoutTime` | Added only for dates that have no row. Otherwise the live row is kept and the staging row is counted as not imported |
| `Measurement`, `MeasurementUnit` | Built-ins matched by `builtin_key` (or, when no live row has the key, by exact name), custom by exact name, each only with a unit of the same type, else created. A unit-type clash → a live "Name (n)" with a unit of that type, else created as "Name (2)". A created measurement: `builtin_key` copied only when no live row has it, else NULL with `custom` 1; unit, goal and `enabled` as in the file; `sort_order` = MAX + 1. A unit is matched by long name and type, else created |
| `MeasurementRecord` | Converted to the live measurement's unit when the two units are kg and lbs or cm and in (the seeded units, ids 2–5), then rounded to 2 decimals; any other pair keeps the number. Equal measurement, date, time and rounded value (live, or added earlier in this merge) → skipped |
| Everything else | Not read: routines, goals, favourites, plates, bars, `settings` |

- After the inserts, PRs are recomputed for every exercise that got sets, in the same transaction, when the live
  `track_personal_records` is on.
- Settings, the running workout timer and the first-run flags are untouched.
- On success the staging copy is deleted and a summary is shown: sets added, duplicates skipped, exercises and
  categories created, measurement records added, and the workout comments, workout times and FitNotes rows not
  imported (when there are any).
- On failure the transaction rolls back, the live database is row-for-row unchanged, and the error says nothing was
  added.

## Crash safety

- A marker file is written before the live database closes; the copy is renamed over it in one atomic step.
- At the next launch, before the database opens: marker and copy present → roll back (delete both; live data as
  before). Marker without copy → finish (restore preferences from the `settings` table, drop it, stop the timer,
  delete the marker). A copy without a marker is deleted. This includes a staging copy left by a crash during
  *Add workouts*, whose transaction never committed, so the live data is as it was.

## Compatibility tests

- **Round trip:** back up, then restore onto a fresh install. Every row and every preference must be equal (SC-004).
- **Add:** add a backup to data that shares part of its history. Only the missing sets, comments, times and records
  are added, every preference is unchanged, and adding the same file again adds nothing (SC-012). Cover a
  same-name exercise of another type, a lbs-against-kg measurement and a pending set equal to a logged one. A forced
  failure partway through leaves every table row-identical (SC-007).
- **Older files:** for each released version N, the fixture `vN.liftmatrix` restores into the current version.
- **Newer files:** a file with `user_version` = current + 1 is refused, and the live database's bytes are unchanged.
- **Platform neutrality:** the file opens with the stock `sqlite3` CLI and has no Android-only metadata. The
  `android_metadata` table is excluded from the copy.
