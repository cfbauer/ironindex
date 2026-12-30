# Lift Matrix seed data

What a fresh Lift Matrix database contains before the user adds anything: the default exercises (most of this
document), then the categories, measurements, measurement units, bars and plates ([other seed tables](#other-seed-tables)).
The schema is in [`liftmatrix-spec.md`](liftmatrix-spec.md) (section 3).

## How it is created

- Inserted only when a **new database** is created. Seeding does not run on upgrades or restores, so an existing database
  never gets these rows added.
- One transaction, one `INSERT` per exercise, in the order below. `exercise._id` is `AUTOINCREMENT`, so the first row is id 1 and
  ids follow the list order (1 to 102). The Category rows must exist first: the exercise `category_id` values are the seeded
  category ids 1 to 11 (`liftmatrix-spec.md` section 5).
- Only `name`, `builtin_key`, `category_id` and `exercise_type_id` are written. Every other column takes its default: `notes` NULL,
  `weight_increment` NULL, `default_graph_id` NULL, `default_rest_time` NULL, `weight_unit_id` 0 (use the app-wide unit),
  `is_favourite` 0.
- Exercise type ids: 0 = Weight and reps, 1 = Distance and time, 2 = Weight and distance, 7 = Reps, 9 = Time.
- **Built-in key.** Every seeded exercise and category gets a `builtin_key`: its English name in lower snake case
  (`Barbell Flat Bench Press` → `barbell_flat_bench_press`, `EZ Bar Curl` → `ez_bar_curl`). v1 shows the
  stored English `name`; the key stays stable so a later release can show a translated name, falling back to `name`.
  When the user renames an exercise or category, the key is cleared and their name is shown from then on.
- **No later additions.** Migrations MUST NOT add, rename or remove built-in exercises or categories. The list is fixed
  at the moment a database is created, so users never see exercises appear unexpectedly.

## Summary

102 exercises: 89 weight and reps, 8 distance and time, 1 weight and distance, 2 reps, 2 time.

| Category | Category id | Exercises | Seed ids |
|---|---|---|---|
| Shoulders | 1 | 16 | 1 to 16 |
| Triceps | 2 | 10 | 17 to 26 |
| Biceps | 3 | 10 | 27 to 36 |
| Chest | 4 | 11 | 37 to 47 |
| Back | 5 | 17 | 48 to 64 |
| Quads | 6 | 8 | 65 to 72 |
| Hamstrings | 7 | 5 | 73 to 77 |
| Glutes | 8 | 3 | 78 to 80 |
| Calves | 9 | 4 | 81 to 84 |
| Abs | 10 | 9 | 85 to 93 |
| Cardio | 11 | 9 | 94 to 102 |

## The list

Columns: seed id (insert order), name, exercise type.

**Naming convention.** Equipment first, then the movement
(`Dumbbell Lateral Raise`, `Cable Rope Pushdown`), with no hyphens or parentheses. Bodyweight movements with no
equipment use the movement alone (`Pull Up`, `Crunch`, `Plank`), and cardio uses the activity name (`Treadmill Running`).
User-created exercises are not checked against this convention.

### Shoulders (category 1)

| Id | Name | Type |
|---|---|---|
| 1 | Barbell Overhead Press | Weight and reps |
| 2 | Dumbbell Seated Shoulder Press | Weight and reps |
| 3 | Dumbbell Lateral Raise | Weight and reps |
| 4 | Dumbbell Front Raise | Weight and reps |
| 5 | Barbell Push Press | Weight and reps |
| 6 | Barbell Behind The Neck Press | Weight and reps |
| 7 | Machine Shoulder Press | Weight and reps |
| 8 | Dumbbell Seated Lateral Raise | Weight and reps |
| 9 | Machine Lateral Raise | Weight and reps |
| 10 | Dumbbell Rear Delt Raise | Weight and reps |
| 11 | Machine Rear Delt Fly | Weight and reps |
| 12 | Dumbbell Arnold Press | Weight and reps |
| 13 | Dumbbell One Arm Standing Press | Weight and reps |
| 14 | Cable Face Pull | Weight and reps |
| 15 | Log Press | Weight and reps |
| 16 | Smith Machine Overhead Press | Weight and reps |

### Triceps (category 2)

| Id | Name | Type |
|---|---|---|
| 17 | Barbell Close Grip Bench Press | Weight and reps |
| 18 | Cable V Bar Pushdown | Weight and reps |
| 19 | Parallel Bar Triceps Dip | Weight and reps |
| 20 | Barbell Lying Triceps Extension | Weight and reps |
| 21 | Cable Rope Pushdown | Weight and reps |
| 22 | Cable Overhead Triceps Extension | Weight and reps |
| 23 | EZ Bar Skullcrusher | Weight and reps |
| 24 | Dumbbell Overhead Triceps Extension | Weight and reps |
| 25 | Ring Dip | Weight and reps |
| 26 | Smith Machine Close Grip Bench Press | Weight and reps |

### Biceps (category 3)

| Id | Name | Type |
|---|---|---|
| 27 | Barbell Curl | Weight and reps |
| 28 | EZ Bar Curl | Weight and reps |
| 29 | Dumbbell Curl | Weight and reps |
| 30 | Dumbbell Seated Incline Curl | Weight and reps |
| 31 | Machine Curl | Weight and reps |
| 32 | Dumbbell Hammer Curl | Weight and reps |
| 33 | Cable Curl | Weight and reps |
| 34 | EZ Bar Preacher Curl | Weight and reps |
| 35 | Dumbbell Concentration Curl | Weight and reps |
| 36 | Dumbbell Preacher Curl | Weight and reps |

### Chest (category 4)

| Id | Name | Type |
|---|---|---|
| 37 | Barbell Flat Bench Press | Weight and reps |
| 38 | Dumbbell Flat Bench Press | Weight and reps |
| 39 | Barbell Incline Bench Press | Weight and reps |
| 40 | Barbell Decline Bench Press | Weight and reps |
| 41 | Dumbbell Incline Bench Press | Weight and reps |
| 42 | Dumbbell Flat Fly | Weight and reps |
| 43 | Dumbbell Incline Fly | Weight and reps |
| 44 | Cable Crossover | Weight and reps |
| 45 | Machine Incline Chest Press | Weight and reps |
| 46 | Machine Decline Chest Press | Weight and reps |
| 47 | Machine Fly | Weight and reps |

### Back (category 5)

| Id | Name | Type |
|---|---|---|
| 48 | Barbell Deadlift | Weight and reps |
| 49 | Trap Bar Deadlift | Weight and reps |
| 50 | Barbell Sumo Deadlift | Weight and reps |
| 51 | Pull Up | Weight and reps |
| 52 | Chin Up | Weight and reps |
| 53 | Neutral Grip Chin Up | Weight and reps |
| 54 | Dumbbell Row | Weight and reps |
| 55 | Barbell Row | Weight and reps |
| 56 | Barbell Pendlay Row | Weight and reps |
| 57 | Cable Lat Pulldown | Weight and reps |
| 58 | Machine Row | Weight and reps |
| 59 | Cable Seated Row | Weight and reps |
| 60 | T Bar Row | Weight and reps |
| 61 | Barbell Shrug | Weight and reps |
| 62 | Cable Straight Arm Pushdown | Weight and reps |
| 63 | Barbell Rack Pull | Weight and reps |
| 64 | Barbell Good Morning | Weight and reps |

### Quads (category 6)

| Id | Name | Type |
|---|---|---|
| 65 | Barbell Squat | Weight and reps |
| 66 | Barbell Front Squat | Weight and reps |
| 67 | Machine Leg Press | Weight and reps |
| 68 | Machine Hack Squat | Weight and reps |
| 69 | Machine Leg Extension | Weight and reps |
| 70 | Dumbbell Walking Lunge | Weight and reps |
| 71 | Dumbbell Standing Lunge | Weight and reps |
| 72 | Dumbbell Rear Leg Elevated Split Squat | Weight and reps |

### Hamstrings (category 7)

| Id | Name | Type |
|---|---|---|
| 73 | Barbell Romanian Deadlift | Weight and reps |
| 74 | Barbell Stiff Legged Deadlift | Weight and reps |
| 75 | Machine Seated Leg Curl | Weight and reps |
| 76 | Machine Lying Leg Curl | Weight and reps |
| 77 | Glute Ham Raise | Weight and reps |

### Glutes (category 8)

| Id | Name | Type |
|---|---|---|
| 78 | Barbell Glute Bridge | Weight and reps |
| 79 | Kettlebell Swing | Weight and reps |
| 80 | Cable Glute Kickback | Weight and reps |

### Calves (category 9)

| Id | Name | Type |
|---|---|---|
| 81 | Machine Standing Calf Raise | Weight and reps |
| 82 | Machine Seated Calf Raise | Weight and reps |
| 83 | Machine Donkey Calf Raise | Weight and reps |
| 84 | Barbell Calf Raise | Weight and reps |

### Abs (category 10)

| Id | Name | Type |
|---|---|---|
| 85 | Ab Wheel Rollout | Weight and reps |
| 86 | Cable Crunch | Weight and reps |
| 87 | Crunch | Weight and reps |
| 88 | Machine Crunch | Weight and reps |
| 89 | Decline Crunch | Weight and reps |
| 90 | Hanging Knee Raise | Reps |
| 91 | Hanging Leg Raise | Reps |
| 92 | Plank | Time |
| 93 | Side Plank | Time |

### Cardio (category 11)

| Id | Name | Type |
|---|---|---|
| 94 | Cycling | Distance and time |
| 95 | Walking | Distance and time |
| 96 | Rowing Machine | Distance and time |
| 97 | Stationary Bike | Distance and time |
| 98 | Swimming | Distance and time |
| 99 | Treadmill Running | Distance and time |
| 100 | Outdoor Running | Distance and time |
| 101 | Elliptical Trainer | Distance and time |
| 102 | Sled Drag | Weight and distance |

## Notes

- Hanging Knee Raise and Hanging Leg Raise are the only built-in *Reps* exercises, Plank and Side Plank the only *Time*
  exercises, and Sled Drag the only *Weight and distance* exercise.
- The schema does not prevent duplicate names, but this list has none (all 102 names are unique).

## Other seed tables

All of these are created with the tables when a **new database** is made, like the exercises.

### Categories

| Id | Name | Colour |
|---|---|---|
| 1 | Shoulders | #8E44AD |
| 2 | Triceps | #27AE60 |
| 3 | Biceps | #F39C12 |
| 4 | Chest | #C0392B |
| 5 | Back | #2980B9 |
| 6 | Quads | #54B2B6 |
| 7 | Hamstrings | #16A085 |
| 8 | Glutes | #E67E22 |
| 9 | Calves | #8D6E63 |
| 10 | Abs | #F1C40F |
| 11 | Cardio | #607D8B |

All with `sort_order` 0 (so alphabetical or id order until the user reorders). Colours are stored as signed ARGB ints with
alpha FF. All seeded colours come from the same 20-colour palette that user-created categories pick from, in
`liftmatrix-spec.md` section 5.

### Measurements

| Id | Name | Key | Enabled | Unit (metric / imperial) |
|---|---|---|---|---|
| 1 | Bodyweight | `bodyweight` | yes | kg / lbs |
| 2 | Body Fat | `body_fat` | yes | % |
| 3 | Neck | `neck` | no | cm / in |
| 4 | Shoulders | `shoulders` | no | cm / in |
| 5 | Chest | `chest` | no | cm / in |
| 6 | Waist | `waist` | no | cm / in |
| 7 | Hips | `hips` | no | cm / in |
| 8 | Upper Arm (Right) | `upper_arm_right` | no | cm / in |
| 9 | Upper Arm (Left) | `upper_arm_left` | no | cm / in |
| 10 | Forearm (Right) | `forearm_right` | no | cm / in |
| 11 | Forearm (Left) | `forearm_left` | no | cm / in |
| 12 | Thigh (Right) | `thigh_right` | no | cm / in |
| 13 | Thigh (Left) | `thigh_left` | no | cm / in |
| 14 | Calf (Right) | `calf_right` | no | cm / in |
| 15 | Calf (Left) | `calf_left` | no | cm / in |

All built-in (`custom` 0), goal None, `sort_order` 0. Each gets a `builtin_key` (the Key column), its English name in lower snake case, kept for future translation. Built-in measurements can't be renamed, so the key is never cleared. Units are seeded metric (kg, cm). The unit system picked in the
first-launch welcome dialog sets them: Imperial switches Bodyweight to lbs and the girths to in. After that they change only
per measurement (`liftmatrix-spec.md` section 10).

### Measurement units

| Id | Type | Name | Abbreviation |
|---|---|---|---|
| 1 | 0 none | (empty) | (empty) |
| 2 | 1 weight | Kilograms | kg |
| 3 | 1 weight | Pounds | lbs |
| 4 | 2 length | Centimetres | cm |
| 5 | 2 length | Inches | in |
| 6 | 3 percent | Percent | % |

User-created units get type 4 (custom). Conversions exist only between 2 and 3 (×2.20462) and between 4 and 5 (×0.393701).

### Bars

| Unit | Weight | Exercise |
|---|---|---|
| Kg (0) | 20.0 | none (default bar) |
| Lbs (1) | 45.0 | none (default bar) |
| Kg (0) | 10.0 | EZ Bar Curl, EZ Bar Skullcrusher, EZ Bar Preacher Curl (EZ curl bar) |
| Lbs (1) | 25.0 | EZ Bar Curl, EZ Bar Skullcrusher, EZ Bar Preacher Curl (EZ curl bar) |
| Kg (0) | 25.0 | Trap Bar Deadlift (trap bar) |
| Lbs (1) | 55.0 | Trap Bar Deadlift (trap bar) |

Bars are stored one row per exercise and unit, so the EZ curl bar is three rows per unit. Users can change any bar weight
to match their own equipment.

### Plates

Count is the total owned, both sides of the bar. Width and height are relative to the 20 kg / 45 lb plate.

**Kg (unit 0)**

| Weight | Count | Enabled | Colour | Width ratio | Height ratio |
|---|---|---|---|---|---|
| 50 kg | 20 | no | #2C3E50 | 1.5 | 1 |
| 25 kg | 20 | yes | #C0392B | 1.2 | 1 |
| 20 kg | 20 | yes | #2980B9 | 1 | 1 |
| 15 kg | 20 | yes | #F39C12 | 0.75 | 1 |
| 10 kg | 20 | yes | #27AE60 | 0.75 | 1 |
| 5 kg | 20 | yes | #E74C3C | 0.5 | 0.5 |
| 2.5 kg | 20 | yes | #7F8C8D | 0.35 | 0.35 |
| 1.25 kg | 20 | yes | #7F8C8D | 0.25 | 0.25 |
| 1 kg | 20 | no | #7F8C8D | 0.25 | 0.25 |
| 0.5 kg | 20 | no | #7F8C8D | 0.15 | 0.2 |
| 0.25 kg | 20 | no | #7F8C8D | 0.15 | 0.15 |

**Lbs (unit 1)**

| Weight | Count | Enabled | Colour | Width ratio | Height ratio |
|---|---|---|---|---|---|
| 100 lb | 20 | no | #2C3E50 | 1.5 | 1 |
| 55 lb | 20 | no | #C0392B | 1.2 | 1 |
| 45 lb | 20 | yes | #2980B9 | 1 | 1 |
| 35 lb | 20 | yes | #F39C12 | 0.75 | 1 |
| 25 lb | 20 | yes | #27AE60 | 0.75 | 1 |
| 10 lb | 20 | yes | #E74C3C | 0.5 | 0.5 |
| 5 lb | 20 | yes | #7F8C8D | 0.35 | 0.35 |
| 2.5 lb | 20 | yes | #7F8C8D | 0.25 | 0.25 |
| 1.25 lb | 20 | yes | #7F8C8D | 0.2 | 0.2 |
| 1 lb | 20 | no | #7F8C8D | 0.2 | 0.2 |
| 0.5 lb | 20 | no | #7F8C8D | 0.15 | 0.15 |
| 0.25 lb | 20 | no | #7F8C8D | 0.1 | 0.1 |
