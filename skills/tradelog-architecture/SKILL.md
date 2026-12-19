---
name: TradeLog FA Architecture
description: Maintain TradeLog FA Kotlin Android MVVM architecture, manual DI, Domain repository contracts and focused safe refactoring. Use for architecture, ViewModels, new features and dependency wiring.
---
# Architecture — TradeLog FA

1. Inspect `git status --short`, current task's source files, and relevant interfaces only; avoid repository-wide scans unless a blocker requires them. Source code and actual tests override stale docs.
2. Native Kotlin + Compose, MVVM with StateFlow, one Gradle `:app` module. Domain models/scoring and Domain-owned `TradeRepository`; Room implementations in Data; UI depends on Domain-facing contracts. Application `AppContainer` handles manual DI. No unsolicited Hilt, extra modules or pass-through use cases.
3. Gregorian `LocalDate` and `YearMonth` own journal identity. Jalali (Android ICU) is for presentation only. TP(n)=+n, SL(n)=-n, BE/MC=0; levels are positive `Int`, scores and aggregates `Long` with checked addition. Calculated totals are not persisted.
4. Reuse the actual interfaces and naming; no invented methods. Keep Composables free from database access and scoring decisions; no unrelated changes to navigation or persistent data.
5. Clarify new authentication/data-ownership design before touching account-bound DB instances. Legacy records must never be silently assigned, migrated or destroyed.
6. For UI tasks, also load `tradelog-compose-ui`; for persistence, `tradelog-room-safety`; for credentials or local lock, `tradelog-auth-security`; for final verification, `tradelog-quality-gate`.
7. Implement one coherent requested task, then test, report a compact real summary and STOP. Do not auto-commit.
