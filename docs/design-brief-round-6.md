# IronIndex design brief: round 6

Everything not mentioned stays the way it is. This round makes the boards agree with each other and with Material 3 Expressive. A
review on 2026-12-17 found places where the same thing is drawn two ways, a few drawing slips, and some parts that
still follow the original Material 3, and the owner decided each one. There is one new piece to design, the rest-timer
pill's progress bar, plus a few new frames. Everything else is a correction to an existing board.
[`design/tokens.md`](design/tokens.md) already holds the decisions (see its Conventions section), so the tokens board
catches up with it (section 10). The numbers on the boards are sample data, so they don't need to be exact.

Every earlier rule still applies: both themes, 4.5:1 for text, 3:1 for marks, 48 dp targets, 200% text without
clipping, colour never the only signal, and the dialog button rules on the tokens page. The timer pill's bar is the one
agreed exception to the colour rule, because the pill shows the time as text.

## 1. Rules for every board

Apply these wherever they occur, including on boards not named below.

1. **Sentence case** for buttons, menu items, rows, tabs, chips and titles. Today the boards use three styles: ALL CAPS
   in Track and Edit sets, Title Case on the empty day and in Settings, sentence case elsewhere.
   - Track's *SAVE*, *CLEAR*, *UPDATE* and *DELETE* become *Save*, *Clear*, *Update* and *Delete*, with no letter
     spacing.
   - Edit sets' *ADD SET* and *UPDATE SET* become *Add set* and *Update set*.
   - The empty day's buttons become *Start new workout* and *Copy previous workout*.
   - Settings' rows become *Restore / import*, *Spreadsheet export*, *Calculate personal records* and *Delete workout
     history*.
   - Names keep their capitals: IronIndex, FitNotes, Google Drive, and Today, Track, History, Calendar and Settings
     when they name the tab (*Go to Track*). The uppercase label styles stay uppercase: section headings, field
     labels, "PLANNED", month titles and a routine day's heading.
2. **Section headings are violet, field labels grey**, in both themes.
   - A heading over a group of items is `uv.text`, as Selection, Settings and routine days already draw it.
   - A label over a single control is onSurfaceVariant, as the training screen's field cards draw it.
   - Changes: the filter sheet's CATEGORIES and Edit sets' WHEN APPLIED and PLANNED SETS become violet.
   - EXERCISE, ROUTINE NAME, NOTES, WEIGHT (KG), REPS, DISTANCE (KM) and TIME stay grey.
