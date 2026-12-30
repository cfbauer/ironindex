# Contract: FitNotes backup import

Lift Matrix reads a FitNotes backup and converts it into a current-version Lift Matrix database: the *staging copy* of
Detail §13.2. *Replace all data* then swaps that copy in, and *Add workouts* merges it, by the same rules as an
Lift Matrix backup ([backup-file.md](backup-file.md)). The rules are in Detail §13.5. This contract adds the column
mapping and the guarantees that tests check. Lift Matrix never writes FitNotes files.

## Format

| Property | Value |
|---|---|
| Container | A plain SQLite 3 database, as written by FitNotes' own backup |
| Extension / MIME | `.fitnotes` / any. The picker accepts every file type, and the extension is never checked |
| Version seen | `PRAGMA user_version` 22 (FitNotes backup from 2026). The version is not checked: the file is accepted when it has the required columns |
| Size limit | 64 MB, as for a Lift Matrix backup |

## Identification

Identification happens in this order. Table and column names compare without regard to letter case.

1. The file is not SQLite or can't be read → refused as unreadable.
2. `Category`, `exercise` and `training_log` are not all present → refused: "not a Lift Matrix or FitNotes backup".
3. `Category` has a `builtin_key` column → Lift Matrix backup ([backup-file.md](backup-file.md)).
4. One of the required columns is missing (`Category.name`; `exercise.name`, `category_id`, `exercise_type_id`;
   `training_log.exercise_id`, `date`, `metric_weight`, `reps`) → refused: "this FitNotes backup can't be read",
   naming the missing column.
5. Otherwise → FitNotes backup.

## Conversion

A new database file, `<database>.restore-converting`, is created with the current schema and **no seed rows**
(`DatabaseFiles.create`, [platform-interfaces.md](platform-interfaces.md)), on one connection, so the FitNotes staging
copy can be attached to it as `fitnotes`. Each FitNotes table is then copied with `INSERT … SELECT` from the attached
file, keeping `_id`, in one transaction with foreign keys on; `PRAGMA foreign_key_check` must then be empty. The file
is detached and the new file moved over the staging copy in one atomic step. A column that is missing in the file takes the Lift Matrix
default. Rows are processed in `_id` order. Every dropped row is counted under its kind; the *Add workouts* summary
lists the kinds *Add* takes (Detail §13.2), not routines, goals, plates, bars or favourites.

**One row never fails an import.** The Lift Matrix schema enforces its rules with `CHECK`, `UNIQUE` and foreign-key
constraints, so a single row that breaks one would make its `INSERT … SELECT`, and the whole conversion, fail. Every
such row is therefore either fixed by a rule in the table below or dropped and counted. Only a missing required column
(Identification) or a file that can't be read refuses the import. Common rules for every table:

- **Names** (`Category`, `exercise`, `Routine`, `Measurement`) are trimmed. An already-taken name gets the first free
  "Name (2)". An empty name is replaced by the table's word ("Category", "Exercise", "Routine", "Measurement") and gets
  the first free "Category (2)" and so on. Names compare without regard to letter case.
- **Dates** (`training_log.date`, `WorkoutComment.date`, `WorkoutTime.workout_date`, `MeasurementRecord.date`) must be
  `yyyy-MM-dd`, or the row is dropped.
- **Values** (`metric_weight`, `reps`, `distance`, `duration_seconds`) below 0 drop the row.
- **Text** that must not be blank (`Comment.comment`, `WorkoutComment.comment`) is dropped when blank after trimming.
- **Flags** (0/1 columns such as `is_favourite`, `is_complete`, `enabled`, `is_default`): any non-zero value → 1.

