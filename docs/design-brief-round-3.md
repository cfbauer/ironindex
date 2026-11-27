# IronIndex design brief: round 3

Round 2 is in good shape, so keep everything on the board unless this brief changes it. This round covers four
things:

1. a few fixes to the round 2 screens
2. a **tokens page** that lists every value the build needs
3. three new areas: **Calendar**, **Routines**, and the logging screen's **History** and **Graph** tabs
4. which screens and items ship in the first release and which come later

Every rule from round 2 still applies: both themes, 4.5:1 for text, 3:1 for marks, 48 dp targets, 200% text, colour
never the only signal, Move up / Move down wherever dragging is possible, and no checkmarks or planned-set styling on
the main screens.

## 1. Fixes to round 2

- **200% text still clips the weight.** In "Logging at 200 text", `100.0` is cut off at the right edge of the field,
  and CLEAR touches the edge of its button. Weights and reps must never be cut off. Change the layout at large text
  sizes, for example by putting the − and + buttons below the number. Show the fixed version.
- **Release 1 has no overflow menu on the logging screen.** Stats and the calculators both ship later (see section 5),
  and features that aren't released yet are hidden, not shown as "coming later". The release 1 app bar is back,
  exercise name, notes and rest timer. Show the later version with ⋮ (Stats, Calculators) as a small variant.
- **Rest timer default is 180 s.** The dialog already shows 180, which is now correct.
- **Remove the Recent section** from exercise selection. Training is usually programmed weekly, so a recent list
  would hold most of the week's exercises and add little. The list starts with A–Z, with Favourites as a filter.
- **Light theme version of the planned/complete variant.** A ticked checkbox filled with Volt is very faint on the
  light background. Make sure a ticked box still reaches 3:1 in light mode: keep the Volt fill with a dark check mark
  and a dark `#172000` outline (no olive, see the next item).
- **Wordmark: a Volt badge in both themes.** `IRONINDEX` sits in dark ink `#172000` on a Volt `#C5F23A` tile or pill
  (13 : 1), the same lockup in dark and light. It replaces the Volt text on dark and the olive text on light.
- **No olive anywhere.** Remove `#4A6300` and any other dark yellow-green from the light theme. It clashes with the
  Volt fills beside it. Volt is only ever a **fill**, always with dark ink `#172000` on it. Where light mode used olive:
  - **Active navigation item and active icons:** a Volt-filled indicator with a dark icon, as the navigation bar
    already does.
  - **Tab indicator (Track / History):** a Volt-filled pill behind the selected tab with a dark label, or a dark
    `onSurface` underline. Either way it needs 3:1 against the background.
  - **Text accents and links:** the normal text colour (`onSurface`), with weight or an icon for emphasis.

  In dark theme, Volt as text and as an indicator is fine (14.8 : 1), so dark mode only changes the wordmark.
- **Home cards are simpler.** Each exercise card shows only the exercise name and **every** set. Remove the
  category dot and name, the "6 sets" count, and "+1 more". The set count is easy to see from the rows, and the goal
  is minimalism. Show a card with eight or more sets to prove a long day still reads well.
- **Home's "Add exercise" button** covers the last set row. A note that the list ends with enough space to scroll
  clear of the button is enough.

## 2. Category colours are adjusted automatically

The round 2 approach ("tint on dark, shade on light") is now the rule in the spec. The app stores the colour the user
picked and works out a display colour for each theme:

- keep the hue
- mix toward white in dark mode, or toward black in light mode, in small steps
- stop when the colour reaches 3:1 against the most contrasting surface it can sit on (`surfaceContainerHighest` in
  dark, the background in light)
- leave colours that already pass unchanged

Users choose custom category colours from this 20-colour palette, so the rule has to work for all of them:

`#54B2B6 #2ECC71 #3498DB #9B59B6 #607D8B #16A085 #27AE60 #2980B9 #8E44AD #2C3E50 #F1C40F #E67E22 #E74C3C #8D6E63
#BDBDBD #F39C12 #D35400 #C0392B #5D4037 #757575`

