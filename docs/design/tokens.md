# Lift Matrix design tokens · release 1

Transcribed from the Claude Design canvas, page *Lift Matrix tokens*, artboard *Tokens — both themes*
(`https://claude.ai/artifact/GAM6zgdahUvRgHm6tD7GuP#page-67ffe1bcd65c`, read 2026-11-28). The image
[`Tokens — both themes.png`](Tokens%20%E2%80%94%20both%20themes.png) is the same board. When the canvas changes,
update this file in the same change; the Compose theme (`androidApp/.../ui/theme/`) is built only from this file.

**Ahead of the canvas.** The design review of 2026-12-17 settled the comps' inconsistencies. Its decisions are written
into this file already, so some rows here differ from the boards until the round 6 comps are drawn
([`design-brief-round-6.md`](../design-brief-round-6.md)). Where a row changed in a way the boards don't show yet, it
says what it was. The [Conventions](#conventions) section collects the rules the review set.

- Material 3 role names map 1 : 1 to Compose `ColorScheme`, `Typography` and `Shapes`.
- Contrast targets: text ≥ 4.5 : 1, marks (icons, outlines, chart lines) ≥ 3 : 1, measured against the surface each
  token sits on ("vs"). Ratios use the WCAG 2 relative-luminance formula.
- Light theme uses Volt (`primary`) only as a fill, never as text or lines. Components that draw `primary` as text or
  lines (text buttons, focus ring, switch, radio, slider, text-field focus, date and time pickers) use `onSurface`
  in light. A chosen radio is `onSurface` in dark too, as the Routines comp draws Edit sets' options.

## Colour · Material 3 roles

| Role | Source | Dark | Light | Vs · note |
|---|---|---|---|---|
| primary | Volt | `#C5F23A` | `#C5F23A` | vs surface (3 : 1). Dark: fills, text and indicators. Light: fill only, never text |
| onPrimary | On-Volt ink | `#172000` | `#172000` | vs primary (4.5). Every label, icon and outline on Volt, both themes |
| primaryContainer | Volt tone | `#2E3A05` | `#E3F7A6` | Rest-timer pill (the part of the rest still to run; `timer.elapsed` fills the time gone), chips. Pale tint in light, not olive |
| onPrimaryContainer | Volt tone | `#DDF98A` | `#1F2A00` | vs primaryContainer (4.5) |
| secondary | Ultraviolet | `#A48BFF` | `#5B3FD6` | vs surfaceContainer (4.5). Set numbers, PR trophy, filled comment, section headings |
| onSecondary | Ultraviolet | `#1E0B5C` | `#FFFFFF` | vs secondary (4.5) |
| secondaryContainer | Ultraviolet | `#3A2A85` | `#E9E3FF` | PR row, selected chip |
| onSecondaryContainer | Ultraviolet | `#E7E0FF` | `#23126B` | vs secondaryContainer (4.5). PR row text and trophy |
| tertiary | Neutral slate | `#C5CCD8` | `#3E4654` | vs surface (4.5). No third brand hue; neutral emphasis only |
| onTertiary | Neutral | `#1B1E23` | `#FFFFFF` | vs tertiary (4.5) |
| tertiaryContainer | Neutral | `#2D323A` | `#DCE0E6` | |
| onTertiaryContainer | Neutral | `#F1F2F4` | `#121418` | vs tertiaryContainer (4.5) |
| error | Ember | `#FF7A5C` | `#C23B17` | vs surface (4.5). Delete and errors only |
| onError | Ember | `#3A0A00` | `#FFFFFF` | vs error (4.5) |
| errorContainer | Ember | `#5C1A0A` | `#FFDBD1` | |
| onErrorContainer | Ember | `#FFDBD1` | `#3A0A00` | vs errorContainer (4.5) |
| background | Neutral | `#0D0E11` | `#EFF1F4` | Same as surface |
| onBackground | Neutral | `#F1F2F4` | `#121418` | |
| surface | Neutral | `#0D0E11` | `#EFF1F4` | Screen background |
| onSurface | Neutral | `#F1F2F4` | `#121418` | Body text; also every text accent in light |
| surfaceVariant | Neutral | `#2D323A` | `#DCE0E6` | Stepper buttons |
| onSurfaceVariant | Neutral | `#A8AEB9` | `#4A505B` | vs surfaceContainerHighest (4.5). Secondary text, inactive icons |
| surfaceDim | Neutral | `#0D0E11` | `#DCE0E6` | |
| surfaceBright | Neutral | `#2D323A` | `#F7F8FA` | |
| surfaceContainerLowest | Neutral | `#08090B` | `#FFFFFF` | Non-standard use: light cards and menus sit here (white) |
| surfaceContainerLow | Neutral | `#15171B` | `#F7F8FA` | Navigation bar, workout bar. Not the card colour: cards are `ironCard` |
| surfaceContainer | Neutral | `#1B1E23` | `#ECEEF1` | Non-standard use: dark cards sit here. Use token `ironCard` |
| surfaceContainerHigh | Neutral | `#23272E` | `#E6E9EE` | Selected set row, contextual app bar, Selection's search bar |
| surfaceContainerHighest | Neutral | `#2D323A` | `#DCE0E6` | Menus (dark), stepper buttons. Category colours are checked against this |
| outline | Neutral | `#6E7581` | `#737A86` | vs surface (3 : 1). Unticked boxes, planned-set dashes, chip and button borders |
| outlineVariant | Neutral | `#2D323A` | `#DCE0E6` | Decorative dividers and edges only (navigation bar and workout bar top edge) |
| inverseSurface | Neutral | `#F1F2F4` | `#2D323A` | Snackbar |
| inverseOnSurface | Neutral | `#1B1E23` | `#F1F2F4` | |
| inversePrimary | Volt / ink | `#172000` | `#C5F23A` | vs inverseSurface (4.5). Snackbar action; dark uses on-Volt ink |
| scrim | Neutral | `#000000` | `#000000` | Alpha 62 % dark, 45 % light |
| surfaceTint | Neutral | `#0D0E11` | `#EFF1F4` | Equal to surface: turns tonal tint off |

## Colour · Lift Matrix tokens

App-specific tokens, with the surface each sits on. "Min" is the contrast it must reach; 0 means a fill whose
contrast is carried by its content.

| Token | Used for | Dark (on) | Light (on) | Min | Note |
|---|---|---|---|---|---|
| ironCard | Card background | surfaceContainer `#1B1E23` | surfaceContainerLowest `#FFFFFF` | — | Shape 24 dp, level 0 |
| wordmark.letters | Lift Matrix letters | `#FFFFFF` (`#0D0E11`) | `#0D0E11` (`#FFFFFF`) | 4.5 | Wordmark C6. Boards and brand only: the app shows no logo on its own screens (spec.md Session 2026-12-16) |
| wordmark.lNear | Layer behind the L, nearest | `#C5F23A` (`#0D0E11`) | `#5B3FD6` (`#FFFFFF`) | 3 | Below 32 dp type the layers drop and the L and M take their nearest-layer colour |
| wordmark.lBack | Layer behind the L, back | `#9FC51F` (`#0D0E11`) | `#9C80FF` (`#FFFFFF`) | 3 | |
| wordmark.mNear | Layer behind the M, nearest | `#A48BFF` (`#0D0E11`) | `#5B3FD6` (`#FFFFFF`) | 3 | |
| wordmark.mBack | Layer behind the M, back | `#6246E4` (`#0D0E11`) | `#9C80FF` (`#FFFFFF`) | 3 | Layers step 0.15 em to the left in all, with 0.03 em gaps cut out between them |
| onVolt | Anything on a Volt fill | `#172000` (`#C5F23A`) | `#172000` (`#C5F23A`) | 4.5 | Text, icons, check marks, outlines |
| nav.indicator | Active nav item pill | `#C5F23A` (`#15171B`) | `#C5F23A` (`#F7F8FA`) | 0 | Icon on it is onVolt; label is onSurface weight 700 |
| tab.indicator | Track / History underline | `#C5F23A` (`#0D0E11`) | `#121418` (`#EFF1F4`) | 3 | Light uses onSurface |
| row.selectedOutline | Set being edited, 2 dp | `#C5F23A` (`#23272E`) | `#121418` (`#E6E9EE`) | 3 | |
| uv.text | Set numbers, trophy, section headings | `#A48BFF` (`#1B1E23`) | `#5B3FD6` (`#FFFFFF`) | 4.5 | Every section heading, on every surface (see [Conventions](#conventions)); 5.9 : 1 or more on each |
| pr.container | PR row fill | `#3A2A85` (`#1B1E23`) | `#E9E3FF` (`#FFFFFF`) | 0 | Never the only signal: the trophy marks every PR row (no "PR" text) |
| pr.text | PR row text and trophy | `#E7E0FF` (`#3A2A85`) | `#23126B` (`#E9E3FF`) | 4.5 | |
| planned.outline | Dashed planned row, 1.5 dp | `#6E7581` (`#0D0E11`) | `#737A86` (`#EFF1F4`) | 3 | |
| planned.label | "PLANNED" and muted numbers | `#A8AEB9` (`#0D0E11`) | `#4A505B` (`#EFF1F4`) | 4.5 | |
| tick.fill | Ticked checkbox | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | |
| tick.check | Check mark | `#172000` (`#C5F23A`) | `#172000` (`#C5F23A`) | 3 | |
| tick.outline | Ticked box edge, 1.5 dp | `#C5F23A` (`#0D0E11`) | `#172000` (`#EFF1F4`) | 3 | Light needs the dark edge to reach 3 : 1 |
| tick.unticked | Empty box, 2 dp | `#6E7581` (`#0D0E11`) | `#737A86` (`#EFF1F4`) | 3 | |
| comment.empty | Outline bubble | `#A8AEB9` (`#0D0E11`) | `#4A505B` (`#EFF1F4`) | 3 | |
| comment.filled | Filled bubble | `#A48BFF` (`#0D0E11`) | `#5B3FD6` (`#EFF1F4`) | 3 | Filled shape + label "Edit set comment". Every set row that has a comment uses it: Track, History, Home and workout detail, PR rows too (4.2 : 1 on pr.container in dark, 5.4 in light). Review 2026-12-17: Home's and workout detail's were the row's text colour |
| change.good | Body change, good | `#5EDC9A` (`#1B1E23`) | `#187A45` (`#FFFFFF`) | 4.5 | Always with ▲ / ▼ and a sign |
| change.bad | Body change, bad | `#FF8AB8` (`#1B1E23`) | `#B0245F` (`#FFFFFF`) | 4.5 | Pink, kept apart from Ember |
| change.neutral | Body change, neutral | `#A8AEB9` (`#1B1E23`) | `#4A505B` (`#FFFFFF`) | 4.5 | |
| chart.goal | Goal line, dashed 6/4 | `#A48BFF` (`#1B1E23`) | `#5B3FD6` (`#FFFFFF`) | 3 | Labelled "Goal: value" |
| chart.trend | Trend line, dashed 2/3 | `#A8AEB9` (`#1B1E23`) | `#4A505B` (`#FFFFFF`) | 3 | |
| chart.grid | Grid lines, 1 dp | `#2D323A` (`#1B1E23`) | `#DCE0E6` (`#FFFFFF`) | 0 | Decorative |
| chart.axisText | Axis labels | `#A8AEB9` (`#1B1E23`) | `#4A505B` (`#FFFFFF`) | 4.5 | |
| cal.today | Today number, weight 800 | `#F1F2F4` (`#0D0E11`) | `#121418` (`#EFF1F4`) | 4.5 | Bold + underline (2 dp, 3 dp below the baseline), not colour |
| cal.selectedFill | Selected day circle | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | Number is onVolt |
| cal.selectedEdge | Selected circle edge | `#C5F23A` (`#0D0E11`) | `#172000` (`#EFF1F4`) | 3 | 1.5 dp edge |
| cal.filterActive | Filter action badge | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | Filled icon + badge with onVolt edge + "Filtered" chip |
| dialog.optionMain | Main option card fill | `#C5F23A` (`#1B1E23`) | `#C5F23A` (`#F7F8FA`) | 0 | Title, text and icon circle in onVolt `#172000` |
| dialog.optionDestructive | Destructive option outline, 1.5 dp | `#FF7A5C` (`#1B1E23`) | `#C23B17` (`#F7F8FA`) | 3 | Plus errorContainer icon circle; never colour alone |
| progress.track | Progress bar track | `#2D323A` (`#1B1E23`) | `#DCE0E6` (`#F7F8FA`) | 0 | Decorative. Starts 4 dp after the fill, as current Material 3 draws it |
| progress.indicator | Progress bar fill, 6 dp, and the stop dot | `#C5F23A` (`#2D323A`) | `#121418` (`#DCE0E6`) | 3 | Light uses onSurface: Volt on a light track is under 3 : 1. The 4 dp stop dot at the track's end is this colour. Review 2026-12-17: the bar was solid, with no gap or dot |
| timer.elapsed | Rest-timer pill, the time gone | `#4F6117` (`#2E3A05`) | `#A6CC1F` (`#E3F7A6`) | 0 | A bar inside the pill that grows from its start edge as the rest runs, empty at the start and full at 0:00; the rest of the pill is primaryContainer. The pill's text and icon (onPrimaryContainer) reach 5.9 : 1 on it in dark and 8.1 : 1 in light. The bar is shown by colour alone (1.8 : 1 against primaryContainer in dark, 1.6 : 1 in light), which is accepted because the pill shows the time as text. Review 2026-12-17: replaces the 3 dp line under the app bar, which shrank with the time left |

### Chart series (later release)

Lines also differ by dash and end label. Dark is checked against the graph card `#1B1E23`, light against `#FFFFFF`,
3 : 1 minimum.

| Series | Dark | Light |
|---|---|---|
| chart.series1 (first rep count) | `#C5F23A` | `#121418` |
| chart.series2 | `#A48BFF` | `#5B3FD6` |
| chart.series3 | `#5FD4E8` | `#00788C` |
| chart.series4 | `#FF9E6B` | `#B3501A` |
| chart.series5 | `#FFD54F` | `#3E6B8A` |
| chart.series6 | `#4DD0A1` | `#187A45` |
| chart.series7 | `#FF8AB8` | `#B0245F` |
| chart.series8 | `#8FB3FF` | `#2F5BD3` |
| chart.series9 | `#E0E0E0` | `#6B4E9B` |
| chart.series10 | `#D7A86E` | `#7A5230` |

## Category display colours

Rule (Detail §5): keep the hue and mix each channel toward white (dark theme) or black (light theme) in 2 % steps,
stopping at the first step that reaches 3 : 1 against `surfaceContainerHighest`: `#2D323A` (dark) and `#DCE0E6`
(light), the surfaces a dot is hardest to see on. Each channel is rounded half up after mixing. Colours that already
pass are unchanged. On the violet selected chip a dot may fall to about 2.7 : 1; that is accepted because the name is
always beside it.

| Picked | Seeded category | Dark display | vs `#2D323A` | Light display | vs `#DCE0E6` |
|---|---|---|---|---|---|
| `#54B2B6` | Quads | `#54B2B6` | 5.2 : 1 | `#40878A` | 3.1 : 1 |
| `#2ECC71` | — | `#2ECC71` | 6.1 : 1 | `#208F4F` | 3.1 : 1 |
| `#3498DB` | — | `#3498DB` | 4.1 : 1 | `#2D83BC` | 3.1 : 1 |
| `#9B59B6` | — | `#A163BA` | 3.1 : 1 | `#9B59B6` | 3.5 : 1 |
| `#607D8B` | Cardio | `#63808D` | 3.1 : 1 | `#607D8B` | 3.3 : 1 |
| `#16A085` | Hamstrings | `#16A085` | 3.9 : 1 | `#138D75` | 3.1 : 1 |
| `#27AE60` | Triceps | `#27AE60` | 4.5 : 1 | `#208F4F` | 3.1 : 1 |
| `#2980B9` | Back | `#2D83BA` | 3.1 : 1 | `#2980B9` | 3.2 : 1 |
| `#8E44AD` | Shoulders | `#A062BA` | 3.0 : 1 | `#8E44AD` | 4.4 : 1 |
| `#2C3E50` | — | `#707C88` | 3.0 : 1 | `#2C3E50` | 8.3 : 1 |
| `#F1C40F` | Abs | `#F1C40F` | 7.8 : 1 | `#957A09` | 3.1 : 1 |
| `#E67E22` | Glutes | `#E67E22` | 4.5 : 1 | `#BD671C` | 3.1 : 1 |
| `#E74C3C` | — | `#E74C3C` | 3.4 : 1 | `#E24A3B` | 3.0 : 1 |
| `#8D6E63` | Calves | `#927469` | 3.0 : 1 | `#8D6E63` | 3.5 : 1 |
| `#BDBDBD` | — | `#BDBDBD` | 6.9 : 1 | `#7D7D7D` | 3.1 : 1 |
| `#F39C12` | Biceps | `#F39C12` | 5.9 : 1 | `#AF700D` | 3.1 : 1 |
| `#D35400` | — | `#D35400` | 3.1 : 1 | `#D35400` | 3.1 : 1 |
| `#C0392B` | Chest | `#CA594D` | 3.1 : 1 | `#C0392B` | 4.1 : 1 |
| `#5D4037` | — | `#8E7973` | 3.2 : 1 | `#5D4037` | 7.0 : 1 |
| `#757575` | — | `#7B7B7B` | 3.0 : 1 | `#757575` | 3.5 : 1 |

**Hard to tell apart.** The board also lists palette pairs closer than ΔE 15 (CIE76) after adjustment; pairs under
ΔE 8 read as the same colour. The category name always sits beside the dot, but the colour picker should warn when
both colours of such a pair are in use.

## Type · Material 3 scale and Lift Matrix numerals

All Roboto Flex (variable: weight `wght`, width `wdth`), sizes in sp. Nothing shrinks below its size (no
auto-shrink). At 200 % font scale numerals scale linearly and the layout reflows: steppers restack, set rows wrap.
Numeral styles use tabular figures.

| Style | Weight | Width | Size | Line | Tracking | Tabular | Use |
|---|---|---|---|---|---|---|---|
| displayLarge | 400 | 100 | 57 | 64 | −0.25 | no | Not used |
| displayMedium | 400 | 100 | 45 | 52 | 0 | no | Not used |
| displaySmall | 400 | 100 | 36 | 44 | 0 | no | Empty-state numbers |
| headlineLarge | 400 | 100 | 32 | 40 | 0 | no | Not used |
| headlineMedium | 400 | 100 | 28 | 36 | 0 | no | Not used |
| headlineSmall | 600 | 100 | 24 | 32 | 0 | no | The rest timer's, restore choice's and import summary's titles; sheet headers |
| titleLarge | 600 | 100 | 22 | 28 | 0 | no | Every app bar title except Home's date: the training screen's exercise name, workout detail's date, the routine screens, Selection, Calendar, Settings, and the selection bar's count ("1 selected"). Also dialog titles and the workout sheet header. Long titles wrap (FR-097). Review 2026-12-17: the routine screens and the selection bar were 20 sp / 600, and the training screen and workout detail 19 sp / 650 |
| title.day | 700 | 100 | 20 | 24 | 0 | no | Home's date title, the empty day's "Nothing logged", empty-state titles |
| title.emptyCard | 700 | 100 | 18 | 24 | 0 | no | Calendar's empty-state card, "No workouts yet" |
| label.action | 700 / 800 | 100 | 15 | 20 | 0 | no | Dialog, workout sheet and 48 dp empty-state buttons (filled ones 800) |
| label.actionLarge | 700 / 800 | 100 | 16 | 20 | 0 | no | 56 dp buttons: workout detail's *Cancel* in Select mode and the filter sheet's *Reset* (700); the main action (800), such as *New routine*, *Add day*, *Create "…"*, *Show N workouts*, *Go to this day* |
| cal.weekday | 700 | 100 | 12 | 16 | 0 | no | The month grid's weekday letters (onSurfaceVariant) |
| cal.monthTitle | 800 | 100 | 13 | 18 | 1 | no | Month titles in the grid ("DECEMBER 2026") |
| cal.day | 400 / 800 | 100 | 14 | 20 | 0 | yes | Day numbers in the grid (today 800) |
| list.heading | 700 | 100 | 15 | 20 | 0 | no | History's day headers, the set selection dialog's *Select all* |
| list.item | 650 / 600 | 100 | 15 | 20 | 0 | no | The set selection dialog's exercise names and set values; at 600, routine exercise names and Edit sets' options |
| titleMedium | 650 | 100 | 17 | 24 | 0.15 | no | Card exercise name, Settings row titles; option card titles (800, or 700 when destructive), with no tracking |
| titleSmall | 600 | 100 | 14 | 20 | 0.1 | no | Tabs |
| bodyLarge | 400 | 100 | 16 | 24 | 0.5 | no | Search field text, list titles |
| bodyMedium | 400 | 100 | 14 | 20 | 0.25 | no | Body text |
| bodySmall | 400 | 100 | 13 | 18 | 0.25 | no | Subtitles, last-performed line |
| body.dialog | 400 | 100 | 15 | 22.5 | 0 | no | Dialog body text (onSurfaceVariant; a person's own notes and comments onSurface); a routine with no days |
| body.empty | 400 | 100 | 14 | 21 | 0 | no | Empty-state messages |
| body.note | 400 | 100 | 12 | 17.4 | 0 | no | A dialog's small print (History's note on what Copy does) |
| body.detail | 400 | 100 | 13 | 19 | 0 | no | A dialog's 13 sp small print: the restore choice's file name and "Neither choice can be undone.", the import summary's notes |
| body.small | 400 | 100 | 14 | 20 | 0 | no | Option card text, the import summary's *Not imported* counts |
| body.count | 400 | 100 | 15 | 20 | 0 | no | The import summary's counts ("Sets added") |
| labelLarge | 700 | 100 | 16 | 20 | 0 | no | Buttons: the training screen's *Save* / *Clear* and *Update* / *Delete*, Edit sets' *Add set* / *Update set* (*Save*, *Update*, *Add set* and *Update set* at 800). Review 2026-12-17: the 0.6 sp tracking went with the capitals |
| labelMedium | 700 | 100 | 12 | 16 | 0.6 | no | Uppercase section headings (`uv.text`) and field labels (onSurfaceVariant); see [Conventions](#conventions) |
| label.nav | 700 / 500 | 100 | 12 | 16 | 0 | no | Navigation bar labels (700 for the current destination) |
| label.menuItem | 400 | 100 | 15 | 20 | 0 | no | Menu items |
| label.summary | 400 | 100 | 12 | 16 | 0 | no | Home summary tile labels, History statistic labels, what each Edit sets option does |
| title.card | 700 | 100 | 16 | 20 | 0 | no | The empty day's *Copy previous workout* title; the workout panel's and list view's dates; at 650: workout detail's exercise names, the routine list's names, the days in *Move to another day* |
| label.compact | 600 / 700 | 100 | 14 | 20 | 0 | no | Filter condition names and *Match* options (selected 700), list view exercise names, Selection's category chips, a routine day's *Add exercise* (700), *Log all* (800), the import summary's *Not imported* heading (700) |
| routine.day | 800 | 100 | 13 | 18 | 0.8 | no | A routine day's heading ("DAY 1 · SQUAT"), in ultraviolet |
| label.fieldCompact | 700 | 100 | 11 | 16 | 0.6 | no | A compact field card's label in Edit sets ("WEIGHT (KG)"), onSurfaceVariant |
| list.exerciseName | 500 | 100 | 16 | 22 | 0 | no | Selection's exercise names; while searching 400, with the matched letters 800 |
| label.section | 700 | 100 | 12 | 16 | 0.8 | no | Selection's section label ("ALL EXERCISES · A–Z", "3 MATCHES"), in ultraviolet |
| label.chip | 600 / 650 | 100 | 13 | 18 | 0 | no | Filter category chips; the "Filtered · …" chip at 650 |
| field.value | 600 / 700 | 100 | 15 | 20 | 0 | no | The filter's exercise field; typed criterion values at 700 |
| labelSmall | 800 | 100 | 11 | 16 | 0.5 | no | "PLANNED", tags |
| num.stepper | 800 | 62 | 44 | 52 | 0 | yes | Weight / reps / distance field |
| num.stepper.time | 800 | 62 | 40 | 48 | 0 | yes | Hours, minutes and seconds in the time card |
| num.stepper.compact | 800 | 62 | 30 | 36 | 0 | yes | Edit sets' compact steppers and time parts |
| num.setRow | 750 | 80 | 19 | 24 | 0 | yes | Weight and reps in set rows (Home uses 18) |
| num.setNumber | 800 | 100 | 13 | 18 | 0 | yes | Set number in logging and Home set rows |
| num.sheetCount | 700 | 100 | 13 | 18 | 0 | yes | Set counts in the workout sheet; the progress dialog's percentage |
| num.unit | 400 | 100 | 12 | 16 | 0 | no | "kg", "reps" suffix |
| num.statUnit | 500 | 100 | 13 | 18 | 0 | no | The unit after a History statistic ("910 kg") |
| num.summary | 800 | 62 | 26 | 30 | 0 | yes | Home summary row |
| num.timer | 800 | 100 | 15 | 20 | 0 | yes | App-bar countdown, M:SS like the dialog's (`60:00` at the top; the dialog's uses 48 / width 62) |
| num.graphReadout | 800 | 62 | 32 | 36 | 0 | yes | Graph detail panel value |

Tracking is in sp (Compose `letterSpacing`).

## Shape

Material 3 Expressive shape steps.

| Step | Radius | Components |
|---|---|---|
| extraSmall | 4 dp | Not used |
| small | 8 dp | The filter sheet's and Graph's chips. Selection's 36 dp chips have 10 dp corners (Spacing, Chip). Review 2026-12-17: this row listed every chip and the unit picker |
| medium | 12 dp | Set rows, PR rows, text fields |
| notice (custom) | 14 dp | Notices on a filled card (the copy flow's "Choose a date…") |
| large | 16 dp | Stepper buttons, menus, FAB, summary tiles, History statistic tiles |
| largeIncreased | 20 dp | Small variant frames |
| ironCard (custom) | 24 dp | Cards, Settings sections. Between largeIncreased and extraLarge; its own token |
| extraLarge | 28 dp | Dialogs, bottom sheets (top corners), primary buttons at 56 dp |
| full | 50 % | Buttons, search bar, nav indicator, icon buttons, day circles, rest-timer pill, unit picker (36 dp, 18 dp corners) |

## Spacing and size

| Token | Value | Note |
|---|---|---|
| Grid unit | 4 dp | Steps 4 · 8 · 12 · 16 · 20 · 24 · 32 |
| Screen side margin | 16 dp | |
| Card padding | 12 dp | Set rows inset 8 dp inside the card |
| Gap between cards | 12 dp | |
| Gap inside cards | 4 / 8 dp | Rows 2–4, field blocks 8 |
| Set row (logging) | 52 dp | The whole row is the edit target |
| Set row (Home) | 34 dp | Visual only; the whole exercise card is the tap target. Columns 22 dp · flexible · 78 dp · 52 dp, 4 dp gaps, 10 dp sides; values right-aligned. Wraps instead at ≥ 150 % font scale |
| List row, one line | 56 dp | |
| List row, two lines | 68 dp | Exercise list, routine rows |
| Settings row | 72 dp | Inset 16 dp inside its card, 10 dp top and bottom |
| App bar | 64 dp | A top-level title with no navigation icon (Calendar, Settings) starts 20 dp from the edge |
| Home date bar | 64 dp | 4 dp all round, five 48 dp columns: an empty slot, ‹, the date, ›, ⋮. When a word of any title the bar can show would no longer fit between the arrows, the date drops onto its own full-width line under them, as logging's title does at 200 %; the arrows and ⋮ stay put. In English on a 360 dp screen that is from 150 % font scale (T303) |
| Month grid | 12 dp insets | Weekday letters 6 dp above the divider; month titles 12 dp above, 6 dp at the sides and below; cells at least 52 dp, 2 dp between weeks, a 34 dp circle, 3 dp, then the dots. At 360 dp the columns are 48 dp |
| Tab row | 48 dp | |
| Navigation bar | 64 dp | Material 3 Expressive's short navigation bar (Compose `ShortNavigationBar`), keeping the Volt indicator. Review 2026-12-17: was the 80 dp bar |
| Workout bar | 56 dp | Pinned to the bottom of logging |
| Primary button | 56 dp | Save, Start new workout |
| Secondary button | 48 dp | |
| Stepper button | 64 × 56 dp | Restacks below the number at ≥ 150 % font scale |
| Chip | 36 dp visual / 48 dp target | Selection's category chips: 10 dp corners, 14 dp at the sides, 8 dp apart, outlined or secondaryContainer. The filter sheet's category chips are 32 dp visual with 8 dp corners; the "Filtered" chip's clear button is a 48 dp target overhanging the 36 dp chip. Every selected chip leads with a ✓, before its dot or icon, so selection never shows by fill alone. Review 2026-12-17: Selection's chips had no ✓ |
| Button group | 48 dp | Match any / Match all, and (later) Graph's periods: a Material 3 Expressive connected button group. The selected button is secondaryContainer with a ✓ before its label; the others are outlined. Review 2026-12-17: was a segmented control with no ✓ |
| Filter sheet bottom row | 56 dp | Pinned under the criteria: *Reset* (outlined pill, only while a filter is applied) at the left, then *Show N workouts* (Volt) taking the rest of the width, 8 dp apart. Review 2026-12-17: *Reset* was an underlined text button beside the title |
| Filter value box | 48 dp | A criterion's typed value: 1 dp `outline` border, 12 dp corners, no fill, like the comparison dropdown beside it. Review 2026-12-17: was filled |
| Compact field card | 48 dp controls | Edit sets' fields: 20 dp corners, 8 dp padding, label indented 4 dp and 6 dp above; − / + 48 × 48 dp with 14 dp corners in surfaceContainerHighest, 4 dp apart; the value box at least 48 dp with 10 dp corners in surface. 8 dp between cards |
| Touch target | 48 × 48 dp minimum | Small visuals (checkbox 22, dots, chips) get transparent padding to 48 |

## Elevation

Tonal first; shadows only where a surface floats over content.

| Surface | Colour role | Elevation |
|---|---|---|
| Cards | ironCard | Level 0, no shadow |
| Menus | surfaceContainerHighest (dark) / surfaceContainerLowest (light) | Level 2 shadow, 16 dp corners. The ⋮ button that opened one sits on a surfaceContainerHighest circle while it is open |
| Dialogs | surfaceContainer (dark) / surfaceContainerLow (light) | Level 3 shadow over scrim |
| Bottom sheets | surfaceContainer (dark) / surfaceContainerLow (light) | Level 1 over scrim |
| FAB | primary (Volt) | Level 3 shadow |
| Navigation bar | surfaceContainerLow | Level 0 + 1 dp outlineVariant top edge |
| Workout bar | surfaceContainerLow | Level 0 + 1 dp outlineVariant top edge |
| Number tiles (a number over a label) | Home's summary: ironCard. History's statistics: surfaceContainerHigh, one step above the dialog | Level 0, filled, no outline. Review 2026-12-17: Home's were outlined, with no visible fill |

## Conventions

Rules the design review of 2026-12-17 set, so the same thing looks the same everywhere.

- **Capitalisation.** Sentence case for every button, menu item, row, tab, chip and title: *Save*, *Start new
  workout*, *Copy previous workout*, *Calculate personal records*. Names keep their capitals: Lift Matrix, FitNotes,
  Google Drive, and the destinations Today, Track, History, Calendar and Settings when they name the tab (*Go to
  Track*). Only the uppercase label styles stay in capitals: section headings, field labels, "PLANNED", the month
  grid's titles and a routine day's heading. The specs' Title Case item names (from FitNotes) name the items; the app
  shows them in sentence case.
- **Section headings and field labels.** Both are uppercase labels; their colour says which one it is, in both themes.
  - A **section heading** names a group of several items, such as a list section, a set of chips or options, or a
    group of rows or cards. It is `uv.text`. Examples: Selection's "ALL EXERCISES · A–Z", Settings' "DATA", a routine
    day's heading, Edit sets' "WHEN APPLIED" and "PLANNED SETS", and the filter sheet's "CATEGORIES".
  - A **field label** names the one control right under it. It is onSurfaceVariant. Examples: "WEIGHT (KG)", "REPS",
    "DISTANCE (KM)" and "TIME · H : MM : SS" on the training screen and in Edit sets, Edit routine's "ROUTINE NAME"
    and "NOTES", and the filter sheet's "EXERCISE".
  - Review 2026-12-17: the filter sheet's "CATEGORIES" and Edit sets' two headings were onSurfaceVariant.
- **Dates.** There are two formats, in the locale's order. The year follows after a comma only when it isn't the
  current year.
  - **Long** (`EEEE, MMMM d`: "Tuesday, November 24"; "Tuesday, November 24, 2025") for a date on its own line and in
    sentences. This covers the line under Home's *Today*, *Yesterday* or *Tomorrow*, workout detail's title, the workout sheet's header, the workout panel's
    date, History's and the list view's day headers, the workout time dialog's date, and a dialog's sentence such as
    "…copy the selected sets to Thursday, November 26?".
  - The line under Home's *Today*, *Yesterday* or *Tomorrow* is the short date instead on a day whose long date won't
    fit on one line, as on a 360 dp screen at 100 % text: *Tomorrow* over "Wed, Dec 30", while *Today* keeps "Tuesday,
    December 29" (2026-12-29).
  - **Short** (`EEE, MMM d`: "Tue, Nov 24") where the date shares a compact line with other words. Examples: an action
    title such as "Copy to Thu, Nov 26", the subtitle "From Tue, Nov 24", the copy and move notices, *Copy previous
    workout*'s line, and Delete workout history's dates.
  - A range joins two short dates without their weekdays: "Aug 26 – Nov 24".
  - Home's title on any other day splits the long date: the weekday ("Wednesday") as the title, and `MMMM d`
    ("September 30") under it, so it never wraps (2026-12-19).
  - Exceptions: a time on another day keeps `MMM d` after the time ("10:33 AM Dec 7", Detail §4.6), the month grid's
    title stays `MONTH yyyy`, and shared text always carries the year. Review 2026-12-17: there were five formats.
- **Menus.** Every item in an action menu (opened from ⋮ or a long press) leads with an 18–20 dp icon, so the labels
  line up. That includes selection mode's *Select all*, *Move up* and *Move down*. A choice list opened from a field
  (units, comparisons, exercise type, rest presets) shows only its values. Review 2026-12-17: selection mode's and
  Graph's ⋮ were text only.
- **App bar titles.** titleLarge everywhere except Home's date bar (title.day), which stays as drawn.
- **Closing a screen.** A screen that edits a copy and saves on *Done* closes with ✕ ("Close without saving"): Edit
  routine, New routine and Edit sets. ✕ discards the changes, asking first when anything changed. A screen that saves
  as it goes, or only shows, keeps ←. A screen that has ← needs no *OK* or *Close* button too. Review 2026-12-17: Edit
  sets had ←, and workout detail had an *OK* beside its ←.
- **Paging buttons.** Home's previous and next chevrons sit in tonal circles; workout detail's are bare, and
  Home's ⋮ is bare. This difference is deliberate and stays as drawn (review 2026-12-17).
- **Ellipsis.** Use the … character, never three dots: "Adding workouts…".

## Settings sections (design "Settings › Data — dark")

Every Settings section is an uppercase label over one card; the rows of Home Screen Settings form one card with no
label.

- **Label:** labelMedium, uppercase, `uv.text`, inset 4 dp from the card's edge, 8 dp above and below. Sections are
  8 dp apart, so 16 dp separates a card from the next label.
- **Card:** ironCard fill and shape, 4 dp padding at top and bottom, inside the 16 dp screen margin. Rows are
  separated by 1 dp outlineVariant dividers.
- **Rows:** at least 72 dp (Settings row), the title in titleMedium and its value or summary in bodySmall
  onSurfaceVariant, 2 dp apart. A switch sits at the right. Data rows, and Other's (Privacy policy, About), lead with
  a 24 dp icon, 16 dp before the text; Delete Workout History draws its icon and title in error.

## Dialog buttons

Every dialog draws its buttons the same way (design "Routines — states 2", History, Calendar and Logging dialogs).
All are `full` shape (pills), at least 48 dp tall, label.action (15 sp, no tracking); the app's shared components are
in `androidApp/.../ui/components/Dialogs.kt`. Every dialog's title is titleLarge and its body body.dialog
(`IronAlertDialog`); the rest timer, the restore choice and the import summary keep headlineSmall titles, as drawn.

**Rest timer.** No text buttons and no *Cancel*: − and + (64 × 56 dp, surfaceVariant, 10 seconds each, icons 26 dp)
either side of the time, shown as M:SS (`3:00`, `1:30`; num.timer at 48 / width 62), then one centred 64 dp Volt
circle with a 30 dp play icon in onPrimary, which becomes pause while a rest runs. Tapping outside the dialog or Back
closes it.

**Dialogs with their own frame.** `IronAlertDialog` is Material's AlertDialog, which pads every side 24 dp and can't
be re-padded. Four dialogs whose comps are spaced differently are built on `BasicAlertDialog` and a `Surface` instead,
with the same shape, `dialogContainerColor()` and elevation. The rest timer is built the same way, since it has no
button row at all:

| Dialog | File | Why |
|---|---|---|
| Restore choice | `ui/backup/RestoreFlow.kt` | 20 dp from the screen's edges, so the option cards' text has room at 200 % |
| History's day and set dialog | `ui/training/HistoryTab.kt` | Wider, so *Close*, *Edit* and *Copy* fit on one row at 360 dp |
| Set selection | `ui/components/SetSelectionDialog.kt` | 20 / 8 / 16 dp padding, the list between dividers |
| Import summary | `ui/backup/ImportSummaryDialog.kt` | 12 dp below *OK*, *OK* 16 dp from the side, full-width dividers when the list scrolls |
| Rest timer | `ui/training/RestTimerDialog.kt` | No button row: 20 dp between the title, − / time / + and the play circle |

This may be revisited: moving some back to `IronAlertDialog` would trade the comps' spacing for one dialog frame.

| Button | Look | Examples |
|---|---|---|
| Main action | primary (Volt) fill, onPrimary text, ExtraBold | Save, Copy, Move, Log, OK, Done, Go |
| Destructive action | error (Ember) fill, onError text, ExtraBold | Delete day, Delete routine, Restore, Discard |
| Middle action | outline border, onSurface text, Bold | Edit, Share, Options; the filter sheet's *Reset* (56 dp, left of *Show N workouts*) |
| Dismiss | text only, onSurface, Bold | Cancel, Close, Keep editing |

- Buttons sit at the bottom right in the order dismiss, middle, main.
- A **destructive confirmation** (deleting, overwriting or discarding data) leads with a 40 dp errorContainer circle
  holding a 22 dp onErrorContainer icon (trash for deletes and discards, warning for Restore and an exercise type
  change), centres its title, and confirms with the Ember pill. A confirmation that also needs a "cannot be undone"
  checkbox looks the same, with the pill disabled until it is ticked.
- A dialog with only a dismiss button (a picker) shows just the text button. Dismiss text is onSurface in both
  themes, not the Volt that other dark-theme text buttons use.
- A destructive action that opens a confirmation, such as Delete inside the comment dialogs, stays error-coloured text.
- The **set selection dialog** (copy, move, replace, share, *Log all*) is drawn 20 dp from the screen's edges with
  20 dp padding at the top, 8 dp at the sides and 16 dp at the bottom, 6 dp gaps, and the heading indented 12 dp. Its
  rows use the 22 dp tick (a dash when part ticked): *Select all* in list.heading over a divider, exercise headings
  and sets in list.item, sets indented 44 dp after their num.setNumber in ultraviolet. Set rows keep the 48 dp
  target, where the comp draws 44 dp. The buttons sit under a divider, with 8 dp padding.

### Option cards, scrolling and progress (design "Restore / Import — states 1 and 2")

- **Option cards.** When each choice needs a sentence, the choices are stacked cards instead of buttons: radius 20 dp,
  padding 16 dp, at least 72 dp tall, a 40 dp icon circle, a title and up to 3 lines of text. The whole card is one
  target, and its label reads the title and text; a card with a chevron adds "Asks you to confirm next.".
  - **Main:** `dialog.optionMain` fill, onVolt title and text, a `#172000` icon circle with a Volt icon.
  - **Destructive:** `dialog.optionDestructive` 1.5 dp outline, errorContainer icon circle, onSurface title,
    onSurfaceVariant text, and a chevron when it leads to a confirmation.
  - *Cancel* sits below the cards at the right, with any note (such as "Neither choice can be undone.") at the left.
    When the note wraps, *Cancel* moves to its own line, still at the right.
  - A dialog of option cards leaves 20 dp at each side of the screen (at most 560 dp wide) instead of the platform's
    dialog width, so the cards' text has room at 200%.
- **Scrolling.** A dialog taller than the screen scrolls. Choice dialogs scroll as a whole. List dialogs scroll the list
  between 1 dp dividers and keep their buttons pinned.
- **Progress dialog.** It can't be dismissed and has no buttons: a title, one status line, then a 6 dp determinate bar
  (`progress.track`, `progress.indicator`) with its percentage at the right, exposed as a progress bar so screen
  readers announce it. The bar is named by the title; the percentage text (num.sheetCount, onSurfaceVariant) is hidden
  from screen readers, since the bar already reports it.
- **Import summary.** Drawn in its own frame, not Material's: 24 dp above the title, 12 dp below *OK*, 12 dp between
  the title, the list and *OK*; the list inset 24 dp, *OK* 16 dp from the side. Each count is a body.count label with
  its number (num.summary at 20 sp; 17 sp, 750 under *Not imported*) on the label's first baseline, over a divider.
  When the list scrolls, its dividers run the dialog's full width.

## Empty states (designs Selection, History, Routines, Calendar and Graph)

Shared as `EmptyState` in `androidApp/.../ui/components/EmptyState.kt`, so they stay alike. Every empty screen uses
it; none is a bare line of text (review 2026-12-17).

- A 72 dp ironCard tile with a 34 dp onSurfaceVariant icon, a title.day heading, a body.empty message in
  onSurfaceVariant and one button: centred, 12 dp apart, with 8 dp more above the button.
- Buttons:
  - A 56 dp Volt pill with a 22 dp icon, 28 dp side padding and label.actionLarge: Selection's *Create "…"*, Routines'
    *New routine*, and a routine with no days' *Add day*.
  - A 48 dp pill with 24 dp side padding and label.action: Volt for Calendar's *Go to Today*, outlined for History's
    *Go to Track* and Graph's.
- A routine with no days: *No days yet*, with *Add day*. Review 2026-12-17: it was one line of text that named the
  pencil by its look.
- Graph with no records (later release): the same pattern. *Show all time* when the period hides older records,
  otherwise *Go to Track*. Review 2026-12-17: it was one line of text. Never logged: the line-chart tile, *No history
  yet*, "Log a set of <exercise> and its graph appears here." and *Go to Track*; the type picker, share and periods
  are hidden.
- Calendar's is a card: no icon, the ironCard fill with 24 dp corners and 20 dp padding, title.emptyCard, 10 dp gaps.
  It sits 16 dp under today's month, in the scrolling list, so it never covers a day.
- Selection hides *New exercise* while nothing matches: the empty state offers *Create "…"*.

## Icons

Material Symbols Rounded · FILL 0 (1 for active or filled states) · weight 500 · GRAD 0 light, −25 dark · optical
size 24 · 24 dp (18–20 dp inside rows and menus). Every action-menu item has one ([Conventions](#conventions), Menus).

| Symbol | Where |
|---|---|
| arrow_back | Back (logging, selection, routines, detail) |
| chevron_left / chevron_right | Previous / next day, previous / next workout, graph detail |
| more_vert | Day options, row menus, routine menu |
| add | Add exercise, New exercise, New routine, Add set, Add day, *Add workouts*, the rest timer's + (10 seconds more) |
| remove | Stepper minus, the rest timer's − (10 seconds less) |
| search | Search field |
| zoom_out | Selection's no-matches empty state (round 6 Selection board) |
| close | Clear search, exit selection, remove from routine |
| sort | Category order |
| star (fill 0 / 1) | Favourite chip, favourite row |
| edit | Edit, Edit routine |
| history | History menu item |
| delete | Delete, Delete Workout History |
| swap_horiz | Replace exercise, *Replace all data* |
| drag_indicator | Drag handles |
| check | Tick, selected |
| timer | Rest timer |
| play_arrow (fill 1) | Play in the rest timer dialog, read as "Start rest timer, 3 minutes" |
| pause (fill 1) | Pause in the rest timer dialog while a rest runs, read as "Pause rest timer, 2 minutes 53 seconds left". Not on the canvas: the dialog during a rest has no comp |
| description | Exercise notes, routine notes, the file in the restore choice |
| chat_bubble (fill 0 / 1) | Set comment empty / filled, workout comment |
| emoji_events | PR trophy, Calculate Personal Records |
| fitness_center | Today tab, empty day |
| calendar_month | Calendar tab, *Move this workout* in the copy menu |
| calendar_view_month | Calendar's Month view toggle, shown in the list view. Review 2026-12-17: it was calendar_month, which looked like the Today action beside it |
| settings | Settings tab |
| checklist | Routines (Home ⋮) |
| view_agenda | A routine with no days' empty state (review 2026-12-17) |
| schedule | Workout time |
| share | Share, everywhere: the day menu, *Share backup*, *Share export*, and (later) *Share graph image*. The only share glyph: the Home comp's arrow out of a tray (ios_share) is not used (review 2026-12-17) |
| content_copy | Copy, and *Add from workout* in a routine day's menu (round 6 Routines board) |
| expand_less | Workout bar chevron |
| error | Edit sets' "Add at least one planned set" error |
| filter_list | Calendar filter |
| view_list | Calendar's List view toggle, shown in the month view |
| today | Calendar Today action |
| info | Calendar picking-mode notice, "Name (2)" note in the *Add workouts* summary, About (Settings › Other) |
| privacy_tip | Privacy policy (Settings › Other), which opens in the browser |
| download / upload | Backup / Restore / Import (Settings › Data) |
| table | Spreadsheet Export |
| arrow_upward / arrow_downward | Move up / Move down, in every menu (selection mode's ⋮ included, review 2026-12-17) |
| select_all | *Select all* in selection mode's ⋮ |
| timer_off | *Cancel timer* in the workout time dialog's ⋮ |
| palette | *Colours* in the category list's ⋮ |
| arrow_drop_down | Unit and graph-type pickers |
| bar_chart | Stats (later), in the training screen's ⋮ too |
| calculate | Calculators (later), in the training screen's ⋮ too |
| trending_up | Progress tab (later) |
| monitor_weight | Body tab (later) |

## App icon

From the canvas's *Lift Matrix logo* page, boards *Final icon — step 1: 8D-4b, the locked mark*, *step 2: launcher,
store and splash* and *step 2: notification icon* (read 2026-12-24). The owner chose 8D-4b on dark and N1 on
2026-12-23 (spec.md Session 2026-12-24). The drawables and the Play PNG are generated from the boards' paths by
`tools/icons/` (`make_icons.py`, then `render_png.py`), so change them there and run both again.

**Launcher mark (8D-4b).** Three 25 kg plates and a bare sleeve end on a 108 dp canvas, drawn only with ellipses and
arcs. The plates are 23.5 × 26 dp radii, with faces 5.25 dp apart along the bar and the front face centred at 61.75, 54.
The front rim is an 18.75 × 20.75 dp ellipse, cut as a 1.5 dp gap. The sleeve end is a 5 × 5.5 dp face at 66, 54 with a
1.3 dp ring. Every other part is separated by a 1.8 dp gap in the background colour. Everything sits inside the 66 dp
safe zone; the widest point is 31.25 dp from the centre.

| Layer | Colour | vs #0D0E11 |
|---|---|---|
| Back plate edge | `#6246E4` | 3.2 : 1 |
| Back plate face | `#7457F0` | 4.0 : 1 |
| Middle plate edge | `#9C80FF` | 6.4 : 1 |
| Middle plate face | `#B09CFF` | 8.3 : 1 |
| Front plate edge | `#9FC51F` | 9.6 : 1 |
| Front plate face (Volt) | `#C5F23A` | 14.8 : 1 |
| Sleeve side | `#8E96A3` | 6.5 : 1 |
| Sleeve end | `#D9DDE4` | 14.2 : 1 |
| Background and gaps | `#0D0E11` | — |

The edges carry the silhouette, so the back edge was lifted from `#4B31C2` to `#6246E4` to keep 3 : 1.

| Item | Spec |
|---|---|
| Adaptive icon | `mipmap-anydpi/ic_launcher` and `ic_launcher_round`. The background layer is solid `#0D0E11`. The foreground is the mark with its gaps drawn as `#0D0E11` strokes. The monochrome layer is one colour with every gap cut out, for themed icons on Android 13 and later. The debug build uses the same icon |
| Splash, dark | The foreground alone on a `#0D0E11` window, with no icon background. Icon 288 dp; the mark sits in its 192 dp circle |
| Splash, light | The mark on a `#0D0E11` icon background, on a `#EFF1F4` window, with dark status bar icons. Icon 240 dp; the mark sits in its 160 dp circle |
| Splash theme | The app's `app_theme`, set as the application night mode on Android 12 and later. On Android 10 and 11 the system's dark mode decides |
| Notification icon (N1 · Stack) | 24 dp, white on transparent, inside the 20 dp live area. Three plate silhouettes (7 × 9 dp radii, 2.75 dp apart) with 1 dp gaps, and the sleeve end (2.1 × 2.3 dp) cut out |
| Notification colour | Volt `#C5F23A` while `app_theme` is Dark, Ultraviolet `#5B3FD6` while it is Light: the circle behind the small icon on Android 10 to 16. Android 17's shade shows the launcher icon instead |
| Google Play icon | [`docs/store/play-icon-512.png`](../store/play-icon-512.png): 512 × 512, 32-bit RGBA, sRGB, a full square with no rounded corners or shadow. The 72 dp visible area of the background and foreground, scaled to fill it |

## Motion and states

| Item | Spec |
|---|---|
| Scheme | Expressive for spatial motion (sheets, FAB, dialogs); standard for effects (colour, fade) |
| Day paging (Home, workout detail) | Shared axis X, 300 ms, fastSpatial spring; content keeps its scroll position per day |
| Open workout / filter sheet | Expressive default spatial spring from the bar; scrim fades with defaultEffects |
| PR appears | Violet container fades in (fastEffects); trophy scales 0.6 → 1 (fastSpatial). Haptic CONFIRM |
| Reduced motion | All of the above become 150 ms cross-fades |
| Pressed / focused / dragged | Material 3 default state layers: 10 % / 10 % / 16 % of the content colour. On Volt fills the layer uses `#172000` |
| Focus indicator | 3 dp outline, 2 dp offset, full shape. Dark `#C5F23A`, light `#121418` (both ≥ 3 : 1) |
