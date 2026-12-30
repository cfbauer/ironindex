# Lift Matrix — product specification

Written for: the people designing and building Lift Matrix, an offline-first workout and body-tracking log.

This is the baseline behaviour Lift Matrix starts from. Everything here is a requirement. Seed data is listed in [`seed-data.md`](seed-data.md).

---

## Clarifications

### Session 2026-11-23

- Q: Which platform or platforms must the first release run on? → A: Android first, iOS later (v1 ships on Android only; design so iOS is not blocked)
- Q: Should local SQLite remain the storage engine? → A: Yes, stay on local SQLite (sync-capable and object/document stores considered and rejected)
- Q: How should the database schema be versioned and how should restore treat older or newer backups? → A: Integer schema version stored in the database and backup file; older files are migrated up on restore; newer files are refused with a clear message
- Q: How should the open design decisions in section 16 be resolved? → A: Adopt the proposed fix for every item and rewrite section 16 into normal requirements; items that are real product choices are asked individually first (done: section 16 removed, each item folded into the section it affects)
- Q: Should Delete Workout History also delete the day's comment and time? → A: Yes when the delete covers all exercises or no sets remain on that day; otherwise only the chosen exercises' sets
- Q: Should Total Sets count all-zero placeholder and pending sets? → A: No; exclude all-zero placeholder rows and rows with `is_pending_update = 1`
- Q: Should v1 be translated into other languages? → A: English only in v1, but all text lives in string resources, dates and numbers use locale formatting, and `unit_system` is a language-independent value
- Q: Should the spec rule out analytics and crash reporting? → A: No; removed the statements that excluded them from section 1 (advertising, billing and paid tier remain excluded). Telemetry may be added later.

- Q: Should supersets (workout groups) be part of the product? → A: No; the feature is not implemented, so the spec no longer mentions groups, supersets, circuits, auto-jump or group rest-timer behaviour

### Session 2026-11-24

- Q: Which built-in exercises need different types? → A: Remove Dragon Flag; Hanging Knee Raise and Hanging Leg Raise become Reps; Plank and Side Plank become Time (95 seeded exercises at that point; see the seed changes below)
- Q: May migrations add new built-in exercises to existing users? → A: No; the built-in list is fixed when a database is created
- Q: How do seeded names work with later translation? → A: Seeded exercises and categories carry a stable `builtin_key`; v1 shows the stored English name, and later translations may resolve the key until the user renames the row
- Q: Should the welcome dialog's unit system set the measurement units? → A: Yes; Metric gives kg and cm, Imperial gives lbs and in, and the Body Tracker setup dialog is removed
- Q: Which seed exercises and categories change? → A: Add walking lunges, standing lunges, rear leg elevated split squats, hack squats, kettlebell swings and sled drag (weight and distance); replace Legs with Quads, Hamstrings, Glutes and Calves (102 exercises, 11 categories)
- Q: How should built-in exercises be named? → A: Equipment + movement, no hyphens (bodyweight moves use the movement alone)
- Q: Which weight abbreviation is used? → A: `kg` (not `kgs`); `lbs` unchanged
- Q: Which plate and bar defaults change? → A: Enable the 25 kg plate; add EZ curl bar and trap bar presets
- Q: Should Cardio's seed colour come from the category palette? → A: Yes; Cardio is #607D8B, so every seeded category colour is a palette colour
- Q: Which further seed changes? → A: Remove Machine Shrug; move Barbell Sumo Deadlift to Back; add Cable Glute Kickback to Glutes (still 102 exercises)

### Session 2026-11-25

- Q: Should Home show the workout comment and workout time? → A: No; Home shows only the day's exercises and sets (plus optional measurements). Comment and time stay reachable from the overflow menu and in the calendar
- Q: When the exercise has pending sets on the day and no set is selected, what does Save do? → A: It fills the first pending set (lowest id) with the entered values, as an Update would, instead of inserting a new row. The fields are prefilled from that first pending set
- Q: Can a pending set be a personal record? → A: No; pending sets are excluded from PR detection and recompute until they are logged
- Q: What happens to pending sets left on a past date? → A: Nothing; they stay until the user logs or deletes them, are never removed automatically, and are never counted

### Session 2026-11-26

- Q: How does the user reach the app's main screens? → A: A bottom navigation bar on the top-level screens: Today, Calendar and Settings in release 1, with Progress and Body inserted before Settings when they ship (five in all). There is no navigation drawer, because Material 3 Expressive deprecated it. Routines, used less often, open from Home's overflow menu. The bar is hidden on the training screen, which has the workout bar instead
- Q: How does the user move between the day's exercises on the training screen? → A: A slim workout bar pinned to the bottom shows `Workout · n of m` (no date). Tapping it, or dragging its handle, opens a modal bottom sheet with the date in its header, the day's exercises, *Add exercise* and *Go to day view*. It replaces the left drawer, and reordering stays on Home
- Q: How are category colours shown in each theme? → A: The stored colour is adjusted per theme for display: same hue, mixed toward white (dark) or black (light) until it reaches 3:1 contrast; colours that already pass are unchanged. This applies to seeded and custom categories
- Q: Which surface is the category colour checked against, and what is Abs's colour? → A: `surfaceContainerHighest` in both themes, the hardest surface for a dot. On the violet container (selected chips) a dot may fall to about 2.7:1; that is accepted, because the category name is always beside it. Abs changes from #2C3E50 to #F1C40F, because after adjustment #2C3E50 was indistinguishable from Cardio in dark mode
- Q: Should exercise selection have a Recent section? → A: No. Training is usually programmed weekly, so a recent list would hold most of the week's exercises and add little
- Q: What is the default rest timer duration? → A: 180 seconds (`rest_timer_seconds`)
- Q: What does each exercise on Home show? → A: Its name and every set, nothing else: no category, no set count and no "+N more" limit. The set-limit and category-visibility settings are removed

### Session 2026-11-27

- Q: When does the move confirmation offer to move the workout comment and time? → A: Only when the source day has one and the move takes every set off the source date. A partial move leaves the comment and time on the source date, so the checkboxes are not shown

### Session 2026-11-28

- Q: Should the exercise list keep its routine drop-down (All exercises, each routine, Create new routine)? → A: No. Routines are reached only from Home's ⋮ menu › Routines; the exercise list always shows all exercises, and the `navigation_item_id` preference is removed
- Q: Should the app take part in Android cloud backup and device-to-device transfer? → A: Yes. The user controls both in system settings (Constitution 1.1.2, Principle I). Only the database and the preference store are included, so they always restore together; the private `IronIndex/` export and share folder is excluded (2)
- Q: What is the default for *Include timestamp in file name* when saving a backup (`backup_include_timestamp`)? → A: Off, the same as the spreadsheet export's checkbox (14)

### Session 2026-11-29

- Q: Does a backup or restore carry a running workout timer? → A: No. The running state (`workout_date`, `start_millis`) is device state kept outside every backup, including Android backup; finished workout times are `WorkoutTime` rows and are backed up. A restore stops a running timer as *Cancel Timer* does, saving no `WorkoutTime` row (4.6, 13.2)
- Q: Which past sets can prefill the Track tab? → A: Only real ones: not all-zero and not pending. A planned set on an earlier date is not something the user lifted (4.2)
- Q: Is a weight typed in pounds rounded to 2 decimals in kilograms? → A: No. It is stored as the exact conversion so it reads back as typed (US1 scenario 3); displays and exports round to 2 decimals (3.2)
- Q: What exactly does Share Workout print? → A: As in contracts/share-text.md: only counted sets (placeholders and planned sets are left out, as is an exercise with none); set comments are shown with the Workout Comments option; totals are one line, `Volume: …, Sets: …, Reps: …`; a running timer shows `<start> -` (4.7)

### Session 2026-11-30

- Q: Where does a copied or moved workout time land? → A: On the new date with the same clock times and duration; start and end move by the number of days between the dates (7)
- Q: Does Delete Workout History recompute records itself? → A: Yes, for exercises that lost a PR set, in the same transaction; the app still offers a full recalculation afterwards (7, 12)
- Q: What does the calendar treat as a workout? → A: A date with counted sets. Planned-only and all-zero-only dates get no dots and aren't counted; comment- or time-only dates show only with no filter and are never counted (7)
- Q: Does *Show N workouts* use the whole filter? → A: Yes (7.1). The navigation bar's *N workouts*, which used the category filter only, was removed on 2026-12-19
- Q: Do planned or all-zero sets count as sets that remain after a move or a history delete? → A: Yes; every row on the date counts, so the day's comment and time stay (7)

### Session 2026-12-04

