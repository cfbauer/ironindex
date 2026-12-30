# Feature Specification: Lift Matrix v1

**Feature Branch**: `001-liftmatrix-v1`

**Created**: 2026-11-24

**Status**: Draft

**Input**: User description: "IronIndex v1: an offline-first, single-user Android workout and body-tracking log, as
fully described in docs/liftmatrix-spec.md (source of truth, including its Clarifications section) and
docs/seed-data.md. Create the feature directory and spec from that existing document rather than inventing new scope."

**Detailed behaviour**: This spec is the stakeholder-level view. Exact rules, field lists, labels, defaults and
formulas live in [`docs/liftmatrix-spec.md`](../../docs/liftmatrix-spec.md) (cited below as "Detail §n") and
[`docs/seed-data.md`](../../docs/seed-data.md). Where the two disagree, the detail document wins and this spec is
corrected (Constitution, Principle IV).

## Clarifications

### Session 2026-11-24

- Q: What performance targets should v1 be accepted against, including history size and test phone? → A: On a mid-range phone about 4 years old with 10 years / ~100,000 sets of history: cold start to today's log under 2 s; switching days, opening an exercise and saving a set under 300 ms; graphs, breakdown and rep-max grid under 1.5 s; backup and restore under 15 s
- Q: What accessibility level must v1 meet before it can ship? → A: Baseline gate: full TalkBack use with alternatives to drag-to-reorder, text scaling to 200% without clipping, touch targets ≥ 48 dp, text contrast ≥ 4.5:1 in both themes, and colour never the only signal
- Q: Which user stories must be complete before v1 is first released? → A: First release = P1 + P2 (Stories 1–7); P3 Stories 8–11 follow in updates
- Q: What is the oldest Android version v1 must support? → A: Android 10 (API 29) and later
- Q: Should backup files be password-protected or stay unencrypted? → A: Unencrypted in v1; the Save/Share dialog warns that the file contains personal data; optional encryption may come later as a versioned format change

### Session 2026-11-25

- Q: When the exercise has pending sets on the day and no set is selected, what does Save do? → A: It fills the first pending set with the entered values instead of adding a new set; the fields are prefilled from that pending set
- Q: Can a pending set be a personal record? → A: No; pending sets are excluded from PR detection and recalculation until they are logged
- Q: What happens to pending sets left on a past date? → A: Nothing; they stay until the user logs or deletes them and are never counted

### Session 2026-11-26

- Q: How does the user reach the app's main screens? → A: A bottom navigation bar with Today, Calendar and Settings in the first release, and Progress and Body added when they ship. There is no navigation drawer. Routines open from Home's overflow menu, and the bar is hidden while logging an exercise
- Q: How are category colours shown in each theme? → A: Each category's colour is adjusted per theme for display (same hue, lighter in dark mode, darker in light mode) until it reaches 3:1 contrast
- Q: Which surface is the category colour checked against, and what is Abs's colour? → A: The hardest surface for a dot in each theme; dots on the violet highlight may fall slightly below 3:1, which is accepted. Abs becomes yellow (#F1C40F) so it can't be confused with Cardio
- Q: Should exercise selection have a Recent section? → A: No; training is usually programmed weekly, so a recent list would add little
- Q: What is the default rest timer duration? → A: 180 seconds
- Q: What does each exercise on Home show? → A: Its name and every set; no category, no set count and no "+N more" limit
- Q: How does the user move between the day's exercises while logging? → A: A slim workout bar at the bottom of the logging screen shows only the exercise position (no date); tapping it opens a bottom sheet with the date, the day's exercises, Add exercise and Go to day view

### Session 2026-11-28

- Q: Should the exercise list keep its routine drop-down? → A: No; routines are reached only from Home's overflow menu

### Session 2026-11-29

- Q: Do personal records need weight and reps? → A: No; weight-and-reps exercises keep the best weight at each rep
  count, and the single-field types (weight, reps, distance, time) get one record each, the best value ever. Other
  two-field types have no records (Detail §12)
- Q: Which goal and graph types does each exercise type support? → A: The ones whose required fields the type has,
  listed in Detail §8.1 and §9; a type change uses them to delete goals and graph favourites and to clear the default
  graph
- Q: Which graph favourites does a type change remove? → A: Those whose graph type the new type doesn't support, and
  those that compare the exercise with exercises of another type; the whole favourite goes (Detail §5)
- Q: How are weights rounded by *Just Change Unit*? → A: To kg, two decimals; to lbs, the exact value, as typed pounds
  are stored (Detail §5)
- Q: When does *Change Weight Unit* ask? → A: Only when the new type has weight, the displayed unit changes with
  Default resolved against the app's unit system, and a logged set has weight > 0 (Detail §5)
- Q: What does the delete confirmation for an exercise or category say? → A: It lists what else the delete removes
  (exercises, workouts, routines, goals, graph favourites; only the counts above 0) and needs a ticked checkbox when
  anything beyond the row itself would go (Detail §5)

### Session 2026-11-30

- Q: Where does a copied or moved workout time land? → A: On the new date, with the same clock times and duration
  (Detail §7)
- Q: Does deleting workout history recalculate records? → A: Yes, for exercises that lost a record, in the same
  transaction; the app still offers a full recalculation (Detail §7)
- Q: What counts as a workout in the calendar? → A: A date with counted sets. Dates with only planned or all-zero sets
  get no dots and aren't counted; dates with only a comment or time show only when no filter is on and are never
  counted (Detail §7)
- Q: Which filter does a workout count use? → A: The filter sheet's *Show N workouts* uses the whole filter (Detail
  §7.1). The navigation bar's *N workouts*, which used the category filter only, was removed (Session 2026-12-19)
- Q: Do planned or all-zero sets count as sets remaining on a date after a move or delete? → A: Yes, so the day's
  comment and time stay (Detail §7)

### Session 2026-12-04

- Q: Is workout detail a dialog? → A: No, a full screen with back and previous / next arrows; *Go to* takes it off
  the back stack so the Calendar tab returns to the calendar (Detail §7.1)
- Q: Can the workout time be edited in workout detail? → A: Not yet; it is read-only until the workout timer
  (User Story 7) adds editing. Workout and set comments can be edited there (Detail §7.1)
- Q: Where is *Go to selected date*? → A: A button at the bottom of the workout panel, not in the action bar
  (Detail §7.1). It is now *Go to date*, beside *Details* (Session 2026-12-19)
- Q: Where does the navigation bar sit? → A: Below the month grid, never over a day (Detail §7.1). It was removed
  (Session 2026-12-19)
- Q: How is the filter's exercise chosen? → A: From a full-screen search picker, so the keyboard never hides the
  results (Detail §7.1)
- Q: How many category dots can a day show? → A: Six at most, in category order (Detail §7.1)
- Q: Is the calendar filter saved? → A: Only the match-any / match-all choice; the filter lasts until it is cleared
  or the app is closed (Detail §7)
- Q: At what screen width does SC-010's touch-target scan run? → A: 360 dp (the emulators run at 360×640, 160 dpi).
  Seven 48 dp calendar day columns can't fit in 320 dp; on a 320 dp phone they are about 44 dp wide (Detail §7.1)
- Q: How does Home's *Copy* offer copy, move and copy previous? → A: In a dialog; copy and move this workout appear
  only when the day has sets (Detail §7)
- Q: What does the empty day's *Copy Previous Workout* copy? → A: The latest earlier workout, named on the button; it
  opens that workout's set selection straight away. The menu's version picks any date from the calendar
  (Detail §4.1, §7)
- Q: Which copy options does the confirmation show? → A: Only those the source has; all are still remembered
  (Detail §7)
- Q: Do copy and move offer planned sets? → A: Yes, every set on the source date (Detail §7)
- Q: Where does a copy or move leave the user? → A: On Home, showing the date the sets went to, with a toast
  (Detail §7)
- Q: What does the set selection dialog's *Edit* do? → A: There is none; see 2026-12-06 (Detail §7)
- Q: What do Delete Workout History's dates start on? → A: Today for both From and To; a range ending before it
  starts can't be deleted (Detail §7)
- Q: Which exercises can a history delete choose from? → A: Only those with logged sets (Detail §7)
- Q: Does the delete screen show what it will remove? → A: Yes, a live count of sets and dates; Delete is disabled
  when nothing would go (Detail §7)
