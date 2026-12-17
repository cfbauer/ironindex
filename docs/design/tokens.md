# IronIndex design tokens · release 1

Transcribed from the Claude Design canvas, page *IronIndex tokens*, artboard *Tokens — both themes*
(`https://claude.ai/artifact/GAM6zgdahUvRgHm6tD7GuP#page-67ffe1bcd65c`, read 2026-11-28). The image
[`Tokens — both themes.png`](Tokens%20%E2%80%94%20both%20themes.png) is the same board. When the canvas changes,
update this file in the same change; the Compose theme (`androidApp/.../ui/theme/`) is built only from this file.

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
| primaryContainer | Volt tone | `#2E3A05` | `#E3F7A6` | Rest-timer pill, chips. Pale tint in light, not olive |
| onPrimaryContainer | Volt tone | `#DDF98A` | `#1F2A00` | vs primaryContainer (4.5) |
| secondary | Ultraviolet | `#A48BFF` | `#5B3FD6` | vs surfaceContainer (4.5). Set numbers, PR trophy, filled comment, section labels |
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
| surfaceContainerLow | Neutral | `#15171B` | `#F7F8FA` | Summary tiles, navigation bar, workout bar |
| surfaceContainer | Neutral | `#1B1E23` | `#ECEEF1` | Non-standard use: dark cards sit here. Use token `ironCard` |
| surfaceContainerHigh | Neutral | `#23272E` | `#E6E9EE` | Selected set row, contextual app bar, Selection's search bar |
| surfaceContainerHighest | Neutral | `#2D323A` | `#DCE0E6` | Menus (dark), stepper buttons. Category colours are checked against this |
| outline | Neutral | `#6E7581` | `#737A86` | vs surface (3 : 1). Unticked boxes, planned-set dashes, chip and button borders |
| outlineVariant | Neutral | `#2D323A` | `#DCE0E6` | Decorative dividers and edges only (summary tiles) |
| inverseSurface | Neutral | `#F1F2F4` | `#2D323A` | Snackbar |
| inverseOnSurface | Neutral | `#1B1E23` | `#F1F2F4` | |
| inversePrimary | Volt / ink | `#172000` | `#C5F23A` | vs inverseSurface (4.5). Snackbar action; dark uses on-Volt ink |
| scrim | Neutral | `#000000` | `#000000` | Alpha 62 % dark, 45 % light |
| surfaceTint | Neutral | `#0D0E11` | `#EFF1F4` | Equal to surface: turns tonal tint off |

## Colour · IronIndex tokens

App-specific tokens, with the surface each sits on. "Min" is the contrast it must reach; 0 means a fill whose
contrast is carried by its content.