On the tokens page, show all 20 with their light and dark display values and contrast ratios, using the same rule.
Flag any pair that become hard to tell apart after adjustment.

## 3. Tokens page

One board, both themes side by side, that a developer can turn into a Material 3 theme with no guessing. Please use
Material 3 role names wherever one fits, so each value maps directly to Compose. For every colour, give the hex value
in light and dark and the contrast ratio against the surface it's used on.

### Colour: Material 3 roles

| Group | Roles |
|---|---|
| Primary | `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer` |
| Secondary | `secondary`, `onSecondary`, `secondaryContainer`, `onSecondaryContainer` |
| Tertiary | `tertiary`, `onTertiary`, `tertiaryContainer`, `onTertiaryContainer` |
| Error | `error`, `onError`, `errorContainer`, `onErrorContainer` |
| Surfaces | `background`, `onBackground`, `surface`, `onSurface`, `surfaceVariant`, `onSurfaceVariant`, `surfaceDim`, `surfaceBright` |
| Surface containers | `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `surfaceContainerHighest` |
| Outlines | `outline`, `outlineVariant` |
| Inverse | `inverseSurface`, `inverseOnSurface`, `inversePrimary` |
| Other | `scrim`, `surfaceTint` |

Say which brand colour fills each role (Volt, Ultraviolet, Ember, or a neutral). Where IronIndex uses a role in a
non-standard way, note it.

### Colour: IronIndex-specific tokens

| Token | Used for |
|---|---|
| Wordmark badge: fill and ink | The `IRONINDEX` lockup, both themes |
| On-Volt ink (`#172000`) | Text, icons and outlines on any Volt fill |
| Active indicator | Navigation bar item and tab indicator, per theme. No olive in light |
| Ultraviolet text and trophy | Set numbers, PR trophy and "PR" label |
| PR row container and its text | Highlighted PR rows |
| Selected row outline | The set being edited |
| Planned set outline and label | Dashed row and "PLANNED" |
| Complete tick: fill, check mark, outline | Completion checkbox, ticked and unticked |
| Comment icon: empty and filled | Set comment button |
| Category display colours | All 20 palette colours, both themes (section 2) |
| Good, bad and neutral change | Body measurement changes (later release, but define now) |
| Chart series palette | Up to 10 lines on one graph, each 3:1 on the graph background |
| Chart goal line, trend line, grid lines, axis text | Graph tab |
| Calendar: today, selected day, day with workouts, filter-active marker | Calendar |

### Type

- The full Material 3 type scale: display, headline, title, body and label, each in large, medium and small (15
  styles).
- The IronIndex numeral styles:
  - the stepper number
  - weight and reps in set rows
  - unit suffixes (`kg`, `reps`)
  - the Home summary numbers
  - the rest timer countdown
  - the graph value readout
- For each style give: font family, weight, `wdth` axis value, size in sp, line height, letter spacing, and whether
  it uses tabular figures.
- Note the minimum size any style can shrink to (if any) and how numerals behave at 200%.

### Shape

- The corner radius for each Material 3 shape step you use (extra small to extra large, and full).
- Which step each component uses: cards, set rows, PR rows, buttons, steppers, chips, text fields, dialogs, bottom
  sheets, the navigation bar indicator, menus, the FAB.

### Spacing and size

- The base grid unit (for example 4 dp) and the spacing steps.
- Screen side margins, card padding, gaps between cards, and gaps inside cards.
- Heights: set row, list row (one and two lines), app bar, tab row, navigation bar, workout bar, buttons, steppers,
  chips.
- Minimum touch target (48 dp) and how small visual elements are padded to reach it.

### Elevation

- The tonal and shadow elevation for each surface: cards, menus, dialogs, bottom sheets, the FAB, the navigation bar,
  the workout bar.

### Icons

