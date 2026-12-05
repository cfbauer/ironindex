# Contract: `.ironindex` backup file

The backup file is a stable, versioned format between IronIndex versions and platforms (Constitution III). The
behaviour is defined in Detail §13.1–13.2; this contract adds the guarantees that tests check.

## Format

| Property | Value |
|---|---|
| Container | A plain SQLite 3 database file (no encryption in v1) |
| Extension / MIME | `.ironindex` / `application/octet-stream` |
| Schema version | `PRAGMA user_version` of the file. It equals the app's schema version at backup time |
| Contents | Every table in [data-model.md](../data-model.md), plus a `settings` table with exactly one row |
| `settings` table | One `TEXT`/`INTEGER`/`REAL` column per preference key in the Detail §14 registry (not the workout timer's running state, Detail §4.6). A key the app doesn't know is ignored on restore. A key missing from the file, or holding a value of the wrong type or outside the key's choices, is reset to that key's defined default, never inherited from live app settings |
| Journal | Self-contained: copied after `PRAGMA wal_checkpoint(TRUNCATE)`, then set to `journal_mode = DELETE`, so it opens with no `-wal`/`-shm` side files |
| Names | Manual: `IronIndex_Backup[_yyyy_MM_dd_HH_mm_ss].ironindex`. Automatic: `IronIndex_Automatic_Backup_<ts>.ironindex` |

## Create (guarantees)

1. The copy is taken while no write transaction is open. Writes wait for the copy to finish.
2. `settings` is built in the **copy**, never in the live database.
3. The Save and Share options show the personal-data notice (FR-080) before the file leaves the app.

## Restore (guarantees)

| Input file | Result | Live data |
|---|---|---|
| Not SQLite, unreadable, or missing `Category`, `exercise` or `training_log` | Refused: "not an IronIndex backup" | Unchanged |
| `user_version` > app version | Refused: "made by a newer IronIndex; update the app" | Unchanged |
| `user_version` < app version | Migrated in a temporary copy, then restored | Replaced only after the migration succeeds |
| Migration throws | Refused with the error | Unchanged; the temporary copy is deleted |
| `user_version` = app version | Restored | Replaced |
| Larger than 64 MB, or the picked document can't be opened (Android) | Refused: "couldn't be read" | Unchanged |

After the swap:
- Preferences present in `settings` are restored exactly. Missing preferences use their defined defaults. Live
  preferences are not consulted or preserved. Unknown keys are ignored. First-run tutorial flags are turned off.
- A running workout timer is stopped without saving a `WorkoutTime` row. Its state is never in the file.
- PRs were recomputed in the copy before the swap, when the file's `track_personal_records` is on. The app restarts.

## Crash safety

- A marker file is written before the live database closes; the copy is renamed over it in one atomic step.
- At the next launch, before the database opens: marker and copy present → roll back (delete both; live data as
  before). Marker without copy → finish (restore preferences from the `settings` table, drop it, stop the timer,
  delete the marker). A copy without a marker is deleted.

## Compatibility tests

- **Round trip:** back up, then restore onto a fresh install. Every row and every preference must be equal (SC-004).
- **Older files:** for each released version N, the fixture `vN.ironindex` restores into the current version.
- **Newer files:** a file with `user_version` = current + 1 is refused, and the live database's bytes are unchanged.
- **Platform neutrality:** the file opens with the stock `sqlite3` CLI and has no Android-only metadata. The
  `android_metadata` table is excluded from the copy.
