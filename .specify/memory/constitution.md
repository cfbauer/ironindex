# Lift Matrix Constitution

## Core Principles

### I. Offline-First, Local Data

Lift Matrix is a single-user app with no account and no server of its own. All user data MUST live on the device. The only way data leaves the device is a backup or export that the user enabled or started, such as Google Drive backup, local backup, or CSV export. OS-provided backup and device transfer that the user controls through system settings count as user-enabled backups.

The app MUST NOT include advertising or billing SDKs, and every feature MUST be available to every user (no paid tier). Analytics and crash reporting are not prohibited. If either is added, it MUST be disclosed in the privacy policy and this constitution MUST be amended in the same change.

Rationale: users own their training history, and the app must keep working with no connection.

### II. Data Integrity

The local SQLite database is the single source of truth. Every multi-row or destructive operation (delete, move, reorder, copy, restore) MUST run in one transaction. Deleting an owner MUST delete its dependent rows, so no orphaned rows remain. Schema changes MUST be versioned migrations tracked by an integer schema version
(`PRAGMA user_version`), applied in order, with no skipped versions.

Rationale: a training log is long-lived data, and silent corruption is unrecoverable for the user.

### III. Backup Compatibility

The `.liftmatrix` backup file MUST stay a platform-neutral SQLite file, so a file made on Android restores on iOS and the reverse. Restore MUST refuse files with a newer schema version than the app, MUST migrate older files in a temporary copy before replacing the live database, and MUST leave the live database untouched if
validation or migration fails.

Rationale: backups are the only recovery path, and the platform plan (Android first, iOS later) depends on
one portable format.

### IV. Spec-Driven Development

`docs/liftmatrix-spec.md` is the source of truth for behaviour. A change that alters behaviour MUST update the spec in the same change. Open questions MUST be recorded in the spec's Clarifications section, not left only in code or chat.

Rationale: the spec is detailed enough to rebuild the app from, and drift between spec and code removes that value.

## Technology & Platform Constraints

- v1 ships on Android only; iOS follows later. Platform-specific code (foreground service, background
  scheduling, file provider, Google sign-in) MUST sit behind interfaces, while the database, backup format and
  business rules stay platform-neutral.
- Storage is local SQLite. Settings live in a separate preference store (backup carries a `settings` snapshot).
- The language and UI toolkit are chosen in the implementation plan, not in this constitution.
- v1 is English only. All user-facing interface text MUST live in string resources, except seeded names, which are data, not interface text. Dates and numbers MUST use locale formatting.

## Testing & Quality Gates

- Business logic MUST be developed test-first: personal-record detection, estimated 1RM, plate calculator, unit conversions, migrations, and backup restore. UI is tested more lightly.
- Every schema change MUST ship with a migration test that upgrades a database from the previous version.
- Lint MUST pass before a change is merged.
- Performance mandatory targets measured on the reference phone (a mid-range Android phone about 4 years old) with the
reference history (10 years, about 100,000 sets):
  - cold start to today's log under 2 s (SC-002)
  - day switch, exercise open and set save under 300 ms (SC-003a)
  - backup and restore under 15 s (SC-003b)
  - graphs, breakdown and rep-max grid under 1.5 s (SC-003, in the release that ships analysis)
- Accessibility baseline requirements FR-095 through FR-099 and SC-010:
  - TalkBack end-to-end completion
  - 200% text
  - 48 dp targets
  - 4.5:1 contrast
  - colour never the only signal


Rationale: the specification now defines measurable performance and
accessibility targets. They are promoted from deferred guidance to
release gates under this minor constitution amendment.

## Governance

This constitution supersedes other practices for this project. Chris Bauer is the sole owner and the only person who may amend it. An amendment MUST state its rationale, bump the version, and update the Last Amended date. Versioning is semantic: MAJOR for removing or redefining a principle, MINOR for adding a principle or
materially expanding guidance, PATCH for wording and clarifications. A change that affects behaviour MUST include its spec update (Principle IV). Plans and reviews MUST check compliance with this constitution, and
any deviation MUST be recorded with a justification.

**Version**: 1.1.3 | **Ratified**: 2026-11-23 | **Last Amended**: 2026-12-24
