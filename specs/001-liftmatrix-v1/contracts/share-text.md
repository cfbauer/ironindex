# Contract: Share Workout text

Plain text handed to the Android share sheet. The behaviour and options are in Detail §4.7; the superset option is removed.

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
- **Options**: Personal Records, Workout Comments, Workout Time, Body Weight, Total Workout Volume/Sets/Reps and Total Exercise Volume/Sets/Reps. All are off by default.
- **Set counts**: totals use counted sets only (FR-061).
- **Which sets**: only counted sets are printed. All-zero placeholders and planned (pending) sets are left out, and an exercise left with no sets is left out entirely. Totals use the same sets.
- **Set lines**: the type's fields in the order weight, reps, distance, time, joined with ` x `: `- 100.0 kg x 5 reps`, `- 5.0 km x 25m 00s`, `- 12 reps`, `- 1m 15s`. Weights, distances and body weight print one or two decimals in the
  locale's format. Durations print `1h 05m 09s`, `5m 00s` or `45s`.
- **Tags**: ` [PR]` with the Personal Records option. ` [<set comment>]` with the Workout Comments option, which also adds the workout comment line.
- **Totals**: one line, the enabled parts joined with `, ` (`Volume: 815.0 kg, Sets: 6, Reps: 21`). Volume is Σ weight × reps over weight-and-reps exercises, in the app-wide unit for the workout and the exercise's unit for an
  exercise. An exercise's Volume part needs a weight-and-reps exercise and its Reps part an exercise with reps.
- **Time range**: `<start> - <end> (<duration>)`; while the timer is running, just `<start> -`.
- **Words** (title, `reps`, `Body weight`, `Volume`, `Sets`, `Reps`, `PR`) come from string resources; unit strings and the duration format are fixed.
- **Test**: golden texts in `shared/commonTest` with fixed labels and times: all options off, each option on its own, and all on, plus the cross-midnight, running-timer and pounds cases.
