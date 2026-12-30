# Contract: shared-core platform interfaces

Platform-specific code sits behind these interfaces, which are declared in
`shared/src/commonMain/kotlin/app/liftmatrix/core/platform/` (Constitution, Technology & Platform Constraints).
Android implements them in `androidApp/.../platform/`, and iOS will implement the same set later. The signatures are
indicative; the names and responsibilities are the contract.

| Interface | Responsibility | Android implementation |
|---|---|---|
| `Clock` | Current instant, local date and time zone | `kotlinx.datetime.Clock.System` |
| `NameResolver` | Display name for a seeded row (exercise, category, measurement). In v1 this is the stored English `name`; a later release may resolve the `builtin_key` instead, falling back to the stored name | v1: returns the stored name (no resources). Later: string resources `builtin_*_<key>` |
| `NumberFormatter` | Locale-aware parsing (accepts the locale's decimal separator) and display formatting | `java.text.NumberFormat` / `DecimalFormatSymbols` |
| `TimerHost` | Start, stop and update the rest-timer foreground presence; the alert (sound at a volume, vibration pattern) | `RestTimerService`, `MediaPlayer`, `Vibrator` |
| `WorkoutTimerNotifier` | Show or clear the ongoing workout chronometer notification | `NotificationManagerCompat` |
| `BackupScheduler` | Enqueue, replace and cancel automatic backup work | WorkManager unique work |
| `FileGateway` | Write a file to the private export folder (emptying it first), hand out a share URI, read a user-picked document and its shown name, save to a user-picked document | `FileProvider`, Storage Access Framework |
| `DatabaseFiles` | Path of the live database, WAL checkpoint, holding writes off during the backup copy, close/reopen, atomic file swap, opening a backup copy as is, creating a new database file from a schema on one connection (the FitNotes conversion attaches the source to it) | `Context.getDatabasePath`, SQLDelight driver |
| `GoogleAuthorizer` | Authorise the Drive scopes, report the account email, sign out | Identity Services `AuthorizationClient` |
| `DriveStore` | List, upload, download and delete files in `appDataFolder` | Ktor client against Drive REST v3 |
| `AppRestarter` | Restart the app after restore or a theme change | Relaunch the task |
| `PermissionGate` | Whether notifications are allowed, and opening system settings | `POST_NOTIFICATIONS`, settings intent |

## Rules

- `commonMain` must not import `android.*` or Android-only `androidx.*` libraries (enforced by the module setup:
  `commonMain` has no Android dependencies). Multiplatform AndroidX libraries are allowed; DataStore Preferences is the
  one in use (research R5).
- Every interface has a fake in `commonTest`, so domain tests never need a device.
- The timer state machines and backup and restore orchestration live in `commonMain` and call these interfaces. Only
  the effects are platform code.
