# IronIndex design brief: round 2

The first board (Volt / Ultraviolet, dark-first, Roboto Flex, three screens) is a strong direction, so keep it. This brief lines it up with the product spec, so the designs can be built as drawn. Where this brief and the current board
disagree, follow the brief.

## The product in one paragraph

IronIndex is an offline Android workout log for one person. It has no account, no social features and no coaching.
People use it in the gym between sets, often one-handed, sweaty, in poor light, with the phone on a bench. Every screen should get out of the way and favor simplicity. Logging a set that repeats last session should take two taps: open the exercise (the fields
are already filled from last time), then Save. Data comes first and decoration second.

## Platform and style

- Android 10 and later, using the latest Material 3 (Expressive) components and motion.
- **Both themes are required.**
  - Dark is the hero, and the current palette is right for it.
  - Light is also needed, because the spec's default theme today is Light. Design a light board with the same roles.
  - Every text colour must clear 4.5:1 contrast in **both** themes.
- **Colour roles** (keep these): Volt for actions, Ultraviolet for data emphasis and personal records, Ember for delete and error only, and near-black surfaces in dark.
- **Category colours.** The 11 workout categories each have a fixed colour (table below), shown as a dot or strip next
  to exercises. Several are dark, for example Abs #2C3E50 and Back #2980B9, and will disappear on near-black. Propose
  how category colour reads in dark mode. Options include a lighter tint, a ring, or a dot on a raised chip. Any non-text mark needs at least 3:1 contrast against its background.

| Category | Colour | Category | Colour |
|---|---|---|---|
| Shoulders | #8E44AD | Hamstrings | #16A085 |
| Triceps | #27AE60 | Glutes | #E67E22 |
| Biceps | #F39C12 | Calves | #8D6E63 |
| Chest | #C0392B | Abs | #2C3E50 |
| Back | #2980B9 | Cardio | #607D8B |
| Quads | #54B2B6 | | |

- **Type**: Roboto Flex is fine. The big narrow numbers must still fit when the system font size is 200% (see
  Accessibility).

## Accessibility rules (release gate, not optional)

1. **Touch targets** are at least 48 × 48 dp, including the − / + steppers, set rows, chips and the comment icon.
2. **Text scaling**: text scales to 200% with no clipping or overlap. Show one screen at 200% to prove the layout
   holds. Wrapping and growing are fine, and truncating weights or reps is not.
3. **Contrast**: 4.5:1 for text, and 3:1 for icons, dots and other non-text marks, in both themes.
4. **Colour is never the only signal.**
   - A personal record always shows the trophy icon (or a "PR" label), not only a violet highlight.
   - A completed set shows a tick.
   - A pending set (planned by a routine but not yet done) shows a distinct outline or label.
   - A category shows its name, or the dot has a screen-reader label.
5. **Reordering without dragging**: anything that can be dragged to reorder also needs *Move up / Move down* in its
   menu.
6. **Screen readers**: every icon-only button needs an obvious label, for example "Add set comment" or "Start rest
   timer".

## Default state for the main designs

Pending sets and the completion tick are minor, optional features. *Mark sets complete* is off by default, and most
people won't use routines heavily. So the main Home and logging screens show only ordinary logged sets: **no
checkmarks, no completion checkboxes and no pending styling**. Show pending sets and the tick once each, in the small
variants listed under Deliverables, not on the hero screens.

## Screen 1: Daily exercise list (Home)

What is already on the board and stays: previous and next day arrows, the summary row, one card per exercise with
aligned set rows, the PR highlight, and *Add exercise*.

Must also show:
- **Navigation bar**: a Material 3 Expressive navigation bar at the bottom, with an icon and a visible label for each
  destination.
  - Release 1 has three destinations: **Today**, **Calendar** and **Settings**.
  - Later updates insert **Progress** and **Body** before Settings, for five in all. Show the release 1 bar, plus a
    small note of the five-item version.
  - The bar appears on the top-level screens only. It's hidden on the logging screen (Screen 2).
  - No navigation drawer and no ☰ icon.
- **Overflow menu (⋮, top right)**: actions for the day: *Routines* (apply a routine to the day), *Workout comment*,
  *Workout time*, *Share* and *Copy*.
- **Date title**: *Today*, *Yesterday*, *Tomorrow*, or `Wednesday, November 19` (with the year when it isn't this
  year). Tapping the title jumps back to today. Swiping left or right changes the day.
- **Set limit**: each card shows only the first (or last) N sets, 5 by default, followed by "+N more".
- **No comment or time row**: don't show the workout comment or workout time as a row at the top of Home. Both stay
  available from the day's overflow menu (*Workout comment*, *Workout time*), which opens their dialogs.
- **Category**: optionally, the category name, or the name and colour, on each card.
- **Empty day**: two clear actions, *Start New Workout* and *Copy Previous Workout*.
- **Selection mode**: long-press a card to enter it. It offers Delete, Replace exercise, Select all and reorder
  (drag, plus Move up / down).
- **Summary row**: counts only real logged sets. Planned (pending) sets don't count toward sets or total weight.

