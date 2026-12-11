# IronIndex design brief: round 5

Rounds 1–4 stay as they are. This round adds one small feature to the first release: **restoring a backup can now
either replace everything or add to what's already logged, and the same flow imports a FitNotes backup.** It needs a
renamed Settings row and three new dialogs on a new **Restore / Import** board. All other boards are unchanged. The
numbers below are sample data, so they don't need to be exact.

Every earlier rule still applies: both themes, 4.5:1 for text, 3:1 for marks, 48 dp targets, 200% text without
clipping, colour never the only signal, and the dialog button rules on the tokens page (main action Volt pill,
destructive Ember pill with the icon circle, middle action outlined, dismiss as plain text).

## The flow

1. **Settings › Data › Restore / Import** (was *Restore*) opens the system file picker.
2. The user picks a file. The app checks what it is: an **IronIndex backup** or a **FitNotes backup** (FitNotes is
   another workout log app; people switching from it bring their history). Anything else is refused.
3. **Choice dialog**: *Add Workouts* or *Replace All Data*.
   - *Add Workouts* starts straight away → progress → **summary dialog**. The app stays where it was.
   - *Replace All Data* → the existing red Restore confirmation → progress → the app restarts, as restore does today.
4. Any problem shows a refusal dialog that says why and that nothing was changed.

## 1. Settings row

Rename *Restore* to **Restore / Import**. New supporting text: "Replace or add to your data from an IronIndex or
FitNotes backup". There is no Settings board yet, so show only the Data group (Backup, Restore / Import, Spreadsheet
Export, Calculate Personal Records, Delete Workout History) in dark and light, using the list row style from the
other screens.

## 2. Choice dialog (new)

This is the main design problem of the round. The user picks between two very different outcomes, and each needs a
sentence of explanation. Two pills in the button row won't hold that, so consider two **option rows or cards**, each
with an icon, a title and one or two lines of text, with *Cancel* below. Other layouts are fine if they meet the
rules below.

- **Title** names the kind of file: *Restore Backup* (IronIndex) or *Import FitNotes Backup*. Below the title, the
  file name (`IronIndex_Backup_2026_12_01.ironindex`, `FitNotes_Backup.fitnotes`), which can be long and must wrap,
  not truncate.
- **Add Workouts** — "Add the workouts and body measurements from this file to your log. Sets you already have are
  skipped. Your settings, routines and goals stay as they are." This is the safe, common choice; give it the main
  emphasis (Volt).
- **Replace All Data** — "Replace everything in IronIndex, settings included, with this file." It overwrites data, so
  it reads as the destructive option (Ember accent and icon, never colour alone). It leads to the existing
  confirmation, so it doesn't need its own warning here.
- Neither option can be undone; say so once, in small text above *Cancel* or in the Add text.
- Each option is one tap target of at least 48 dp, with a screen-reader label that includes its text.
- At 200% text the dialog scrolls; the options never clip.

Show: dark (IronIndex file), light (FitNotes file), and dark at 200% text.

## 3. Replace confirmation (existing, now drawn)

Already built from the tokens page rule but never drawn. Show it once so the board is complete: warning icon in the
errorContainer circle, centred title *Restore backup?*, body "Restore `<file name>`? This will overwrite your existing
IronIndex data and can't be undone.", *Cancel* and the Ember **Restore** pill. For a FitNotes file the title is
*Import FitNotes backup?* and the pill **Import**.

## 4. Progress dialog

One non-dismissable dialog with a progress line and bar, no buttons. Text by case:

| Case | Title | Line |
|---|---|---|
| Add | Adding workouts… | Checking for sets you already have. |
| Replace | Restoring… / Importing… | IronIndex restarts when it's done. |

One frame (dark) is enough. Progress is announced to screen readers; a caption saying so is fine.

## 5. Summary dialog after Add (new)

Shown when *Add Workouts* finishes. Title **Workouts added**, one **OK** (Volt). A short list of counts, numbers
right-aligned in the numeric style, rows with a zero count left out:

| Row | Sample |
|---|---|
| Sets added | 1,204 |
| Duplicate sets skipped | 24,313 |
| Exercises created | 12 |
| Categories created | 2 |
| Body measurement records added | 41 |

Then, only when there are any, a muted **Not imported** group with a one-line reason under its heading ("These were
already there or can't be stored in IronIndex"):

| Row | Sample |
|---|---|
| Workout comments (date already had one) | 3 |
| Workout times (date already had one) | 1 |
| Workout groups (FitNotes) | 1 |
| Comments on deleted sets (FitNotes) | 15 |

Exercises that came in under a changed name (an exercise with the same name but a different type is created as
"Plank (2)") count under *Exercises created*; one line such as "Same-named exercises of another type were added as
'Name (2)'" appears only when it happened.

Show three states:

1. **Typical** (dark): the counts above, with the Not imported group.
2. **Nothing new** (light): everything was a duplicate. Title **Nothing to add**, body "Every set in this file is
   already in your log." with the skipped count, and OK.
3. **Long at 200% text** (dark): the list scrolls inside the dialog and OK stays visible.

## 6. Refusal dialog

Same look as today (title *Couldn't restore*, message, OK). Updated messages, no new layout:

- "This file isn't an IronIndex or FitNotes backup. Nothing was changed."
- "This FitNotes backup can't be read: it's missing `<column>`. Nothing was changed."
- "Couldn't add the workouts (`<reason>`). Nothing was added."

Show the first one once (light).

## Deliverables

1. Settings Data group with **Restore / Import**, dark and light.
2. A new **Restore / Import — states** board on the "IronIndex screens" page with: the choice dialog (3 frames), the
   Replace confirmation (IronIndex and FitNotes), the progress dialog, the summary dialog (3 states) and one refusal.
3. Final wording. The text in this brief is a draft; the board's wording wins, so change it where it reads better.
4. Any new token (for example an option-row style) added to the tokens page.
