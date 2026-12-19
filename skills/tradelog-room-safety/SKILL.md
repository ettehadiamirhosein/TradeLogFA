---
name: TradeLog FA Room Data Safety
description: Safely modify or test Room database, DAO, repository Flow, date ranges, CRUD, persistence, backup and migrations while preserving existing trading journals.
---
# Room and data safety

- Confirm Git state, DAO/Entity/Repository signatures, Room version and actual schema file before editing. Never edit Room-generated implementations.
- Existing `completed_trades` v1 stores `id` (autoincrement), Gregorian epoch day, stable final-result code (`TP`,`SL`,`BE`,`MC`) and nullable level, indexed on day. Multiple trades/day, no stored daily/monthly totals.
- For Gregorian months query `epochDay >= firstDay && epochDay < firstDayOfNextMonth`; deterministic `ORDER BY journal_date_epoch_day ASC, id ASC`. Observe with Flow; no time-zone shifts.
- Existing Row-count contract for update/delete: one affected row means success; missing/unexpected rows produce explicit `IllegalStateException`. No silent overwrite or success claims.
- Room schema v1 baseline SHA-256 (as last user-reported): `dd7b5701b3f6bc30433634c66ec4b84a9f863df3ffd0a3a754a867501dbbea0f`. Verify actual file/hash before relying on this; if unchanged, report it; if changed, stop unless approved migration planned.
- Never destructively migrate, clear app data, auto-link legacy records to an auth account, change backup rules, or overwrite files without explicit approval and tested recovery.
- Instrumentation tests are unverified until run on Android; JVM fake-repository tests are not proof of Room disk persistence. Keep proven and unproven checks separate.
- If adding per-account DB instances, define account-scoped lifecycle, session isolation and safe legacy-data migration in an approved design before implementation.