## Screen 2: Exercise logging (training screen)

What is already on the board and stays: the Track / History / Graph tabs, the large − / + steppers, Save and Clear, the set list with the PR trophy, and editing a set by tapping it (Save becomes Update,
Clear becomes Delete).

Must also show:
- **Fields depend on the exercise type.** Show the main **weight + reps** layout, plus a second variant for **distance
  + time** (for example Treadmill Running: distance with a unit picker, and time as h:mm:ss). Note in a corner that
  there are also reps-only (Hanging Leg Raise), time-only (Plank) and weight + distance (Sled Drag) types.
- **Units**: the weight unit is not switchable on this screen. It comes from the app-wide setting (Settings › Unit
  System), and an exercise can override it in *Edit exercise* (Default, Metric, Imperial). The logging screen shows the
  unit only as a label (`kg` or `lbs`). The weight step is the exercise's increment, 2.5 kg or 5 lbs by default.
- **Per-set extras**:
  - A comment icon on every set row, filled when the set has a comment.
  - A completion checkbox on each row, only when "Mark sets complete" is on (off by default). Leave it off the main
    design and show it in the variant only.
  - Pending sets from a routine look different until they're logged. Show this in the variant only.
  - With pending sets and no set selected, the fields show the first pending set's values and Save logs that set
    (no new row is added). The board's "Save fills the next planned set" behaviour is correct.
  - A pending set is never shown as a PR, even if its planned weight would be one.
- **Top app bar actions**: exercise notes, rest timer (showing remaining seconds while running), and an overflow menu
  for stats and the calculators. The calculators ship later, so a placeholder is fine.
- **Workout bar and sheet**: this is how the user moves between the day's exercises without going back.
  - **The bar**: a slim bar about 56 dp tall, pinned to the bottom of the screen. It shows only a label and the
    position, for example `Workout · 2 of 5`, plus a drag handle and an expand chevron. It does **not** show the date.
    Keep it plain.
  - **Opening it**: tapping anywhere on the bar opens the sheet, and that's the main way in. Dragging the handle up
    also works. TalkBack reads the bar as one button, for example "Workout, exercise 2 of 5, open".
  - **The open sheet** (a modal bottom sheet):
    - The date being logged goes in its header (*Today*, *Yesterday* or `Wednesday, November 19`).
    - Below that, the day's exercises with set counts, with the current one highlighted. Tapping one switches to it.
    - At the bottom, *Add exercise* and *Go to day view* (which returns to Home).
    - Reordering stays on Home, not in the sheet.
- **Rest timer**: a compact running state (countdown in the app bar) and the dialog to set it: seconds with − / + in
  10 s steps, Start, and Cancel.

## Screen 3: Exercise selection

What is already on the board and stays: the pill search bar, the category chips, an A–Z list, and the last-performed
detail line.

Must also show:
- **Category filter**: a *Favourites* filter that appears only once something is favourited. Categories can be shown
  in alphabetical or manual order.
- **Search**: multi-word search where "bench inc" matches "Barbell Incline Bench Press", with the matched words in bold.
- **Row menu**: Edit, Delete, Favourite / Unfavourite, History.
- **New exercise**: an action that opens the create form.
- **Empty search**: a no-results state that offers to create the exercise.
- **Real exercise names** from the built-in list. They follow an *equipment + movement* pattern with no hyphens:
  Barbell Squat, Barbell Flat Bench Press, Barbell Deadlift, Dumbbell Lateral Raise, Cable Rope Pushdown, Machine Hack
  Squat, Kettlebell Swing, Plank, Treadmill Running.

## Remove or flag

- **RPE**: v1 doesn't store it, so remove the RPE chips. If RPE should become a feature, mark it on the board as a proposal and it can be added to the spec.
- **Last-session strip** on the logging screen: remove it. The History tab already shows past sessions, and the fields
  are prefilled from the last session.
- **kg / lb toggle** on the logging screen: remove it. Units are set app-wide or per exercise, never while logging.
- **Recent section** in exercise selection: keep it, but label it as a proposal. It isn't in the spec yet.
- **Bottom navigation bar**: keep it, with the release 1 destinations Today, Calendar and Settings (Screen 1). Routines
  is no longer a tab; it's in Home's overflow menu. On the logging screen, the workout bar takes the bottom edge
  instead (Screen 2).
- **Supersets / workout groups**: not part of IronIndex. Don't design them.
- **Social, sharing feeds, coaching and streak gamification**: out of scope.

## Deliverables for this round

1. A light-theme colour and type board, with contrast ratios.
2. Dark-mode treatment of the 11 category colours.
3. The three screens updated per this brief, in both themes.
4. States:
   - empty day on Home
   - editing a set
   - rest timer running
   - search with no results
   - one screen at 200% text
   - the logging screen's workout sheet open
5. The distance + time variant of the logging screen.
6. One small variant of the logging screen's set list with *Mark sets complete* on and a routine applied: two
   pending sets, one logged set with its tick, and one logged set without. This is the only place checkmarks and
   pending styling appear.

Content should use realistic data in kg, with exercise names from the built-in list.
