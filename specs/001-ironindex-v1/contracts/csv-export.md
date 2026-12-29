# Contract: CSV export

The exact formats are in Detail §13.4. This contract states the rules the formatter tests check (FR-084, SC-009).

## Common rules

| Rule | Value |
|---|---|
| Encoding | UTF-8 with a BOM (`EF BB BF`) as the first three bytes, so Excel detects UTF-8 when the file is opened directly. The BOM is not part of the first header name |
| Separator / rows | `,`, or `;` on a comma-decimal phone (below) / LF, no trailing newline |
| Header | First row, unquoted |
| Text cells | Always quoted with `"`, internal quotes doubled, newlines replaced with a space, and an empty value written as `""`. This covers names and comments |
| Numbers | Rounded to 2 decimals, with the decimal mark below and no grouping separator, unquoted. Unused numeric fields are empty |
| Dates / times | `yyyy-MM-dd` / `H:MM:SS` (durations) or `HH:mm:ss` (measurement times) |
| Names | The displayed name: the stored English name of a built-in row in v1, or the user's own |
| File names | `LiftMatrix_Export[_ts].csv`, `LiftMatrix_BodyTracker_Export[_ts].csv`, with `_ts` when `export_include_timestamp` is on |

## Separator and decimal mark

They follow the phone's number format (its language and region), so a spreadsheet in the same language reads the file
as it opens (owner, 2026-12-28, T192):

| Phone writes decimals with | Separator | Numbers | For example |
|---|---|---|---|
| `,` (German, French, Spanish, …) | `;` | `62,5` | `2026-12-01;"Press, ""heavy""";"Chest";62,5;"kg";5;;"";` |
| Anything else (English, …) | `,` | `62.5` | `2026-12-01,"Press, ""heavy""","Chest",62.5,"kg",5,,"",` |

A spreadsheet set to the other kind of language may read the decimals as text. Dates, times and quoting are the same
either way.

## Workout data

`Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time[,Comment]`
- One row per set that was done, ordered by date, then id. Pending sets and all-zero rows are left out.
- Weight is in the exercise's display unit (`kg` or `lbs`).
- Distance is in its stored unit (`m`, `km`, `ft`, `mi`).
- The Comment column appears only when `export_include_comments` is on.

## Body tracker data

`Date,Time,Measurement,Value,Unit[,Comment]`
- Only enabled measurements are included.
- Rows are ordered by date, then measurement order, then time.

## Test cases

- A name containing `,`, `"` and a line break round-trips through a standard CSV parser into the right column, with
  either separator.
- A comma-decimal phone (for example `de-DE`) exports `62,5` with `;` between cells; any other exports `62.5` with `,`.
  The format follows the phone's number format, not the default locale of the process.
- Empty optional fields keep the column count constant on every row.
- The file starts with exactly one UTF-8 BOM, and a BOM-aware CSV parser reads the first header as `Date`.