- Q: Is workout detail a dialog? → A: No, a full screen with a back arrow and previous / next arrows in the app bar; *Go to* (now *Go to this day*) removes it from the back stack, so returning to the Calendar tab shows the calendar (7.1)
- Q: Can the workout time be edited in workout detail? → A: Not in release 1's calendar work; it is shown read-only until the workout timer (4.6) adds editing. The workout comment and set comments are editable there (7.1)
- Q: Where is *Go to selected date*? → A: A button at the bottom of the workout panel, not in the action bar, so it is there exactly when the panel is (7.1). Since 2026-12-19 it is *Go to date*, beside *Details*
- Q: Where does the navigation bar sit? → A: Below the month grid, never over it (7.1). It was removed on 2026-12-19
- Q: How is the exercise filter's exercise chosen? → A: From a full-screen search picker with *Any exercise* first and plain rows, so the keyboard never hides the results (5, 7.1)
- Q: How many category dots can a day show? → A: Six at most, in category order; more don't fit a day cell on a 320 dp screen (7.1)
- Q: Is the calendar filter saved? → A: Only the match-any / match-all choice (`calendar_category_filter_match_all`). The filter itself lasts until it is cleared or the app is closed (7)
- Q: How does the Home menu's *Copy* offer its three actions? → A: In a dialog; Copy This Workout and Move This Workout appear only when the day has sets (7)
- Q: What does the empty day's *Copy Previous Workout* copy? → A: The latest earlier date with counted sets, named on the button ("Tue, Nov 24 · 3 exercises · 15 sets"); it opens that date's set selection dialog straight away. The menu's Copy Previous Workout opens the calendar to pick any date (4.1, 7)
- Q: Which copy options does the confirmation show? → A: Only those the source has (set comments when a ticked set has one, the workout comment, the workout time); all are still remembered (7)
- Q: Do copy and move offer planned sets? → A: Yes; the set selection dialog lists every set on the source date (7)
- Q: What does the picking calendar show, and where does it lead? → A: Only the notice and month grid, as a full screen. Tapping the current date, or an empty date when copying from or selecting, explains itself in a toast. After a copy or move, Home shows the target date with a toast (7)
- Q: What does the set selection dialog's *Edit* do? → A: There is none; see the 2026-12-06 answer (7)
- Q: What do Delete Workout History's date range fields start on? → A: Today for both From and To; a range that ends before it starts can't be deleted (7)
- Q: Which exercises can be chosen for a history delete? → A: Only those with logged sets, in a searchable checklist (7)
- Q: Does the delete screen say what it will remove before deleting? → A: Yes, a live count of sets and dates, plus the comment and time rule that applies; Delete is disabled when nothing would go (7)
- Q: When does Delete Workout History offer to recalculate records? → A: After a date-range delete that removed a personal record. A delete of every date leaves nothing to recheck for the exercises it covered, and when no record was removed nothing changed (7, 12, 14.1)
- Q: Why is the calendar filter's *Show N workouts* button pinned, and why does the sheet stop below the top? → A: The criteria can outgrow a short screen; pinning keeps the action in reach. Stopping 48 dp below the status bar keeps the drag handle and the tap-to-close area full touch targets (SC-010) (7.1)
- Q: At what width must screens pass the 48 dp touch-target check? → A: 360 dp, the narrowest common phone width; the test emulators run at 360×640, 160 dpi. Seven 48 dp day columns can't fit in 320 dp, so on a 320 dp phone the calendar's day cells are about 44 dp wide (2, 7.1)
- Q: When are personal records recalculated on a restore? → A: In the prepared copy, before it replaces the live database, and only when the backup's own `track_personal_records` is on. A restore never adds flags the user had turned off, and a backup of consistent data restores row for row (13.2, SC-004)
- Q: What if the app stops in the middle of a restore? → A: A marker file is written before the swap, and the copy sits next to the database so the swap is one atomic rename. At the next launch, before the database opens, a restore that stopped before the swap rolls back (the old database stays, the copy is deleted); one that stopped after it finishes (preferences, settings table removed, timer stopped). If the swap itself fails, the app restarts into that check (13.2, SC-007)
- Q: What if a backup's settings row holds a value the app can't use? → A: That key is reset to its default, like a missing key: a value of the wrong type, or text outside a key's choices (theme, unit system, category order). A bad setting never stops a restore or crashes the app later (13.1)
- Q: Can a backup be opened outside the app? → A: Yes. The file uses a rollback journal, not WAL, so any SQLite tool opens it with no `-wal` or `-shm` files (13.1)
- Q: Which sets does the workout CSV export include? → A: Only sets that were done: planned (pending) sets and all-zero placeholder rows are left out (13.4)
- Q: What does Settings › Restore open while Drive backup isn't built? → A: The system file picker straight away (any file type, since backups have no registered type). *Select Automatic Backup* is hidden behind the Drive flag; when Drive backup arrives (US11), Restore becomes the *Select Backup* / *Select Automatic Backup* choice (13.1, 13.3)
- Q: How strong is the restore confirmation? → A: It names the picked file and has a red Restore button, but no "I understand" checkbox like Delete Workout History: the user has just picked the file on purpose, and it is the step the detail spec describes (13.1)
- Q: What does the user see while a backup, export or restore runs? → A: A progress line and bar inside the dialog, announced to screen readers. The dialog can't be dismissed and its buttons are off until the work ends, so its result always lands. A restore shows its own progress dialog until the app restarts (13.1, 13.2)
- Q: What does a refused restore say? → A: Why, and that nothing was changed: not an IronIndex backup, from a newer IronIndex, an upgrade that failed (with the reason), or a file that couldn't be read (13.2)
- Q: Is there a size limit on a file picked for restore? → A: Yes, 64 MB; a larger file is refused as unreadable before it is read into memory. Ten years of heavy logging is about 15 MB (13.2)
- Q: What happens to the open screens while the restore swaps the database? → A: Database calls wait (up to a minute) instead of failing while the live database is closed, and every open query refreshes once it reopens; the restart follows straight after (13.2)
- Q: How does the app restart after a restore? → A: It starts the launch screen in a fresh task, then ends the old process, so nothing from before the restore stays in memory. The next launch runs the interrupted-restore check only when a marker or copy file exists; a normal launch doesn't wait (13.2)
- Q: When are the dialogs' checkboxes saved? → A: As soon as they are ticked, whether or not the backup or export is then made (13.1, 13.4)
- Q: What does Spreadsheet Export offer before the body tracker exists? → A: Workout data only; the Workout Data / Body Tracker Data choice appears with the body tracker (Update B, T161, T164) (13.4)
- Q: Where does Share put the file? → A: In a private folder in the app's cache, emptied before each export, offered to the chosen app with read-only access; Android backup never copies it (13.1, 13.4)
- Q: Which unit does a predefined set's distance take when applied? → A: The unit goes with the distance: the routine's unit when the routine gives a distance, the latest log's unit when the distance comes from that log, otherwise metres. The schema never stores an empty unit, so "routine unit if valid" means "the routine gives a distance" (6)
- Q: What counts as a predefined set's "latest log"? → A: The latest row by (date, _id) tied to that predefined set that is neither pending nor all-zero; a planned set that was never done is not a log (6)
- Q: Which workout does *Copy previous workout* copy? → A: The counted sets of the exercise's latest workout before the date being applied to, so sets already logged on that date are not copied again; with none, one empty set (6)
- Q: What does saving Edit Sets do to existing predefined sets? → A: Sets that stay are updated in place and keep their ids, so the logs that came from them stay tied to them and keep filling empty values; new sets are added and removed ones deleted. `sort_order` becomes 0..n-1 (6)
- Q: What happens to predefined sets when the populate type changes away from *Use predefined sets*? → A: They are deleted; the logged sets that came from them keep their values but are no longer tied to the routine. What is stored is what the screen shows (6)
- Q: Where does a new routine exercise go, and what does it populate? → A: After the day's last exercise (MAX + 1, like days), with *Don't populate any sets*. Reordering a day's exercises rewrites 0..n-1. *Move Day* puts the exercise at the end of the other day, with its predefined sets (6)
- Q: Which exercises does *Add From Workout* add? → A: Those with counted sets on the chosen date, in the day's order, skipping exercises the day already has (6)
- Q: Does applying re-read the routine after the set selection dialog? → A: No; it creates exactly the sets the user confirmed. An exercise deleted in the meantime is skipped, and a set whose predefined set was deleted is created without the routine link (6)
- Q: Which exercise opens after applying? → A: The first one that got sets; if none did (only *Don't populate* exercises, or every set unticked), the first exercise applied (6)
- Q: What does *LOG ALL* do with a predefined exercise that has no sets? → A: It contributes no sets; the rest of the day still applies. Tapping that exercise on its own is refused (6)
- Q: Does applying a routine run the workout-timer automation? → A: No (decided 2026-12-06): only a real save starts the workout timer. Applying creates planned sets, which aren't a workout until one is logged; logging the first of them starts the timer under the usual auto-start rule (4.6, 6)
- Q: Can the routine list be reordered by hand? → A: No. It stays A–Z ignoring case (FR-024) and `Routine` has no sort column; the row menu is Edit, Copy and Delete. Most people keep a handful of routines, which an A–Z list keeps easy to scan. FR-096's Move up / Move down applies inside a routine, where exercises and planned sets are dragged; days move with Move up / Move down in their menu (6)
- Q: What does the routine-apply set selection dialog show under each exercise heading? → A: No text: no populate type, no "Copied from" date, no "opens the exercise" note. Each heading is just the exercise name with its planned sets below; a *Don't populate any sets* exercise is a heading with no sets (6, 7)

### Session 2026-12-05

- Q: When does edit mode save its changes? → A: On Done, all at once in one transaction. Edit mode works on a copy of the routine; the ✕ button ("Close without saving") discards every change, asking first when anything changed. Edit Sets' Done keeps its changes in that copy and its ✕ discards them, asking first (a back arrow until the design review of 2026-12-17). A failed save (a duplicate name) changes nothing and shows the problem under the name (6)
- Q: How are a routine's days reordered? → A: With Move up and Move down in each day's ⋮ menu in edit mode; days have no drag handle. Exercises within a day have a drag handle and Move up / Move down in their own menu; planned sets in Edit Sets the same (6, FR-096)
- Q: What is in edit mode's routine menu? → A: Copy and Delete. The name and notes are fields on the screen, so there is no Edit; the routine list's row menu keeps Edit, which opens edit mode (6)
- Q: How is a new routine created? → A: *New routine* opens edit mode titled "New routine" with an empty name; Done creates it, and an empty or duplicate name is shown under the field (6)
- Q: Where are routine notes edited and shown? → A: Edited in a Notes field under the name in edit mode; shown read-only in a dialog from view mode's Notes button, which appears only when the routine has notes (6)
- Q: What does Copy copy? → A: The routine as last saved. The copy needs its own unique name and starts as "<name> (copy)"; copying from edit mode with unsaved changes says the copy won't include them (6)
- Q: Where does the user land after Done or Delete in edit mode? → A: Done returns to the screen that opened edit mode (the list or view mode). Deleting the routine returns to the routine list. The delete confirmation says its days, exercises and planned sets are deleted and logged workouts stay (6)
- Q: How is a day added or renamed, and what does Delete Day do? → A: In a dialog; a name is required and a new day starts as "Day N". Delete Day asks first and takes the day's exercises and planned sets with it when Done is tapped (6)
- Q: What happens when an exercise is added that the day already has? → A: *Add exercise* (the full exercise list) and *Add From Workout* skip it with a short message, since an exercise appears at most once per day. Removing an exercise (✕) needs no confirmation, since ✕ on the screen can still discard everything (6)
- Q: How does Edit Sets add and change planned sets? → A: The exercise's own fields, stacked, with *Add set*; the fields start on the last planned set's values so a run of equal sets is quick. Tapping a planned set loads it for *Update set*, and tapping it again lets it go. A field left empty is allowed: it is filled from the last log when applied (6)
- Q: What does *Move to another day* offer? → A: The routine's other days; one that already has the exercise is shown but can't be picked ("Already has this exercise"). Moving keeps Edit Sets' changes and puts the exercise at the end of the other day. The button is hidden when the routine has only one day (6)
- Q: What does view mode show for a routine with no days? → A: The shared empty state: *No days yet* with an *Add day* button that opens edit mode with its *Add day* dialog showing (changed in the design review of 2026-12-17; it was the line "No days yet. Tap the pencil to add one.") (6)
- Q: How are dialog buttons drawn? → A: As the comps draw them, in every dialog: the main action is a Volt pill, a middle action (Edit, Share, Options) an outlined pill, and Cancel / Close plain on-surface text. Every destructive confirmation matches the designed delete-day dialog: an icon in an error-container circle (trash, or warning for Restore and an exercise type change), a centred title and an Ember pill naming the action ("Delete day", "Delete routine") (2, tokens.md)
- Q: What does the copy and move set selection dialog say under its title? → A: Only the source date ("From Tue, Nov 24"); the "tap an exercise to tick all its sets" hint was dropped as unnecessary (7)
- Q: What does the delete-day confirmation say? → A: "Its N exercises and their planned sets will be removed from this routine. Workouts you've already logged aren't affected.", or "This day has no exercises." for an empty day (6)
- Q: How are a routine's sets confirmed before they are applied? → A: In the set selection dialog, every set ticked, titled "Log <day name>" (Log all) or "Log <exercise>" (one exercise), with "Adds planned sets to <Today / Yesterday / the date>" under it. The select-all row reads "Select all · N exercises, M sets". *Log* applies the ticked sets; Cancel applies nothing. A *Don't populate* exercise is a ticked heading with no sets; unticking it only changes which exercise opens afterwards (6, 7)
- Q: Does the routine-apply dialog have an Edit button? → A: No; see the 2026-12-06 answer (7)
- Q: What does the select-all row of the copy and move set selection say? → A: "Select all · N sets", as the calendar design shows (7)
- Q: How are planned sets shown in the routine-apply dialog? → A: Numbered in the same format as the calendar's set selection ("1.  140.0 kg × 5 reps"), so the two dialogs match (6, 7)
- Q: Which date does applying use, and what does it apply? → A: The date being logged when *Log all* or the exercise was tapped, and exactly the plan the dialog showed (6)
- Q: Where does the user land after applying? → A: The routine screens close and the first exercise that got sets opens on top of Home, so Back returns to Home with the planned sets. Tapping a *Don't populate* exercise does the same; an exercise's History keeps the routine screens behind it (6)

### Session 2026-12-06

- Q: Does applying a routine start the workout timer when auto-start is on? → A: No; only a real save does. Planned sets aren't a workout until one is logged, so the first set saved (a planned one filled in, or a new one) starts it when the day's counted sets are exactly the saved ones (4.6, 6)
- Q: Which rest timer durations count as "manually entered" and become the global default? → A: Any duration the user starts from the rest timer dialog, when the exercise has no `default_rest_time`. Starting with the default unchanged saves the same value. A timer started automatically after a save never changes the default (4.5)
- Q: Which timer does auto-stop stop? → A: Only a running timer, and only when every counted set on that timer's own date is complete; completing sets on another date doesn't stop it. Planned sets aren't counted, so they don't hold it open (4.6)
- Q: What about a rest duration outside 1–3600 s? → A: It is refused, not adjusted; the dialog's − and + (10 s steps) keep the value inside the range, so only bad input reaches the limit (4.5)
- Q: How does the rest timer keep time? → A: It counts against the clock, not the number of ticks, so a late tick never makes it run long; the display drops once a second. Pause is a cancel and a new start from the seconds shown (4.5)
- Q: Where does a workout timer that crosses midnight save its time? → A: On the date it started, with the end on the next day (4.6)
- Q: What does the rest timer dialog show while a rest runs? → A: The time left, counting down as M:SS (`2:53`), with the pause button in place of play; − and + are disabled. Pause cancels silently and leaves that time in the dialog, so play carries on from it. The dialog closes when the rest ends or is cancelled from the notification. Until Session 2026-12-20 the dialog had *Stop* and *Close* instead (4.5)
- Q: How does the training screen show a running rest? → A: As the design draws it: a Volt-tone pill with the time left (`0:53`) in place of the timer button, opening the dialog. A bar inside the pill, in a stronger Volt tone, fills up with the time gone, from empty at the start to full at 0:00; there is no line along the app bar's bottom edge (changed in the design review of 2026-12-17: the line looked like a second tab indicator). It shows on every exercise's screen, since there is one rest timer (4.5)
- Q: Where is the finish beep heard, and does a locked phone alert on time? → A: The beep plays as media and briefly ducks other audio, so with headphones in it is heard in them over music rather than from the speaker. The vibration uses the alarm usage, so it runs with the screen off, and the app keeps the CPU awake while a rest counts down (at most the rest's length plus a minute), so the alert comes on time (4.5)
- Q: How are a workout's start and end entered by hand? → A: As clock times on the dialog's date. An end earlier than the start is on the next day and shows its date ("10:33 AM Dec 7"), so a workout that crossed midnight can be entered as well as timed. The end can be picked once there is a start; Save needs a start (4.6)
- Q: Do the copy, move and routine-apply set selection dialogs have an *Edit* button? → A: No; they show Cancel and the action (Copy, Move, *Log*). Copied sets arrive pending and applied sets planned, and both are confirmed or changed on the training screen when logged, so editing them in the dialog would only repeat that step. Edit on Move would also rewrite logged history, since moved sets keep their ids. The designs' Edit buttons are dropped (7)
- Q: What does the workout time dialog do while a timer runs? → A: On the timer's own date the start is the timer's, the end reads "Timer running", the duration counts up and Save is hidden: *Stop Timer* saves. On another date the dialog names the date the timer runs for and offers *Stop Timer* for it. *Cancel Timer* is in ⋮ only while a timer runs (4.6)
- Q: What do the timer notifications open? → A: The rest timer's opens its exercise's training screen, and the workout timer's opens the workout time dialog for the running timer's date (the date being logged if it has stopped since), over whatever screen is showing (4.5, 4.6)
- Q: When is notification permission asked for? → A: On Android 13 and later, the first time play is tapped in the rest timer dialog or *Start Timer* in the workout time dialog while notifications aren't allowed. The timer starts either way; only the notification is missing until they are (4.5, 4.6)
- Q: Which saves start the rest timer automatically? → A: A save that logs a set: a new set, a placeholder or planned set filled in, or a planned set selected and updated. It starts when `rest_timer_auto_start` is on, or when the set was planned by a routine or a copy (`timer_auto_start`), with the exercise's default duration; a rest already running is left alone. Editing a set already logged never starts it (4.2, 4.5)
- Q: Where are the rest timer's settings? → A: In Settings › Rest Timer, between General and Data: Auto Start, Vibrate, Sound and Volume. Volume is a 0–100% slider in 10% steps, usable while Sound is on; letting go of it plays the beep at the new level. An automatic rest never passes the dialog's play button, so on Android 13 and later turning Auto Start on asks for notification permission instead (4.5, 14.1)

### Session 2026-12-09

- Q: Can IronIndex read a FitNotes backup? → A: Yes. A FitNotes `.fitnotes` file is a SQLite database whose tables and enumerations IronIndex's data model already follows, so it is converted into an IronIndex database and then restored or added like an IronIndex backup (13.2, 13.5)
- Q: What choice does restoring or importing a file offer? → A: For both file types, *Replace all data* (what restore always did, settings included) or *Add workouts* (merge into the current data) (13.2)
- Q: What does *Add workouts* bring in? → A: Workout history (sets, set comments, workout comments, workout times, and the categories and exercises they need) and body measurement records. Routines, goals, graph and rep-max grid favourites, plates, bars and settings stay as they are (13.2)
- Q: What if an added set is already logged? → A: It is skipped when the same exercise already has a set with the same values on that date, counting repeats, so adding the same file twice adds nothing the second time (13.2)
- Q: Does *Replace all data* with a FitNotes file bring its settings? → A: Yes. FitNotes settings with an IronIndex equivalent are mapped and every other key resets to its default, as for an IronIndex backup (13.5)
- Q: Where is import in Settings? → A: Settings › Restore is renamed *Restore / Import*; one flow handles both file types, identified by their contents after picking (13.1, 14.1)
- Q: How are exercises and categories matched when adding? → A: By exact name, IronIndex's uniqueness rule. An exercise with the same name but a different type isn't merged: the imported one is created as "Name (2)" (13.2)
- Q: How does *Add workouts* stay safe? → A: It runs in one transaction on the live database, so everything is added or nothing is, and the app doesn't restart. A crash leaves the data as it was (13.2, SC-007)
- Q: What doesn't come over from FitNotes? → A: Workout groups (supersets and workout groups are out of scope), goal titles, the first-PR flag (records are recalculated) and rows IronIndex can't hold, such as comments on sets that no longer exist (13.5)
- Q: What if one FitNotes row breaks an IronIndex data rule (a goal with distance unit 0, two bars for one exercise, a malformed date)? → A: It is fixed by a stated rule or dropped and counted; one row never fails the import. Only a missing required column or an unreadable file refuses it. A goal whose target date is before its start keeps the goal and loses the target date (13.5)

### Session 2026-12-19

- Q: Which Calendar features stay? → A: The owner removed the navigation bar (‹ N workouts ›, its previous / next and its *Workouts* dialog) and the ⋮ menu with its five display settings (Workout panel, Category dots, Navigation bar, Category names, Show sets), to simplify the screen. Nothing in Settings replaces them, and their preferences are gone (7, 7.1, 14)
- Q: When does the workout panel show? → A: In month view, whenever the selected day has a workout that passes the filter; never in the list view, a picking calendar or the new-user state. A day tap only selects the day (7.1)
- Q: How is workout detail opened from the month view? → A: From the panel's *Details*, beside *Go to date*; the list view's day cards still open it (7.1)
- Q: What do the month grid and the list view show? → A: Category dots always, with no outline-circle alternative; the list view always shows each exercise's sets and dot, never its category name (7, 7.1)
- Q: How does a tester find which version they have? → A: Settings › Other › About shows the version name and build number, and tapping it copies them with the app's name for a bug report. Other holds only About until the privacy policy, help, feedback and change log pages exist (14.1)

### Session 2026-12-20

- Q: What may the keyboard cover? → A: Nothing being typed, on any full screen. The focused field shows whole above the keyboard, a multi-line *Notes* field and a time box with its unit included, and the screen's own actions (*Save*, *Save and new*, *Add set*) can be scrolled to while it is open. Bottom bars, such as the training screen's workout bar, stay behind it; dialogs move above it by themselves. This widens the exercise filter picker's rule that the keyboard never hides the results (Session 2026-12-04) to every screen. From the owner's bug report: *Notes* on New exercise stayed hidden while they typed (4.1)
- Q: What does the simpler rest timer dialog do? → A: The owner dropped the "seconds · 3:00" line, turned −10 and +10 into − and + icons (still read as "10 seconds less" and "10 seconds more"), and replaced *Cancel* and *Start* with one 64 dp Volt play circle, read as "Start rest timer, 180 seconds". Tapping outside the dialog or Back closes it (4.5)
- Q: What happens after play? → A: The rest starts and the dialog closes, as *Start* did; the pill shows the countdown (4.5)
- Q: How is a rest paused now? → A: Play turns into pause while a rest runs. Pause stays the light pause *Stop* was: the rest stops silently, the seconds left stay in the dialog, and play carries on from them. Closing the dialog while paused drops them (4.5)
- Q: Can the seconds still be typed? → A: No. Only − and + change them, so they can't leave 1–3600; − is disabled at 1 and + at 3600. An exercise's default rest time is still typed in its notes, so the dialog can open on 75 (4.5)
- Q: Do − and + adjust a running rest? → A: No; they stay disabled while it runs, as before (4.5)

### Session 2026-12-24

- Q: Does a comment dialog open with the keyboard? → A: Yes, whenever it shows its text box: a new set or workout comment opens with the cursor in the box and the keyboard open, and an existing comment's *Edit* does the same with the cursor after the last character. An existing comment still opens read-only, with no keyboard. At the owner's request (4.4)
- Q: What is the product called? → A: **Lift Matrix**, application id `app.liftmatrix`, decided by the owner (T189). "IronIndex" was a working title. Backups are `LiftMatrix_Backup….liftmatrix` and exports `LiftMatrix_Export….csv`; a backup from before the rename (`.ironindex`) still restores, since only the contents count (13.2)
- Q: What are the app's icons? → A: The owner chose them on 2026-12-23 on the canvas's *Lift Matrix logo* page. The launcher icon is **8D-4b on dark**: three 25 kg plates and a sleeve end, stepping from deep Ultraviolet to Volt, on #0D0E11. The notification icon is **N1 · Stack**, the same plates as one-colour silhouettes. The app still shows no logo on its own screens (Session 2026-12-16) (2)
- Q: Which theme picks the notification's accent, Volt or Ultraviolet? → A: The app's (`app_theme`), on every Android version, so the circle behind the icon matches the app, as the board says. The system's theme can't be read once the app sets its own night mode for the splash screen. On Android 17 the shade shows the full launcher icon instead, so the circle doesn't appear there. Decided by the owner (2)
- Q: How does the rest timer dialog show its time? → A: As M:SS (`3:00`, `1:15`, `60:00` at the top), the pill's minutes-and-seconds reading in place of a count of seconds, at the owner's request after trying the simpler dialog on the phone; the comps draw it. TalkBack reads it in minutes and seconds: "Start rest timer, 3 minutes", "Pause rest timer, 2 minutes 53 seconds left". − and + still step 10 seconds within 1–3600 (4.5)
- Q: Where is the privacy policy, and what does it say? → A: In the repo as `docs/privacy-policy.md`, which Settings › Other › *Privacy policy* opens in the browser from its page on GitHub's main branch, the address Google Play's listing gives too; decided by the owner. It says the app keeps everything on the phone, has no account, no internet access and no ads, analytics or crash reporting, and that Android backup and device transfer include the database and preferences, end-to-end encrypted when the phone has a screen lock, and can be turned off in system settings. It names the owner as the developer, and questions go to the repo's issues page. The release build's manifest is checked for the internet permission, so the policy stays true until Drive backup changes it (2, 14.1)

### Session 2026-12-28

- Q: Which separator and decimal mark does the CSV export use? → A: The ones a spreadsheet in the device's language expects: `;` between cells and `62,5` where the locale writes decimals with a comma (German, French, Spanish and others), otherwise `,` and `62.5`, decided by the owner. The fixed format failed in Google Sheets set to German, which turned `27.5` and `3.1` into dates and left `62.5` as text (T192). A spreadsheet set to the other kind of language may read the decimals as text (13.4)

### Session 2026-12-29

- Q: Does the rest timer's notification show an icon in the status bar? → A: Yes, as installed, with no setting changed; decided by the owner. Its channel is at the default level, because Android 17 shows no status bar icon for a silent notification, but has no sound or vibration of its own, and the notification alerts only once, so the countdown still makes no sound, vibration or pop-up. The finish beep and vibration stay the app's, as the rest timer settings ask. The channel has a new id, since an app can't raise an existing channel's level, and the old silent one is deleted. The workout timer's channel stays silent (4.5)
- Q: How do the running pill and the notification show a full hour? → A: As `60:00`, like the dialog, never `1:00:00`; decided by the owner. The exercise notes dialog shows a one-hour default rest the same way. The workout timer and set times keep hours, since they can run past an hour (4.5, 4.7)
- Q: Which way does the notification's bar move? → A: Like the running pill's: it shows the time gone, empty when the rest starts and filling from the start edge (the left, or the right in a right-to-left language) until it is full at 0:00; decided by the owner. Until now it showed the time left and emptied the other way (4.5)
- Q: What does Home's date bar show under *Today*, *Yesterday* or *Tomorrow* when the long date won't fit on one line? → A: The short date (`EEE, MMM d`: "Wed, Dec 30"), with the year when not the current year; decided by the owner. The choice is made per day, so *Today* can keep its long date while *Tomorrow* shows the short one. Where the long date fits, nothing changes, and TalkBack reads the full date either way. On a 360 dp screen at 100 % text the long date wrapped onto two lines ("Wednesday, December / 30") (4.1)
- Q: Which foreground service type does the rest timer declare? → A: Special use, not media playback; decided by the owner. The countdown is silent until its finish alert, and Google Play expects media playback to be audio or video the user starts. Nothing the user sees or hears changes (2)
- Q: How does the History tab show a volume of 1,000 or more? → A: Grouped in the locale's style, like Home's total weight, and still with up to 1 decimal ("3,705", "3,705.5"), in the day's statistics and in a tapped set's. Other weights there, Share Workout's text and the CSV export stay ungrouped (5)

---

## 1. Product summary

An offline-first workout and body-tracking log. Single user, no account, no server of its own. Main capabilities: log
sets per exercise per day; personal records and estimated 1RM; a calendar and history with copy and move; graphs, a
category/exercise breakdown and a rep-max grid; goals; a body measurement tracker; a plate calculator; rest and workout
timers; Google Drive automatic backup; local backup and restore (replace or add); FitNotes import; CSV export. Network
use in v1 is Google Drive backup and Google sign-in. No advertising or billing SDKs, and no paid tier: every feature is
available to every user.

## 2. Platform and architecture

- **Target platform:** v1 ships on Android only, supporting Android 10 (API 29) and later. iOS is a later release, so platform-specific parts (foreground service,
  background scheduling, file provider, Google sign-in) sit behind interfaces, and the database, backup file format and
  business rules stay platform-neutral (a `.liftmatrix` file made on one platform must restore on the other).
- Local SQLite database. Settings live in a separate key-value preference store, not in the database; a `settings` table
  exists only inside backup files as a snapshot of the preferences (13.1).
- No explicit indexes, views or triggers are required. Ordering of exercises and sets within a day is **implicit** in
  row ids (4.3).
- Google Drive backup uses only the `drive.file` and `drive.appdata` scopes; backups go to the app-data folder (13.3).
- The rest timer runs as a foreground service with a notification for the whole countdown; the workout timer uses a
  plain ongoing notification (4.5, 4.6).
- Needed device capabilities: network (Drive backup), notifications (timers, backup notices), vibration (rest timer),
  background scheduling that survives reboots (automatic backup), foreground service of type special use (rest
  timer).
- **Accessibility:** every control works with TalkBack; every drag-to-reorder list also offers Move up / Move down;
  text scales to 200% without clipping; touch targets are at least 48 dp; text contrast is at least 4.5:1 in both
  themes; colour is never the only signal (good/bad changes, PRs, completed sets and category dots also carry text, an
  icon or a screen-reader description).
- **Dialog buttons:** a dialog's main action is a Volt pill, a middle action an outlined pill, and Cancel / Close plain
  text. Every destructive confirmation (delete, discard, restore, exercise type change) leads with an icon in an
  error-container circle, centres its title and confirms with an Ember pill (design "Delete day confirmation";
  tokens.md, Dialog buttons).
- **Language:** v1 is English only. All user-facing text lives in Android string resources, dates and numbers use locale
  formatting, and `unit_system` is stored as a language-independent value, so translations can be added without code changes.
- Files to export or share are written to a private `LiftMatrix/` folder and handed to other apps through a file
  provider. The folder is emptied before each new export or share, so only the latest file stays.
- **Android backup and device transfer:** the app takes part in Android cloud backup and device-to-device transfer,
  which the user controls in system settings. Only the database (with its WAL files) and the preference store are
  included, so they always restore together. The private `LiftMatrix/` export and share folder lives in the cache
  directory and is excluded, like every other file. An OS restore happens at install, before first launch; the app
  then opens the restored database through the normal migrations. This is separate from the app's own backup and
  restore (13).
- Outbound links (opened in the browser or store): privacy policy, help, release notes, the app's store page, feedback
  by email. The privacy policy is `docs/privacy-policy.md`, opened from its page on GitHub's main branch. The release
  build asks for no internet permission, which the policy relies on: `:androidApp:checkNoInternetPermission` fails
  the build if it does, until Drive backup (Update D) updates the policy and removes the check.
- **Icons and splash screen** (tokens.md, App icon):
  - The launcher icon is the 8D-4b mark on #0D0E11, as an adaptive icon. Its monochrome layer gives Android 13 and
    later a themed icon.
  - The splash screen shows the mark until `app_theme` is read, in the app's theme, not the system's. Dark is the mark
    alone on #0D0E11; Light is the mark on a #0D0E11 circle on #EFF1F4. On Android 10 and 11 the splash follows the
    system's dark mode instead, because those versions have no per-app night mode.
  - Both timer notifications use the N1 silhouette as their small icon. The circle behind it is Volt while
    `app_theme` is Dark and Ultraviolet while it is Light (Session 2026-12-24).
  - The app shows no logo on its own screens (Session 2026-12-16).

## 3. Data model

### 3.1 Tables (18)

| Table | Columns (all `_id INTEGER PRIMARY KEY AUTOINCREMENT`) | Notes |
|---|---|---|
| `Category` | name, builtin_key, colour (ARGB int), sort_order | Seeded: 1 Shoulders, 2 Triceps, 3 Biceps, 4 Chest, 5 Back, 6 Quads, 7 Hamstrings, 8 Glutes, 9 Calves, 10 Abs, 11 Cardio |
| `exercise` | name, builtin_key, category_id, exercise_type_id, notes, weight_increment, default_graph_id, default_rest_time, weight_unit_id, is_favourite | Name unique by app check, exact match |
| `training_log` | exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, is_pending_update | One row per set |
| `Comment` | date, owner_type_id, owner_id, comment | owner_type 1 = set comment |
| `WorkoutComment` | date, comment | One per date |
| `WorkoutTime` | workout_date, start_date_time, end_date_time | |
| `Routine` | name, notes | |
| `RoutineSection` | routine_id, name, sort_order | A routine "day" |
| `RoutineSectionExercise` | routine_section_id, exercise_id, sort_order, populate_sets_type | |
| `RoutineSectionExerciseSet` | routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, unit | Predefined sets |
| `Goal` | type_id, exercise_id, metric_weight, reps, unit, target_date, sort_order, distance, duration_seconds, start_date | |
| `Measurement` | name, builtin_key, unit_id, goal_type, goal_value, custom, enabled, sort_order | 15 seeded, each with a `builtin_key` |
| `MeasurementRecord` | measurement_id, date, time, value, comment | |
| `MeasurementUnit` | type, long_name, short_name | 6 seeded |
| `Plate` | weight, unit, count, enabled, colour, width_ratio, height_ratio | |
| `Barbell` | weight, unit, exercise_id | exercise_id 0 = default bar |
| `ExerciseGraphFavourite` | group_id, exercise_id, graph_type_id, sort_order, is_default, time_period, custom_start_date, custom_end_date | Period: 0 1 month, 1 3 months, 2 6 months, 3 1 year, 4 all, 5 custom. 1 month is no longer offered: 0 is shown as 3 months (8) |
| `RepMaxGridFavourite` | exercise_ids, rep_counts (comma-joined ids), is_default, sort_order | |

### 3.2 Encodings

- **Weight** `metric_weight`: always **kilograms** (stored as a real number). Pounds are display only:
  lbs = kg × 2.20462, kg = lbs ÷ 2.20462. Each exercise chooses its display unit via `weight_unit_id`
  (0 default = the app-wide unit, 1 metric, 2 imperial). Displays and exports round to 2 decimals. A weight typed in
  lbs is stored as its exact kg conversion, not rounded, so it reads back as typed.
- **Distance** `distance`: stored in the unit named by `training_log.unit` (2 metres, 3 kilometres, 4 feet,
  5 miles); aggregations convert to metres. Ratios to metres: 1, 1000, 0.3048, 1609.344. Unit 0 (unset) is not allowed: a distance field
  always carries a unit (default: the last unit used for the exercise, else metres), and migration rewrites existing unit 0
  rows to metres (2).
- **Duration** `duration_seconds`: whole seconds.
- **Number entry** accepts the device locale's decimal separator (`1,5` reads as 1.5 in a comma-decimal locale); storage
  always uses `.`. CSV exports follow the locale (13.4).
- **Dates** are text: `yyyy-MM-dd`; measurement time `HH:mm:ss`; comment timestamps `yyyy-MM-dd HH:mm:ss`. Date ranges
  compare as text, inclusive on both ends.
- **Booleans** are 0/1 integers. Colours are signed ARGB ints.

### 3.3 Enumerations

| Enum | Values |
|---|---|
| `exercise_type_id` | 0 WEIGHT_AND_REPS, 1 DISTANCE_AND_TIME, 2 WEIGHT_AND_DISTANCE, 3 WEIGHT_AND_TIME, 4 REPS_AND_DISTANCE, 5 REPS_AND_TIME, 6 WEIGHT, 7 REPS, 8 DISTANCE, 9 TIME |
| `weight_unit_id` | 0 Default, 1 Metric, 2 Imperial |
| `Plate.unit`, `Barbell.unit` | 0 Kg, 1 Lbs |
| `populate_sets_type` | 0 NONE, 1 PREDEFINED_SETS, 2 COPY_PREVIOUS_WORKOUT |
| `Goal.type_id` | 0 MAX_WEIGHT, 1 MAX_REPS, 2 TOTAL_VOLUME, 3 TOTAL_REPS, 4 MAX_DISTANCE, 5 MAX_DURATION, 6 TOTAL_DISTANCE, 7 TOTAL_DURATION, 8 MAX_WEIGHT_AND_REPS, 9 ESTIMATED_1RM, 10 MAX_VOLUME, 11 MAX_WORKOUT_VOLUME, 12 MAX_WORKOUT_REPS, 13 MAX_WORKOUT_DISTANCE, 14 MAX_WORKOUT_DURATION |
| `Measurement.goal_type` | 0 None, 1 Increase, 2 Decrease, 3 Specific |
| `MeasurementUnit` | 1 none (type 0), 2 kg, 3 lbs (type 1), 4 cm, 5 in (type 2), 6 % (type 3), custom units type 4 |
| `graph_type_id` | 0 Estimated 1RM, 1 Max weight, 2 Volume, 3 Total reps, 4 Max reps, 5 Max distance, 6 Max time, 7 Max speed, 8 Total distance, 9 Total time, 10 Weight and reps, 11 Personal records, 12 Max pace, 13 Max volume |

### 3.4 Seed data (created with the tables)

A new database is seeded with 11 categories, 102 default exercises (89 weight and reps, 8 distance and time, 1 weight
and distance, 2 reps, 2 time, in fixed order with ids 1 to 102), 15 measurements, 6 measurement units, a default bar per
unit plus EZ curl bar and trap bar presets for their exercises, and a plate set per unit. The full lists are in [`seed-data.md`](seed-data.md). Seeding runs only for a new database; migrations never add,
rename or remove built-in rows.

**Built-in names.** V1 is English-only. Seeded exercises and categories carry a stable `builtin_key` (null for
user-created rows) and show the stored English `name`; renaming the row clears the key. Built-in measurements
(`custom` 0) carry stable keys for future translation and cannot be renamed. The infrastructure must allow later
key-based name resolution, with the stored English `name` as the fallback. Search, sorting, uniqueness checks,
sharing and CSV export use the displayed English name.

### 3.5 Schema version

The database holds one integer schema version (SQLite `PRAGMA user_version`), starting at 1 and increased by one for
every schema change. The backup file is a copy of the database, so it carries the same value. The app has an ordered
chain of migrations, one per version step, applied on app upgrade and on restore of an older backup (13.2).

## 4. Logging a workout

### 4.1 Screens and navigation

- **Home** is a day pager around one global "current date". Default: 1000 pages, today in the middle. Optional
  "skip empty dates" mode pages only through dates that have training sets, a workout comment, a workout time or
  (if enabled) a measurement record, plus the selected date and today. Day content is a summary list of that day's
  exercises with sets and optional measurements. Each exercise shows only its name and every one of its sets, in
  order: no category, no set count, and no limit or "+N more". The workout comment and workout time are not shown on Home; they
  are opened from the overflow menu (comment / time workout) and shown in the calendar's workout detail and list view.
- Home has no app bar and no Lift Matrix wordmark. The date bar is the top row and holds the overflow menu (⋮) at its
  right end.
- Date bar: previous and next arrows (press and hold jumps 7 days, or 1 date in skip mode); the title shows *Today*,
  *Yesterday* or *Tomorrow* over the date (`EEEE, MMMM d`, or `EEE, MMM d` on a day whose long date won't fit on one
  line), or the weekday (`EEEE`) over the date without it (`MMMM d`), each with the year when not the current year.
  Tapping the title returns to today; TalkBack reads the full date.
- **Navigation bar** (Material 3 Expressive's 64 dp short navigation bar, at the bottom of the screen): it is shown on the top-level screens
  (Home, Calendar, Settings, and later Analysis and Body tracker) and hidden on the training screen and other detail
  screens. The app has no navigation drawer.
  - Release 1 has three destinations: **Today** (Home), **Calendar** and **Settings**.
  - When they ship, **Progress** (analysis) and **Body** (body tracker) are inserted before Settings, for five in all:
    Today, Calendar, Progress, Body, Settings. Unreleased destinations are hidden.
  - Every destination has an icon and a visible label.
  - Selecting Today while Home is already showing returns Home to today's date.
- Overflow menu: actions for the day. These are *Routines* (opens the routine list to apply a routine to the day) and
  comment/copy/share/time workout. It has no add item: the floating *Add exercise* button and an empty day's *Start
  New Workout* open the exercise list. Optional exit confirmation.
- Empty dates show *Start New Workout* and, when an earlier workout exists, *Copy Previous Workout*. That button names
  the latest earlier workout (a date with counted sets), for example "Tue, Nov 24 · 3 exercises · 15 sets", and opens
  its set selection dialog straight away (section 7). In the day summary, exercises can be selected
  (press-and-hold, *Select All*), deleted, replaced, and reordered by dragging or with Move up / Move down (4.3).
  Home is the only place a day's exercises are reordered, replaced or deleted.
- Tapping an exercise opens the **training screen** for that exercise and the current date. It has three tabs:
  **Track**, **History**, **Graph**. Action bar: exercise notes, stats, rest timer, plate calculator, set calculator,
  1RM calculator.
- **Workout bar and sheet** (training screen): a slim bar, about 56 dp tall, is pinned to the bottom of the screen. It
  shows only `Workout · n of m` (the current exercise's position among the day's exercises) with a drag handle. It
  does not show the date. Tapping the bar (the primary way) or dragging the handle up opens a modal bottom sheet:
  - The header shows the date being logged on one line: *Today* on the current date, otherwise the date in the Home
    title's format (`EEEE, MMMM d`, with the year when not the current year). Unlike the Home title it never says
    *Yesterday* or *Tomorrow*, and *Today* has no date under it.
  - Below it are the day's exercises with set counts (plus completed/pending counts when those apply), with the
    current exercise highlighted. Tapping one switches the training screen to it.
  - *Add exercise* opens the exercise list for that date.
  - *Go to day view* returns to Home on that date.

  The sheet has no reorder or per-item menu. The screen reader announces the bar as one button, for example
  "Workout, exercise 2 of 5, open".
- **The keyboard** never hides what is being typed. On every full screen with a text field, the focused field shows
  whole above the keyboard (a multi-line *Notes* field, and a time box with its unit), and the screen's own actions
  (*Save*, *Add set*) can be scrolled to while it is open. Bottom bars, such as the workout bar, stay behind it.
  Dialogs move above it by themselves.

### 4.2 Set lifecycle on the Track tab

- Fields shown depend on the exercise type (weight, reps, distance + unit, time). A form is valid if any shown field
  is > 0. Weight typed in lbs is converted to kg. Failing validation writes nothing. The weight − and + buttons step by
  the exercise's weight increment (or the default); reps step by 1.
- **Prefill.** Opening an exercise that has history fills the fields from the first set (lowest `_id`) on its most
  recent date that has any non-zero value; all-zero placeholder rows and planned (pending) sets are ignored. When the day's list grows, the fields
  take the newest set's values; if that row is an all-zero placeholder, or the day was empty on first load, they take
  the first set of the most recent day with real values. A day that already has sets is never prefilled from older
  history. When the exercise has pending sets on the day, the fields instead take the values of the first pending set
  (lowest `_id`), and after each save the next pending set's values.
- **Add.** With no set selected, Save works in this order:
  1. If the day contains exactly one set for the exercise and it is an all-zero placeholder, it is *updated* with the
     entered values.
  2. Otherwise, if the exercise has pending sets on the day, the first pending set (lowest `_id`) is *updated* with the
     entered values, exactly as Update would (PR evaluated, `is_pending_update` cleared).
  3. Otherwise a new row is inserted with the current date.

  After saving, the list scrolls to the saved row.
- **Select / update / delete.** Tapping a set loads it into the fields and swaps Save/Clear for Update/Delete;
  tapping it again deselects. Update re-evaluates the PR flag, clears `is_pending_update` and (when
  `mark_sets_complete` is off) clears `timer_auto_start`. Delete confirms, deletes by id, and recomputes PRs for the
  exercise when the set was a PR. Clear only empties the fields.
- Every row on the Track tab shows a comment icon (highlighted when the set has a comment); tapping it opens the set
  comment dialog. Press and hold drags a row to reorder sets.
- After a save: show a toast, start the rest timer
  (4.5), possibly auto-start the workout timer (4.6).
- **Next Exercise prompt:** with `mark_sets_complete` on, once all of the current exercise's sets are complete (or,
  with only `auto_select_next_set` on, once none are pending), a dialog offers the day's exercises preselected to the
  next one (after the current, wrapping to the first) that still has incomplete or pending sets; *Go* opens it.
- Preferences: `mark_sets_complete` (per-set checkbox, adds completed counts), `auto_select_next_set` (the first
  `is_pending_update` set is auto-selected in edit mode), `track_personal_records`, `keep_screen_on`.
- Pending sets: rows created by a routine or a copy are inserted with `is_pending_update = 1`, `timer_auto_start = 1`,
  `is_complete = 0`, `is_personal_record = 0`. They are never PRs (section 12) and never counted (section 9). Pending
  sets left on a past date stay until the user logs or deletes them; nothing removes them automatically.

### 4.3 Ordering

There is no sort column. Within a date, an exercise's position is the **minimum `_id`** of its sets, and sets are
ordered by `_id`. Reordering (Home day summary) rewrites rows: exercise reorder deletes all of the date's rows and
re-inserts them in the new order (new ids, set comments re-pointed); set reorder updates existing rows in place keeping
the id sequence. Moving sets to another date keeps their ids, so they may interleave with existing sets on the target
date. Ids are never reused.

### 4.4 Comments

Set comment: one per set, a `Comment` row (owner_type 1), non-empty text, timestamp `yyyy-MM-dd HH:mm:ss`. Workout
comment: exactly one `WorkoutComment` row per date. Saving a comment on a date with no row inserts it; saving over an
existing comment updates that row. Multiple rows for the same date are not retained. The comment dialog opens read-only
for an existing comment (Edit, Done) and in edit mode for a new one (Cancel, Delete for an existing comment, Save);
empty text is refused and Delete confirms. In edit mode, a new comment or after Edit, the cursor is in the text box,
after the last character, and the keyboard is open, so nobody has to tap the box first. Deleting a set deletes its
comment.

### 4.5 Rest timer

- Started per exercise with a duration in seconds (1..3600); − and + step by 10 s. Default duration: the exercise's
  `default_rest_time` if > 0, else preference `rest_timer_seconds` (180). If an exercise has no default, the last manually
  entered duration (any duration started from the dialog) becomes the global default; automatic starts never change it.
  A duration outside 1..3600 is refused. The countdown follows the clock, not the tick count.
- One timer at a time; starting while one runs is ignored. Ticks every second; the time left is shown as M:SS
  (`60:00` at the top) in the action bar's pill and in a foreground notification. The notification's channel shows in
  the status bar but has no sound or vibration, and the notification alerts only once. It has a bar of the time gone
  that fills like the pill's, a Cancel action, and opens the exercise when tapped.
- On finish: optional vibration (pattern 0/1500/1000/1500 ms) and optional beep at `rest_timer_volume` (0..1,
  default 0.5). Both off by default. Cancel makes no sound. Pause is stop plus restart from the displayed seconds.
- The dialog: the title, − / time / +, and one play button (a Volt circle). The time shows as M:SS, minutes with no
  leading zero and two-digit seconds (`3:00`, `1:15`, `0:05`, and `60:00` at the top), and TalkBack reads it in
  minutes and seconds ("1 minute 15 seconds"). It is only stepped, 10 seconds at a time, never typed, so it stays in
  1..3600 seconds. Play starts the rest and closes the dialog. While a rest runs (the dialog opened from the pill) the
  time counts down, − and + are disabled, and play becomes pause: it stops the rest silently and leaves the time left
  in the dialog, so play carries on from it. Closing the dialog while paused drops that time. The dialog has no text
  buttons; tapping outside it or Back closes it.
  The action bar shows the time left in a pill; a bar inside the pill fills up as the rest runs.
- `rest_timer_auto_start`: start automatically after a save that logs a set (a new set, or a placeholder or planned set
  filled in), with the exercise's default duration. A set planned by a routine or a copy (`timer_auto_start`) starts it
  when logged even with the preference off. Editing a set already logged never starts it. When notifications are
  disabled the dialog shows a banner that opens the system settings.
- Settings › Rest Timer: Auto Start (asks for notification permission when turned on), Vibrate, Sound, and Volume
  (0–100% in 10% steps while Sound is on; plays the beep when set).

### 4.6 Workout timer

State in private preferences (`workout_date`, `start_millis`), kept outside every backup: neither the backup file nor
Android backup carries a running timer. On stop it is saved as a `WorkoutTime` row. Auto-start (`workout_time_auto_start_enabled`) fires after saving when the date is today, no timer is running, no `WorkoutTime` exists for the date, and the saved sets are exactly the counted sets of the day. Applying a routine never starts it: planned sets aren't counted until one is logged. Auto-stop (`workout_time_auto_stop_enabled`, needs `mark_sets_complete`) fires when every counted set of the running timer's date is complete. A timer that crosses midnight is saved on the date it started. A silent
notification shows a chronometer; its action opens the workout time dialog. 
The dialog shows start and end times (clock-time pickers on the date; an end earlier than the start is on the next day), the duration when both are set, Start Timer or Stop Timer, and Close, Delete and Save. Saving inserts a `WorkoutTime` row for the date or updates the existing row, so each date has at most one workout time. Delete removes that date's row. Its overflow has *Settings* (the Auto Start and Auto Stop toggles, saved when tapped; a banner warns when Auto Stop is on but Mark Sets Complete is off) and *Cancel Timer*. *Delete*, visible only when a time exists for the
date, removes that date's single `WorkoutTime` row after a confirmation.

### 4.7 Calculators and tools on the training screen

Plate calculator: section 11.

- **Set calculator:** weight (prefilled from the Track tab) × percentage / 100, optionally rounded to the nearest
  multiple of an interval (0.25, 0.5, 1, 1.25, 2, 2.5, 5, 10; default 2.5 metric, 5 imperial; halves round up). The last
  percentage, rounding on/off and interval are remembered. *Select Max* fills the weight from a personal record (weight and reps types only); *Select Percentage* lists 100% down to 5% in steps of 5 with rounded weights; *Add To Workout* opens a small set editor and writes the set on the current date: it fills an existing all-zero placeholder row for the
  exercise if there is one, otherwise inserts a row that is not marked complete.
- **1RM calculator:** weight and reps in, a 1..15 rep table out (weights rounded down to 0.5 in the exercise unit, plus % of 1RM). Opened from the training screen or the Records tab; the reps cap setting does not apply here.
- **Exercise notes dialog:** opens read-only (Edit, Close), with the default rest time as M:SS (`60:00` for 3600 s); edit mode covers notes, weight increment (list or custom), default graph and default rest time (max 3600 s), saved in one update. Saving pins the shown increment to the exercise even if it was only the global default.
- **Share Workout:** select sets (all ticked at start), then share plain text: a title with the date, optional workout lines (time, body weight, totals, workout comment), then per exercise `** Name **`, optional totals and one line per set (`- 100.0 kg x 5 reps`, `[PR]`, `[comment]`; unit strings `kg`/`lbs`). The workout time range reads `<start> - <end>` in the device's 12 or 24 hour pattern (with ` MMM d` on an end date that differs); durations print as `1h 05m 09s`. Options (all off by default), reached through the dialog's *Options* button: Personal Records, Workout Comments, Workout Time, Body Weight; Total Workout Volume, Sets, Reps; Total Exercise Volume, Sets,
  Reps.

## 5. Exercises and categories

- **Exercise list:** alphabetical by displayed name, case-insensitive for every letter, not only A–Z (exercise and
  category lists). Filters: category id, or Favourites (`is_favourite = 1`), or all. Search splits the text on
  whitespace and requires every word to appear in the name (any order, case-insensitive; a word may match inside a
  longer word); results keep the list's order. Every occurrence of every word is bolded, with overlapping or touching
  matches joined into one bold run. Subtitle = category name (Favourites view only) and an optional detail
  from the `exercise_list_show_details_type` preference (0 none, 1 workout count, 2 last used, 3 both; two independent
  menu toggles; parts joined with " • "). Last used is *Never logged* or a relative date (Today, Yesterday, N days, weeks of 7
  days, months of 30 days, years of 365 days, all "ago"). The *Favourites* pseudo-category (id -1) appears at the top of
  the category list only while at least one exercise is a favourite.
- Item actions: tap opens the training screen for that exercise; the overflow menu has Edit, Delete,
  Favourite/Unfavourite and History (opens Exercise Overview). Un-favouriting asks for confirmation only inside the
  Favourites view. Delete confirms, and the dialog lists what the delete also removes, naming only the parts that
  apply: workouts (dates with sets), routines it is in, goals and graph favourites (for example "This deletes 23
  workouts and 2 goals, and removes it from 1 routine."). When any of those counts is above 0 it also requires a
  ticked "cannot be undone" checkbox; with none, it is a plain confirmation. Set comments, bars and rep-max grid
  favourite entries go too but are not counted. Search from the category list searches all exercises; inside a
  category it is scoped to that category. Creating an exercise preselects the category being shown. When nothing
  matches, the list offers *Create "…"* in place of *New exercise*: it opens the new-exercise screen named after the
  search text, trimmed, with runs of spaces made one, and each word starting with a capital whatever case was typed
  ("cable incline fly" → "Cable Incline Fly"); the rest of each word stays as typed ("RDL" stays "RDL"). The
  button shows that name inside the quotes, with no spaces between them and the name.
- The same list is reused as a picker: the row and category menus exist only on the All Exercises screen and the
  routine section exercise picker; every other picker (replace, comparison, calendar filter, add from workout)
  shows plain rows that only select.
- **Exercise Overview:** tabs History, Graph, Records (only for weight and reps types), Stats, Goals. History tab: all
  sets, newest date first, under date headers (`EEEE, MMMM d`, with the year when not the current year); tapping a date
  shows per-date statistics filtered by exercise type, tapping a set shows Estimated 1RM and Total Volume (weight and
  reps types) or Speed and Pace (distance and time types). Both volumes group their thousands and show up to 1 decimal
  ("3,705.5"). Edit Sets, Copy Sets, Edit Set and Copy Set appear only on the training screen's History tab; Copy Set
  creates a pending set on the current date (the date being viewed, not necessarily today).
- **Add/edit:** screen titled *New Exercise* or *Update Exercise*. Validation: non-empty trimmed name; unique name
  (exact match); a category; an exercise type. Fields: name, notes, category (with a button to add a category), type
  (all ten types), weight unit (Default, Metric (kg), Imperial (lbs); only for types with weight). *Save and New*
  (adding only) saves and resets name and notes, keeping category, type and unit. Leaving with unsaved changes asks to
  keep editing or discard.
- Editing an exercise with logged sets: changing the **type** asks *Edit Exercise Type* (only when the exercise has at
  least one logged set), then, in one transaction, zeroes the fields the new type no longer has in `training_log` and
  `RoutineSectionExerciseSet`, deletes the goals whose type the new type doesn't support (§9) and the graph favourites
  that are invalid, clears the exercise's default graph if the new type doesn't support it (§8.1), and recalculates
  the exercise's personal records (§12). A graph favourite is invalid when the new type doesn't support its graph
  type, or when it compares the exercise with exercises of another type (comparisons need one type, §8); the whole
  favourite is deleted. Rows whose fields are all zeroed stay, as placeholders.
  Changing the **weight unit** asks *Change Weight Unit* only when the new type has weight, the displayed unit
  actually changes (Default follows the app's unit system, so Default → Metric under a metric system is no change),
  and some logged set has weight > 0. The example uses the latest logged weight above 0 (latest date, then the last
  set logged): "X will become Y". *Convert Existing Values* leaves stored kg unchanged. *Just Change Unit* keeps the
  displayed number: it multiplies stored kg by 2.20462 when switching to Kg, keeping two decimals, or by 0.45359…
  when switching to Lbs, keeping the exact value as typed pounds are stored, in `training_log`,
  `RoutineSectionExerciseSet` and `Goal`. One must be picked.
- Delete exercise removes its training log rows (and their set comments), routine entries (and their predefined sets), goals, graph favourites and bars. Deleting any owner removes its dependent rows; none are left orphaned.
- Separate small updates: notes, weight increment, default graph, default rest time, favourite.
- **Categories:** `Category(name, colour ARGB int, sort_order)`. Eleven seeded categories. Add exists only on the
  add/edit-exercise screen; edit and delete come from the category row menu. Name: trimmed, non-empty, unique by exact
  match. Colour: pick from a fixed 20-colour grid (#54B2B6 #2ECC71 #3498DB #9B59B6 #607D8B #16A085 #27AE60 #2980B9
  #8E44AD #2C3E50 #F1C40F #E67E22 #E74C3C #8D6E63 #BDBDBD #F39C12 #D35400 #C0392B #5D4037 #757575); a colour already
  used by another category is only a hint, not an error; a new category defaults to the first unused palette colour
  (the first palette colour when all are used).
  **Display colour:** the stored colour is never shown as is. Each theme derives a display colour from it: keep the
  hue and mix toward white (dark theme) or black (light theme) in small steps until the colour reaches 3:1 contrast
  against `surfaceContainerHighest` in both themes (the surface a dot is hardest to see on: the lightest dark surface,
  the darkest light surface). A colour that already passes is unchanged. On the violet secondary
  container (selected chips) a dot may fall to about 2.7:1. That is an accepted exception, because the category name
  is always beside it. The rule applies to every category, seeded or custom, and to the
  20-colour picker's swatches. The category name is always shown next to its colour, or the mark has a
  screen-reader label.
  New `sort_order` = MAX + 1 (the first user category gets 1). List sort mode is the `category_sort_order` preference:
  alphabetical (default) or manual (`sort_order, _id`); Reorder Save in manual mode rewrites `sort_order` 0..n-1, in
  alphabetical mode only the preference changes. The *Colours* toggle (`category_show_colours`, default off) only shows
  colour circles on this list. *Favourites* is a pseudo-row. Delete confirmation lists what the delete removes, naming
  only the parts that apply: its exercises, their workouts (dates with sets), the routines they are in, goals and
  graph favourites (for example "This deletes 4 exercises, 31 workouts and 1 goal, and removes them from 2
  routines."). When the category has exercises it also requires a ticked "cannot be undone" checkbox; an empty
  category gets a plain confirmation.
- **Category delete:** in one transaction deletes the training logs (with their set comments), routine entries, goals, graph
  favourites and bars of every exercise in the category, then the exercises, then the category.

## 6. Routines

- Routine → sections ("days") → exercises → predefined sets. Names unique for routines (exact match); section name
  required. Order via `sort_order` (a new day gets MAX + 1, so the first day is 1; reorder rewrites 0..n-1). Copy
  routine is a deep copy under a new name. Deleting a routine or section cascades over sets, exercises and
  sections. A new exercise goes after the day's last one with *Don't populate any sets*; reordering a day's exercises
  rewrites 0..n-1. The routine list is A–Z ignoring case and is not reordered by hand (`Routine` has no sort column);
  each row's menu has Edit, Copy and Delete.
- An exercise appears at most once per section. `populate_sets_type` per exercise:
  - **NONE** ("Don't populate any sets", record sets on the fly): opening it just opens the exercise.
  - **PREDEFINED_SETS:** one training log row per predefined set. For weight, reps, distance and duration the routine
    value is used if > 0, otherwise the value from the latest log by (date, _id) that came from the same routine set
    (0 if never logged; pending and all-zero rows are not logs). Distance unit: the routine's unit when the routine
    gives a distance, else the latest log's unit, else metres. "Use predefined sets" with no sets is refused; in *LOG
    ALL* such an exercise contributes no sets. Saving Edit Sets updates kept sets in place (same ids, so their logs
    stay tied to them); choosing another populate type deletes the predefined sets.
  - **COPY_PREVIOUS_WORKOUT:** copies every counted set of the exercise's latest workout before the date applied to;
    if there is none, one empty row.
- Applying a day (or one exercise) creates the sets the user left ticked in the set selection dialog, after the date's
  existing sets, as *pending* (4.2), in one transaction; recomputes PRs; and opens the first exercise that got sets
  (or the first exercise applied when none did). It never starts the workout timer: only a save does (4.6). The
  dialog's exercise headings show only the exercise name, with no text below it; a *Don't populate* exercise has no
  sets.
  Planned values keep only the fields the exercise's type has. An exercise deleted since the dialog opened is skipped.
  The dialog is titled "Log <day>" or "Log <exercise>" with "Adds planned sets to <day>" and "Select all · N exercises,
  M sets", and applies to the date shown when it was opened. After *Log*, the routine screens close and the first
  exercise opens on top of Home.
- "Add from workout" adds the exercises with counted sets on a chosen date, in the day's order and skipping those the
  day already has, as COPY_PREVIOUS_WORKOUT entries with no predefined sets.
- **Screen modes.** *View mode* logs from the routine: *LOG ALL* on a day opens the set selection dialog for the whole
  day (refused when the day is empty); tapping an exercise opens the training screen (NONE) or the set selection dialog
  for that exercise (copy previous or predefined); each exercise's menu has History. The action bar shows Notes (when
  the routine has notes; a read-only dialog) and Edit. A routine with no days shows the shared empty state, *No days
  yet*, whose *Add day* button opens edit mode with its *Add day* dialog showing, as edit mode's own *Add day* does.
  *Edit mode* (pencil; *New routine* opens it empty) works on a copy of the routine: *Done* saves every change in one
  transaction and returns to the screen that opened it; ✕ discards them, asking first when anything changed. It shows
  the name and notes fields; each day's menu (Add From Workout, Edit Day, Move up, Move down, Delete Day); each
  exercise's drag handle, menu (Move up, Move down) and remove ✕; *Add exercise* per day; *Add day*; and the routine
  menu (Copy, Delete). Day names are required (a new day starts as "Day N"); an exercise the day already has is
  skipped with a message. Tapping an exercise opens Edit Sets: the populate type, the planned sets (drag, Move up /
  down, Delete; tap to load one for *Update set*), the exercise's fields with *Add set*, and *Move to another day*
  (a day that has the exercise can't be picked). Edit Sets closes like edit mode: *Done* keeps its changes in the copy,
  and ✕ ("Close without saving") discards them, asking first when anything changed.
  Exercise subtitles: "N sets" (predefined), "Copy previous sets" (copy) or none.

## 7. Calendar and past workouts

- Modes: browse, copy current to a date, copy another date to current, move current to a date, select a date (for "add
  from workout"). A notice line tells the user what to do in the non-browse modes. Month view (infinite vertical list,
  category colour dots per day, and the workout panel for a selected workout day) and a List view (newest first; per
  date the time, the workout comment, optional measurements, and each exercise with its category dot and sets).
- Filters (in a filter sheet, a modal bottom sheet opened from the action bar): **category** set with match-any (default) or match-all; **exercise** filter = one exercise
  plus optional weight/reps/distance/duration criteria (exactly / at least / at most / any), ANDed on the same set row. While an exercise filter is active, a matching day still shows the
  dots of all categories that have sets that day. Only the match-any / match-all choice is saved
  (`calendar_category_filter_match_all`); the filter itself lasts until it is cleared or the app is closed.
- **What the calendar counts as a workout:** a date with counted sets (section 9: not pending, not all-zero). A date
  with only planned or all-zero sets gets no dots and is not counted. With no filter on, the calendar also shows dates
  that have only a workout comment or a workout time; a filter hides them, and they are never counted as workouts.
  Filters compare only counted sets; weights compare in kg
  and distances in metres, both to 2 decimals, and durations in seconds. A filter passes a date when the category part
  and the exercise part both pass.
- **Copy Workout** (Home menu, *Copy*) is a dialog offering Copy This Workout and Move This Workout (only when the day
  has sets) and Copy Previous Workout, each opening the calendar in the matching mode. Unlike the empty day's button,
  Copy Previous Workout here lets the user pick any date.
- **Picking calendar** (copy to, copy from, move to, select): a full screen with a close button, the mode's title, the
  notice line and the month grid only (no filter, list view or workout panel), and no bottom navigation bar. Tapping
  the current date itself toasts *Choose a different date*; in copy-from and select modes, tapping a date with no sets
  toasts *Nothing logged on this date*. Copy and move then open the set selection dialog ("Copy to Thu, Nov 26", "From
  Tue, Nov 24"), which offers every set on the source date, planned ones included, then the confirmation. Afterwards Home shows the date the sets went to and toasts *Sets copied to …* or
  *Sets moved to …*. In select mode a tap opens workout detail in Select mode, and *Select* hands the date back to the
  screen that opened the calendar.
- **Copy workout:** choose sets from the source date; new rows are appended to the target date (pending flags, PR
  cleared then recomputed). Confirmation: "Are you sure you want to copy the selected sets to <date>?" with remembered
  options: set comments (false), workout comment (false), workout time (false). Each option is shown only when the
  source has that item (set comments: when a ticked set has one); with none, it is a plain confirmation, and a hidden
  option keeps its remembered value. Copying the workout comment inserts
  it as the target date's sole comment, replacing any comment already on the target date. Copying workout time replaces
  any time already on the target date. Copies follow the source day's order (exercise position, then set) whatever
  order the sets were ticked in, come after the target date's existing sets, and are not tied to a routine. Only ticked
  sets that are on the source date are copied.
- **Move workout:** choose sets; rows keep their ids and get the new date; PRs recomputed. The confirmation shows a
  workout-comment checkbox and a workout-time checkbox only when the source day has one and the move takes every set
  off the source date; both start ticked and are not remembered. Moving a comment or time replaces any existing comment or time on the target date. Metadata moves only
  if no sets remain on the source date; if sets remain, the source comment and time stay on the source date. "No sets
  remain" counts every row on the date, planned and all-zero ones included. Moving to the same date changes nothing.
- **Workout time on a new date:** a copied or moved workout time keeps its clock times and duration; its start and end
  move by the number of days between the two dates (a time crossing midnight still ends the next day).
- **Set selection dialogs:** copy, move, replace-exercise, routine-apply and share dialogs open with every set ticked;
  tapping an exercise heading ticks or unticks all its sets, and ticking every set updates the heading and the
  select-all box. Buttons: Cancel and the action (Copy, Move, *Log*, OK); the share dialog adds Options between them
  and its action is Share. There is no Edit: copied sets arrive pending and applied sets planned, both changed when logged.
  The select-all row counts the sets ("Select all · 15 sets"; the routine dialog also counts exercises).
- **Delete workout history** (in Settings): all or date-range workouts × all or selected exercises; requires a
  disclaimer checkbox; deletes the matching `training_log` rows (with their set comments). For each
  affected date it also deletes the workout comment and `WorkoutTime` rows when the delete covers all
  exercises or no sets remain on that date; otherwise those stay. With every exercise, that is every date in the range,
  including a date with only a comment or time. Dates are inclusive; "all" means every date. "No sets remain" counts
  planned and all-zero rows as sets. Exercises that lost a PR set are recomputed in the same transaction (section 12);
  afterwards the app still offers a full PR recalculation.
- **Delete Workout History screen:** a full screen with two radio groups, *All workouts* / *Date range* and *All
  exercises* / *Chosen exercises*. A date range shows *From* and *To* rows that open a date picker; both start on
  today, and a range that ends before it starts disables Delete with a message. *Choose exercises* opens a searchable
  checklist of the exercises that have logged sets (others have nothing to delete) and shows how many are chosen. A
  live line says what the choices would remove ("Deletes 4 sets on 1 date, with their set comments.", counting
  planned sets, and counting a comment- or time-only date when every exercise is chosen) or *Nothing to delete.*,
  with a second line stating the comment and time rule that applies. Delete is enabled only when something would be
  removed, and asks for confirmation with the required "I understand this can't be undone" box. After a date-range
  delete that removed a personal record, a dialog offers to calculate every record (opening Calculate Personal
  Records, already started); after any other delete the app toasts *Deleted N sets* and returns to Settings.

### 7.1 Workout detail, navigation and drawing

- **Workout detail** (read-only view of one day): a full screen, not a dialog, titled with the day's long date
  (`EEEE, MMMM d`, with the year after a comma when not the current year), with a back
  arrow and previous / next arrows in the app bar and a swipeable page per date. Each page shows the workout time
  (only when the day has one; tapping it opens the workout time dialog, 4.6, for that date), the workout comment (*Add a
  comment* when there is none; tap to edit) and the measurement strip, then every set grouped under exercise headings
  (the exercise the view was opened for is in the accent colour; sets with a comment show a comment icon that opens
  the comment dialog). The time and comment are each one button, marked with a decorative pencil, whose spoken label
  ends in the action ("Workout comment: … Edit"). The back arrow closes it, so there is no *OK*. Buttons by mode: none
  when it is opened only to look; **Go to this day** (opens the home screen on that date) in Go to mode; **Cancel**
  and **Select** (returns the date to the calendar's select mode) in Select mode. *Go to this day* also takes workout
  detail off the back stack, so returning to the Calendar tab shows the calendar.
- **Day tap** by mode: copy from or to the current date, move to the tapped date, select, or (browsing) select the
  date, which shows or hides the workout panel. Workout detail opens in Go to mode from the panel's *Details* or a
  list view day card. The dates offered to the pager are the dates with events plus the opened date.
- **Action bar:** the title *Calendar*, then *Today*, which selects today and shows it (toast *Today selected*); a
  List / Month toggle; and *Filter*, last (a filled accent circle while a filter is on). There is no overflow menu.
  While a filter is on, a *Filtered · …* chip under the action bar summarises it and has a clear button (toast *Filter
  removed*).
- **Workout Panel:** in month view, shown whenever the selected date has a workout (counted sets) that passes the
  filter, and hidden otherwise: a comment- or time-only date gets none. Never in the list view, a picking calendar or
  the new-user state. It holds the selected date, then each exercise with counted sets, its category dot and *N sets*,
  then two outlined buttons side by side, equal in width and 8 dp apart: **Details** (workout detail in Go to mode) and
  **Go to date** (home on that date). TalkBack reads each with the date ("Details, workout on Thursday, November 19").
  At large text, when a label won't fit on one line, the buttons stack, *Details* on top. In portrait the panel is
  pinned below the grid, takes at most 40 % of the height below the weekday header (its exercises scroll past that;
  the date and buttons stay), and the grid scrolls so the selected week stays clear of it. In landscape it sits beside
  the grid.
- **Filter sheet:** category chips (a tick on each chosen one) with a *Match any* / *Match all* connected button group
  (a tick on the chosen one); an *Exercise* field
  that opens a full-screen search picker (*Any exercise* first, then plain rows), so the keyboard never hides the
  results; once an exercise is chosen, a comparison and an outlined value box for each of its fields; and *Show N
  workouts*, which applies the filter. N counts every date in the whole history that has sets and passes the whole
  filter, exercise criteria included; dates with only a comment, a time or a measurement don't count. *Reset*, an outlined button to the left of *Show N workouts* that is there only
  while a filter is applied, clears it, unchecks the categories, keeps the match mode, toasts *Filter removed* and
  closes. The criteria scroll while the row with *Reset* and *Show N workouts* stays pinned at the bottom of the
  sheet. On a short screen the sheet expands no higher than a 48 dp strip below the status bar, so its
  drag handle is never under the status bar and the dimmed area above the sheet (tap to close) is a full touch
  target.
- **Month grid:** `MONTH yyyy` title in capitals; seven weekday columns from `first_day_of_week`; today bold, selected day
  a filled circle; days with workouts show one dot per category colour under the number. Today also has a short bar under the number,
  so it isn't marked by colour alone. Dots follow the category order and stop at six, the most a day cell holds on a
  320 dp screen. Day cells share the width equally: 48 dp or more from 360 dp up, about 44 dp on a 320 dp screen (the
  48 dp touch-target check runs at 360 dp). With no history at all, a card below the grid
  says so and offers *Go to today*.

## 8. Analysis

Tabs: Workouts, Breakdown, Exercises, Goals, Records (all five stay loaded). A *Full screen* menu item hides the action
bar and tab strip and makes the window full screen (swiping still works); Back leaves full screen first.

- **Common graph behaviour:** periods 3 and 6 months, 1 year and all (90, 180, 365 days back from now, no end; default
  3 months), chosen in a connected button group with Custom; 1 month is not offered (design review 2026-12-17), and a
  stored period 0 is shown as 3 months; custom date range (start then end, start after end rejected; overrides the period; shown as a row with both
  dates, each tappable; the menu item becomes *Clear Custom Date*). Period and range survive rotation only, not
  restarts. Toggles `graph_show_points` (true), `graph_show_trend_line` (false, least-squares line over a single
  series), `graph_start_at_zero` (false); goal line only when the goal value > 0 and the data spans at least two x
  values (horizontal, #99CC00, titled "Goal: value"); up to 10 series (palette of 10 colours). Tapping a point shows its
  value (and the set behind it, in brackets, for derived values) and its date, with previous and next buttons; before a
  tap the panel reads "Tap a point on the graph to view more details". No data: the shared empty state, with *Show all
  time* when older records are outside the period and *Go to Track* when there are none. An exercise never logged
  shows the line-chart tile, *No history yet*, "Log a set of <exercise> and its graph appears here." and *Go to Track*,
  and hides the graph type picker, *Share graph image* and the periods, since there is nothing to filter or share
  (design review 2026-12-17).
- **Share as PNG:** written to the private `LiftMatrix/` folder as `LiftMatrix_Graph_<yyyy_MM_dd_HH_mm_ss_SSS>.png` on the
  graph's background colour and shared through the file provider. With `graph_share_include_graph_details` (default
  true) a centred header of detail lines is drawn above the graph.
- **Workouts tab:** 19 metrics — per workout: volume, sets, reps, duration; per week/month/year: workouts, volume, sets,
  reps, duration. Base series per date (workouts = 1, sets = COUNT of counted sets (section 9), volume = Σ weight×reps for weight-and-reps
  exercises, reps = Σ reps, duration from `WorkoutTime`), then bucketing into weeks (start = `first_day_of_week`),
  months, years with empty buckets filled as 0. Filter: none, category or exercise. A settings dialog saves the default
  graph and period (Reset: volume per workout, 3 months).
- **Exercises tab:** the exercise graph (graph types in 3.3) with an exercise field. With nothing chosen the field opens
  the exercise picker; afterwards a compare dialog (Cancel, Clear, Add) adds exercises of the same type, up to 10 (errors
  for another type or a duplicate). Per date: best set of the day for the max types, sums for the total types, one
  series per selected rep count for Max Weight for Reps and Personal Records (up to 10 rep counts with one exercise, 1
  when comparing). Favourites are groups of exercises + a graph type + the period; one can be the default and is loaded when the tab
  opens.
- **Breakdown tab:** pie + list. By category or by exercise × sets, reps, workouts, volume (a category spinner appears
  for the by-exercise kinds). Ranges: workout, week, month, year, all time, custom; ▲ ▼ step between periods. Rows:
  colour, name, value, percentage; only values above 0, largest first; tapping a row selects its slice; exercise rows
  have a History menu. Summary totals for the range: workouts, workout time (when recorded), sets, reps, volume, and
  distance and time when present. A settings dialog saves the default breakdown and period.
- **Records tab (rep-max grid):** exercises are the **columns** (names across the top, sorted by name) and rep counts
  are the **rows** (labelled *n RM*, 1 RM at the top), both headers fixed while scrolling. Only sets flagged as personal
  records of weight-and-reps exercises are used. A cell holds the PR set at exactly that rep count, otherwise the set
  carried down from the next higher rep count (best weight for *that many reps or more*); cells above an exercise's
  highest PR rep count show `_ _`. Exact PRs are drawn in the normal colour, carried and empty cells muted. Weight is
  shown as the converted value with one or two decimals (`62.5`, `100.0`) plus `kg` or `lbs`. Tapping a cell opens that
  set's personal-record history; tapping a header opens Exercise Overview. Empty: "No personal records found".
  - **Filter dialog:** tabs Exercises (category spinner of categories that have PR exercises, list headed *All
    exercises*) and Reps (*All reps*, then *n RM*); Cancel, Reset, Save; Save with no exercise selected is refused. The
    filter icon is highlighted while a filter is active; no match shows "No records found matching your applied filter
    settings".
  - **Favourites dialog:** saves the current filter (refused if it has no exercises or duplicates an existing favourite);
    rows show up to 10 exercise names plus "+n more", the rep counts, delete (confirmed) and a *default* checkbox (ticking
    makes it the only default, unticking clears all); drag to reorder. The default favourite is applied when the tab
    loads. One-time hint preference `rep_max_grid_favourites_info_shown`.
- **Exercise stats screen** (training screen's stats button, titled with the exercise name): tabs Records (weight and
  reps exercises only, with Calculate and Settings actions), Stats and Goals.
- **Period selector** shared by Breakdown and the exercise Stats tab: Workout (each workout date, newest first), Week
  (`d MMM yyyy - d MMM yyyy`, weeks from `first_day_of_week`), Month (`MMMM yyyy`), Year, All and Custom (from/to
  pickers), with earlier and later arrows. The Records tab uses the same periods plus an Actual / Estimated switch
  (`personal_record_type_actual_selected`, default Actual): Actual lists the PR frontier within the period (recomputing
  the exercise's PR flags on its first load), tapping a row opens that rep count's record history within the period;
  Estimated shows the period's best estimated set and the 1..15 rep table.
- **Stats tab list**, filtered by type: Total Workouts, Total Sets, Total Reps, Total Volume or Total Weight, Total
  Distance, Total Time, Max Weight, Estimated 1RM, Workout Weight, Max Reps, Workout Reps, Max Volume, Workout Volume,
  Max Distance, Workout Distance, Max Time, Workout Time, Max Speed, Max Pace.
- **Speed, pace and PR graphs:** speed in mph if the exercise's most frequent distance unit in the period is feet or
  miles, otherwise km/h, rounded to 2 decimals; pace = 60 / speed shown as `mm:ss`. *Max Weight for Reps* plots the
  heaviest weight at exactly each chosen rep count per date. *Personal Records* plots the record progression per rep
  count (a set with R reps counts for every rep count up to R); a record counts when it is the best set at that rep count among all sets up to the
  end of the period (earlier records carry into the period; the first plotted point is the record standing at the period start). Choosing either graph for the
  first time shows a one-time info dialog.
- **Personal-record history dialog:** the record progression for one exercise and rep count (bounded by a period when
  opened from the Records tab); a *Graph* button, shown when not bounded, opens the Personal Records graph (all time) for
  the lowest rep count in the list.

### 8.1 Labels and rendering rules

- **Goal type labels** (id: label): 0 Max Weight, 1 Max Reps, 2 Total Volume, 3 Total Reps, 4 Max Distance, 5 Max Time,
  6 Total Distance, 7 Total Time, 8 Max Weight for Reps, 9 Estimated 1RM, 10 Max Volume, 11 Max Workout Volume,
  12 Max Workout Reps, 13 Max Workout Distance, 14 Max Workout Time.
- **Exercise graph type labels** (id: label): 0 Estimated 1RM, 1 Max Weight, 2 Workout Volume, 3 Workout Reps, 4 Max
  Reps, 5 Max Distance, 6 Max Time, 7 Max Speed, 8 Workout Distance, 9 Workout Time, 10 Max Weight for Reps, 11 Personal
  Records, 12 Max Pace, 13 Max Volume.
- **Fields an exercise needs for each graph type** (a graph applies to an exercise type that has all of them):
  weight and reps for 0, 2, 10, 11 and 13; weight for 1; reps for 3 and 4; distance for 5 and 8; time for 6 and 9;
  distance and time for 7 and 12. Personal Records (11) stays weight and reps only; single-field records (§12) have
  no graph of their own.
- **Graph y axis:** from all points and the goal value (a goal below the data lowers the minimum, above raises the
  maximum): minimum 0 when *Y-Axis From 0* is on, otherwise `floor(max(0, min - 2.5% of min))`; maximum
  `ceil(max + 2.5% of max)`; horizontal grid lines only; legend only for several series; x labels `d MMM`, or
  `d MMM yyyy` across years. A single point with the trend line on gets a synthetic second point.
- **Breakdown pie:** angle = value / total × 360 from 12 o'clock; the selected slice (first by default) shows `dd.dd%`;
  category slices use the category colour, exercise slices cycle a 14-colour palette by position; no data shows one
  light grey slice.

## 9. Goals

Aggregates used by goals, the Stats tab and the history-date statistics: totals are SUM/COUNT over `training_log` (Total
Volume only for weight and reps exercises). **Counted sets** exclude all-zero placeholder rows and rows with
`is_pending_update = 1`; every set count (Total Sets, the Workouts tab "sets" metrics, Breakdown by sets, share-workout
totals) uses counted sets only. The remaining rules: distances are normalised to metres by unit, speed is metres per second,
single-set maxima and best-workout values break ties by the earliest date. Estimated 1RM graph: when two sets on a date tie,
the earliest (lower id) is shown, and dates whose best value is 0 are not plotted.

- 15 goal types, each with "fields to enter" and "fields the exercise must have" (e.g. Max volume asks for a weight but
  needs weight and reps). Fields the exercise must have, by goal type id: weight and reps for 2, 8, 9, 10 and 11;
  weight for 0; reps for 1, 3 and 12; distance for 4, 6 and 13; time for 5, 7 and 14. Validation: every displayed field > 0; start and target dates optional, target not before
  start (equal is allowed). New goal `sort_order` = max + 1 per exercise. The goal's exercise can be changed on edit only to an exercise whose type supports the goal type.
- Progress is computed on demand: best set (by weight, reps, volume, estimated 1RM, distance, duration) or best workout
  day or totals over the goal's inclusive date range; percentage = clamp(current ÷ target × 100, 0, 100), truncated. No
  completed or expired state; goals stay listed at 100%.
- UI: Goals tab with an exercise spinner (all, or exercises that have goals), cards grouped by exercise (header menu:
  Add Goal, Reorder Goals; tap the header for Exercise Overview). A card shows the type, optional dates (`d MMM yyyy`), a
  progress bar and current and target values. Tap → options dialog (target, current, the set or workout behind it, View
  Workout, Edit Goal, Delete Goal with confirmation). Empty: "You haven't created any training goals yet".

## 10. Body tracker

- Screen: tabs Track, History and Graph; action bar Measurements (the list) and Settings (*Show measurements in workout
  log*). Measurement units start from the unit system chosen in the welcome dialog (14); there is no separate setup
  dialog.
- Measurements: enabled flag, custom flag, unit, goal (None/Increase/Decrease/Specific + value), sort_order. The
  Measurements list has an enabled checkbox per row (saved at once; disabled rows muted) and drag-to-reorder (sort_order
  rewritten 0..n-1 on drop). A new measurement is custom, enabled and placed at the top. Only enabled measurements appear
  anywhere else. Built-in measurements keep their name; Reset (built-in) deletes their records, Delete (custom) deletes
  the measurement and its records; both confirm.
- Record: value > 0 (2 decimals), date and time (default now), optional comment. Tapping a Track row adds a record,
  tapping a History row edits one. Track tab shows the latest value, relative time and change vs the previous record;
  colour good/bad from the goal type (Specific compares the *previous* value with the goal). With no previous record, a
  change of exactly 0, or goal type None, the colour is neutral; for Specific, a previous value equal to the goal marks
  any non-zero change as bad. History lists records newest first with a filter to one measurement. Graph: one
  measurement over time; a Specific goal draws a goal line.
- Units: conversion only kg↔lbs (2.20462) and cm↔in (0.393701). Unit types 0 none, 1 weight, 2 length, 3 percent, 4
  custom. A built-in measurement may only pick units of its own type; new and custom measurements may pick any unit. The
  convert-or-relabel dialog (*Convert Existing Values* or *Just Change Unit*) appears only when the unit changes,
  records exist and a conversion pair exists; with Convert the measurement's goal value is rescaled too; any other change just relabels. Records have no unit of their own. Custom
  units: name and abbreviation required (trimmed, no uniqueness check); delete is refused while a measurement uses the
  unit.
- Day view: with `measurement_tracker_show_in_workout_log` on, the home day summary and the calendar workout detail list
  that date's records of enabled measurements (measurement order, then newest time first): name, value with unit,
  comment; tapping one opens the record dialog.

## 11. Plate calculator

- Per unit (kg / lbs) plate set with weight, owned count (both sides), enabled, colour, width/height ratios; bar weight
  per unit, with optional exercise-specific bars (0..1000; one per exercise and unit). Everything is in the exercise's
  unit; there is no conversion between plate sets.
- Algorithm: target T, bar B, enabled plates. The result is a symmetric loading (pairs of plates) whose total is the
  largest loadable weight not above T, shown with its true total; when T can't be reached exactly, a message shows the
  nearest loadable weight. Errors for T ≤ bar and T > 1000. A fast heaviest-plate-first pass is enough for the default
  plate sets; custom plate sets need an exact search. Among loadings with the same total and the fewest plates, the one using the heaviest
  plates first is shown.
- The weight field recalculates on every change; − and + step by the exercise's weight increment.
- Plate edit validation: weight 0.1–100, count > 0 and even, width ratio 0.1–2, height ratio 0.1–1, weight unique in the
  unit; a confirmation shows the sorted list with the new plate highlighted. Add form defaults: count 20, colour grey
  #7F8C8D, weight and ratios empty (hints "0.1 - 2.0" and "0.1 - 1.0"); ratios are relative to the 20 kg or 45 lb plate,
  whose own edit form hides the ratio fields. Reset deletes and reseeds the unit's plates and/or bars.
- Display: graphical stack of plates (one side of the bar, size from the ratios, filled with the plate colour) with a
  summary line, or a two-column list (Plate Weight, Each Side); *Switch View* toggles and remembers
  `plate_calculator_show_plate_view` (true).

## 12. Personal records and estimated 1RM

- Eligible: preference `track_personal_records` (true), `is_pending_update = 0`, and an exercise type that has
  records: WEIGHT_AND_REPS (weight > 0 and reps > 0), or one of the single-field types WEIGHT, REPS, DISTANCE and TIME
  (that field > 0). The other two-field types (distance and time, weight and distance, weight and time, reps and
  distance, reps and time) have no personal records; their bests are in Stats, graphs and goals. Pending sets are
  ignored both as candidates and as the existing sets a candidate is compared against, in detection and in recompute.
  A pending set is evaluated when it is logged.
- Stored flag `is_personal_record`, one rule per kind of type.
- **Weight and reps** (the best weight at each rep count): a set is a PR if no existing set has reps ≥ its reps, or
  its weight (2 decimals) is greater than the best such set's weight, or the weights tie and its reps are ≥ and it is
  earlier (date, then lower id). A new PR clears older PR flags of the same exercise with weight ≤ and reps ≤ the new
  set.
- **Single-field types** (one record per exercise, the best ever): heaviest weight (kg, 2 decimals), most reps,
  longest distance (compared in metres to 2 decimals, so sets in different units compare), or longest time (seconds).
  A set is a PR if its value is greater than the current record's, or equal and it is earlier (date, then lower id). A
  new PR clears the previous flag, so at most one set per exercise is flagged.
- Recompute (Settings → Calculate Personal Records, and after deletes, moves, restores and exercise type changes):
  weight and reps sort by reps asc, weight desc, date, id; first row per rep count; then walk reps descending keeping
  only strictly heavier (2 decimals). Single-field types flag the set with the highest value, the earliest (date, then
  lower id) among ties. The recalculation screen shows *Tap To Calculate*, progress, then *Records Calculated*.
- Where records show: every flagged set gets the trophy on set rows (Home, Track, History), with no *PR* text, and
  "personal record" in the row's screen-reader description and in the History set detail. The Records tab, the Personal Records graph, the personal-record
  history dialog and estimated 1RM are weight and reps only.
- **Estimated 1RM** (kg): reps ≤ 10 → `w / (1.0278 − 0.0278·reps)` (Brzycki); reps > 10 → `w · (1 + reps/30)` (Epley);
  0 if w ≤ 0 or reps ≤ 0. Weight for reps from a 1RM is the inverse. Rep table 1..15 in 0.5 steps with percent of 1RM.
  Preferences: `estimated_1rm_max_reps_to_include` (0 = no cap; recommended 10–15) and
  `estimated_1rm_max_apply_to_graph`.

## 13. Backup, restore, export

### 13.1 Backup file and local backup

A backup file (`.liftmatrix`) is a **plain SQLite database**: a byte copy of the database after a WAL checkpoint, with a
`settings` table rebuilt in the copy holding one row of preferences (metric, first day of week, selected navigation
item, weight increment, goal fields, estimated-1RM options, track personal records, mark sets complete, and the rest of
section 14). On restore, preferences present in the row are written back exactly. Preferences missing from the file
are reset to their defined defaults, not inherited from live app settings. Unknown preference columns are ignored, a value
of the wrong type or outside a key's choices is treated as missing, and the first-run tutorial flags are turned off.
The file uses a rollback journal (not WAL), so it is complete on its own. File names: manual
`LiftMatrix_Backup[_yyyy_MM_dd_HH_mm_ss].liftmatrix`; automatic `LiftMatrix_Automatic_Backup_<ts>.liftmatrix`. MIME
`application/octet-stream`.

**Entry points.** Settings → *Backup* opens a dialog with *Save Backup* (system document picker; suggested name with or
without a timestamp per the *Include timestamp in file name* checkbox, preference `backup_include_timestamp`) and *Share
Backup* (share chooser). Backups are not encrypted; the dialog shows a notice that the file holds the user's personal
training and body data and can be read by anyone who has it. While the file is made the dialog shows progress and
can't be dismissed; the checkbox is saved as soon as it is ticked. Settings → *Restore / Import* offers *Select Backup*
(system file chooser, any file type: a Lift Matrix backup or a FitNotes backup, 13.5) or *Select Automatic Backup* (the
Drive backup list, Restore only, 13.3); until Drive backup ships it opens the file chooser straight away. Both continue
with the restore and import flow below.

### 13.2 Restore and import

**Identify.** A picked file over 64 MB, or one that can't be read, is refused as unreadable. Otherwise it is copied next
to the database (the *staging copy*) and identified by its contents, never its name or MIME type:

- **Lift Matrix backup**: a SQLite database with `Category`, `exercise` and `training_log`, where `Category` has a
  `builtin_key` column. Its integer schema version (3.5) is read; a version higher than the app's is refused with a
  message saying the backup comes from a newer Lift Matrix.
- **FitNotes backup**: a SQLite database with the same three tables, no `builtin_key` column in `Category`, and the
  columns 13.5 requires.
- Anything else is refused as "not a Lift Matrix or FitNotes backup".

Because only the contents count, a backup made before the app was renamed, named `IronIndex_Backup….ironindex`,
restores and adds like any other.

**Choose.** A dialog (design "Restore / Import — states 1") titled *Restore backup* or *Import FitNotes backup*, with
the file name below the title (wrapped, never truncated), offers two option cards, then "Neither choice can be
undone." and *Cancel*:

- *Add workouts*: "Add the workouts and body measurements from this file to your log. Sets you already have are
  skipped. Your settings, routines and goals stay as they are." It starts at once (Add, below).
- *Replace all data*: "Replace everything in Lift Matrix, settings included, with this file." It leads to the
  confirmation: warning icon, title *Restore backup?* or *Import FitNotes backup?*, "Everything in Lift Matrix, settings
  included, will be replaced with **file name**. This can't be undone.", *Cancel* and a red *Restore* or *Import*
  button, no checkbox. Then Replace, below.
- *Cancel*, which deletes the staging copy and changes nothing. The confirmation's *Cancel* does the same: it ends
  the restore rather than going back to the choice.

No dialog is shown while the picked file is copied and identified; the choice, or the refusal, opens when it is ready.

**Prepare.** After the choice, the staging copy is brought to the current schema: an older Lift Matrix backup is migrated
up (3.5) and a FitNotes backup is converted (13.5). The conversion writes a new database file next to the staging
copy (`<database>.restore-converting`), on one connection with the FitNotes file attached, then moves it over the
staging copy in one atomic step. Either way the live database is untouched; a failed migration or conversion is
refused with the reason and the staging copy and any conversion file are deleted. From here the staging copy is a current-version
Lift Matrix database with a `settings` row, whatever the source.

**Replace.** Personal records are recomputed in the staging copy, before the swap, when its `track_personal_records` is
on. Then: write a recovery marker, close the live database, remove WAL/SHM, rename the copy over the database (one
atomic step), copy the `settings` row back into preferences, drop the `settings` table, stop a running workout timer
(as *Cancel Timer*: no `WorkoutTime` row is saved), delete the marker and restart the app (the launch screen in a
fresh task, then the old process ends). While the live database is closed, database calls wait rather than fail, and
open queries refresh when it reopens. At the next launch, a restore that stopped before the rename rolls back; one that
stopped after it is finished.

**Add.** One transaction on the live database reads the staging copy and adds to the live data; settings, the running
workout timer and everything not listed here are left alone, and the app does not restart. Rows are taken in the
staging copy's `_id` order, so each day keeps its order and added sets follow the sets already on that day (4.3).

- **Categories** match by exact name; an unmatched one is created with its colour and `sort_order` = MAX + 1.
- **Exercises** match by exact name. A match of the same `exercise_type_id` takes the added sets and keeps its own
  category and settings. A match of a different type is not merged: the imported exercise is created as "Name (2)" (the
  first free number from 2). An unmatched exercise is created with its notes, settings and favourite flag, in its
  matched or created category; `builtin_key` is copied only when no live row has it. A later add of the same file
  finds the "Name (2)" exercise again (a live "Name (n)" of the same type, the lowest n), so it creates nothing the
  second time.
- **Sets** (`training_log`) are compared per exercise and date with the live sets. A set is a duplicate when its
  weight and distance (both rounded to 2 decimals), reps, distance unit, duration and pending flag equal a live set's;
  each live set can match one imported set, so two identical sets added onto one leave two. Duplicates and all-zero
  sets are skipped. Added sets keep their values, `is_complete` and `is_pending_update`; `timer_auto_start` is copied,
  `routine_section_exercise_set_id` becomes NULL and `is_personal_record` 0 until the recompute.
- **Set comments** come with their set. A skipped duplicate's comment goes to the live set it matched when that set
  has none; otherwise it is dropped.
- **Workout comments and workout times** are added for dates that have none; a date that already has one keeps it.
- **Measurements** match built-ins by `builtin_key` and custom ones by exact name with a unit of the same type; an
  unmatched one is created (a custom unit with it when needed, matched by name and type). A match whose unit has a
  different type (for example kg against %) is not merged: it is created as "Name (2)". A created measurement keeps its
  `builtin_key` only when no live row has it (an unmatched built-in the user deleted); otherwise `builtin_key` is NULL
  and `custom` 1. It keeps its unit, goal and `enabled`, and gets `sort_order` = MAX + 1. **Measurement records** are
  converted to the live measurement's unit (kg ↔ lbs, cm ↔ in, as in 10, rounded to 2 decimals; other units of the
  same type keep the number); one whose measurement, date, time and value (rounded to 2 decimals) equal a live
  record's is skipped. A "Name (2)" measurement is found again on a later add, as for exercises.
- Personal records are then recomputed for every exercise that got sets, when the live `track_personal_records` is
  on, in the same transaction.

The staging copy is deleted and a summary dialog (design "Restore / Import — states 2") titled *Workouts added* lists,
leaving out zero counts: sets added, duplicate sets skipped, exercises created, categories created and body
measurement records added. When an exercise was created as "Name (2)" it adds "Exercises that share a name with one of
a different type were added as 'Name (2)'." Then, only when there are any, a *Not imported* group ("Already in your
log, or can't be stored in Lift Matrix.") counts workout comments and workout times kept because the date already had
one, and FitNotes data that Lift Matrix can't hold (13.5) of the kinds *Add* takes: exercises, sets, set comments,
comments on deleted sets, workout comments and times, body measurements and their records, and workout groups.
Dropped routines, goals, plates, bars and favourites aren't listed, since *Add* never takes them. When nothing was
added (no set, exercise, category or measurement record) the title is *Nothing to add*, with
"Every set in this file is already in your log." and only the duplicate count. The list scrolls and *OK* stays pinned. A
failure rolls the transaction back and says "Couldn't add the workouts (reason). Nothing was added." A staging copy
left without a recovery marker by a crash is deleted at the next launch.

Every refusal (title *Couldn't restore*) says why and that nothing was changed. While the work runs, a dialog that can't
be dismissed shows a title (*Adding workouts…*, *Restoring…* or *Importing…*), a status line ("Checking for sets you
already have." for Add, "Lift Matrix restarts when it's done." for Replace) and a **determinate** progress bar with
its percentage, announced to screen readers. It moves in whole percents and never goes back: preparing the copy
takes it to 20%; then *Replace* recalculates records up to 90% and swaps at 95%, while *Add* moves with the rows it
has processed up to 99%; it shows 100% only when the work succeeded. After a successful *Replace* it stays until the
app restarts.

### 13.3 Automatic backup to Google Drive

Enabled by `automatic_backup_enabled`. After any database write (insert, update, delete or transaction), unique work is
enqueued if the last enqueue was more than 1 h ago: network required, **2 h** initial delay, exponential backoff starting
at 10 min, up to 5 attempts; a new enqueue replaces the pending job. Pending work survives reboots. Procedure: checks
(online, Google Play services, signed-in account, Drive client), checkpoint + copy the database + rebuild settings, list
backups in the Drive app-data folder, delete all but the newest 4, upload the new file (so 5 remain). If trimming fails
the upload does not happen. Preferences: `automatic_backup_enabled`, `auto_backup_notifications`,
`automatic_backup_error_type_id` and `automatic_backup_error_message` (last failure, drives the Home banner),
`automatic_backup_last_enqueue_timestamp`, `automatic_backup_last_success_timestamp`.

**Automatic Backup screen** (Settings → Automatic Backup). Four states: disabled (an *Enable Automatic Backup* button),
loading, enabled and error; an *Information* row (tap for a help dialog: where backups are stored, how to restore) is
always shown. Enabling signs in to Google (Play services check first; reuses the last account unless forced; requests
only the `drive.file` and `drive.appdata` scopes plus the account email) and only a successful sign-in sets
`automatic_backup_enabled`. A failed sign-in shows an error state with *Cancel* (back to disabled) and *Retry* (forces a
new sign-in). The enabled state has: *Last Backup* (time of the newest Drive backup, or a red error that retries when
offline, signs in again when re-authentication is needed, or shows details), *Backup Now* (refused within 10 minutes of
the last success; otherwise confirm, then a cancellable progress dialog, then success or an error dialog), *Manage
Backups* (list with loading, empty, offline, sign-in and error states; per backup Restore, Download and Delete, Delete
confirmed; only Restore when opened from Settings → Restore / Import, and it continues with the restore and import
flow of 13.2), *Show Notifications* (`auto_backup_notifications`, default
off; asks for the notification permission where the OS requires it) and *Disable* (confirm; cancels the scheduled job,
clears the enable flag and signs the account out of the app; uploaded backups are kept). Backup failure notifications
and the Home banner (*Automatic Backup Error*, *View Details*) lead to an error dialog whose action reopens this screen
with a forced sign-in.

### 13.4 CSV export

Settings → Spreadsheet Export: *Save Export* or *Share Export*, Workout Data or Body Tracker Data (workout data only
until the body tracker ships), *Include timestamp in file name* (`export_include_timestamp`, false), *Include comments
in export* (`export_include_comments`, false). The checkboxes are saved as soon as they are ticked.

UTF-8 with a BOM (`EF BB BF`, so Excel detects the encoding), delimiter `,` with `.` decimals (`62.5`), or `;` with `,` decimals (`62,5`) when the device locale writes decimals with a comma, as spreadsheets in that language expect (owner, T192), LF rows, no trailing newline, header row unquoted, numbers rounded to 2 decimals, dates
`yyyy-MM-dd`. Comment cells are quoted (quotes doubled, newlines → space, empty → `""`); every other text cell (exercise and category names, units) is quoted the same way; numeric and date
  cells are not.

- `LiftMatrix_Export[_ts].csv`: `Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time[,Comment]`,
  one row per set ordered by date then id (only sets that were done: pending and all-zero rows are left out); Weight in the exercise's display unit; Distance in its own stored unit (`m`,
  `km`, `ft`, `mi`); Time `H:MM:SS`; unused fields empty.
- `LiftMatrix_BodyTracker_Export[_ts].csv`: `Date,Time,Measurement,Value,Unit[,Comment]` for enabled measurements, ordered
  by date, measurement order, then time.

### 13.5 FitNotes backup files

A FitNotes backup (`.fitnotes`, made by FitNotes' own backup) is a plain SQLite database. Lift Matrix's tables and
enumerations (3.1, 3.3) follow it, so the conversion (13.2 *Prepare*) copies each table into a new, unseeded database
with the current schema, keeping `_id` values so every reference stays valid, and applies the rules below. The
column-by-column mapping, including the settings, is in
[`contracts/fitnotes-import.md`](../specs/001-liftmatrix-v1/contracts/fitnotes-import.md).

- **Required columns:** `Category.name`; `exercise.name`, `category_id` and `exercise_type_id`; `training_log`
  `exercise_id`, `date`, `metric_weight` and `reps`. Any other table or column may be missing (older FitNotes versions)
  and takes Lift Matrix's default. FitNotes' own schema version is not checked, and columns Lift Matrix doesn't know are
  ignored.
- **One row never fails the import.** A row that would break one of Lift Matrix's data rules (3.1–3.3, 11, and the
  limits below) is fixed by a stated rule or dropped and counted. Only a missing required column or an unreadable file
  refuses the import.
- **Names** of categories, exercises, routines and measurements are trimmed. A name already taken gets the first free
  "Name (2)". An empty name takes the table's word in its place ("Category", "Exercise", "Routine", "Measurement") and
  then gets the first free "Category (2)" and so on, so it never collides with a real "Category".
- **Enumerations** outside Lift Matrix's ranges (3.3) reset to the column default: exercise type 0, `weight_unit_id` 0,
  `default_graph_id` NULL, measurement goal type 0, unit type 4 (custom), distance unit 2 (metres) in sets, routine
  sets and goals. A `default_rest_time` outside 1–3600 s, and a `weight_increment` of 0 or less, become NULL. Flags
  other than 0 become 1.
- **Sets:** `unit` 0 becomes 2 (metres, 3.2); a `routine_section_exercise_set_id` of 0, or one naming a missing
  predefined set, becomes NULL; `is_personal_record_first` is dropped; sets of a missing exercise are dropped. Personal
  records are recomputed before the swap or merge (13.2).
- **Comments and times:** set comments (`owner_type_id` 1) on a missing set are dropped, and a set with several keeps
  the newest. Several workout comments on one date are joined in `_id` order, separated by a blank line, into one row
  that keeps the first comment's `_id`. Several
  workout times on one date keep the newest; an empty start or end becomes NULL.
- **Built-in rows:** categories and exercises arrive as user-created (`builtin_key` NULL). A measurement with `custom` 0
  whose name equals a seeded measurement's takes its `builtin_key`; any other becomes custom. Measurement units are
  copied as they are (ids 1–6 are the seeded units).
- **Legacy body weight:** rows in FitNotes' old `BodyWeight` table become Bodyweight records (and Body Fat records when
  above 0) at `00:00:00`, on dates that have no record for that measurement. `body_weight_metric` is kg; it is
  converted to lbs when the Bodyweight measurement's `unit_id` is 3 (the seeded lbs unit) and kept as kg otherwise.
  These records get new ids after the largest FitNotes `MeasurementRecord._id`, so they never reuse the id of a record
  that was dropped.
- **Rows Lift Matrix can't hold are dropped:** any row with a date not in `yyyy-MM-dd` or a weight, reps, distance or
  duration below 0; set and workout comments that are blank after trimming; measurement records with a value ≤ 0;
  goals of an unknown type, of a missing exercise, or with a field their type shows at 0 (9); routine exercises of a
  missing exercise, and a second entry of the same exercise in one routine day; graph favourites of an unknown graph
  type; bars of a missing exercise or outside 0–1000, and all but the newest bar per exercise and unit; plates outside
  the plate rules (11), and all but the newest plate per weight and unit. `Goal.title` is dropped, and a goal whose
  target date is before its start date keeps the goal without the target date.
- **Adjusted rows:** graph favourites keep a period of 0–4 (else 0) and get no custom dates. Rep-max grid favourites
  keep only ids of existing exercises and are dropped when none are left; an empty `rep_counts` means all reps. A
  routine exercise set to predefined sets that has none becomes populate type 0.
- **Workout groups** (`WorkoutGroup`, `WorkoutGroupExercise`) are dropped: supersets and workout groups are out of
  scope.
- **Settings:** the FitNotes `settings` row is mapped to Lift Matrix keys (unit system, week start, weight increment,
  logging, rest timer, calendar, category list, graph, estimated 1RM and Home options). FitNotes-only columns are
  ignored, and every Lift Matrix key without a usable mapped value resets to its default, as for a Lift Matrix backup
  (13.1). The mapped row becomes the staging copy's `settings` row, so *Replace all data* restores it; *Add workouts*
  ignores it.
- Dropped rows are counted by kind. The *Add workouts* summary lists them (13.2).

## 14. Preferences reference

Known keys and defaults (all booleans unless stated). Logging: `track_personal_records` true, `mark_sets_complete`
false, `auto_select_next_set` false, `keep_screen_on` false,
`workout_time_auto_start_enabled` false, `workout_time_auto_stop_enabled` false. Rest timer: `rest_timer_auto_start`
false, `rest_timer_seconds` 180 (long), `rest_timer_vibrate` false, `rest_timer_sound` false, `rest_timer_volume` 0.5
(float), `rest_timer_show_hint` true. Home: `home_screen_skip_empty_dates` false, `home_screen_confirm_exit` false.
Calendar: `calendar_category_filter_match_all` false (its display switches were removed on 2026-12-19). Copy: `copy_comments` false, `copy_workout_comments` false, `copy_workout_time` false. Graphs: `graph_show_points` true,
`graph_show_trend_line` false, `graph_start_at_zero` false, `graph_share_include_graph_details` true,
`workout_graph_settings_graph_type` and `..._time_period` (int, unset), `analysis_breakdown_settings_breakdown_type` (0)
and `..._time_period` (1). Estimated 1RM: `estimated_1rm_max_reps_to_include` (int, 0),
`estimated_1rm_max_apply_to_graph` false. Body: `measurement_tracker_show_in_workout_log` false. Plates:
`plate_calculator_show_plate_view` true. Export and backup: `backup_include_timestamp` false, `export_include_timestamp`
false, `export_include_comments` false (13.1, 13.4); automatic backup keys in 13.3. General: `app_theme` (Light default, Dark),
`unit_system` (Metric default or Imperial), `first_day_of_week` (Monday, Sunday or Saturday; default the device locale's
first day if it is one of those, else Monday), `weight_increment` (0.25, 0.5, 1.0, 1.25, 2.0, 2.5, 5.0, 10.0; default 2.5
metric or 5.0 imperial). Exercise list: `exercise_list_show_details_type` 0.

First-run and info flags. Default true, switched off once shown: `exercise_list_initial_log`, `calendar_initial_load`,
`calendar_list_view_initial_load`, `training_log_initial_load` (the welcome dialog), `measurement_list_initial_load`. Default false, switched on once shown: `weight_and_reps_graph_info_shown`,
`rep_maxes_graph_info_shown`, `rep_max_grid_favourites_info_shown`. *Show Tutorials Again* re-arms the exercise-list and
calendar first-run dialogs.

**Welcome dialog** (first launch): Theme (Light, Dark; applies at once) and Unit System (Metric (kg), Imperial (lbs));
OK is refused until a unit system is picked. The choice also sets the built-in measurement units: Metric gives kg and
cm, Imperial gives lbs and in. "Your selections can be changed from the Settings menu later."

### 14.1 Settings screen and day-summary actions

- **Settings > General:** Theme, Unit System, Calendar Week Start (Monday, Sunday or Saturday), Default Weight Increment,
  Home Screen Settings, Track Personal Records, Mark Sets Complete, Auto-Select Next Set, Keep Screen On. **Rest
  Timer:** Auto Start, Vibrate, Sound, Volume (4.5). Changing the
  theme restarts Home on today. Switching unit system converts nothing (weights are stored in kg). Turning Track
  Personal Records on offers to calculate records now.
- **Home Screen Settings:** Skip Empty Dates (asks to restart), Confirm Exit.
- **Data:** Backup, Restore / Import (13.2), Automatic Backup, Spreadsheet Export, Calculate Personal Records, Delete Workout History.
  **Other:** Rate, Help, Feedback (email), Change Log, Show Tutorials Again, Privacy Policy, About. For now Other
  holds Privacy Policy and About; the other rows join it when their pages exist.
- **Privacy Policy:** a row with the privacy_tip icon and "What the app keeps and where it goes", which opens the
  policy's page in the browser (2). TalkBack says a double-tap will "Open in browser". With no app to open the page, a
  toast says so.
- **About:** a sub-screen with the app's name, the installed version as "Version 0.1.0 (1)" (version name, then build
  number), one sentence on what the app is, and its licence (GNU GPL, version 3). Settings › Other's About row shows the
  version too. Tapping the version copies "Lift Matrix 0.1.0 (1)" for a bug report; Android 13 and later confirm the copy
  themselves, below that a toast *Version copied* does. No links yet.
- **Delete Workout History:** choose all or a date range, and all or specific exercises; confirmation needs a ticked
  "cannot be undone" box. Deletion rules for the day's comment and time are in section 7; it offers a
  personal-record recalculation after a date-range delete.
- **Day summary actions:** long-press selects exercises; Delete removes all their sets for that date (recomputing PRs
  that were flagged); Replace exercise (one exercise at a time,
  choose a different exercise, then the sets to move; fields the new type lacks are zeroed, PR flags cleared); Select
  all; drag to re-order (rewrites the day's sets, see 4.3).

## 15. Suggested build order

1. SQLite schema + enums + seed data + preference store (sections 3, 14).
2. Home pager, training screen Track tab (set lifecycle, ordering, comments) (4.1–4.4).
3. Exercise CRUD with the type and unit change rules (section 5).
4. PR detection/recompute and estimated 1RM (section 12).
5. Calendar/history with copy, move and delete (section 7).
6. Routines (section 6), timers (4.5, 4.6).
7. Analysis tabs, goals, body tracker (sections 8–10), plate calculator (section 11).
8. CSV export and local backup and restore (section 13); Drive backup last, since it depends on the network.

## 16. Terminology

User-facing terms and what they mean in this spec: **Navigation bar** (the bottom bar of
top-level destinations, 4.1), **Workout bar / Workout sheet** (the training screen's bottom bar and the day's exercise
list it opens, 4.1), **Personal Records: Estimated / Actual** (section 12), **Records** (the rep-max grid,
section 8), **Re-order a Workout** (Home day-summary reorder, 4.3), **Show Exercise Details** (the exercise list detail line,
section 5), **Settings > Data** (backup, restore, export, delete history, section 13).

**Wording on screen.** Buttons, menu items, rows, tabs and titles are in sentence case (*Start new workout*); the Title
Case names in this spec, many taken from FitNotes (*Start New Workout*, *Spreadsheet Export*), name the items, not their
wording. Dates use two formats: long (`EEEE, MMMM d`) on their own line and in sentences, short (`EEE, MMM d`) inside a
compact line, each with the year after a comma only when it isn't the current year. Both rules, with their exceptions,
are in docs/design/tokens.md (Conventions); they come from the design review of 2026-12-17.
