# Data Model: Lift Matrix v1

The storage design for [plan.md](plan.md). Column names, encodings and enumerations come from Detail §3; this document
adds SQL types, keys, cascades, indexes, validation and state. **Schema version 1 contains every table below**,
including those for features that ship after the first release.

## Conventions

- **Primary keys.** Every table has `_id INTEGER PRIMARY KEY AUTOINCREMENT`, so ids are never reused (Detail §4.3).
- **Value encodings.**
  - Weights are stored in kilograms as `REAL`.
  - Distances use the unit in the row's `unit` column.
  - Durations are whole seconds as `INTEGER`.
  - Dates are `TEXT` in `yyyy-MM-dd`, times in `HH:mm:ss`, and timestamps in `yyyy-MM-dd HH:mm:ss`.
  - Booleans are `INTEGER` 0/1, and colours are signed ARGB `INTEGER`.
- **Foreign keys.** `PRAGMA foreign_keys = ON` is set on every connection. **FK ↓** means
  `REFERENCES … ON DELETE CASCADE`, **FK ⊘** means `ON DELETE SET NULL`, and **FK ✕** means `ON DELETE RESTRICT`.
- **App-level cascade.** Some references can't be foreign keys. The repository deletes or rewrites them in the same
  transaction, and `OrphanAudit` checks them in tests (research R3).
- **Built-in names.** `builtin_key TEXT NULL` is set only on seeded rows. Renaming a row clears it (Detail §3.4).
- **Schema version.** `PRAGMA user_version` holds it; version 1 is the first release (Detail §3.5).

## Entities

### Category
| Column | Type | Rules |
|---|---|---|
| name | TEXT NOT NULL | Trimmed, non-empty, unique by displayed name (exact match) |
| builtin_key | TEXT NULL | Seeded rows only |
| colour | INTEGER NOT NULL | One of the 20-colour palette for new categories. Stored as picked; the display colour per theme is derived at render time (Detail §5) |
| sort_order | INTEGER NOT NULL DEFAULT 0 | New = MAX + 1. Manual reorder rewrites 0..n-1 |

### exercise
| Column | Type | Rules |
|---|---|---|
| name | TEXT NOT NULL | Trimmed, non-empty, unique by displayed name |
| builtin_key | TEXT NULL | |
| category_id | INTEGER NOT NULL | **FK ↓ Category**. Deleting a category deletes its exercises (Detail §5) |
| exercise_type_id | INTEGER NOT NULL | 0–9 (Detail §3.3) |
| notes | TEXT NULL | |
| weight_increment | REAL NULL | NULL means the global default |
| default_graph_id | INTEGER NULL | Graph type 0–13 |
| default_rest_time | INTEGER NULL | 1–3600 s, or NULL |
| weight_unit_id | INTEGER NOT NULL DEFAULT 0 | 0 default, 1 metric, 2 imperial |
| is_favourite | INTEGER NOT NULL DEFAULT 0 | |

### training_log (set)
| Column | Type | Rules |
|---|---|---|
| exercise_id | INTEGER NOT NULL | **FK ↓ exercise** |
| date | TEXT NOT NULL | `yyyy-MM-dd` |
| metric_weight | REAL NOT NULL DEFAULT 0 | kg. Typed in kg: 2 decimals. Typed in lbs: the exact conversion, unrounded, so it reads back as typed (US1 scenario 3). Displays and exports round to 2 decimals |
| reps | INTEGER NOT NULL DEFAULT 0 | |
| unit | INTEGER NOT NULL DEFAULT 2 | Distance unit 2–5. **Never 0**: the migration rewrites 0 to 2 (metres) |
| distance | REAL NOT NULL DEFAULT 0 | |
| duration_seconds | INTEGER NOT NULL DEFAULT 0 | |
| routine_section_exercise_set_id | INTEGER NULL | **FK ⊘ RoutineSectionExerciseSet**. The set keeps its values when the routine is deleted |
| timer_auto_start | INTEGER NOT NULL DEFAULT 0 | |
| is_personal_record | INTEGER NOT NULL DEFAULT 0 | Maintained by `domain/records` |
| is_complete | INTEGER NOT NULL DEFAULT 0 | |
| is_pending_update | INTEGER NOT NULL DEFAULT 0 | |