- Q: When does it offer to recalculate records? → A: After a date-range delete that removed a personal record
  (Detail §7, §14.1)
- Q: How does the calendar filter sheet fit a short screen? → A: The criteria scroll, *Show N workouts* stays pinned,
  and the sheet stops 48 dp below the status bar so its handle and tap-to-close area are full touch targets
  (Detail §7.1, SC-010)
- Q: When does a restore recalculate personal records? → A: In the prepared copy before the swap, and only when the
  backup's own `track_personal_records` is on, so a restore never adds flags the user turned off and a consistent
  backup restores row for row (Detail §13.2, SC-004)
- Q: What if the app stops mid-restore? → A: A marker is written before an atomic rename of the copy over the
  database. At the next launch, before the database opens, a restore that stopped before the rename rolls back and
  one that stopped after it is finished; a failed swap restarts the app into that check (Detail §13.2, SC-007)
- Q: What if a backup's settings row holds an unusable value? → A: The key resets to its default, as if missing: a
  wrong type, or text outside the key's choices (theme, unit system, category order) (Detail §13.1)
- Q: Can a backup be opened outside the app? → A: Yes, it uses a rollback journal, so any SQLite tool opens it
  without `-wal` or `-shm` files (Detail §13.1)
- Q: Which sets does the workout CSV include? → A: Only sets that were done; pending sets and all-zero rows are left
  out (Detail §13.4)
- Q: What does Restore open before Drive backup exists? → A: The system file picker straight away; it becomes the
  *Select Backup* / *Select Automatic Backup* choice with User Story 11 (Detail §13.1)
- Q: How strong is the restore confirmation? → A: It names the file and has a red Restore button, with no checkbox
  (Detail §13.1)
- Q: What shows while a backup, export or restore runs? → A: Progress in the dialog, announced to screen readers;
  it can't be dismissed until the work ends (Detail §13.1, §13.2)
- Q: What does a refused restore say? → A: Why (not a backup, newer version, failed upgrade, unreadable) and that
  nothing was changed (Detail §13.2)
- Q: Is there a size limit on a restore file? → A: 64 MB; a larger file is refused as unreadable (Detail §13.2)
- Q: What do open screens do during the swap? → A: Database calls wait instead of failing, and queries refresh when
  the database reopens (Detail §13.2)
- Q: How does the app restart after a restore? → A: A fresh task, then the old process ends; the next launch checks
  for an interrupted restore only when its files exist (Detail §13.2)
- Q: When are the backup and export checkboxes saved? → A: As soon as they are ticked (Detail §13.1, §13.4)
- Q: What does Spreadsheet Export offer before the body tracker? → A: Workout data only (Detail §13.4)
- Q: Which unit does an applied predefined distance take? → A: The unit goes with the distance: the routine's when it
  gives one, else the latest log's, else metres (Detail §6)
- Q: What is a predefined set's "latest log"? → A: The latest row tied to it that is neither pending nor all-zero
  (Detail §6)
- Q: Which workout does *Copy previous workout* copy? → A: The latest one before the date applied to; with none,
  one empty set (Detail §6)
- Q: What does saving Edit Sets do to kept sets? → A: Updates them in place, so their logs stay tied to them; another
  populate type deletes the predefined sets (Detail §6)
- Q: Where do new routine exercises go? → A: After the day's last exercise, with nothing to populate; *Move Day*
  puts one at the end of the other day (Detail §6)
- Q: Which exercises does *Add From Workout* add? → A: Those with counted sets on the date, in day order, skipping
  ones the day already has (Detail §6)
- Q: What does applying create? → A: Exactly the sets confirmed in the set selection dialog, skipping exercises
  deleted meanwhile; then the first exercise that got sets opens (Detail §6)
- Q: What does *LOG ALL* do with a predefined exercise that has no sets? → A: Adds no sets for it; the rest of the
  day applies (Detail §6)
- Q: Can the routine list be reordered by hand? → A: No; it stays A–Z ignoring case and its row menu is Edit, Copy
  and Delete. Days and exercises inside a routine are reordered (Detail §6)
- Q: What shows under each exercise in the routine-apply set selection dialog? → A: Nothing; just the exercise name
  and its planned sets (Detail §6)

### Session 2026-12-05

- Q: When does routine edit mode save? → A: On Done, every change in one transaction; ✕ discards them, asking first
  when anything changed. Edit Sets' Done keeps its changes until then (Detail §6)
- Q: How are a routine's days reordered? → A: With Move up / Move down in each day's menu; exercises and planned sets
  can also be dragged (Detail §6, FR-096)
- Q: What is in edit mode's routine menu? → A: Copy and Delete; the name and notes are fields on the screen
  (Detail §6)
- Q: How is a new routine created? → A: *New routine* opens edit mode with an empty name; Done creates it
  (Detail §6)
- Q: Where are routine notes edited and shown? → A: In a field under the name in edit mode; view mode shows them in
  a read-only dialog (Detail §6)
- Q: What does Copy copy? → A: The routine as last saved, under a new unique name starting "<name> (copy)"
  (Detail §6)
- Q: Where does edit mode return to? → A: Done returns to the screen that opened it; Delete returns to the routine
  list (Detail §6)
- Q: How are days added and named? → A: In a dialog; a name is required and a new day starts as "Day N" (Detail §6)
- Q: What if an added exercise is already in the day? → A: It is skipped with a short message (Detail §6)
- Q: How does Edit Sets add planned sets? → A: With the exercise's fields, starting on the last planned set's values;
  tap a set to update it. An empty field is filled from the last log when applied (Detail §6)
- Q: What does *Move to another day* offer? → A: The other days; one that already has the exercise can't be picked
  (Detail §6)
- Q: How are dialog buttons drawn? → A: Main action a Volt pill, middle action an outlined pill, Cancel plain text;
  every destructive confirmation has an icon in a red circle, a centred title and an Ember pill (Detail §2,
  tokens.md)
- Q: What does the copy and move set selection say under its title? → A: Only the source date (Detail §7)
- Q: How are routine sets confirmed before applying? → A: In the set selection dialog, "Log <day or exercise>" with
  "Adds planned sets to <day>" and "Select all · N exercises, M sets"; *Log* applies the ticked sets (Detail §6, §7)
- Q: Does the routine-apply dialog have Edit? → A: No; Cancel and *Log* only (Detail §7)
- Q: What does copy and move's select-all row say? → A: "Select all · N sets" (Detail §7)
- Q: Where does applying leave the user? → A: On the first exercise, above Home; Back returns to Home (Detail §6)

### Session 2026-12-06

- Q: Does applying a routine start the workout timer? → A: No; only a real save starts it, so the first planned set
  logged does (Detail §4.6, §6)
- Q: Which rest durations become the global default? → A: Any started from the dialog when the exercise has no
  default; automatic starts never change it (Detail §4.5)
- Q: Which timer does auto-stop stop? → A: Only a running timer, when every counted set on its own date is complete
  (Detail §4.6)
- Q: What about a rest duration outside 1–3600 s? → A: It is refused; the dialog's steps stay in range (Detail §4.5)
- Q: How is a rest paused? → A: Pause in the running dialog leaves the seconds left there, and play carries on from
  them. Until Session 2026-12-20 these were *Stop* and *Start* (Detail §4.5)
- Q: Do the copy, move and routine-apply dialogs have *Edit*? → A: No; copied sets arrive pending and applied sets
  planned, both changed when logged, and Edit on Move would rewrite history. The designs' Edit is dropped (Detail §7)
- Q: How is a workout that crossed midnight entered by hand? → A: An end earlier than the start is on the next day
  (Detail §4.6)
- Q: What do the timer notifications open? → A: The rest timer's opens its exercise; the workout timer's opens the
  workout time dialog for its date (Detail §4.5, §4.6)
- Q: Which saves start the rest timer automatically? → A: A save that logs a set, with Auto Start on or the set
  planned by a routine or a copy; editing a set already logged never does (Detail §4.2, §4.5)
- Q: Where are the rest timer's settings? → A: Settings › Rest Timer: Auto Start, Vibrate, Sound and Volume
  (Detail §4.5, §14.1)

### Session 2026-12-09

