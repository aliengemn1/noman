# Symphony maintenance — keyword index repair, report schedule, backup fix (5 Dec 2026)

SirsiDynix Symphony 4.1 on Windows, Oracle 11.2.0.4 (SID `unic`, schema `SIRSI`).

## 1. What was broken

| Symptom | Cause |
|---|---|
| WorkFlows keyword search returned *"No keywords found"* and *"Search time limit exceeded"* (e.g. Title keyword `math`) | The nightly **Add, Delete, Update Databases** (`adutext`) report failed every night from 21 to 29 Nov 2026 (log: `**too many users`). The BRS keyword index (`Searchdb\KUNI`) had also grown to **4.2 GB** (`txt1.db` = 2.3 GB), past SirsiDynix's 1.6 GB limit for the last TXT file, because *Reorganize Text Dictionary (TEXT)* was never scheduled. |
| Small inconsistencies in the browse (heading) index | 44 index-3 headings with wrong counts, 2 orphan display terms, 2 visible catalog records never indexed (`HEADING_OFFSET = 0`). |
| Nightly backup produced no ZIP since 28 Nov | `symphony_backup.ps1` was extended to copy `Searchdb`; `Compress-Archive` (PowerShell 5.1) cannot zip any file > 2 GB → *"Stream was too long"*. |

## 2. What was done

1. **Rebuild Text Database** (10:49–11:00) — keyword index rebuilt from all 254,162 catalog records. Index size went from 4.2 GB to 0.27 GB. Keyword search works again.
2. **Rebuild Heading Databases** (11:01–11:30) — browse index rebuilt.

   | Table | Before | After |
   |---|---|---|
   | HEADINGVED | 2,393,846 | 2,393,860 |
   | HEADING1 / 2 / 3 / 4 | 190,285 / 396,865 / 190,388 / 41,012 | 190,289 / 396,869 / 190,392 / 41,012 |
   | HEADDSP1 / 2 / 3 / 4 | 190,040 / 396,599 / 190,244 / 41,012 | 95,144 / 198,434 / 95,195 / 20,506 (one display row now shared by the library-0/library-1 heading pair) |
   | Catalog records not indexed | 10 | 9 (shadowed records) |

   `HEADLINK*` / `HEADNORM*` are empty by design (heading normalization is not configured).
3. **Report schedule** — maintenance reports added to `D:\SirsiDynix\Unicorn\Rptsched\schedlist` (see `report-schedule/`).
4. **Backup script fix** — see `backup/`.

## 3. `report-schedule/`

`schedlist` format (19 `|`-separated fields): `id|report|label|frequency|next run YYYYMMDDHHMM|last run|owner||pid||||0|3||0|Library notice|ENGLISH|`.
Each entry also needs `<id>.set` (options) and `<id>.selans` (summary shown in WorkFlows) in the same folder.

**Frequency codes** (decoded from `reportrun.exe`):

| Code | Meaning |
|---|---|
| `o` | once |
| `d1` | every day |
| `pN` | every N days |
| `wN[,N…]` | weekly on day N — **1 = Sunday … 7 = Saturday** (`w6` = Friday) |
| `mN[,N…]` | monthly on day N of the month |

| ID | Report | Frequency | Time |
|---|---|---|---|
| aaav | Add, Delete, Update Databases | daily | 23:00 |
| aaay | Add, Delete, Update User | daily | 23:30 |
| aaaz | Update User Delinquency Status | daily | 00:30 |
| aaba | Consolidate Daily Logs | daily | 00:45 |
| aabb | Statistics Log | daily | 01:15 |
| aabc | Synchronize Policies | daily | 01:30 |
| aabd | Reorganize Text Dictionary — INDEX | Friday | 02:30 |
| aabe | Reorganize User Text Dictionary | Friday | 03:00 |
| aabf | Prepare GUI Offline Data (`prepstand`) | Friday | 03:30 |
| aabg | Analyze Oracle Tables | Friday | 04:00 |
| aabh | Reorganize Text Dictionary — TEXT | 1st of month | 05:00 |

Not scheduled yet (they delete data — set retention first): Purge Finished Reports, Purge Inactive Holds, Remove Paid Bills, Remove Patron Favorites, Reset Checkout Tracking, Purge Charge History.

`gen_schedule.py` regenerates the `.set` / `.selans` files and the schedlist lines (CRLF). To deploy by hand: make sure no report is running (`Unicorn\Locks\reportrun.pid` empty), back up `schedlist` and `schedid`, copy `files\*` into `Rptsched`, append `schedlist-new-lines.txt` to `schedlist`, and set `schedid` to the next free ID.

## 4. `backup/symphony_backup.ps1`

Runs at 00:05 as scheduled task `SymphonyDailyBackup`. Changes from the previous version:

- ZIP is built with `System.IO.Compression.ZipFile` (streams, ZIP64) instead of `Compress-Archive` — no 2 GB-per-file limit.
- Waits (up to 6 h) for any running Symphony report, e.g. the nightly `adutext`, before copying.
- Halts Symphony services (`auto_haltrun halt`) while copying `Unicorn\*` folders so the BRS index is not captured mid-update, and always restarts them (`auto_haltrun run`) in a `finally` block.

Install: back up `D:\Backups\Symphony\symphony_backup.ps1`, then replace it with this file.

## 5. `diagnostics/`

`Q.java` — minimal JDBC runner (needs `ojdbc6.jar` for Oracle 11g):
`java -cp "ojdbc6.jar;." Q jdbc:oracle:thin:@<host>:1521:unic <user> <password> @counts.sql`
SQL files: heading/index consistency checks (`check1-4.sql`), table counts (`counts.sql`), rebuild progress (`prog.sql`). All read-only.

## 6. Weekly checks still to do by hand

- `brssize kuni` — last INV/TXT file must stay below 1,600,000,000 bytes.
- Free disk space on all drives.
- Finished reports: look for status ERROR or the word ABNORMALLY.