- **Validation**: at least one field shown for the exercise type is > 0 (Detail §4.2).
- **Order**: within a date, an exercise's position is the minimum `_id` of its sets, and sets are ordered by `_id`
  (Detail §4.3).
- **Counted set**: not all-zero, and `is_pending_update = 0` (spec FR-061).
- **PR-eligible set**: `is_pending_update = 0`, and an exercise type with records (weight and reps, or the
  single-field types weight, reps, distance and time), in addition to the Detail §12 rules (spec FR-030).
- **Save target**: with no set selected, Save updates the sole all-zero placeholder, else the first pending set
  (lowest `_id`), else inserts (Detail §4.2, spec FR-042). Pending sets are never deleted automatically.
- **Indexes**: `(date)`, `(exercise_id, date)`, `(exercise_id, is_personal_record)`.

### Comment (set comment)
| Column | Type | Rules |
|---|---|---|
| date | TEXT NOT NULL | Timestamp |
| owner_type_id | INTEGER NOT NULL | 1 = set |
| owner_id | INTEGER NOT NULL | `training_log._id`. Polymorphic, so no FK (app-level cascade) |
| comment | TEXT NOT NULL | Non-empty |

- At most one per set. When a set is deleted, its comment is deleted. On exercise reorder, comments are re-pointed to
  the new ids (Detail §4.3).
- **Index**: `(owner_type_id, owner_id)`.

### WorkoutComment
`date TEXT NOT NULL UNIQUE`, `comment TEXT NOT NULL`. There is exactly one row per date. Saving a comment inserts or
updates the row for that date. Copying or moving a workout comment replaces any existing comment on the target date.
Delete Workout History removes the row under the FR-052 rule.

### WorkoutTime
`workout_date TEXT NOT NULL UNIQUE`, `start_date_time TEXT NULL`, `end_date_time TEXT NULL` (timestamps). There is
exactly one row per date. Saving inserts or updates the row for that date. Copying or moving workout time replaces any
existing time on the target date, and moves `start_date_time` and `end_date_time` by the days between the two dates, so
the clock times and duration stay the same (Detail §7). Delete Workout History removes it under the FR-052 rule.

### Routine → RoutineSection → RoutineSectionExercise → RoutineSectionExerciseSet
| Table | Columns | Keys and rules |
|---|---|---|
| Routine | name TEXT NOT NULL UNIQUE-by-app, notes TEXT NULL | |
| RoutineSection | routine_id, name TEXT NOT NULL, sort_order | **FK ↓ Routine** |
| RoutineSectionExercise | routine_section_id, exercise_id, sort_order, populate_sets_type 0–2 | **FK ↓ RoutineSection**, **FK ↓ exercise**. Unique `(routine_section_id, exercise_id)` |
| RoutineSectionExerciseSet | routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, unit | **FK ↓ RoutineSectionExercise** |

- **Order**: a new day or exercise gets MAX(`sort_order`) + 1 within its parent, so the first is 1; a reorder rewrites
  0..n-1; Edit Sets saves predefined sets as 0..n-1. Routines have no `sort_order` and list A–Z ignoring case.
- **Predefined sets** exist only while `populate_sets_type` is PREDEFINED_SETS (1), which needs at least one. Saving
  keeps the ids of sets that stay, so `training_log.routine_section_exercise_set_id` keeps pointing at them.
- **Copy** creates new rows at every level, keeping names, notes, order and values; the copy needs its own unique name.
- **Editing**: edit mode saves a whole routine on Done in one transaction. Removed exercises and days are deleted
  first, exercises that moved between days keep their row (and their predefined sets) and are moved in an order that
  never puts an exercise in a day twice, then new rows are inserted. Rows that keep their order keep their
  `sort_order` and new ones get MAX + 1; any reorder rewrites 0..n-1. A duplicate name changes nothing.