- Q: Can IronIndex import a FitNotes backup? → A: Yes, a `.fitnotes` file, converted into an IronIndex database and
  then restored or added like an IronIndex backup (User Story 12, Detail §13.2, §13.5)
- Q: What choice does a restore or import offer? → A: For both file types, *Replace all data* (the existing restore,
  settings included) or *Add workouts* (merge into the current data) (Detail §13.2)
- Q: What does *Add workouts* bring in? → A: Workout history (sets, set comments, workout comments, workout times and
  the exercises and categories they need) and body measurement records; routines, goals, favourites, plates, bars and
  settings stay as they are (Detail §13.2)
- Q: What if an added set is already logged? → A: It is skipped when the same exercise has a set with the same values
  on that date, counting repeats, so adding the same file twice adds nothing the second time (Detail §13.2)
- Q: Does *Replace all data* with a FitNotes file bring its settings? → A: Yes; FitNotes settings with an IronIndex
  equivalent are mapped and every other key resets to its default (Detail §13.5)
- Q: Where is import in Settings? → A: Settings › Restore becomes *Restore / Import*, one flow for both file types,
  identified by contents after picking (Detail §13.1, §14.1)
- Q: How are exercises matched when adding? → A: By exact name; a same-named exercise of another type is created as
  "Name (2)" (Detail §13.2)
- Q: How does *Add workouts* stay safe? → A: One transaction on the live database, with no restart: all of it is added
  or none of it (Detail §13.2, SC-007)
- Q: What if one FitNotes row breaks an IronIndex data rule? → A: It is fixed by a stated rule or dropped and counted;
  one row never fails the import (Detail §13.5, SC-011)

### Session 2026-12-15

- Q: What does the workout sheet's header say? → A: Only "Today" on the current date, with no date under it; on any
  other date, that date in the Home title's format (`EEEE, MMMM d`, plus the year when not the current year), never
  "Yesterday" or "Tomorrow" (Detail §4.1, logging design)
- Q: Where do a reorderable row's Move up / Move down actions live? → A: On the row's own node, the one TalkBack
  focuses and reads, which takes in the whole row as one stop. TalkBack offers only the focused node's actions, so
  actions on a wrapper around the row can't be reached (FR-095, FR-096)
- Q: What does TalkBack say for a button whose text is hidden from it, such as an extended floating button? → A: The
  same words as its visible text, given as the button's description, so it never reads as just "Button" (FR-095)
- Q: What happens to a long title in a top app bar at 200% text? → A: It wraps onto as many lines as it needs; it is
  never cut short or truncated with "…" (FR-097)
- Q: Which digits can number fields read? → A: Any locale's decimal digits (for example Arabic-Indic and Persian),
  with the locale's decimal separator, as well as 0–9; numbers are shown in the locale's digits (FR-005)
- Q: Where does punctuation that joins parts of a label come from (", ", " · ", " – ", "×", "62.5 kg")? → A: From
  string resources, never from code, so a translation can change or reorder it (FR-005)
- Q: What if the app is killed while it makes a backup or converts a FitNotes file? → A: The half-written working copy
  is deleted at the next launch, before the database opens, so no partial file is left in the app's data, which
  Android cloud backup would upload; the live data is unchanged (SC-007)

### Session 2026-12-16

- Q: How does a set row mark a personal record? → A: With the trophy alone, on every set row (Home, Track, History),
  together with the PR fill and "personal record" in the row's screen-reader description. There is no "PR" text: the
  trophy's shape already shows it without colour (FR-099, Detail §12, design review T230)
- Q: What does Home's overflow menu hold? → A: *Routines*, *Workout comment*, *Workout time*, *Share* and *Copy*.
  There is no *Add exercise* item: the floating *Add exercise* button and an empty day's *Start New Workout* already
  open the exercise list (Detail §4.1, Home design)
- Q: Which icons do the Today and Settings tabs and the empty day use? → A: Material Symbols fitness_center for Today
  and the empty day, and settings (the gear) for Settings, as the tokens board names them; the Home comp's hand-drawn
  barbell and sliders are not followed (tokens.md, Icons)
- Q: Do the items in selection mode's overflow menu have icons? → A: No. *Select all*, *Move up* and *Move down* are
  text only, so their labels line up (Home design)
- Q: What does an exercise row's detail line show in the exercise list? → A: What Detail §5 gives: the
  `exercise_list_show_details_type` preference's workout count and/or last used, with last used as a relative date. An
  exercise never logged reads *Never logged*. The Selection comp's date and top set ("Nov 24 · 160 kg × 1") are not
  followed (Detail §5, design review T246)
- Q: Can the workout time be edited in workout detail? → A: Yes. The time card has a pencil that opens the workout
  time dialog for that date; this replaces Session 2026-12-04's read-only answer, now that the workout time dialog
  exists (Detail §7.1, design review T253)
- Q: How heavy is the small label style ("PLANNED", tags)? → A: Weight 800 at 11 sp, as the comps draw it; labelSmall
  is raised from 600 (tokens.md, Type)
- Q: Does Home show the IRONINDEX badge? → A: No. Home has no app bar: the date bar is the top row, with ⋮ day options
  at its right end and an empty 48 dp slot at its left so the date stays centred between the arrows. The app keeps to
  "be simple and get out of the way", and the list starts about 56 dp higher. Selection mode keeps its own bar
  (Detail §4.1, Home design)

### Session 2026-12-17

- Q: In workout detail, is the time or comment card's pencil a separate button? → A: No. Each card is one button, as
  the Workout detail comp draws it; the pencil only marks it as editable, and the spoken label ends in the action
  ("Workout time 18:02 to 19:10, 1 hour 8 minutes. Edit"). This refines Session 2026-12-16's answer: the time card,
  not its pencil, opens the workout time dialog (Detail §7.1, design review T251)

The design review of the comps against each other and Material 3 Expressive (2026-12-17) settled the questions
below. Its look-only decisions are in docs/design/tokens.md (Conventions) and docs/design-brief-round-6.md.

