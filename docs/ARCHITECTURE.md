# TradeLog FA — Architecture reference

> Snapshot from user-provided OpenCode reports; verify paths and signatures against source before changing code.

## Technology
Android Native, Kotlin, Jetpack Compose, MVVM + StateFlow, Room 2.7.1, KSP, one `:app` module, Gradle wrapper 8.11.1, AGP 8.10.1, JDK 17, compile SDK API 36. minSdk 26; targetSdk 36 was reported on device-test checkpoint.

## Package boundaries
```text
com.tradelogfa
├── app/           TradeLogApplication, AppContainer (manual DI)
├── presentation/
│   ├── calendar/   CalendarScreen, CalendarViewModel, CalendarUiState, layout, Jalali display
│   └── journal/    JournalScreen, JournalViewModel, JournalUiState
├── domain/
│   ├── model/      SavedTrade, CompletedTrade, TradeFinalResult, GregorianJournalDate
│   ├── scoring/    TradeScoreCalculator
│   └── repository/ TradeRepository (interface)
└── data/
    ├── local/      Room Entity, DAO, DB, mappings
    └── repository/ RoomTradeRepository
```
- Dependencies: `Presentation -> Domain`; `Data -> Domain`; `AppContainer -> Data + Domain`.
- No direct UI access to Room/DAO. ViewModels use injected Domain repository contracts.
- `TradeLogApplication` supplies lazy `AppContainer`; application context creates one private Room DB in current MVP.
- `CalendarViewModel` observes a `YearMonth` with `flatMapLatest`; navigation and Journal CRUD maintain one source of truth through Room Flow.

## Room v1 (committed schema)
Table `completed_trades`:
- `id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT`
- `journal_date_epoch_day INTEGER NOT NULL`
- `result_type TEXT NOT NULL` (`TP`, `SL`, `BE`, `MC`)
- `result_level INTEGER NULL`
- Nonunique index `index_completed_trades_journal_date` on `journal_date_epoch_day`.
- No stored score, Jalali date, daily/monthly summary, owner UID, or separate accounts table.
- Existing DB filename `trade_log.db` (reported in security review). SQLite constraints do not independently enforce all domain invariants.
- Expected committed v1 schema SHA-256: `dd7b5701b3f6bc30433634c66ec4b84a9f863df3ffd0a3a754a867501dbbea0f`.

## Time and query rules
- `LocalDate.toEpochDay()` captures the chosen **Gregorian journal day**, timezone independent.
- Monthly query uses `[firstDayEpoch, nextMonthFirstDayEpoch)` with `ORDER BY journal_date_epoch_day ASC, id ASC`.
- Android ICU Persian calendar is used ONLY for display. Use fixed UTC calendar handling, fail if the calendar type is not `persian`.

## Error behavior
- Update/Delete: exactly one affected row is success; otherwise throw `IllegalStateException` (documented in Domain Repository).
- UI must preserve form input and show failure if write fails; no success before persistence completes.
- No destructive Room migration; v1 schema is committed as baseline.

## Avoid premature complexity
- Do not add extra Gradle modules, Hilt, pass-through use cases, computed summary tables, or server components absent an approved requirement.
- Authentication account-scoping is a future redesign: never switch the current singleton DB between accounts without data-isolation work.