| Token | Used for | Dark (on) | Light (on) | Min | Note |
|---|---|---|---|---|---|
| ironCard | Card background | surfaceContainer `#1B1E23` | surfaceContainerLowest `#FFFFFF` | — | Shape 24 dp, level 0 |
| wordmark.fill | IRONINDEX badge | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | Same lockup both themes. Foundation boards only: the app shows no badge (spec.md Session 2026-12-16) |
| wordmark.ink | IRONINDEX text | `#172000` (`#C5F23A`) | `#172000` (`#C5F23A`) | 4.5 | |
| onVolt | Anything on a Volt fill | `#172000` (`#C5F23A`) | `#172000` (`#C5F23A`) | 4.5 | Text, icons, check marks, outlines |
| nav.indicator | Active nav item pill | `#C5F23A` (`#15171B`) | `#C5F23A` (`#F7F8FA`) | 0 | Icon on it is onVolt; label is onSurface weight 700 |
| tab.indicator | Track / History underline | `#C5F23A` (`#0D0E11`) | `#121418` (`#EFF1F4`) | 3 | Light uses onSurface |
| row.selectedOutline | Set being edited, 2 dp | `#C5F23A` (`#23272E`) | `#121418` (`#E6E9EE`) | 3 | |
| uv.text | Set numbers, trophy, Settings section labels | `#A48BFF` (`#1B1E23`) | `#5B3FD6` (`#FFFFFF`) | 4.5 | |
| pr.container | PR row fill | `#3A2A85` (`#1B1E23`) | `#E9E3FF` (`#FFFFFF`) | 0 | Never the only signal: the trophy marks every PR row (no "PR" text) |
| pr.text | PR row text and trophy | `#E7E0FF` (`#3A2A85`) | `#23126B` (`#E9E3FF`) | 4.5 | |
| planned.outline | Dashed planned row, 1.5 dp | `#6E7581` (`#0D0E11`) | `#737A86` (`#EFF1F4`) | 3 | |
| planned.label | "PLANNED" and muted numbers | `#A8AEB9` (`#0D0E11`) | `#4A505B` (`#EFF1F4`) | 4.5 | |
| tick.fill | Ticked checkbox | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | |
| tick.check | Check mark | `#172000` (`#C5F23A`) | `#172000` (`#C5F23A`) | 3 | |
| tick.outline | Ticked box edge, 1.5 dp | `#C5F23A` (`#0D0E11`) | `#172000` (`#EFF1F4`) | 3 | Light needs the dark edge to reach 3 : 1 |
| tick.unticked | Empty box, 2 dp | `#6E7581` (`#0D0E11`) | `#737A86` (`#EFF1F4`) | 3 | |
| comment.empty | Outline bubble | `#A8AEB9` (`#0D0E11`) | `#4A505B` (`#EFF1F4`) | 3 | |
| comment.filled | Filled bubble | `#A48BFF` (`#0D0E11`) | `#5B3FD6` (`#EFF1F4`) | 3 | Filled shape + label "Edit set comment" |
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
| cal.workoutRing | Day with workout, dots off | `#A8AEB9` (`#0D0E11`) | `#4A505B` (`#EFF1F4`) | 3 | 1.5 dp ring |
| cal.filterActive | Filter action badge | `#C5F23A` (`#0D0E11`) | `#C5F23A` (`#EFF1F4`) | 0 | Filled icon + badge with onVolt edge + "Filtered" chip |
| dialog.optionMain | Main option card fill | `#C5F23A` (`#1B1E23`) | `#C5F23A` (`#F7F8FA`) | 0 | Title, text and icon circle in onVolt `#172000` |
| dialog.optionDestructive | Destructive option outline, 1.5 dp | `#FF7A5C` (`#1B1E23`) | `#C23B17` (`#F7F8FA`) | 3 | Plus errorContainer icon circle; never colour alone |
| progress.track | Progress bar track | `#2D323A` (`#1B1E23`) | `#DCE0E6` (`#F7F8FA`) | 0 | Decorative |
| progress.indicator | Progress bar fill, 6 dp | `#C5F23A` (`#2D323A`) | `#121418` (`#DCE0E6`) | 3 | Light uses onSurface: Volt on a light track is under 3 : 1 |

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

## Type · Material 3 scale and IronIndex numerals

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
| titleLarge | 600 | 100 | 22 | 28 | 0 | no | App bar title, dialog titles, workout sheet header |
| title.day | 700 | 100 | 20 | 24 | 0 | no | Home's date title, the empty day's "Nothing logged", empty-state titles |
| title.emptyCard | 700 | 100 | 18 | 24 | 0 | no | Calendar's empty-state card, "No workouts yet" |
| title.selection | 600 | 100 | 20 | 24 | 0 | no | Selection bar count ("1 selected"); the routine screens' titles (list, routine, *Edit routine*, *… · Edit sets*) |
| title.training | 650 | 100 | 19 | 23 | 0 | no | Exercise name in the training screen's app bar |
| label.action | 700 / 800 | 100 | 15 | 20 | 0 | no | Dialog, workout sheet and 48 dp empty-state buttons (filled ones 800) |
| label.actionLarge | 700 / 800 | 100 | 16 | 20 | 0 | no | 56 dp buttons: workout detail's *OK* and *Cancel* (700); the main action (800), such as *New routine*, *Create "…"*, *Show N workouts*, *Go to* |
| label.timerStep | 800 | 100 | 14 | 20 | 0 | no | The rest timer's −10 and +10 |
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
| labelLarge | 700 | 100 | 16 | 20 | 0.6 | no | Buttons (SAVE uses 800) |
| labelMedium | 700 | 100 | 12 | 16 | 0.6 | no | Section labels, field labels |
| label.nav | 700 / 500 | 100 | 12 | 16 | 0 | no | Navigation bar labels (700 for the current destination) |
| label.menuItem | 400 | 100 | 15 | 20 | 0 | no | Menu items |
| label.summary | 400 | 100 | 12 | 16 | 0 | no | Home summary tile labels, History statistic labels, what each Edit sets option does |
| title.card | 700 | 100 | 16 | 20 | 0 | no | The empty day's *Copy Previous Workout* title; the workout panel's and list view's dates; at 650: workout detail's exercise names, the routine list's names, the days in *Move to another day* |
| label.compact | 600 / 700 | 100 | 14 | 20 | 0 | no | Filter condition names and *Match* options (selected 700), list view exercise names, Selection's category chips, the workout strip's count (700), a routine day's *Add exercise* (700), *Log all* (800), the import summary's *Not imported* heading (700) |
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
| num.timer | 800 | 100 | 15 | 20 | 0 | yes | App-bar countdown (the dialog uses 48 / width 62) |
| num.graphReadout | 800 | 62 | 32 | 36 | 0 | yes | Graph detail panel value |

