# Contract: Share Workout text

Plain text handed to the Android share sheet. The behaviour and options are in Detail §4.7; the superset option is
removed.

```text
<Workout title with date>
[<start> - <end> (<1h 05m 09s>)]          ← Workout Time option
[Body weight: <value> <unit>]             ← Body Weight option
[Volume / Sets / Reps totals]             ← Total Workout options
[<workout comment>]                       ← Workout Comments option

** <Exercise name> **
[<exercise totals>]                       ← Total Exercise options
- 100.0 kg x 5 reps [PR] [<set comment>]
```

- **Unit strings**: `kg` and `lbs`. Each set uses the exercise's display unit.
- **Time range**: uses the device's 12- or 24-hour pattern. When the end is on a different date, ` MMM d` is added.
- **Options**: Personal Records, Workout Comments, Workout Time, Body Weight, Total Workout Volume/Sets/Reps and Total
  Exercise Volume/Sets/Reps. All are off by default.
- **Set counts**: totals use counted sets only (FR-061).
- **Test**: a golden-text test per option combination in `shared/commonTest`, with fixed locale and clock.
