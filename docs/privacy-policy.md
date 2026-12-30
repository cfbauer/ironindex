# Lift Matrix privacy policy

Last updated: 24 December 2026

Lift Matrix is a workout log for Android, made by Chris Bauer. This page explains what the app keeps, where it goes
and how to remove it. In short: your data stays on your phone, and nobody else gets it unless you give it to them.

## What the app keeps

Lift Matrix keeps what you enter: your exercises and categories, the sets you log (weight, reps, distance and time),
comments, workout times, routines, personal records and your settings. It keeps them in the app's private storage on
your phone, where other apps can't read them.

## What the app doesn't do

- **No account.** You never sign up or sign in.
- **No internet.** The app doesn't ask Android for internet access, so it can't send anything anywhere.
- **No tracking.** There are no ads, no analytics and no crash reporting. Nobody, including the developer, can see
  what you log.

## Permissions

The app asks Android only for what its timers need:

- **Notifications:** to show the rest timer and the workout timer outside the app. Android 13 and later ask you
  first, and the app works without them.
- **Vibration, foreground service and keeping the phone awake:** so the rest timer keeps counting with the screen off
  and can sound or vibrate when it ends.

None of these lets the app read anything else on your phone.

## Files you save or share

When you ask, the app makes a file and hands it to you:

- **Backup** saves all your data to a file.
- **Spreadsheet export** saves your workouts as a CSV file.
- **Share** sends a workout as text.

You choose where each one goes, using Android's file picker or share sheet: a folder on your phone, a cloud drive,
an email and so on. Once it's there, that app or service's own privacy policy applies. A file waiting to be shared
is kept in the app's private storage until the next one replaces it.

**Restore / import** reads only the file you pick, a Lift Matrix or FitNotes backup.

## Android backup and moving to a new phone

Android can include Lift Matrix's data (your log and your settings) in your phone's backup to your Google account,
and can copy it to a new phone when you set one up. This is how your history follows you to a new phone. It's run
by Android and Google, not by Lift Matrix, and the developer never sees it.

- When your phone has a screen lock (a PIN, pattern or password), the backup is end-to-end encrypted with it, so
  Google can't read it either.
- You can turn backup off in your phone's settings, often under *System › Backup* or *Google › Backup*. The names
  vary by phone, and the switch usually covers every app, not only Lift Matrix.
- Files waiting to be shared and a running workout timer are never included.

Google's privacy policy covers the backup itself.

## Removing your data

- **Settings › Delete workout history** removes the workouts you've logged: all of them, a range of dates or
  chosen exercises.
- **Uninstalling the app**, or clearing its storage in your phone's settings, removes everything the app keeps on
  your phone.
- Copies you made yourself (backups and exports you saved or shared) stay where you put them until you delete
  them. Your Google account's settings let you see and delete your phone's backups.

## Checking for yourself

Lift Matrix is free software under the GNU General Public License, version 3. Its source code is public at
<https://github.com/cfbauer/liftmatrix>, so anyone can check what it does.

## Changes

If a later version changes any of this, for example by adding optional backup to Google Drive, this page is updated
before that version is released, with a new date at the top.

## Questions

Ask about privacy on the project's issues page: <https://github.com/cfbauer/liftmatrix/issues>.