- Q: How are buttons, menu items, rows and titles capitalised? → A: Sentence case everywhere, as Material 3 does: *Save*,
  *Start new workout*, *Copy previous workout*, *Calculate personal records*. IronIndex, FitNotes, Google Drive and the
  destinations (Today, Track, History, Calendar, Settings) keep their capitals. Only the uppercase label styles stay in
  capitals (section headings, field labels, "PLANNED", month titles, a routine day's heading). The Title Case item
  names in this spec and the detail spec name the items; the app shows them in sentence case (FR-005, tokens.md)
- Q: How does the training screen show a running rest? → A: In the pill alone. A bar inside it, in a stronger Volt
  tone than the rest of the pill, fills up with the time gone: empty when the rest starts, full at 0:00. The 3 dp line
  along the app bar's bottom edge is removed, since it looked like a second tab indicator. The bar shows only by
  colour, which is accepted because the pill shows the time as text (Detail §4.5, tokens.md `timer.elapsed`)
- Q: What name does *Create "…"* suggest when nothing matches the search? → A: The search text, trimmed, with runs of
  spaces made one, and each word starting with a capital whatever case was typed ("cable incline fly" → "Cable
  Incline Fly"); the rest of each word stays as typed, so "RDL" stays "RDL". The quotes hug the name, with no spaces
  inside them (Detail §5)
- Q: What does view mode show for a routine with no days? → A: The shared empty state: *No days yet*, a line saying
  what a day holds, and *Add day*, which opens edit mode with its *Add day* dialog showing (the name prefilled "Day
  1"), as edit mode's own *Add day* does.
  This replaces the detail spec's Session 2026-12-04 answer, "No days yet. Tap the pencil to add one." (Detail §6)
- Q: How does Edit sets close? → A: With ✕ ("Close without saving") and *Done*, like edit mode. ✕ discards the
  changes, asking first when anything changed; *Done* keeps them in the routine's copy. Only the icon changes: the
  back arrow already discarded. Screens that save as they go keep the back arrow (Detail §6)
- Q: Which buttons does workout detail show? → A: No *OK*, since the back arrow closes it. Go to mode has one Volt
  *Go to this day*; Select mode keeps *Cancel* and *Select*; the plain view has no button row at all (Detail §7.1)
- Q: How are dates written? → A: Two formats, in the locale's order, with the year after a comma only when it isn't
  the current year. Long (`EEEE, MMMM d`, "Tuesday, November 24, 2025") is for a date on its own line and in
  sentences. Short (`EEE, MMM d`, "Tue, Nov 24") is for a date that shares a compact line with other words ("Copy to
  Thu, Nov 26", "From Tue, Nov 24", *Copy previous workout*'s line). A range joins two short dates without weekdays
  ("Aug 26 – Nov 24"). A time on another day keeps "10:33 AM Dec 7", the month grid keeps `MONTH yyyy`, and shared
  text always carries the year. Workout detail's title is long, so it is no longer `EEEE, MMM d yyyy` (FR-005, Detail
  §7.1, tokens.md)
- Q: Where is the filter sheet's *Reset*? → A: In the bottom row, as an outlined pill to the left of the Volt *Show N
  workouts*, and still only while a filter is applied; the header holds only the title. Typed criterion values sit in
  outlined boxes, like the comparison beside them (Detail §7.1)
- Q: Which periods do graphs offer? → A: 3 months, 6 months, 1 year, All and Custom; 1 month is dropped, and 3 months is
  the default. A stored period of 0 (1 month, from a FitNotes file) is shown as 3 months; files and the database keep
  FitNotes' numbering (Detail §8, later release)
- Q: Do menu items have icons? → A: Yes. Every item in an action menu (opened from ⋮ or a long press) leads with an
  icon, selection mode's *Select all*, *Move up* and *Move down* included; this replaces Session 2026-12-16's
  text-only answer. A choice list opened from a field (units, comparisons, rest presets) shows only its values
  (tokens.md, Icons)
- Q: Which navigation bar does the app use? → A: Material 3 Expressive's short navigation bar (64 dp, Compose
  `ShortNavigationBar`), keeping the Volt indicator, in place of the 80 dp bar (Detail §4.1, tokens.md)
- Q: What picks one of a few options in a row, such as *Match any* / *Match all* or a graph's period? → A: A Material 3
  Expressive connected button group, the chosen button marked with a ✓ as well as its fill, in place of the segmented
  control (Detail §7.1, tokens.md)

### Session 2026-12-19

From the owner's testing on their phone.

- Q: What does Home's title show on a day that isn't Today, Yesterday or Tomorrow? → A: The weekday ("Wednesday") as
  the title, with the date ("September 30"; "September 30, 2025" in another year) under it, as *Today* already sits
  over its date. The full date often wrapped the title onto two lines. The "Tap the title to return to Today" hint is
  gone: the tap is easy to find. TalkBack still reads the full date, and the tap still returns to today (Detail §4.1)
- Q: What does the Calendar keep? → A: The owner removed the navigation bar (‹ N workouts ›) and the ⋮ menu with its
  five display settings (Workout panel, Category dots, Navigation bar, Category names, Show sets), to simplify the
  screen; nothing in Settings replaces them. Category dots always show, with no outline ring, and the list view always
  shows each exercise's sets and dot, never its category name (Detail §7, §7.1)
- Q: When does the workout panel show, and how does workout detail open? → A: In month view, whenever the selected
  day has a workout that passes the filter; never in the list view, a picking calendar or the new-user state. A day
  tap only selects. The panel ends with *Details* (workout detail) and *Go to date* (Home on that date) side by side;
  in portrait it is pinned at the bottom and takes at most 40 % of the height, its exercises scrolling past that
  (Detail §7.1)
- Q: How does a tester find which version they have? → A: Settings gets an *Other* section with one row, *About*,
  showing the version. About shows the app's name, "Version 0.1.0 (1)" (version name, then build number), one sentence
  on what the app is, and the licence (GNU GPL, version 3). Tapping the version copies "IronIndex 0.1.0 (1)" for a bug
  report. The other Other rows (privacy policy, help, feedback, change log) join when their pages exist (Detail §14.1)

### Session 2026-12-20

From the owner's bug report: *Notes* on New exercise stayed hidden under the keyboard while they typed.

- Q: What may the keyboard cover? → A: Nothing being typed. On every full screen the focused text field shows whole
  above the keyboard, and the screen's own actions (*Save*, *Add set*) can be scrolled to while it is open. This
  widens the filter picker's rule that the keyboard never hides the results. Bottom bars such as the workout bar stay
  behind it, and dialogs move above it by themselves (Detail §4.1)

The owner simplified the rest timer dialog: no "seconds · 3:00" line, − and + icons for −10 and +10, and one Volt play
circle in place of *Cancel* and *Start*. Tapping outside it or Back closes it.

- Q: What happens after play? → A: The rest starts and the dialog closes (Detail §4.5)
- Q: How is a rest paused now? → A: Play becomes pause while a rest runs, and stays the light pause: the rest stops
  silently and the seconds left stay for play (Detail §4.5)
- Q: Can the seconds still be typed? → A: No; only − and + change them, within 1–3600 (Detail §4.5)
- Q: Do − and + adjust a running rest? → A: No; they stay disabled while it runs (Detail §4.5)

### Session 2026-12-24

- Q: Does a comment dialog open with the keyboard? → A: Yes, at the owner's request, whenever it shows its text box. A
  new set or workout comment opens with the cursor in the box and the keyboard open; *Edit* on an existing comment
  does the same, with the cursor after the last character. An existing comment still opens read-only (Detail §4.4)
- Q: What is the product called? → A: **Lift Matrix**, with the application id `app.liftmatrix`, decided by the owner
  (T189). "IronIndex" was a working title; entries above keep it. Backup and export files carry the new name, and a
  backup from before the rename (`.ironindex`) still restores, since only its contents count (Detail §13.2)
- Q: What are the app's icons? → A: The owner chose them on 2026-12-23 on the canvas's *Lift Matrix logo* page. The
  launcher icon is **8D-4b on dark** (three 25 kg plates and a sleeve end, Ultraviolet to Volt, on #0D0E11). The
  notification icon is **N1 · Stack**, the same plates as silhouettes. The app still shows no logo on its own screens
  (Detail §2)
- Q: Which theme picks the notification's accent? → A: The app's (`app_theme`), on every Android version: Volt in
  Dark, Ultraviolet in Light, so the circle behind the icon matches the app. The system's theme can't be read once the
  app sets its own night mode for the splash screen. Decided by the owner (Detail §2)
- Q: How does the rest timer dialog show its time? → A: As M:SS (`3:00`, `1:15`), at the owner's request after trying
  the simpler dialog on the phone, as the comps draw it. TalkBack reads it in minutes and seconds ("Start rest timer,
  3 minutes"). − and + still step 10 seconds within 1–3600 (Detail §4.5)
- Q: Where is the privacy policy? → A: `docs/privacy-policy.md` in the repo, decided by the owner. Settings › Other ›
  *Privacy policy*, above About, opens its page on GitHub's main branch in the browser, and Google Play's listing gives
  the same address. It names the owner as the developer and sends questions to the repo's issues page. It says the
  data stays on the phone, with no account, internet access, ads or analytics, and covers Android backup (research
  R14). A build check keeps the internet permission out of the release build until Drive backup updates the policy
  (Detail §2, §14.1)
- Q: Where do the speed tests (SC-002 to SC-003b) run? → A: On a benchmark build with its own application id,
  `app.liftmatrix.benchmark` (*Lift Matrix Benchmark*), at the owner's request, so they run on the reference phone
  beside the tester build and never touch its data. The build carries the reference histories. The benchmarks report
  each timing, and a criterion is met when the median on the reference phone is under its limit (research R4, R13)

### Session 2026-12-28

- Q: Which separator and decimal mark does the CSV export use? → A: The ones a spreadsheet in the phone's language
  expects, decided by the owner: `;` between cells and `62,5` where the language writes decimals with a comma (German,
  French, Spanish and others), otherwise `,` and `62.5`. The single fixed format failed in Google Sheets set to German,
  which turned `27.5` and `3.1` into dates and left `62.5` as text (T192). A spreadsheet set to the other kind of
  language may read the decimals as text (Detail §13.4, contracts/csv-export.md)

### Session 2026-12-29

- Q: Does the rest timer's notification show an icon in the status bar? → A: Yes, as installed, decided by the owner.
  Its channel is at the default level, since Android 17 shows no status bar icon for a silent notification, but it has
  no sound or vibration, and the notification alerts only once: the countdown still makes no sound, vibration or
  pop-up. The finish alert stays the app's. The workout timer's channel stays silent (Detail §4.5)
- Q: How do the running pill and the notification show a full hour? → A: As `60:00`, like the dialog, decided by the
  owner; so does a one-hour default rest in the exercise notes (Detail §4.5, §4.7)
- Q: Which way does the notification's bar move? → A: Like the running pill's, decided by the owner: it shows the time
  gone, empty at the start and filling from the start edge until it is full at 0:00 (Detail §4.5)
- Q: What does Home's date bar show under *Today*, *Yesterday* or *Tomorrow* when the long date won't fit on one line?
  → A: The short date ("Wed, Dec 30"), decided by the owner. The choice is made per day; where the long date fits,
  nothing changes, and TalkBack reads the full date either way (Detail §4.1)
- Q: Which foreground service type does the rest timer declare? → A: Special use, not media playback, decided by the
  owner: the countdown is silent until its finish alert. Nothing the user sees or hears changes (Detail §2)
- Q: How does the History tab show a volume of 1,000 or more? → A: Grouped, like Home's total weight, and still with up
  to 1 decimal ("3,705.5"), for a day and for a single set. Share Workout and the CSV export stay ungrouped
  (Detail §5)

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Log today's workout (Priority: P1)

A lifter opens the app on today's date, picks an exercise, and records each set (weight and reps, or distance, time
or reps depending on the exercise). They can correct or delete a set, add a comment to a set or to the whole workout,
and reorder exercises and sets. Next time they open the exercise, the fields are prefilled from their last real
session.

**Why this priority**: Recording sets is the reason the app exists. Every other feature reads this data.

**Independent Test**: On a fresh install, log three exercises with several sets each, edit one set, delete one, add
comments, reorder, close and reopen the app, and confirm everything is shown exactly as entered.

**Acceptance Scenarios**:

1. **Given** an exercise with past sessions, **When** the user opens it on an empty day, **Then** the fields show the
   first set of the most recent day that has real (non-zero) values.
2. **Given** a set form where every shown field is 0, **When** the user taps Save, **Then** nothing is recorded.
3. **Given** a weight entered in pounds, **When** it is saved, **Then** it is shown back in pounds with the same
   value (stored internally in one canonical unit).
4. **Given** the day already has sets, **When** the user reorders exercises by dragging, **Then** the new order is
   kept after restarting the app.
5. **Given** a set with a comment, **When** the set is deleted, **Then** its comment is deleted too.
6. **Given** any date, **When** the user pages left or right on Home, **Then** they move one day (or, with "skip empty
   dates" on, to the next date that has data).
7. **Given** an exercise with eight sets on a day, **When** Home shows that day, **Then** all eight sets are listed
   under the exercise name, with no category, set count or "more" link.
8. **Given** the user is logging the second of five exercises, **When** they tap the workout bar, **Then** a sheet
   opens showing the date and the day's five exercises; tapping another exercise switches to it, and *Go to day view*
   returns to Home on that date.

---

### User Story 2 - Manage exercises and categories (Priority: P1)

The user starts with 11 categories and 102 built-in exercises. They can search, favourite, create, edit and delete
exercises and categories, choose each exercise's type and display unit, and safely change type or unit on an exercise
that already has history.

**Why this priority**: Logging needs exercises. Correct type and unit changes protect existing history.

**Independent Test**: On a fresh install, confirm the seeded lists. Create a custom exercise, log a set, change its
weight unit using each option, change its type, and delete it; confirm history is converted, zeroed or removed as
described.

**Acceptance Scenarios**:

1. **Given** a fresh install, **When** the exercise list opens, **Then** it shows the 11 seeded categories and 102
   seeded exercises from the seed data.
2. **Given** the search text "bench inc", **When** filtering, **Then** only exercises whose names contain both words
   (any order, any case) are shown.
3. **Given** an exercise name that already exists, **When** saving a new exercise with it, **Then** the save is
   refused.
4. **Given** an exercise with logged weights, **When** the user changes its weight unit, **Then** they must choose
   *Convert Existing Values* or *Just Change Unit*, with an example of the result.
5. **Given** a category with exercises and history, **When** it is deleted after the required confirmation, **Then**
   its exercises and all their dependent data are removed, and nothing is left orphaned.

---

### User Story 3 - See personal records and estimated 1RM (Priority: P1)

As the user logs sets, the app marks personal records and shows estimated one-rep maxes. For weight-and-reps
exercises a record is the best weight at each rep count; for exercises that record a single field (weight, reps,
distance or time) it is the best value ever. Records stay correct after edits, deletes, moves and restores.

**Why this priority**: Progress tracking is the main motivation for logging. Wrong PRs destroy trust in the app.

**Independent Test**: Log a sequence of sets with known weights and reps, then delete and move some. Compare the PR
flags and estimated 1RM values against hand-calculated results.

**Acceptance Scenarios**:

1. **Given** no set yet with at least 5 reps, **When** the user logs 100 kg × 5, **Then** it is marked as a PR.
2. **Given** a PR at 100 kg × 5, **When** the user logs 105 kg × 5, **Then** the new set is a PR and the older one
   loses its flag.
3. **Given** a PR set, **When** it is deleted, **Then** records for that exercise are recalculated.
4. **Given** 100 kg × 5, **When** estimated 1RM is shown, **Then** it uses the formula in Detail §12 for the rep range.
5. **Given** a time-only exercise whose longest set is 90 s, **When** the user logs 95 s, **Then** the new set is a PR
   and the 90 s set loses its flag; logging another 95 s set later does not make it a PR.

---

### User Story 4 - Browse history, copy and move workouts (Priority: P2)

The user browses past training in a month calendar or a list, filters by category or by exercise and set criteria,
opens a read-only day view, and copies or moves a past workout to another date.

**Why this priority**: Users repeat and compare workouts. Copying a past session is the fastest way to log a new one.

**Independent Test**: Log workouts on several dates, then filter the calendar, copy one day to today and move another
to a new date. Confirm sets, comments and times end up where expected and PRs are recalculated.

**Acceptance Scenarios**:

1. **Given** a past workout, **When** the user copies it to today, **Then** the copied sets appear as pending sets with
   PRs recalculated, and set comments, workout comment and time are copied only if chosen. Copying a workout
   comment replaces any existing comment on the target date.
2. **Given** a past workout, **When** the user moves it, **Then** the sets keep their identity and get the new date,
   and its comment and time move if no sets remain on the source date. If sets remain on the source date, the comment
   and time stay with the source date.
3. **Given** an exercise filter is active, **When** a matching day is shown, **Then** it still shows dots for every
   category trained that day.
4. **Given** the user deletes workout history for all exercises in a date range, **When** the delete completes,
   **Then** those dates' sets, workout comments and workout times are gone.

---

### User Story 5 - Protect data with local backup, restore and export (Priority: P2)

The user saves a full backup file to a place they choose or shares it, restores from a backup file (replacing all
data, or adding its workouts to the current data), and exports workouts as a spreadsheet file. Exporting body
measurements arrives with the body tracker (User Story 9).

**Why this priority**: Data lives only on the device. Losing a phone must not mean losing years of training history.

**Independent Test**: Log varied data, back it up, wipe the app, restore, and confirm every record and setting is back.
Log more sets, add the backup to them, and confirm only the missing workouts were added. Export to CSV and open it in a
spreadsheet app.

**Acceptance Scenarios**:

1. **Given** a backup made by this version, **When** it is restored, **Then** all data and settings match the moment
   of backup.
2. **Given** a backup from an older schema version, **When** it is restored, **Then** it is upgraded and restored; if
   the upgrade fails, the current data is unchanged.
3. **Given** a backup from a newer app version, **When** restore is attempted, **Then** it is refused with a clear
   message and the current data is unchanged.
4. **Given** an exercise name that contains a comma or quote, **When** exported to CSV, **Then** the row still opens
   correctly in a spreadsheet.
5. **Given** a backup and current data that share some workouts, **When** the user restores it with *Add workouts*,
   **Then** the backup's sets, set comments, workout comments, workout times and measurement records that are not
   already there are added, the duplicates are skipped, settings, routines and goals are unchanged, and a summary
   shows what was added and skipped.
6. **Given** a backup, **When** the user restores it with *Replace all data*, **Then** the red confirmation is shown
   before anything changes, and confirming behaves as scenario 1.

---

### User Story 6 - Train from routines (Priority: P2)

The user builds routines made of days, each with exercises that either have predefined sets, copy the previous
workout, or start empty. They apply a whole day (or one exercise) to the current date and log against it.

**Why this priority**: Most lifters follow a program. Routines remove repetitive entry.

**Independent Test**: Create a routine with one day containing one exercise of each populate type, apply it, and
confirm the pending sets created match the rules.

**Acceptance Scenarios**:

1. **Given** a routine exercise with predefined sets, **When** applied, **Then** one pending set is created per
   predefined set, filling empty values from the last time that routine set was logged.
2. **Given** a routine exercise set to copy the previous workout and never logged, **When** applied, **Then** one
   empty set is created.
3. **Given** a routine day with no exercises, **When** the user taps *LOG ALL*, **Then** the action is refused.
4. **Given** an exercise with three pending sets on today, **When** the user opens it and taps Save without selecting a
   set, **Then** the first pending set becomes a logged set with the entered values, no new set is added, and the
   fields show the second pending set's values.
5. **Given** a pending set heavier than any logged set, **When** it is created, **Then** it is not marked as a PR; it
   becomes a PR only once it is logged.

---

### User Story 7 - Time rests and workouts (Priority: P2)

Between sets the user runs a rest timer (optionally starting automatically after each saved set, with optional
vibration and sound), and records how long each workout lasted with a workout timer that can start and stop
automatically.

**Why this priority**: Rest timing is used during almost every session, and workout duration feeds the analysis.

**Independent Test**: Start a rest timer, leave the app, and confirm the notification counts down and alerts at zero.
Turn on workout timer auto-start and auto-stop, log a full session, and confirm the duration is saved.

**Acceptance Scenarios**:

1. **Given** a running rest timer, **When** the user starts another, **Then** the second start is ignored.
2. **Given** an exercise with no default rest, **When** the user enters a duration manually, **Then** it becomes the
   global default.
3. **Given** auto-start is on and today has no workout time, **When** the first set of the day is saved, **Then** the
   workout timer starts.

---

### User Story 12 - Switch from FitNotes (Priority: P2)

A user moving from FitNotes picks their FitNotes backup (`.fitnotes`) in Settings › Restore / Import. They either
replace everything in Lift Matrix with it, settings included, or add its workouts and body measurements to what they
have already logged in Lift Matrix. (Numbered after the P3 stories because it was added later; it ships with the other
P2 stories.)

**Why this priority**: People who would switch to Lift Matrix usually have years of history in another app. Without
bringing it along, Lift Matrix starts empty and switching costs them their records.

**Independent Test**: On a fresh install, import a FitNotes backup with *Replace all data* and compare every set,
comment, workout time and measurement record with the source file. Log some sets, then import the same file twice with
*Add workouts*: the first import adds only what is missing, and the second adds nothing.

**Acceptance Scenarios**:

1. **Given** a FitNotes backup, **When** it is imported with *Replace all data*, **Then** its categories, exercises,
   sets (values, dates, order, pending and complete flags), set and workout comments, workout times, routines, goals,
   measurements and records, plates, bars and favourites are in Lift Matrix with the changes in Detail §13.5, its
   settings are mapped, personal records are recalculated, and the app restarts.
2. **Given** Lift Matrix data and a FitNotes backup, **When** it is imported with *Add workouts*, **Then** sets go to the
   exercise with the same name, missing categories and exercises are created, settings are unchanged, and a summary
   shows what was added, skipped and not imported.
3. **Given** a Lift Matrix exercise and a FitNotes exercise with the same name but different types, **When** the file
   is imported with *Add workouts*, **Then** the FitNotes exercise is created as "Name (2)" with its sets.
4. **Given** a FitNotes backup already added once, **When** it is imported with *Add workouts* again, **Then** nothing
   is added and the summary says every set was skipped as a duplicate.
5. **Given** a file that is neither a Lift Matrix nor a FitNotes backup, or a FitNotes file missing a required column,
   **When** it is picked, **Then** it is refused with the reason and the current data is unchanged.
6. **Given** a date with a workout comment in Lift Matrix and a different one in the file, **When** the file is imported
   with *Add workouts*, **Then** the Lift Matrix comment is kept and the summary counts the one not imported.

---

### User Story 8 - Analyse progress and set goals (Priority: P3)

The user views graphs per workout, per exercise and over time, a category or exercise breakdown, a rep-max grid of
their records, and per-exercise statistics. They set goals per exercise and see progress toward each goal.

**Why this priority**: Analysis turns logged data into insight, but the app is useful without it.

**Independent Test**: With a known data set, open each analysis tab and goal type and compare the values shown with
hand-calculated totals, maxima and percentages.

**Acceptance Scenarios**:

1. **Given** a routine applied but not yet performed, **When** set totals are shown, **Then** the pending and all-zero
   placeholder sets are not counted.
2. **Given** a goal of 140 kg max weight and a best set of 120 kg, **When** the goal is shown, **Then** progress reads
   85% (truncated).
3. **Given** a period with no data, **When** a graph opens, **Then** it shows "No records found for the selected time
   period".
4. **Given** the Personal Records graph for a period, **When** it is drawn, **Then** records set before the period are
   carried in as the starting point.

---

### User Story 9 - Track body measurements (Priority: P3)

The user records body weight, body fat, girths and custom measurements, sets a goal direction for each, and sees
history, change since last time (coloured good or bad), and a graph.

**Why this priority**: A valued companion to training data, but independent of workout logging.

**Independent Test**: Enable a few measurements, add records over several dates, set goals, and confirm the colours,
history, graph and unit conversion behave as described.

**Acceptance Scenarios**:

1. **Given** a measurement with goal *Decrease*, **When** a lower value is recorded, **Then** the change is shown as
   good.
2. **Given** a measurement with records, **When** its unit changes from kg to lbs with *Convert*, **Then** both the
   records and the goal value are converted.
3. **Given** a custom unit used by a measurement, **When** the user tries to delete the unit, **Then** it is refused.

---

### User Story 10 - Calculate plates and working weights (Priority: P3)

The user enters a target weight and sees which plates to load on each side of the bar. They also use a set
calculator (percentage of a weight, rounded) and a 1RM calculator, and can manage their own plates and bars.

**Why this priority**: Convenience tools during a session, not core to the log.

**Independent Test**: With the default plate set and custom plate sets, enter targets that are and aren't exactly
loadable, and confirm the loading and messages.

**Acceptance Scenarios**:

1. **Given** a target that can't be loaded exactly, **When** calculated, **Then** the heaviest loadable weight below
   the target is shown, with a message naming it.
2. **Given** two loadings with the same total and number of plates, **When** calculated, **Then** the one that uses
   heavier plates first is shown.
3. **Given** a target at or below the bar weight, **When** calculated, **Then** an error is shown.

---

### User Story 11 - Automatic backup to Google Drive (Priority: P3)

The user turns on automatic backup with their Google account. The app then keeps the five newest backups in a private
app folder on their Drive, notifies them of failures if they choose, and lets them back up now, manage, download or
restore those backups.

**Why this priority**: Protects users who forget manual backups. It depends on the network and on local backup working
first.

**Independent Test**: Enable automatic backup, make changes, wait for the scheduled job, and confirm a backup appears.
Make six backups and confirm only five remain. Restore one onto a fresh install.

**Acceptance Scenarios**:

1. **Given** sign-in fails, **When** enabling automatic backup, **Then** it stays disabled and offers Retry and Cancel.
2. **Given** a successful backup less than 10 minutes ago, **When** the user taps *Backup Now*, **Then** the request is
   refused.
3. **Given** automatic backup is disabled, **When** the user confirms, **Then** scheduled backups stop and uploaded
   backups are kept.

---

### Edge Cases

- A day with only all-zero placeholder sets: the next save updates the placeholder instead of adding a new set.
- Moving sets onto a date that already has sets: moved sets may interleave with existing ones (ordering follows
  creation order, Detail §4.3).
- Decimal input in a comma-decimal locale: `1,5` is read as 1.5.
- A distance set with no unit chosen: the unit defaults (last used, else metres) and is never left unset.
- Ties: equal best sets resolve to the earliest; equal plate loadings resolve to heavier plates first; dates whose best
  estimated 1RM is 0 are not plotted.
- Restore of a corrupt file or a file missing the core data: refused with no change to current data.
- A backup or FitNotes file added to the data it came from: every set is a duplicate, so nothing is added.
- Adding a file whose measurement uses a different unit (for example Bodyweight in lbs against kg): its records are
  converted to the current unit.
- FitNotes data Lift Matrix can't hold (workout groups, comments on deleted sets, goal titles): not imported, and the
  *Add workouts* summary counts them.
- Automatic backup with no network, Google services unavailable or an expired sign-in: retried with backoff, and the failure
  is shown on Home and (if enabled) as a notification.
- Notifications disabled at OS level: the rest timer still runs, and the timer dialog offers a shortcut to system
  settings.
- Deleting history for only some exercises: the day's comment and time stay unless no sets remain on that day.
- Turning off "Track Personal Records" and on again: the app offers to recalculate records.
- Pending sets left on a past date: they stay as they are, are never counted, and are removed only if the user deletes
  them.

## Requirements *(mandatory)*

### Functional Requirements

**Platform and data ownership**

- **FR-001**: The app MUST work fully without a network connection; only Google Drive backup and Google sign-in need
  the network.
- **FR-002**: The app MUST have no user account and no server of its own, and MUST keep all user data on the device
  except backups and exports the user enables or starts.
- **FR-003**: Every feature MUST be available to every user, with no advertising and no paid tier.
- **FR-004**: v1 MUST ship on Android and MUST support Android 10 and every later version; acceptance scenarios are
  run on the oldest and newest supported versions. Backup files MUST be platform-neutral so a later iOS version can restore them.
- **FR-005**: v1 MUST be in English, with all text translatable later without changing behaviour, and dates and
  numbers formatted for the device locale. Punctuation that joins parts of a label comes from string resources, and
  number fields read the locale's digits as well as 0–9.

**Logging (Detail §4)**

- **FR-010**: Users MUST be able to page through days on Home, jump to today, and (optionally) skip dates without data.
- **FR-010a**: The top-level screens MUST show a bottom navigation bar with the released destinations: Today, Calendar
  and Settings in the first release, with Progress and Body added when they ship. Every destination MUST have an icon
  and a visible label. The bar MUST be hidden on the logging screen. Routines MUST be reachable from Home's overflow
  menu, and only from there (Detail §4.1).
- **FR-010b**: The logging screen MUST show a slim workout bar at the bottom with the current exercise's position among
  the day's exercises and no date. Tapping it MUST open a sheet showing the date being logged, the day's exercises
  (tap to switch), *Add exercise* and *Go to day view* (Detail §4.1).
- **FR-011**: Users MUST be able to add, select, update and delete sets for an exercise on a date, with fields matching
  the exercise type (Detail §4.2).
- **FR-012**: The app MUST prefill set fields from history using the rules in Detail §4.2.
- **FR-013**: Users MUST be able to reorder exercises within a day and sets within an exercise, and the order MUST
  survive restarts (Detail §4.3).
- **FR-014**: Users MUST be able to add one comment per set and one comment per workout day (Detail §4.4).
  `WorkoutComment` MUST contain at most one row per date; saving a comment MUST insert or update that date's row.
- **FR-015**: With *Mark Sets Complete* on, users MUST be able to tick sets complete and be offered the next exercise
  once the current one is done.
- **FR-016**: Users MUST be able to share a workout as text with the options in Detail §4.7.

**Exercises and categories (Detail §5, seed data)**

- **FR-020**: A new install MUST contain the 11 categories, 102 exercises, 15 measurements, 6 measurement units, default
  bars and plate sets listed in the seed data.
- **FR-020a**: Updates MUST NOT add, rename or remove built-in exercises or categories on an existing install.
- **FR-020b**: In v1, built-in exercises, categories and measurements MUST be shown in English. Their stored
  built-in keys MUST remain stable and available for future translation; renaming a built-in exercise or category
  MUST remove the key and preserve the user's name.
- **FR-021**: Users MUST be able to create, edit, favourite, search and delete exercises, with unique names and one of
  the ten exercise types.
- **FR-022**: Changing an exercise's type or weight unit on an exercise with history MUST follow the confirm-and-convert
  rules in Detail §5.
- **FR-023**: Users MUST be able to create, edit, colour, reorder and delete categories.
- **FR-023a**: Category colours MUST be shown with a per-theme display colour that keeps the hue and reaches at least
  3:1 contrast against the app's surfaces, for seeded and custom categories alike. Dots on the violet highlight
  (selected chips) are an accepted exception (Detail §5).
- **FR-024**: Exercise and category lists MUST sort alphabetically without regard to letter case.

**Records, timers and tools (Detail §4.5–4.7, §11, §12)**

- **FR-030**: The app MUST detect, store and recalculate personal records using the rules in Detail §12, for
  weight-and-reps exercises and the single-field types (weight, reps, distance, time), and MUST recalculate after
  deletes, moves, restores and exercise type changes. Pending sets MUST NOT be personal records and MUST be ignored when
  records are detected or recalculated.
- **FR-031**: The app MUST compute estimated 1RM with the formulas and rep table in Detail §12.
- **FR-032**: Users MUST be able to run a rest timer that keeps counting while the app is in the background and alerts
  at zero (Detail §4.5).
- **FR-033**: Users MUST be able to record workout start and end times manually or with an automatic timer
  (Detail §4.6). Each date MUST have at most one workout-time row; saving it MUST insert or update that date's row.
- **FR-034**: Users MUST have a plate calculator, set calculator and 1RM calculator, and be able to manage plates and
  bars per unit (Detail §4.7, §11).

**Routines (Detail §6)**

- **FR-040**: Users MUST be able to create, copy, reorder and delete routines, days and routine exercises, with
  predefined sets.
- **FR-041**: Applying a routine day or exercise MUST create pending sets according to its populate type.
- **FR-042**: When an exercise has pending sets on the day and no set is selected, Save MUST fill the first pending set
  with the entered values instead of adding a new set, and the fields MUST be prefilled from the next pending set.
  Pending sets MUST NOT be removed automatically.

**History (Detail §7)**

- **FR-050**: Users MUST be able to browse history by month and as a list, and filter by category (any or all) and by
  exercise with set criteria.
- **FR-051**: Users MUST be able to copy and move sets between dates with the options in Detail §7.
- **FR-052**: Users MUST be able to delete workout history by date range and exercise. When the delete covers all
  exercises, or no sets remain on a date, that date's workout comment and time MUST also be deleted.

**Analysis and goals (Detail §8, §9)**

- **FR-060**: Users MUST be able to view workout graphs, exercise graphs (including comparisons of up to 10 exercises),
  a breakdown, a rep-max grid and per-exercise statistics, over preset or custom periods.
- **FR-061**: Set counts everywhere MUST exclude all-zero placeholder sets and pending sets.
- **FR-062**: Users MUST be able to save favourite graph and rep-max grid configurations, including the graph period,
  and mark one as default.
- **FR-063**: Users MUST be able to create, edit, reorder and delete goals of the 15 goal types, and see progress as a
  percentage from 0 to 100.
- **FR-064**: Users MUST be able to share a graph as an image.

**Body tracker (Detail §10)**

- **FR-070**: Users MUST be able to enable, reorder, create and delete measurements and custom units, and record dated
  values with optional comments.
- **FR-071**: The app MUST colour changes good, bad or neutral according to each measurement's goal.
- **FR-072**: Changing a measurement's unit with *Convert* MUST convert both its records and its goal value.
- **FR-073**: Users MUST be able to show measurement records in the day view of the workout log.

**Backup, restore, export (Detail §13)**

- **FR-080**: Users MUST be able to save or share a full backup file, including settings. Backup files are not
  encrypted in v1, and the Save and Share options MUST show a notice that the file contains the user's personal
  training and body data and can be read by anyone who has it.
- **FR-081**: Restore MUST validate the file, upgrade older versions, refuse newer versions, and leave current data
  unchanged on any failure. This applies to both restore choices in FR-085.
- **FR-085**: Settings › Restore / Import MUST accept Lift Matrix backups and FitNotes backups, identify them by their
  contents, and offer *Replace all data* (with the red confirmation) or *Add workouts* for either (Detail §13.2).
- **FR-086**: *Add workouts* MUST add the file's workout history (sets, set comments, workout comments and workout times,
  with the categories and exercises they need) and measurement records in one transaction, without changing settings,
  routines, goals, favourites, plates or bars. It MUST match categories and exercises by exact name, skip sets
  that duplicate a logged set on the same date, keep a date's existing workout comment and time, convert measurement
  records to the current unit, recalculate records for affected exercises, and show a summary (Detail §13.2).
- **FR-087**: A FitNotes backup MUST be converted with the rules in Detail §13.5: every set, comment, workout time and
  measurement record Lift Matrix can hold is kept with its values, and the settings are mapped for *Replace all data*.
- **FR-082**: Users MUST be able to turn on automatic Google Drive backup, which keeps the 5 newest backups and retries
  on failure (Detail §13.3).
- **FR-083**: Users MUST be able to back up now, list, download, delete and restore Drive backups.
- **FR-084**: Users MUST be able to export workout data and body tracker data as CSV files in which every text cell is
  safely quoted.

**Data integrity**

- **FR-090**: Deleting any item MUST delete everything that depends on it; no hidden orphaned data may remain.
- **FR-091**: Multi-step changes (delete, copy, move, reorder, restore, import, *Add workouts*) MUST either complete
  fully or leave data unchanged.
- **FR-092**: Number entry MUST accept the device locale's decimal separator.

**Accessibility**

- **FR-095**: Every control MUST be labelled and operable with the Android screen reader (TalkBack). A control
  whose visible text is hidden from TalkBack MUST be described with that same text.
- **FR-096**: Every drag-to-reorder list (exercises, sets, categories, a routine's exercises and planned sets,
  measurements, favourites) MUST also offer a non-drag way to move an item (for example, Move up / Move down
  actions), on the node TalkBack focuses for that item. A routine's days, which can't be dragged, move with Move up /
  Move down in their menu.
- **FR-097**: Text MUST scale up to 200% without being clipped or overlapping (long titles wrap rather than truncate),
  and touch targets MUST be at least 48 dp.
- **FR-098**: Text MUST have a contrast ratio of at least 4.5:1 against its background in both light and dark themes.
- **FR-099**: Colour MUST NOT be the only way information is shown. Good/bad measurement changes, personal records,
  completed sets and category dots MUST also carry text, an icon or a screen-reader description.

**Settings (Detail §14)**

- **FR-100**: Users MUST be able to change theme, unit system, week start, default weight increment, Home display
  options and the logging preferences listed in Detail §14, with the defaults stated there.
- **FR-101**: A first-launch welcome MUST require choosing a unit system before continuing, and that choice MUST also
  set the units of the built-in body measurements.

### Key Entities

- **Category**: a named, coloured group of exercises (for example, Chest). Has an optional manual order.
- **Exercise**: something the user trains. Has a name, a category, one of ten types (which fields a set records),
  a display unit, notes, a weight increment, a default rest time and a favourite flag.
- **Set (training log entry)**: one performed or planned set of an exercise on a date, with weight, reps, distance
  and unit, and duration as the type requires. Flags for personal record, complete and pending.
- **Set comment / Workout comment**: free text attached to one set or to one day.
- **Workout time**: start and end of the session on a date.
- **Routine → Routine day → Routine exercise → Predefined set**: a training program and its planned sets.
- **Goal**: a target for one exercise (15 types), with optional start and target dates.
- **Measurement / Measurement record / Measurement unit**: a body metric, its dated values, and the unit they use.
- **Plate / Barbell**: equipment for the plate calculator, per unit (kg or lbs).
- **Graph favourite / Rep-max grid favourite**: saved analysis views.
- **Backup file**: a complete copy of the user's data and settings, with a schema version.
- **FitNotes backup file**: a backup made by the FitNotes app. Lift Matrix can read it but never writes one.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: After opening an exercise, a returning user can log a set that repeats their last session in 2 taps or
  fewer (open is prefilled, Save).
- **SC-002**: With the reference history (10 years, about 100,000 sets) on the reference phone (a mid-range Android
  phone about 4 years old), a cold start reaches today's log in under 2 seconds.
- **SC-003**: With the same history and phone, every analysis graph, the breakdown and the rep-max grid display in
  under 1.5 seconds.
- **SC-003a**: With the same history and phone, switching days on Home, opening an exercise and saving a set each
  complete in under 300 milliseconds.
- **SC-003b**: With the same history and phone, a full backup or a restore completes in under 15 seconds (excluding
  network upload time for Drive backup). The same limit applies to importing a FitNotes backup of the same size with
  *Replace all data*, and to adding a backup of the same size to the reference history with *Add workouts*.
- **SC-004**: A backup and restore round-trip reproduces 100% of records and settings, verified by comparing every
  record before and after.
- **SC-005**: Personal-record flags match an independent calculation for 100% of sets in a reference data set,
  including after deletes, moves and restores.
- **SC-006**: All logging, history, analysis, body tracker and calculator features work with the device in airplane
  mode.
- **SC-007**: No user data is lost when the app is killed or the phone restarts during any multi-step operation, and
  no partial backup or import file is left behind.
- **SC-008**: With automatic backup on and a network available, a backup exists on Drive within 4 hours of the first
  change, and no more than 5 backups are ever kept.
- **SC-009**: CSV exports open in common spreadsheet apps with every row in the right columns, including names that
  contain commas, quotes or line breaks.
- **SC-010**: Every screen passes an automated accessibility scan (on a 360 dp-wide screen) with no contrast,
  touch-target or missing-label errors, and a tester using only TalkBack can complete User Stories 1, 2 and 5 end to end.
- **SC-011**: Importing the FitNotes test fixture (a synthetic FitNotes database with a row for every conversion
  rule) with *Replace all data* keeps 100% of its sets, set comments, workout comments, workout times and measurement
  records that Detail §13.5 keeps. This is checked by comparing every value with the source, after the documented
  changes. A row that breaks a Lift Matrix data rule is fixed or dropped and never fails the import.
- **SC-012**: Adding the same Lift Matrix or FitNotes file twice with *Add workouts* adds nothing the second time. Adding
  a file to a fresh install gives the same sets, set comments, workout comments and workout times as *Replace all data*,
  compared by date, exercise name and values.

## Assumptions

- **Source of truth**: `docs/liftmatrix-spec.md` defines exact behaviour, and this spec does not repeat it. Its
  Clarifications section records decisions taken from 2026-11-23 to 2026-11-26.
- **Out of scope for v1**: supersets and workout groups (including FitNotes workout groups on import); exporting to
  FitNotes; iOS; localized UI and built-in-name translations;
  multi-device sync; user accounts; advertising; billing. Analytics and crash reporting are not in v1 but may be
  added later (Constitution, Principle I). V1 MUST keep all user-facing text in string resources and built-in names
  keyed for future translation.
- **Release phasing (definition of done)**: the first public release is done when User Stories 1–7 and 12 (P1 and P2)
  pass their acceptance scenarios and SC-001, SC-002, SC-003a, SC-003b, SC-004 to SC-007 and SC-009 to SC-012 are met. User
  Stories 8–11 (analysis and goals, body tracker, plate calculator, Drive backup) ship in later updates, each done when
  its own acceptance scenarios and related criteria pass (SC-003 for analysis, SC-008 for Drive backup). The first release creates the complete data model and all seed data,
  so later updates add features without changing the stored data. Screens and menu items for features not yet released
  are hidden, not shown disabled.
- **Users**: one person per device, training in the gym, often one-handed and between sets.
- **Scale**: up to about 10 years of training history (about 100,000 sets). This is also the reference data set for
  the performance criteria SC-002 to SC-003b, which are quality gates (Constitution, Testing & Quality Gates).
- **Accessibility**: FR-095 to FR-099 and SC-010 are a release gate (Constitution, Testing & Quality Gates). Graphs
  need a TalkBack summary but not point-by-point navigation or a data-table alternative in v1.
- **Dependencies**: Google sign-in and Google Drive (app-data folder only) for automatic backup; device notifications,
  vibration and background scheduling for timers and backups.