- The icon set and style, for example Material Symbols Rounded with its fill, weight, grade and optical size.
- A list of every icon on the board with its Material Symbols name and where it's used.
- Icon sizes, normally 24 dp.

### Motion and states

- Which Material 3 Expressive motion scheme to use (standard or expressive), and any custom transitions: day paging,
  opening a sheet, a PR appearing.
- The pressed, focused and dragged state colours, if they differ from Material 3 defaults.
- The keyboard and switch-access focus indicator.

## 4. New screens

The navigation bar (Today, Calendar, Settings) appears on Calendar. Routines and the logging screen's tabs are detail
screens, so they don't show it. Use realistic data, in kg, with exercise names from the built-in list.

### 4a. Calendar

Two views, switched from the app bar: **Month** (default) and **List**.

**Month view**
- An endless vertical scroll of months, each titled `NOVEMBER 2026`.
- Seven weekday columns, starting on the user's first day of the week.
- Today is bold. The selected day is a filled circle.
- Days with workouts show one dot per category trained, under the number, in the category's display colour. Show how
  a day with many categories works, for example five or six. With dots turned off, a day with workouts gets an outline
  circle round the number instead.
- **Previous / next workout bar** (on by default): arrows that jump to the nearest day with a workout, and a centre
  label `N workouts` that opens the list view. Spec calls this the calendar's "navigation bar"; it's a different
  thing from the app's bottom navigation bar, so give it a clearly different look.
- **Workout panel** (off by default): below the grid, a summary of the selected day, with *Go to selected date*.
- App bar: *Today*, the view switch, a **filter** action, and ⋮ (Workout panel, Category dots, Previous / next bar
  toggles).

**List view**
- Newest first. Each date shows its exercises, and optionally its sets, workout comment and workout time.
- ⋮ toggles: Category dots, Category names, Show sets.

**Filters**: a modal bottom sheet opened from the filter action (the spec previously said drawer).
- Category filter: tick categories, with *Match any* (default) or *Match all*.
- Exercise filter: one exercise, plus optional conditions on weight, reps, distance or time, each *exactly*,
  *at least*, *at most* or *any*.
- *Reset* when a filter is active. The filter action shows a clear active state, with more than colour alone.
- While an exercise filter is on, a matching day still shows dots for every category trained that day.

**Workout detail**: tapping a day opens a read-only view of it.
- Title `Wednesday, Nov 19 2026`, and swipe sideways between days that have workouts.
- The workout comment and workout time at the top (tap to edit), then every set grouped under exercise names, with
  PR trophies and comment icons.
- Buttons depend on how it was opened: *Go to* (opens Home on that date), *OK*, or *Select*.

**Copy and move**: Home's ⋮ → *Copy* offers *Copy this workout*, *Move this workout* and *Copy previous workout*.
Each opens the calendar in a picking mode.
- A notice line under the app bar says what to do, for example "Choose a date to copy this workout to".
- After picking a date, a **set selection dialog** lists the day's sets, all ticked. Tapping an exercise name ticks or
  unticks all its sets, and there's a select-all box. Buttons: Cancel, Edit, and Copy or Move.
- The confirmation for copy has three remembered options: set comments, workout comment, workout time.

**States to show**
- month view, both themes
- month view with the workout panel on
- list view
- the filter sheet, with an exercise filter set
- the picking mode with its notice line
- workout detail
- the set selection dialog
- a new user with no workouts yet

### 4b. Routines

Reached from Home's ⋮ → *Routines*. A routine has **days**, each day has **exercises**, and each exercise has a
**populate type** that decides what happens when it's applied:

- *Use predefined sets*: creates the routine's planned sets, for example 3 × 5 at 100 kg.
- *Copy previous workout*: copies the sets from the last time the exercise was done.
- *Don't populate any sets*: just opens the exercise.

**Routine list**: all routines, with *New routine*. Each row has a menu: Edit, Copy, Delete, plus Move up / Move down.