### Goal
`type_id` 0–14, `exercise_id` (**FK ↓ exercise**), `metric_weight`, `reps`, `unit`, `distance`, `duration_seconds`,
`start_date TEXT NULL`, `target_date TEXT NULL`, `sort_order`.
- **Validation**: every field shown for the goal type is > 0, and target ≥ start when both are set.
- **Changing the exercise**: allowed only to an exercise whose type supports the goal type (Detail §9).
- **Index**: `(exercise_id)`.

### Measurement / MeasurementRecord / MeasurementUnit
| Table | Columns | Keys and rules |
|---|---|---|
| MeasurementUnit | type 0–4, long_name, short_name | Seeded 1–6 (`kg`, `lbs`, `cm`, `in`, `%`, none) |
| Measurement | name, builtin_key TEXT NULL (seeded rows only; never cleared, because built-ins can't be renamed), unit_id, goal_type 0–3, goal_value REAL, custom, enabled, sort_order | **FK ✕ MeasurementUnit**: deleting a unit in use is refused |
| MeasurementRecord | measurement_id, date, time, value REAL > 0, comment NULL | **FK ↓ Measurement**. Index `(measurement_id, date)` |

Built-in measurements (`custom = 0`) can't be renamed. v1 shows the stored English name; `builtin_key` is kept for future translation (FR-020b). A unit change with
*Convert* rescales both the records and `goal_value` (Detail §10).

### Plate / Barbell
| Table | Columns | Keys and rules |
|---|---|---|
| Plate | weight 0.1–100, unit 0/1, count (even, > 0), enabled, colour, width_ratio 0.1–2, height_ratio 0.1–1 | Weight unique per unit |
| Barbell | weight 0–1000, unit 0/1, exercise_id | `exercise_id = 0` is the default bar, a sentinel, so no FK. App-level cascade on exercise delete. One row per (exercise, unit) |

Seeded bars: the default bar, plus the EZ curl bar (3 exercises) and trap bar presets ([seed-data.md](../../docs/seed-data.md)).

### ExerciseGraphFavourite
`group_id` (rows with the same group form one favourite), `exercise_id` (**FK ↓ exercise**), `graph_type_id`,
`sort_order`, `is_default`, **`time_period INTEGER NOT NULL DEFAULT 0`** (0 = 1 month, 1 = 3 months, 2 = 6 months,
3 = 1 year, 4 = all, 5 = custom), **`custom_start_date TEXT NULL`**, **`custom_end_date TEXT NULL`**.
- The three period columns implement the 2026-11-24 decision that favourites remember their period. They are added to
  Detail §3.1.
- Graphs no longer offer 1 month (design review 2026-12-17). The numbering stays FitNotes', so 0 is still valid in
  the database and in backups; the graph shows it as 3 months, and new favourites never store it (Detail §8).
- When a favourite's last exercise is deleted, the favourite is gone.

### RepMaxGridFavourite
`exercise_ids TEXT` and `rep_counts TEXT` (both comma-joined), `is_default`, `sort_order`. Deleting an exercise
removes its id from every list in the same transaction, and a favourite left with no exercises is deleted
(app-level cascade).

### settings (backup file only)
One row with one column per preference key in the Detail §14 registry. It is created only inside a backup copy, or in
the staging copy of a FitNotes import from that file's settings, never in the live database
([contracts/backup-file.md](contracts/backup-file.md), [contracts/fitnotes-import.md](contracts/fitnotes-import.md)).

## Relationships

```text
Category 1─* exercise 1─* training_log 1─0..1 Comment(owner_type 1)
                     ├─* RoutineSectionExercise *─1 RoutineSection *─1 Routine
                     │        1─* RoutineSectionExerciseSet 1─* training_log (SET NULL)
                     ├─* Goal
                     ├─* ExerciseGraphFavourite
                     ├─* Barbell (by value, 0 = default)
                     └─* RepMaxGridFavourite (by comma list)
Measurement *─1 MeasurementUnit;  Measurement 1─* MeasurementRecord
WorkoutComment, WorkoutTime: keyed by date only
```

## State transitions

### Set
```text
            routine apply / copy                save/update (values entered)
 (none) ──────────────────────────▶ PENDING ──────────────────────────────▶ LOGGED
   │       is_pending_update=1,                is_pending_update=0              │
   │       timer_auto_start=1                                                    │ tick complete
   │                                                                             ▼  (mark_sets_complete on)
   └── manual add ───────────────────────────────────────────────▶ LOGGED ──▶ COMPLETE (is_complete=1)
```
- An all-zero row is a **placeholder**. The next save on that day updates it instead of inserting a new row.
- The PR flag is recomputed when a set is saved, updated, deleted, moved or restored (Detail §12). A PENDING set is
  never a PR and is ignored by the recompute; it is evaluated on the PENDING → LOGGED transition.
- PENDING has no expiry: a pending set on a past date stays PENDING until it is logged or deleted.

### Workout timer
`IDLE → RUNNING` (manual start or auto-start rule) → `STOPPED` (manual or auto-stop), which saves a `WorkoutTime` row
on the date the timer started. Only a save can auto-start it; applying a routine (planned sets) never does.
*Cancel Timer* goes back to `IDLE` without saving, and so does a restore. The RUNNING state (`workout_date`,
`start_millis`) is kept in its own store outside every backup (`WorkoutTimerStore`).

### Rest timer
`IDLE → RUNNING (1..3600 s) → FINISHED` (alert) or `→ CANCELLED` (no sound). A start while running is ignored, a
duration outside 1..3600 is refused, and pause is stop followed by restart from the displayed seconds. A duration started
from the dialog becomes `rest_timer_seconds` when the exercise has no `default_rest_time`.

### Restore and import
```text
SELECTED → STAGED (copy next to the DB) → IDENTIFYING
   → (unreadable, not a backup, newer Lift Matrix, FitNotes missing a required column) REFUSED, copy deleted
   → CHOOSING (Lift Matrix | FitNotes) → (Cancel, here or in REPLACE's confirmation) copy deleted
   → PREPARING: older Lift Matrix → MIGRATING_COPY; FitNotes → CONVERTING_COPY (Detail §13.5)
       → (fail) FAILED, live DB untouched, copy deleted
   → REPLACE: PRS_RECOMPUTED (in the copy, when its settings track records) → READY
       → MARKER_WRITTEN → SWAPPING → PREFS_RESTORED → TIMER_STOPPED → MARKER_DELETED → RESTARTED
   → ADD: MERGING (one transaction on the live DB, PRs of touched exercises recomputed when the live settings track
       records) → (fail) ROLLED_BACK, copy deleted | COMMITTED → copy deleted → SUMMARY (no restart)
```
- The copy lives next to the database, so SWAPPING is one atomic rename.
- While the marker exists, the next launch settles the restore before the database opens: if the copy is still there
  the swap never happened and it rolls back; otherwise it finishes from PREFS_RESTORED (each step is safe to repeat).
- ADD never writes the marker. A copy found without a marker is deleted at launch, whatever state it reached.
- After PREPARING the copy is always a current-version Lift Matrix database with a `settings` row. REPLACE and ADD don't
  depend on the file's kind.
- ADD's matching and duplicate rules are in [contracts/backup-file.md](contracts/backup-file.md). The FitNotes
  conversion is in [contracts/fitnotes-import.md](contracts/fitnotes-import.md).

## Migration policy

- Version 1 is created from the `.sq` files, and seeding runs only here (Detail §3.4). Migrations never add, rename or
  remove built-in rows.
- Each later version ships a `.sqm` migration and a fixture database of the previous version in
  `shared/src/jvmTest/resources/fixtures/`.
- The upgrade test (fixture → current) is mandatory (Constitution, Testing & Quality Gates).
