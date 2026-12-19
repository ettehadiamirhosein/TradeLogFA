# TradeLog FA — OpenCode project instructions

These rules apply to this repository. Keep this file SMALL: do not paste all reference documents into every prompt.

## Mission & current architecture
- Native Android app for Persian-speaking traders; Kotlin, Jetpack Compose, MVVM, Kotlin Flow, Room, manual DI.
- One `:app` Gradle module for the current MVP. Domain owns `TradeRepository`; Data implements it; Presentation uses Domain contracts only.
- Gregorian `LocalDate`/`YearMonth` are the only persisted/grouping date identities. Jalali is display-only (Android ICU).
- One final result per completed trade: TP(n) = +n, SL(n) = -n, BE = 0, MC = 0. TP/SL levels are positive Int; scores/aggregates are Long, using checked addition. Multiple trades per day.
- Offline-first. Do not add financial P&L, partial closes, broker APIs, cloud sync, or new tables unless expressly approved.

## Reference files — open ONLY when relevant
- Product rules and scope: `docs/PRODUCT_RULES.md`
- Layers, data flows and DB invariants: `docs/ARCHITECTURE.md`
- UI/UX and visual tokens: `docs/DESIGN_SYSTEM.md` (required for UI work)
- Test/approval and credit-efficient workflow: `docs/WORKFLOW.md`
- Last independently reported state and pending milestones: `docs/PROJECT_STATUS.md`
- Auth/PIN/biometric design constraints: `docs/SECURITY_ROADMAP.md` (required for security/auth work)

## Engineering constraints
1. Inspect actual source and Git diff before edits. Reference docs can be stale; implementation and executed tests take precedence for the current state. Report inconsistencies rather than guessing.
2. Keep each task narrowly scoped. Do not change architecture, dependencies, Gradle config, schema or existing user data without explicit approval.
3. Never delete, reset, overwrite, reassign, or migrate existing local trading data without explicit informed approval and a verified recovery plan.
4. Don't modify generated Room implementation files. Preserve the committed Room schema v1 unless an approved migration is planned.
5. For code changes run `gradlew.bat :app:testDebugUnitTest` and `gradlew.bat :app:assembleDebug`. Run `--stacktrace` ONLY when diagnosing errors. Report actual results; Android instrumentation is NOT considered passed without device execution.
6. No `git reset --hard`, forced push, implicit commit, secret leakage, unapproved downloads/dependency additions or silent security-setting changes.
7. Keep user-visible text Persian RTL, but code identifiers and stored enum codes stable. No nonfunctional buttons.
8. Before implementing new UI, read `docs/DESIGN_SYSTEM.md`. When security or login is involved, read `docs/SECURITY_ROADMAP.md`.
9. End each task with a COMPACT Persian report: modified files, exact test counts/build outcomes, Git status, schema change/no change, known remaining risks. Avoid repeating full project history.
10. Update `docs/PROJECT_STATUS.md` only after verifying results, and obtain approval before committing.

Do not treat documented future proposals as already implemented.
