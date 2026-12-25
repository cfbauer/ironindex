# Contract: Google Drive automatic backup (Update D)

The behaviour is in Detail §13.3. This feature ships after the first release, but it is designed now so the backup file
and preferences in release 1 already fit it.

## Authorisation

- **Scopes**: only `https://www.googleapis.com/auth/drive.file` and `https://www.googleapis.com/auth/drive.appdata`,
  plus the account email.
- **Enabling**: only a successful authorisation sets `automatic_backup_enabled`.
- **Disabling**: cancels the scheduled work, clears the flag and signs out. Uploaded files are kept.

## Storage

| Property | Value |
|---|---|
| Space | Drive `appDataFolder`. It is not visible in the user's Drive file list and is readable only by Lift Matrix |
| File | A [`.liftmatrix` backup file](backup-file.md) named `LiftMatrix_Automatic_Backup_<ts>.liftmatrix` |
| Retention | Before each upload, delete all but the newest 4, then upload, so 5 remain. If trimming fails, nothing is uploaded |
| Operations | `files.list` (spaces=appDataFolder, orderBy=createdTime desc), multipart `files.create`, `files.get?alt=media`, `files.delete` |

## Scheduling

| Rule | Value |
|---|---|
| Trigger | Any database write, at most one enqueue per hour (`automatic_backup_last_enqueue_timestamp`) |
| Work | Unique work that replaces any pending job; network required; 2 h initial delay |
| Retry | Exponential backoff from 10 min, up to 5 attempts; survives reboots |
| Manual *Backup Now* | Refused within 10 minutes of the last success |

## Failure reporting

`automatic_backup_error_type_id` and `automatic_backup_error_message` hold the last failure. They drive the Home
banner and, when `auto_backup_notifications` is on, a notification. Error types: offline, no Google services,
authorisation needed, Drive error, trim failed.