Tracking is in sp (Compose `letterSpacing`).

## Shape

Material 3 Expressive shape steps.

| Step | Radius | Components |
|---|---|---|
| extraSmall | 4 dp | Not used |
| small | 8 dp | Chips, wordmark badge, unit picker |
| medium | 12 dp | Set rows, PR rows, text fields |
| notice (custom) | 14 dp | Notices on a filled card (the copy flow's "Choose a date…") |
| large | 16 dp | Stepper buttons, menus, FAB, summary tiles, History statistic tiles |
| largeIncreased | 20 dp | Small variant frames |
| ironCard (custom) | 24 dp | Cards, Settings sections. Between largeIncreased and extraLarge; its own token |
| extraLarge | 28 dp | Dialogs, bottom sheets (top corners), primary buttons at 56 dp |
| full | 50 % | Buttons, search bar, nav indicator, icon buttons, day circles, rest-timer pill |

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
| Month grid | 12 dp insets | Weekday letters 6 dp above the divider; month titles 12 dp above, 6 dp at the sides and below; cells at least 52 dp, 2 dp between weeks, a 34 dp circle, 3 dp, then the dots. At 360 dp the columns are 48 dp |
| Tab row | 48 dp | |
| Navigation bar | 80 dp | |
| Workout bar | 56 dp | Pinned to the bottom of logging |
| Primary button | 56 dp | Save, Start New Workout |
| Secondary button | 48 dp | |
| Stepper button | 64 × 56 dp | Restacks below the number at ≥ 150 % font scale |
| Chip | 36 dp visual / 48 dp target | Selection's category chips: 10 dp corners, 14 dp at the sides, 8 dp apart, outlined or secondaryContainer. The filter sheet's category chips are 32 dp visual; the "Filtered" chip's clear button is a 48 dp target overhanging the 36 dp chip |
| Compact field card | 48 dp controls | Edit sets' fields: 20 dp corners, 8 dp padding, label indented 4 dp and 6 dp above; − / + 48 × 48 dp with 14 dp corners in surfaceContainerHighest, 4 dp apart; the value box at least 48 dp with 10 dp corners in surface. 8 dp between cards |
| Workout strip | 52 dp | ‹ N workouts ›: menu colours, 1 dp outline border, level 2 shadow |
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

## Settings sections (design "Settings › Data — dark")

Every Settings section is an uppercase label over one card; the rows of Home Screen Settings form one card with no
label.

- **Label:** labelMedium, uppercase, `uv.text`, inset 4 dp from the card's edge, 8 dp above and below. Sections are
  8 dp apart, so 16 dp separates a card from the next label.
- **Card:** ironCard fill and shape, 4 dp padding at top and bottom, inside the 16 dp screen margin. Rows are
  separated by 1 dp outlineVariant dividers.
- **Rows:** at least 72 dp (Settings row), the title in titleMedium and its value or summary in bodySmall
  onSurfaceVariant, 2 dp apart. A switch sits at the right. Data rows lead with a 24 dp icon, 16 dp before the text;
  Delete Workout History draws its icon and title in error.

## Dialog buttons

Every dialog draws its buttons the same way (design "Routines — states 2", History, Calendar and Logging dialogs).
All are `full` shape (pills), at least 48 dp tall, label.action (15 sp, no tracking); the app's shared components are
in `androidApp/.../ui/components/Dialogs.kt`. Every dialog's title is titleLarge and its body body.dialog
(`IronAlertDialog`); the rest timer, the restore choice and the import summary keep headlineSmall titles, as drawn.

**Dialogs with their own frame.** `IronAlertDialog` is Material's AlertDialog, which pads every side 24 dp and can't
be re-padded. Four dialogs whose comps are spaced differently are built on `BasicAlertDialog` and a `Surface` instead,
with the same shape, `dialogContainerColor()` and elevation:

| Dialog | File | Why |
|---|---|---|
| Restore choice | `ui/backup/RestoreFlow.kt` | 20 dp from the screen's edges, so the option cards' text has room at 200 % |
| History's day and set dialog | `ui/training/HistoryTab.kt` | Wider, so *Close*, *Edit* and *Copy* fit on one row at 360 dp |
| Set selection | `ui/components/SetSelectionDialog.kt` | 20 / 8 / 16 dp padding, the list between dividers |
| Import summary | `ui/backup/ImportSummaryDialog.kt` | 12 dp below *OK*, *OK* 16 dp from the side, full-width dividers when the list scrolls |

This may be revisited: moving some back to `IronAlertDialog` would trade the comps' spacing for one dialog frame.

| Button | Look | Examples |
|---|---|---|
| Main action | primary (Volt) fill, onPrimary text, ExtraBold | Save, Copy, Move, Log, OK, Done, Go |
| Destructive action | error (Ember) fill, onError text, ExtraBold | Delete day, Delete routine, Restore, Discard |
| Middle action | outline border, onSurface text, Bold | Edit, Share, Options |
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

## Empty states (designs Selection, History, Routines and Calendar)

Shared as `EmptyState` in `androidApp/.../ui/components/EmptyState.kt`, so they stay alike.

- A 72 dp ironCard tile with a 34 dp onSurfaceVariant icon, a title.day heading, a body.empty message in
  onSurfaceVariant and one button: centred, 12 dp apart, with 8 dp more above the button.
- Buttons:
  - A 56 dp Volt pill with a 22 dp icon, 28 dp side padding and label.actionLarge: Selection's *Create "…"*, Routines'
    *New routine*.
  - A 48 dp pill with 24 dp side padding and label.action: Volt for Calendar's *Go to Today*, outlined for History's
    *Go to Track*.
- Calendar's is a card: no icon, the ironCard fill with 24 dp corners and 20 dp padding, title.emptyCard, 10 dp gaps.
  It sits 16 dp under today's month, in the scrolling list, so it never covers a day.
- Selection hides *New exercise* while nothing matches: the empty state offers *Create "…"*.

## Icons

Material Symbols Rounded · FILL 0 (1 for active or filled states) · weight 500 · GRAD 0 light, −25 dark · optical
size 24 · 24 dp (18–20 dp inside rows and menus).

| Symbol | Where |
|---|---|
| arrow_back | Back (logging, selection, routines, detail) |
| chevron_left / chevron_right | Previous / next day, previous / next workout, graph detail |
| more_vert | Day options, row menus, routine menu |
| add | Add exercise, New exercise, New routine, Add set, Add day, *Add workouts* |
| remove | Stepper minus |
| search | Search field |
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
| description | Exercise notes, routine notes, the file in the restore choice |
| chat_bubble (fill 0 / 1) | Set comment empty / filled, workout comment |
| emoji_events | PR trophy, Calculate Personal Records |
| fitness_center | Today tab, empty day |
| calendar_month | Calendar tab, Month view |
| settings | Settings tab |
| checklist | Routines (Home ⋮) |
| schedule | Workout time |
| share | Share |
| content_copy | Copy |
| expand_less | Workout bar chevron |
| error | Edit sets' "Add at least one planned set" error |
| filter_list | Calendar filter |
| view_list | Calendar List view |
| today | Calendar Today action |
| info | Calendar picking-mode notice, "Name (2)" note in the *Add workouts* summary |
| download / upload | Backup / Restore / Import (Settings › Data) |
| table | Spreadsheet Export |
| arrow_upward / arrow_downward | Move up / Move down, where a menu shows icons (not selection mode's ⋮, which is text only) |
| arrow_drop_down | Unit and graph-type pickers |
| bar_chart | Stats (later) |
| calculate | Calculators (later) |
| trending_up | Progress tab (later) |
| monitor_weight | Body tab (later) |
| ios_share | Share graph image (later) |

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