3. **Two date formats.** Long ("Tuesday, November 24") for a date on its own line or in a sentence. Short ("Tue, Nov
   24") where the date shares a compact line with other words, such as "Copy to Thu, Nov 26". The year follows after a
   comma only when it isn't the current year. A range joins two short dates without their weekdays ("Aug 26 – Nov
   24"). Changes:
   - The workout panel's date: today a long weekday with a short month ("Thursday, Nov 19"), it becomes all long
     ("Thursday, November 19").
   - Workout detail's title: "Thursday, Nov 19 2026" becomes "Thursday, November 19", since the boards' year is the
     current one.
   - Graph's range, in the later release.
4. **Icons in every action menu.** Every item in a menu opened from ⋮ or a long press leads with an 18–20 dp icon,
   so the labels line up. A choice list opened from a field (units, comparisons) stays text only. Changes:
   - Home's selection-mode ⋮: select_all, arrow_upward, arrow_downward.
   - Graph's ⋮: bar_chart for Stats, calculate for Calculators.
   - The new Calendar ⋮ frame (section 5).
5. **One share glyph**: `share`, three linked dots. Home's day menu draws the arrow out of a tray (ios_share); swap it.
6. **App bar titles at titleLarge** (22 sp, 600), except Home's date, which stays at 20 sp, 700. These change:
   - The training screen's exercise name on the Logging, History and Graph boards, and workout detail's date (19 sp,
     650 today).
   - The routine screens' titles and Home's selection bar ("1 selected"), at 20 sp, 600 today.
   - "Barbell Flat Bench Press" may now wrap onto two lines on the training screen. Draw it as it falls; titles wrap
     and are never cut short.
7. **Filled number tiles.** A number over a label is a filled tile with no outline. Home's summary tiles become
   ironCard (`#1B1E23` dark, `#FFFFFF` light) with no outline, matching the exercise cards under them. History's
   statistic tiles already follow this rule.
8. **The filled comment bubble is always violet** (`comment.filled`), on PR rows too. Home's rows and workout
   detail's rows draw it in the row's text colour today, white in dark and black in light.
9. **The 64 dp navigation bar**: Material 3 Expressive's short navigation bar (Compose `ShortNavigationBar`) on every
   board that has the bar. Icon above label, the Volt indicator pill behind the active icon as now, and
   surfaceContainerLow with the 1 dp outlineVariant top edge.
10. **Edit screens close with ✕.** A screen that edits a copy and saves on *Done* has ✕ at the left: Edit routine,
    New routine, and now Edit sets. A screen that has ← needs no *OK* or *Close* button too.
11. **Connected button groups** wherever one of a few options is picked in a row: *Match any* / *Match all*, and
    Graph's periods. Use Material 3 Expressive's connected button group, 48 dp tall, in place of the segmented
    control. The chosen button is secondaryContainer with a ✓ before its label, and the others are outlined.
12. **Progress bars** in the current Material 3 style. Leave a 4 dp gap between the fill and the track, and end the
    track with a 4 dp stop dot in the fill colour. The bar stays 6 dp tall.
13. **The ellipsis character**: "Adding workouts…", never three dots.

## 2. Logging: the rest-timer pill (new)

The 3 dp Volt line along the bottom of the app bar goes. It sits right above the Track tab's indicator and reads as a
second one. Instead, the pill itself shows how much rest is left.

- The pill stays as it is: 36 dp tall, full corners, the 18 dp timer icon and the time in num.timer (15 sp, 800),
  in onPrimaryContainer.
- Inside it, a bar grows from the left edge across the share of the rest already gone (time gone ÷ duration). The
  bar is `timer.elapsed`, `#4F6117` in dark and `#A6CC1F` in light. The rest of the pill is primaryContainer, as
  today, so a rest that has just started looks as the pill does now. The bar's right edge is straight, and the pill's
  rounded shape clips it.
- The text and icon sit over both parts and reach 5.9:1 on the bar in dark and 8.1:1 in light.
- The bar grows as the rest runs and fills the pill at 0:00. Then the pill turns back into the timer button, as now.
- The screen-reader label is unchanged ("Rest timer, 84 seconds left. Open timer").

Show dark at three moments: just started (2:55 of 3:00, almost empty), about halfway (1:24 of 3:00, the board's
current state) and near the end (0:12, almost full). Show light at halfway. If the two colours read poorly, adjust
them, keep 4.5:1 for the text over both, and put the new values on the tokens board.

The board also takes rule 1 (*Save*, *Clear*) and rule 6 (the title).

## 3. History

- **Date headers.** The header's button aligns its text by baseline, which pins the date to the top of the 48 dp row
  while the ⋮ beside it stays centred. Centre the date and its set count in the row, and keep the two on one baseline.
  The app already centres them.
- The title, per rule 6.

## 4. Selection

- **No matches.** *Create "Cable Incline Fly"* has spaces inside its quotes; drop them. The name stays title-cased from
  what was typed, as the board shows.
- **Chips.** A selected chip leads with a ✓ before its dot or icon, as the filter sheet's chips do. In the browse
  frame *All* is selected, so it reads "✓ All". Today its only cue in light is losing its outline for a fill at 1.1:1
  against the screen.

## 5. Calendar

- **List view.** The Month view toggle uses calendar_view_month (a grid). Today it is calendar_month, which looks like
  the Today action right beside it.
- **Workout panel.** The long date, per rule 3.
- **Workout detail.**
  - The title is the long date at 22 sp.
  - Drop the outlined 56 dp *OK*, since ← already closes the screen.
  - In Go to mode, the one remaining button is the Volt *Go to this day*, full width. That label is decided.
  - Select mode keeps *Cancel* and *Select*. It isn't drawn, and doesn't need to be.
- **Filter sheet.**
  - Header: the title alone; *Reset* leaves it.
  - Bottom row, pinned under the criteria: *Reset* at the left as an outlined pill (56 dp, label.actionLarge at 700,
    onSurface, 1 dp outline). *Show 5 workouts* (Volt) takes the rest of the width, 8 dp away.
  - *Reset* shows only while a filter is applied. Add a frame without one, where *Show N workouts* spans the row.
  - CATEGORIES violet and EXERCISE grey, per rule 2.
  - *Match any* / *Match all*: a connected button group with a ✓, per rule 11.
  - The weight row's value box (150) becomes outlined, like the comparison box beside it: 1 dp `outline` border,
    12 dp corners, no fill. Today it is filled.
- **Calendar ⋮ menu (new frame, dark).** Draw both versions with an icon on every item.
  - Month view: *Workout panel*, *Category dots* and *Navigation bar*, each with its tick.
  - List view: *Category dots*, *Category names* and *Show sets*.
  - Pick the icons. For example: bottom_panel_open, more_horiz, arrow_range, label and format_list_bulleted.

## 6. Home

- Summary tiles filled with no outline (rule 7), and the comment bubble violet (rule 8).
- The empty day's buttons in sentence case (rule 1).
- The day options menu's *Share* uses the `share` glyph (rule 5).
- Selection mode: icons in the ⋮ menu (rule 4), and "1 selected" at 22 sp (rule 6).
- The 64 dp navigation bar (rule 9).
- Unchanged, by decision: the previous and next chevrons in tonal circles beside the bare ⋮.

## 7. Routines

- Every routine screen's title at 22 sp: the list, a routine, *Edit routine*, *New routine* and *… · Edit sets*.
- **A routine with no days.** Replace the single line ("No days yet. Tap the pencil to add one.") with the shared empty
  state:
  - the 72 dp ironCard tile with an icon;
  - the title *No days yet*;
  - a message, for example "A day holds the exercises for one workout.";
  - a 56 dp Volt *Add day* with the add icon. It opens edit mode with its *Add day* dialog showing.

  Show both themes. The title and button label are decided; the message is yours.
- **Edit sets.** ✕ in place of ← (rule 10). WHEN APPLIED and PLANNED SETS violet (rule 2). *Add set* and *Update set*
  in sentence case (rule 1).

## 8. Settings › Data and Restore / Import

- The rows in sentence case (rule 1).
- The progress dialog: "Adding workouts…" with the … character (rule 13), and the bar with its gap and stop dot
  (rule 12).

## 9. Graph (later release)

- **Periods.** 3M, 6M, 1Y, All and Custom; 1M is dropped. Use a connected button group with a ✓ (rule 11), and check
  that it fits at 360 dp. Today Custom touches the rounded end at 390 dp.
- **⋮ menu**: icons, per rule 4.
- **No records.** Use the shared empty state, which has a tile, title, message and one button. Today it is a single
  line.
  - When the period hides older records, the button is an outlined 48 dp *Show all time*.
  - When the exercise has never been logged, show what History's never-logged state shows, *Go to Track* included.
- *Share graph image* uses `share` (rule 5), and the title is 22 sp (rule 6).

## 10. Color roles and tokens boards

- **Color roles.** The dark theme's card is `#1B1E23`; `#15171B` is container low. The outline row then reads "against
  card #1B1E23, 3.6 : 1" (it passes).
- **Tokens board.** Match docs/design/tokens.md:
  - the 64 dp navigation bar;
  - the `small` shape row (the filter sheet's and Graph's chips, not every chip), and the unit picker under `full`;
  - the new `timer.elapsed`, and the `comment.filled` and progress notes;
  - titleLarge for app bars, with `title.selection` and `title.training` removed;
  - labelLarge with no tracking;
  - the section heading and field label rule;
  - the icons: calendar_view_month, select_all, timer_off, palette and the Calendar menu's icons, with ios_share
    removed;
  - the filter sheet's bottom row, the button group and the chip ✓.

## Not changing

- Home's circled chevrons beside a bare ⋮.
- Chip corners: Selection's chips keep 10 dp, the filter sheet's and Graph's 8 dp. Only the tokens rows were wrong.

## Deliverables

1. The boards above corrected, in dark and light, at 390 dp and in the 360 dp frames where they exist.
2. New frames:
   - the timer pill (four states);
   - the Calendar ⋮ menu (month and list view);
   - the filter sheet without a filter applied;
   - the routine with no days, replacing the old frame;
   - Graph's two empty states.
3. The tokens and Color roles boards updated.
4. Final wording. This brief's text is a draft, and the board's wording wins, except the decided labels: *Go to this
   day*, *No days yet*, *Add day*, and the sentence-case names in rule 1.

## Follow-up after round 6

One change, to the Graph board's never-logged state (light, *Dumbbell Incline Bench Press*). It copied History's
never-logged state, as this brief asked, but that text and icon don't fit a graph.

- **Icon tile:** use the line-chart glyph from the *No records in this period* frame, not History's clock.
- **Message:** "Log a set of Dumbbell Incline Bench Press and its graph appears here." It replaces "Sets you log for
  Dumbbell Incline Bench Press appear here, newest first."
- **Keep:** the title *No history yet*, the outlined 48 dp *Go to Track*, and the type picker, share and periods
  staying hidden.
- **Deliverable:** re-export only "Graph — light, point tapped, rep-count lines, two empty states (later release)".