| Lift Matrix table | From FitNotes | Rules |
|---|---|---|
| `Category` | `Category` | `name` trimmed; an empty or taken name gets the first free "Name (2)". `builtin_key` NULL. `colour` and `sort_order` as they are |
| `exercise` | `exercise` | `name` as for categories. `builtin_key` NULL. `exercise_type_id` outside 0–9 → 0. `weight_unit_id` outside 0–2 → 0. `default_graph_id` outside 0–13 → NULL. `default_rest_time` outside 1–3600 → NULL. `weight_increment` as REAL; 0 or below → NULL (the global default). Rows of a missing category are dropped |
| `training_log` | `training_log` | `unit` outside 2–5 → 2. `routine_section_exercise_set_id` 0 or naming a missing row → NULL. `metric_weight`, `distance` as REAL. `is_personal_record` is set by the recompute. `is_personal_record_first` dropped. Rows of a missing exercise are dropped |
| `Comment` | `Comment` | Only `owner_type_id` 1 on an existing set. For a set with several, the highest `_id` is kept. A `comment` blank after trimming is dropped |
| `WorkoutComment` | `WorkoutComment` | One row per date: the comments are joined in `_id` order, separated by `\n\n`, keeping the first comment's `_id`. Empty ones are dropped |
| `WorkoutTime` | `WorkoutTime` | One row per `workout_date`, keeping the highest `_id`. An empty start or end → NULL |
| `Routine`, `RoutineSection` | same | Routine `name` as for categories (routines are unique by name in the app). Sections of a missing routine are dropped |
| `RoutineSectionExercise` | same | Rows of a missing section or exercise are dropped. A second row for the same (section, exercise) is dropped. `populate_sets_type` outside 0–2 → 0; 1 with no predefined sets → 0 |
| `RoutineSectionExerciseSet` | same | Rows of a missing routine exercise, or with a value below 0, are dropped; `unit` outside 2–5 → 2 |
| `Goal` | `Goal` | `title` dropped. `unit` outside 2–5 → 2 (FitNotes stores 0, which Lift Matrix refuses). A `target_date` before `start_date` → NULL, keeping the goal. Rows are dropped when `type_id` is outside 0–14, the exercise is missing, a value is below 0, or a field the goal type shows is 0 ([data-model.md](../data-model.md) `Goal` validation) |
| `MeasurementUnit` | `MeasurementUnit` | As they are (ids 1–6 are the seeded units); `type` outside 0–4 → 4 (custom) |
| `Measurement` | `Measurement` | `custom` 0 and the name of a seeded measurement → that measurement's `builtin_key`. Any other `custom` 0 → `custom` 1. `name` as for categories. `goal_type` outside 0–3 → 0. Rows of a missing unit are dropped |
| `MeasurementRecord` | `MeasurementRecord`, `BodyWeight` | Records with `value` ≤ 0 or a missing measurement are dropped. `BodyWeight` rows add Bodyweight records (`body_weight_metric` kg, converted to lbs when the Bodyweight measurement's `unit_id` is 3, the seeded lbs unit, else kept as kg) and Body Fat records (`body_fat` > 0) at `00:00:00`, only on dates with no record for that measurement. Their `_id`s follow the largest FitNotes `MeasurementRecord._id`, so a dropped record's id is never reused |
| `Plate` | `Plate` | Rows outside the [data-model.md](../data-model.md) `Plate` rules (Detail §11 plate validation: weight 0.1–100, count above 0 and even, width ratio 0.1–2, height ratio 0.1–1, `unit` 0 or 1) are dropped. A second plate with the same weight and unit is dropped, keeping the highest `_id` |
| `Barbell` | `Barbell` | Rows whose `exercise_id` is not 0 and names a missing exercise, whose `weight` is outside 0–1000 or whose `unit` is not 0 or 1, are dropped. One bar per (`exercise_id`, `unit`), keeping the highest `_id` ([data-model.md](../data-model.md) `Barbell`) |
| `ExerciseGraphFavourite` | same | `graph_type_id` outside 0–13 or a missing exercise → dropped. `time_period` outside 0–4 → 0. `custom_start_date` and `custom_end_date` NULL |
| `RepMaxGridFavourite` | same | `exercise_ids` keeps only existing exercises; if none are left the row is dropped. An empty `rep_counts` (all reps) is kept |
| — | `WorkoutGroup`, `WorkoutGroupExercise` | Dropped (out of scope) |
| — | `android_metadata`, `sqlite_sequence` | Not copied. `sqlite_sequence` follows the inserted ids |
| `settings` | `settings` | Mapped below |

Personal records are then recomputed in the staging copy when the mapped `track_personal_records` is on (Detail §12,
§13.2).

## Settings mapping

The first row of FitNotes' `settings` table is mapped into the staging copy's `settings` row. A value that is missing,
NULL or outside the Lift Matrix key's choices is left out, so that key resets to its default on *Replace all data*.
The tutorial flags are turned off, as for a Lift Matrix backup.

| FitNotes column | Lift Matrix key | Value |
|---|---|---|
| `metric` | `unit_system` | 1 → `METRIC`, 0 → `IMPERIAL` |
| `first_day_of_week` | `first_day_of_week` | `java.util.Calendar` numbering: 2 → 1 (Monday), 1 → 7 (Sunday), 7 → 6 (Saturday); any other value → unset |
| `app_theme_id` | `app_theme` | 0 → `LIGHT`, 1 → `DARK`; any other value → default |
| `category_sort_order` | `category_sort_order` | 0 → `MANUAL`, 1 → `ALPHABETICAL` |
| `weight_increment` | `weight_increment` | Kept only if it is one of the allowed increments (Detail §14) |
| `rest_timer_seconds` | `rest_timer_seconds` | 1–3600 |
| `rest_timer_volume` | `rest_timer_volume` | 0–1 |
| `estimated_1rm_max_reps_to_include` | same | Integer ≥ 0 |
| `exercise_list_detail_type_id` | `exercise_list_show_details_type` | Within Lift Matrix's range |
| `measurement_show_in_workout_log` | `measurement_tracker_show_in_workout_log` | 0/1 |
| `workout_timer_auto_start_enabled`, `workout_timer_auto_stop_enabled` | `workout_time_auto_start_enabled`, `workout_time_auto_stop_enabled` | 0/1 |
| `track_personal_records`, `mark_sets_complete`, `auto_select_next_set`, `keep_screen_on`, `rest_timer_vibrate`, `rest_timer_sound`, `rest_timer_auto_start`, `graph_show_points`, `graph_show_trend_line`, `graph_start_at_zero`, `estimated_1rm_max_apply_to_graph`, `category_show_colours`, `home_screen_skip_empty_dates` | same name | 0/1 |

Not mapped (left at the Lift Matrix default): `selected_navigation_item_id`, `body_weight_increment`,
`body_weight_goal`, `body_weight_goal_weight`, `body_weight_show_in_workout_log`, `measurement_tracker_initial_load`,
`workout_graph_default_graph_type`, `workout_graph_default_time_period`, `analysis_breakdown_breakdown_type`,
`analysis_breakdown_time_period`, `home_screen_limit_type_id`, `home_screen_limit_value`,
`home_screen_category_visibility_id`, `calendar_detail_visible`, `calendar_category_dots_visible`,
`calendar_navigation_bar_visible`, `calendar_history_category_dots_visible`, `calendar_history_category_names_visible`
and `calendar_history_sets_visible`. Their encodings differ from Lift Matrix's, or Lift Matrix has no such setting (the
calendar's display switches were removed on 2026-12-19).

Confirmed on 2026-12-09 against three FitNotes exports of the same data with different settings:

- `metric`: 0 = imperial, 1 = metric.
- `first_day_of_week`: 2 = Monday, 7 = Saturday. This is `java.util.Calendar` numbering, so Sunday is 1.
- `app_theme_id`: 1 = dark, 0 = light.
- `category_sort_order`: 0 = manual, 1 = alphabetical.

Switching FitNotes to metric leaves measurement units as they were (Bodyweight stays lbs). The import therefore
takes each measurement's unit from its own row, never from `metric`.

## Guarantees

| Input | Result | Live data |
|---|---|---|
| FitNotes file with the required columns | Converted, then *Replace all data* or *Add workouts* | Replaced or added to |
| FitNotes file missing a required column | Refused, naming the column | Unchanged; the staging copy is deleted |
| Conversion throws (for example the disk is full) | Refused with the reason | Unchanged; the staging copy and the conversion file are deleted |
| Larger than 64 MB, or the document can't be opened | Refused: "couldn't be read" | Unchanged |

## Tests

- **Fixture:** `FitNotesFixture.kt` (shared tests and the device test `ImportTest`) builds a FitNotes database at test time from the version 22 DDL in
  the appendix, with synthetic data. No fixture file is committed. It has a row for every rule in the conversion table: unit 0 sets, routine id
  0, orphaned comments, two workout comments on one date, a `BodyWeight` row, a workout group, an empty `rep_counts`,
  a lbs Bodyweight measurement, and a settings row. A real user's backup is never committed.
- **Value for value (SC-011):** after *Replace all data*, every kept row equals its source row after the rules above.
  The dropped counts equal the fixture's planted cases.
- **Every constraint has a rule:** for each `CHECK`, `UNIQUE` and foreign key in the schema (read from
  `sqlite_master` of a fresh database, so a constraint added later is caught), the fixture has a row that breaks it,
  and the conversion fixes or drops that row and still succeeds. A constraint with no planted row fails the test.
- **Missing columns:** a copy of the fixture with each optional table or column removed still converts. A copy with
  each required column removed is refused, and the live database's bytes are unchanged.
- **Settings:** every row of the mapping table, including the values that are out of range.
- **Add twice (SC-012):** adding the fixture twice leaves the second summary with 0 added. Adding it to a fresh install
  gives the same sets, set comments, workout comments and workout times as *Replace all data*, compared by date,
  exercise name and values (the seeded exercises take sets whose name and type match).

## Appendix: FitNotes version 22 schema

Taken from a FitNotes backup (`PRAGMA user_version` 22) with the `sqlite3` `.schema` command, minus `sqlite_sequence`.
The fixture builder uses it as it is. It is the file's structure only, with no user data.

```sql
CREATE TABLE android_metadata (locale TEXT);
CREATE TABLE Category(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, colour INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0);
CREATE TABLE exercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, category_id INTEGER NOT NULL, exercise_type_id INTEGER NOT NULL DEFAULT 0, notes TEXT, weight_increment INTEGER, default_graph_id INTEGER, default_rest_time INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0, is_favourite INTEGER NOT NULL DEFAULT 0);
CREATE TABLE training_log (_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, date DATE NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, routine_section_exercise_set_id INTEGER NOT NULL DEFAULT 0, timer_auto_start INTEGER NOT NULL DEFAULT 0, is_personal_record INTEGER NOT NULL DEFAULT 0, is_personal_record_first INTEGER NOT NULL DEFAULT 0, is_complete INTEGER NOT NULL DEFAULT 0, is_pending_update INTEGER NOT NULL DEFAULT 0, distance INTEGER NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0);
CREATE TABLE Routine(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, notes TEXT);
CREATE TABLE RoutineSection(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_id INTEGER NOT NULL, name TEXT NOT NULL, sort_order INTEGER NOT NULL DEFAULT '0');
CREATE TABLE RoutineSectionExercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_id INTEGER NOT NULL, exercise_id INTEGER NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0, populate_sets_type INTEGER NOT NULL DEFAULT 0);
CREATE TABLE RoutineSectionExerciseSet(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_exercise_id INTEGER NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0, distance INTEGER NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0, unit INTEGER NOT NULL DEFAULT 0);
CREATE TABLE Comment (_id INTEGER PRIMARY KEY AUTOINCREMENT, date DATE NOT NULL, owner_type_id INTEGER NOT NULL, owner_id INTEGER NOT NULL, comment TEXT NOT NULL);
CREATE TABLE BodyWeight (_id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, body_weight_metric REAL NOT NULL, body_fat REAL NOT NULL, comments TEXT);
CREATE TABLE WorkoutGroup (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, date TEXT NOT NULL, colour INTEGER NOT NULL, routine_section_id INTEGER, auto_jump_enabled INTEGER NOT NULL DEFAULT 1, rest_timer_auto_start_enabled INTEGER NOT NULL DEFAULT 0);
CREATE TABLE WorkoutGroupExercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, routine_section_id INTEGER NOT NULL, workout_group_id INTEGER NOT NULL);
CREATE TABLE ExerciseGraphFavourite(_id INTEGER PRIMARY KEY AUTOINCREMENT, group_id INTEGER NOT NULL, exercise_id INTEGER NOT NULL, graph_type_id INTEGER NOT NULL DEFAULT 0, time_period INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0, is_default INTEGER NOT NULL DEFAULT 0);
CREATE TABLE Goal (_id INTEGER PRIMARY KEY AUTOINCREMENT, type_id INTEGER NOT NULL, exercise_id INTEGER NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL, title TEXT, target_date TEXT, sort_order INTEGER NOT NULL DEFAULT 0, distance INTEGER NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0, start_date TEXT);
CREATE TABLE Barbell (_id INTEGER PRIMARY KEY AUTOINCREMENT, weight REAL NOT NULL, unit INTEGER NOT NULL DEFAULT 0, exercise_id INTEGER NOT NULL DEFAULT 0);
CREATE TABLE Plate (_id INTEGER PRIMARY KEY AUTOINCREMENT, weight REAL NOT NULL, unit INTEGER NOT NULL DEFAULT 0, count INTEGER NOT NULL DEFAULT 0, enabled INTEGER NOT NULL DEFAULT 0, colour INTEGER NOT NULL DEFAULT 0, width_ratio REAL NOT NULL DEFAULT 1, height_ratio REAL NOT NULL DEFAULT 1);
CREATE TABLE WorkoutComment (_id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, comment TEXT NOT NULL);
CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY AUTOINCREMENT, type INTEGER NOT NULL DEFAULT 0, long_name TEXT NOT NULL, short_name TEXT NOT NULL);
CREATE TABLE Measurement (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, unit_id INTEGER NOT NULL DEFAULT 0, goal_type INTEGER NOT NULL DEFAULT 0, goal_value REAL NOT NULL DEFAULT 0, custom INTEGER NOT NULL DEFAULT 0, enabled INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0);
CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY AUTOINCREMENT, measurement_id INTEGER NOT NULL, date TEXT NOT NULL, time TEXT NOT NULL, value REAL NOT NULL, comment TEXT);
CREATE TABLE RepMaxGridFavourite (_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_ids TEXT NOT NULL, rep_counts TEXT NOT NULL, is_default INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0);
CREATE TABLE WorkoutTime (_id INTEGER PRIMARY KEY AUTOINCREMENT, workout_date TEXT NOT NULL, start_date_time TEXT NOT NULL, end_date_time TEXT NOT NULL);
CREATE TABLE settings (_id INTEGER PRIMARY KEY AUTOINCREMENT, metric INTEGER NOT NULL DEFAULT 0, first_day_of_week INTEGER NOT NULL DEFAULT 0, selected_navigation_item_id INTEGER NOT NULL DEFAULT 0, weight_increment INTEGER NOT NULL DEFAULT 0, body_weight_increment INTEGER, body_weight_goal INTEGER, body_weight_goal_weight INTEGER, body_weight_show_in_workout_log INTEGER, estimated_1rm_max_reps_to_include INTEGER, estimated_1rm_max_apply_to_graph INTEGER, track_personal_records INTEGER, mark_sets_complete INTEGER, auto_select_next_set INTEGER, keep_screen_on INTEGER, graph_show_points INTEGER, graph_show_trend_line INTEGER, graph_start_at_zero INTEGER, rest_timer_seconds INTEGER, rest_timer_vibrate INTEGER, rest_timer_sound INTEGER, rest_timer_volume INTEGER, rest_timer_auto_start INTEGER, calendar_detail_visible INTEGER, calendar_category_dots_visible INTEGER, calendar_navigation_bar_visible INTEGER, calendar_history_category_dots_visible INTEGER, calendar_history_category_names_visible INTEGER, calendar_history_sets_visible INTEGER, category_sort_order INTEGER, category_show_colours INTEGER, measurement_tracker_initial_load INTEGER, measurement_show_in_workout_log INTEGER, workout_graph_default_graph_type INTEGER, workout_graph_default_time_period INTEGER, analysis_breakdown_breakdown_type INTEGER, analysis_breakdown_time_period INTEGER, exercise_list_detail_type_id INTEGER, workout_timer_auto_start_enabled INTEGER, workout_timer_auto_stop_enabled INTEGER, home_screen_limit_type_id INTEGER, home_screen_limit_value INTEGER, home_screen_category_visibility_id INTEGER, home_screen_skip_empty_dates INTEGER, app_theme_id INTEGER);
```