**Routine screen, view mode** (how it's used in the gym):
- Each day is a section with a *Log all* action that applies the whole day.
- Each exercise row shows its name, category and a subtitle: `3 sets`, `Copy previous sets`, or nothing.
- Tapping an exercise applies just that exercise. Its menu has History.
- The app bar has Notes (only when the routine has notes) and Edit.

**Applying**: *Log all* or tapping an exercise opens the same set selection dialog as in Calendar, with every set
ticked. Confirming creates planned sets on the day being viewed and opens the first exercise.

**Edit mode** (pencil to enter, *Done* to leave):
- *Add day* (shown as "Tap to create a new day" when empty), and a day menu: Add from workout, Edit day, Delete day.
- Per exercise: drag handle, Move up / Move down, remove.
- Tapping an exercise opens **Edit sets**: the populate type choice, and for predefined sets a list of planned sets
  with fields matching the exercise type (add, edit, reorder, delete). It also offers Move to another day.
- Routine menu: Edit, Copy, Delete.

**States to show**
- empty routine list
- routine list
- a routine in view mode with two or three days
- edit mode
- the Edit sets screen for predefined sets
- the set selection dialog for *Log all*

### 4c. Logging screen: History tab

Every set ever logged for this exercise, newest date first.
- Date headers `Wednesday, November 19`, with the year when it isn't this year. Keep the header visible while
  scrolling through a long day. This list can hold ten years of history.
- Each set row has the same format as the Track tab, with PR trophies and comment icons.
- Tapping a date header shows that day's statistics: totals and bests for the exercise type.
- Tapping a set shows its estimated 1RM and volume (weight and reps types), or speed and pace (distance and time
  types).
- Actions: *Edit sets* and *Copy sets* per date, *Edit set* and *Copy set* per set. Copying creates planned sets on
  the day being logged.
- Empty state: the exercise has never been logged.

### 4d. Logging screen: Graph tab (ships later)

This arrives with the Progress update, so design it now but mark it as a later release.
- A **graph type** picker. For weight and reps exercises: Estimated 1RM, Max Weight, Workout Volume, Workout Reps,
  Max Reps, Max Weight for Reps, Personal Records, Max Volume. Distance and time types use Max Distance, Max Time,
  Max Speed, Max Pace, Workout Distance and Workout Time.
- **Period**: 1M, 3M, 6M, 1Y, All, and Custom (start and end dates).
- Toggles: show points, trend line, start the y axis at 0.
- A **detail panel** under the graph: "Tap a point on the graph to view more details" before a tap, then the value,
  the set behind it and the date, with previous and next buttons.
- Max Weight for Reps and Personal Records show one line per chosen rep count (up to 10), with a legend.
- An optional goal line, labelled "Goal: value".
- *Share* as an image.
- Empty state: "No records found for the selected time period".
- Graphs need a one-sentence screen-reader summary, for example "Estimated 1RM, last 3 months, rising from 110 to
  118 kg".

**States to show**
- one graph type with points, both themes
- a point tapped
- the multi-line rep-count version
- the empty state

## 5. What ships when

| Area | First release | Later update |
|---|---|---|
| Navigation bar | Today, Calendar, Settings | Adds Progress and Body before Settings |
| Logging screen tabs | Track, History | Adds Graph |
| Logging screen ⋮ menu | None | Stats, Calculators |
| Calendar | Everything in 4a | |
| Routines | Everything in 4b | |

For the logging screen, show the release 1 version (two tabs, no ⋮) as the main design, and the three-tab version
as a variant.

## Deliverables for this round

1. The round 2 fixes in section 1, including the simpler Home cards.
2. The tokens page in section 3, including all 20 category display colours.
3. Calendar, both themes, with the states in 4a.
4. Routines, both themes, with the states in 4b.
5. The History tab with its states, and the Graph tab marked as a later release.
6. The release 1 logging screen (Track and History, no ⋮) and its later three-tab variant.
