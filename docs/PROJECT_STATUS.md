# TradeLog FA — Verified project status / handoff

## Verified working tree — Account lock removed from account section and logout redirect fixed
- Removed the account-mode app-lock settings entry, lock gating, background lock, and session lock policy from the account section; the local journal lock remains unchanged.
- Logout now clears the local Supabase session first instead of waiting on server revocation/network, and the logout trigger is guarded against duplicate or skipped sign-out attempts. The account journal redirects to the login/registration screen immediately.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 282 tests in 41 suites (0 failures, errors, or skips). `:app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Calendar outcome totals and weekly boxes
- Calendar TP/SL totals now sum the actual TP/SL levels (a single TP2 counts as 2 TPs; SL3 as 3 SLs) for days, weeks, and the month summary. Each week row includes a bordered TP/SL summary box beside the week instead of a line below it.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 284 tests in 41 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Account lock removed from logout
- Removed the permanent account safety latch and the close-failure gate from logout. Store/consumer closing is now best-effort with retry, logout always proceeds to the auth sign-out, and the failed-account screen offers a sign-out action instead of a dead end.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 284 tests in 41 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Weekend market closure
- Saturday and Sunday are treated as market-closed days. Journal creation and editing are blocked in the ViewModel and UI, with a visible Persian notice in the journal and calendar day summary; existing weekend trades remain readable and deletable.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 284 tests in 41 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Calendar TP/SL counts
- The calendar shows TP and SL trade counts for each week row and in the month summary. BE and MC are excluded from these counts; existing daily scores, Jalali labels, and Gregorian identity are unchanged.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 282 tests in 40 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Best strategy removed
- The best-strategy dashboard section, domain calculator, strings, and focused tests were removed; dashboard behavior is restored. The logout recovery fix remains.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 281 tests in 40 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Verified working tree — Logout recovery fix
- Failed store/consumer close during logout no longer leaves the account safety latch permanently unsafe. A successful retry clears the latch, failed consumers remain registered for retry, and the Supabase account store now closes online/local/client resources independently and idempotently.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 287 tests in 41 suites (0 failures, errors, or skips). `:app:assembleDebug` succeeded. No device/visual review.
- **Git:** Changes remain uncommitted; Room schema files are unchanged.

## Integrated build — 2026-12-16
- Configured Debug opens the Supabase account flow. Trades and photos remain online; psychology entries use the signed-in account's Room vault on this device. QA remains local-only. Debug retains secure windows; QA protects credential screens separately.
- Room schema v3 adds the psychology table through the 2→3 migration. The existing v1 and v2 snapshots are unchanged.
- Debug and QA APKs and the Debug instrumentation APK built successfully. All 278 Debug JVM tests passed; the instrumentation tests were not run on a device.

## Verified working tree — M93
- The Psychology journal has a direct Gregorian date picker with Jalali display of the selected date. The day panel and history open the editor on the same selected date, including days without trades. Selecting a date cannot replace an open draft; discarding changed text requires confirmation. The date is restorable, and draft text stays in memory.
- `FLAG_SECURE` follows the visible PIN, lock settings, or account authentication route. The unlocked journal screens and dialogs allow normal screenshots. On Android 13+, the app keeps its Recents preview hidden separately. Android window behavior, visual layout, and any device-level capture restrictions were not checked on a device.
- **Data and QA:** Room schema snapshots v1–v3 match their pre-M93 hashes. An in-memory SQLite fixture verified independent notes on two dates (one without trades), preservation of the trade row, and separation of local and account data. APK inspection confirmed `com.tradelogfa.qa` remains local-only with no internet permission, Firebase project resources, or Firebase startup components; Debug remains `com.tradelogfa`.
- **Verification (`--offline`):** `:app:testDebugUnitTest` and `:app:testQaUnitTest` each passed 208 tests in 33 suites (0 failures, errors, or skips). `:app:assembleDebug`, `:app:assembleQa`, and `:app:compileDebugAndroidTestKotlin` succeeded. The Android window and Room tests were compiled only. QA APK: `app/build/outputs/apk/qa/app-qa.apk`.
- **Git:** `main` at `16dfa30`; M93 and the earlier working-tree changes are uncommitted. Nothing was staged, pushed, or installed.

## Verified working tree — M92
- The Persian RTL Psychology tab uses the shared KIANEX header and “MASTER YOUR TRADING DNA”. It has 30 original offline tips with source attributions. The tip is stable for each Gregorian date; the archive supports past month/year selection and category filters.
- The private journal supports one editable entry per day: pre/post-trade mood, 1–5 discipline, emotion tags, structured reflections, and free notes. Entries are listed in date order and deletion and discarding changes require confirmation. Drafts can resume after the existing local lock within the same journal; they stay in memory and do not survive process death.
- **Data:** Room `2 → 3` adds only `psychology_entries` to each existing local or account database. `app/schemas/com.tradelogfa.data.local.TradeLogDatabase/3.json` was generated; v1/v2 match their previous SHA-256 hashes. Host SQLite fixtures verified preserved trade rows, index and sequence, and isolated daily CRUD. No real journal data was opened during verification.
- **Verification (`--offline`):** `:app:testDebugUnitTest` and `:app:testQaUnitTest` each passed 203 tests in 33 suites (0 failures, errors, or skips). `:app:assembleDebug`, `:app:assembleQa`, and `:app:compileDebugAndroidTestKotlin` succeeded. APK inspection confirmed both application IDs, all 30 tips and the exact tagline; QA remains local-only without account mode, internet permission, or Firebase project resources and startup components. Android migration/CRUD tests and visual review were not run on a device.
- **Git:** `main` at `16dfa30`; M92, M91 QA, and shared header changes remain uncommitted. Nothing was staged, pushed, or installed.

## Verified working tree — Shared KIANEX header
- The dashboard, calendar, and journal share a fixed header above scrolling content. It uses the existing gold KIANEX artwork and “MASTER YOUR TRADING DNA”, with RTL placement, system insets, and wrapping for the tagline. It replaces the dashboard-only brand card; screen titles, Back, and bottom navigation are preserved.
- **Scope:** `KianexBrandHeader.kt`, its placement in `JournalFrame.kt`, and removal of the old brand card from `DashboardScreen.kt`. No feature or data changes; Room v1/v2 hashes are unchanged.
- **Verification (`--offline`):** Debug and QA JVM tests each passed 187 tests in 30 suites (0 failures, errors, or skips). `:app:assembleDebug`, `:app:assembleQa`, and `:app:compileDebugAndroidTestKotlin` succeeded. The QA APK contains the original logo resource and exact tagline. No installation, Android test execution, or visual device review.

## Verified local checkpoint and QA build — M91
- Reviewed and committed 35 selected M88–M90 files on `main` as `16dfa30485efd22230f85f03ad094bead17536d2`. The checkpoint excludes local Firebase configuration, secrets, Gradle scripts, and build outputs. The M91 QA changes remain uncommitted.
- The signed **KIANEX QA** APK is `app/build/outputs/apk/qa/app-qa.apk`. Its application ID `com.tradelogfa.qa` gives Room, preferences, the PIN verifier, and journal images their own Android app sandbox. The regular app still uses `com.tradelogfa`. Room v1 and v2 match their pre-M91 SHA-256 hashes.
- QA is local-only. Its APK has no Firebase project resources, startup provider, auth callbacks, or internet permission, and account mode is disabled. Debug retains its Firebase configuration. QA also built from a clean source copy with no Firebase configuration file.
- **Verification (`--offline`):** `:app:testDebugUnitTest` and `:app:testQaUnitTest` each passed 187 tests in 30 suites (0 failures, errors, or skips). `:app:assembleDebug`, `:app:assembleQa`, and `:app:compileDebugAndroidTestKotlin` succeeded. No APK install, Android test execution, or user-data changes.

## Verified working tree — M90
- The existing app displays **KIANEX** in Android and on the account and local-lock screens. The dashboard uses the supplied symbol and wordmark with “TRADING INTELLIGENCE” and “MASTER YOUR TRADING DNA”. The shared theme uses black, deep navy, and gold, with a light variant and unchanged semantic score colors.
- The adaptive launcher icon and native launch screen use the gold symbol only. The symbol and wordmark were checked pixel-for-pixel against the supplied image. The Debug APK reports `KIANEX` with the existing application ID `com.tradelogfa` and includes launch-screen resources for API 26–30 and API 31+.
- **Scope:** Manifest, `MainActivity.kt`, dashboard and account headers, shared theme, and UI resources. Room v1/v2 schemas still match their pre-M90 SHA-256 hashes. Persistence, PIN, Firebase, scoring, journal, and analytics logic are unchanged.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 187 tests across 30 suites (0 failures, errors, or skips); `:app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` succeeded. No APK installation, Android test execution, or visual review on a device.
- **Git:** `main` at `849d5e3`; changes remain uncommitted and nothing is staged.

## Verified working tree — M89
- The existing Persian RTL app has a refined dashboard with cumulative برآیند, summary cards and collapsible M88 filters. The calendar has signed day scores and an updated Gregorian month/year picker. The journal has tappable trade rows, an edit/delete menu, clearer form sections and uncropped image previews. Bottom navigation and both system color modes remain available.
- **Scope:** `presentation/{dashboard,calendar,journal,theme,components}/`, `app/routing/JournalFrame.kt`, UI resources, and `PerformanceScoreScaleTest.kt`. Both Room schema files match the checkpoint byte for byte; persistence, PIN, Firebase, scoring, date logic, and M88 filter logic are unchanged.
- **Checkpoint:** Verified 162 pre-existing source files, including uncommitted M88 work, at `%LOCALAPPDATA%\TradeLogFA\SourceBackups\pre-M89-20261202-234814-b8894a5c`. This is a source backup.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 187 tests in 30 suites (4 new, 0 failures/errors/skips). `:app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` succeeded. No APK installation, Android test execution, or visual review on the Galaxy A51.
- **Git:** `main` at `849d5e3`; M88 and M89 remain uncommitted and nothing is staged.

## Verified working tree — M88
- The Persian RTL Compose dashboard has symbol search, session, direction, timeframe, and all eight M86 setup filters. They default to All, combine with AND, and reset without changing the analytics period. Symbol and timeframe choices come from the current journal. Old trades are included unless they lack a field selected by a filter; an unspecified session is not Other.
- The four M87 sections still use one set of actual trades within the selected period, now filtered by metadata first. Recent journal shortcuts also honor metadata filters and still span periods. TP/SL counts, win-rate denominator, and checked Long scoring are unchanged.
- **Scope:** `domain/scoring/DashboardFilters.kt`, `presentation/dashboard/`, dashboard callbacks in `app/routing/TradeLogRoot.kt`, Dashboard resources, and focused JVM tests. Room v1 and v2 schema hashes are unchanged. No new migration, dependencies, or changes to PIN, Journal CRUD, or Firebase.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 183 tests across 29 suites (6 new tests; 0 failures/errors/skips); `:app:assembleDebug` succeeded. No APK install, Android test execution, or device review. Verify picker/keyboard behavior, narrow RTL and large fonts, and TalkBack on device.
- **Git:** M88 is uncommitted on `main` at `849d5e3`; pre-existing untracked files were left in place. Nothing was staged, reset, committed, or pushed.

## Verified working tree — M87
- The Persian RTL dashboard uses the existing journal-scoped Room feed. The cumulative chart, TP/SL count ratio, M86 setup performance, and summary all use the same selected period. Daily points follow saved IDs; weekly uses Saturday–Friday and monthly uses Gregorian days; the three-month view shows the current Gregorian month and two previous months, grouped by month.
- TP and SL levels affect برآیند but each trade counts once. Setups may overlap without changing global totals. Win rate is based only on TP and SL counts and displays `—` when neither exists. Calendar text changed without changing either date representation or Gregorian identity.
- **Scope:** `domain/scoring/DashboardAnalytics.kt`, `presentation/dashboard/`, the dashboard callback in `app/routing/TradeLogRoot.kt`, calendar formatting, strings, and focused JVM tests. Room v1 and v2 schema hashes match the pre-M87 checkpoint. No changes to dependencies, persistence, scoring rules, account isolation, PIN, or the M86 form labels.
- **Checkpoint:** Verified 83 pre-existing source/doc/schema files and saved the tracked source patch at `%LOCALAPPDATA%\Temp\opencode\TradeLogFA-pre-M87-20261202-103215-8e313de1`. This is a source checkpoint, not a journal data backup.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 177 tests across 28 suites (0 failures/errors/skips); `:app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` succeeded. No install, Android test execution, or visual review was performed; chart readability on narrow screens, with large text, and with TalkBack still needs device checks.
- **Git:** `main` at `40baf49`; prior changes and M87 remain uncommitted. Nothing was staged, reset, committed, or pushed. No real journal data was opened or changed during verification.

## Verified working tree — M86
- Persian RTL Advanced Trade Entry supports create, read, edit, and confirmed delete in the real journal. New drafts default to `US30` and five minutes. Symbol search also allows custom values. One final outcome, independent multi-select setups, six notes, and save/discard protection are in `presentation/journal/`. No change to the scorer or Gregorian/Jalali date identity.
- Photo Picker links a draft only to its own journal and editor session. Saving copies up to five images (20 MiB each) into an app-private, per-database directory. An ordinary PIN pause keeps only the draft in memory, not unlocked journal consumers. No cloud upload, Firebase changes, new storage permissions, or backup-rule changes.
- `data/local/TradeLogMigrations.kt` adds 12 nullable columns with no new tables; both legacy and account DB builders use the same `1 → 2` migration. Generated `app/schemas/com.tradelogfa.data.local.TradeLogDatabase/2.json` matches the added columns, and preserves the v1 columns, primary key and date index. `1.json` remains byte-identical to HEAD.
- Before schema edits, verified a 66-file selective source checkpoint plus the tracked diff at `%LOCALAPPDATA%\Temp\opencode\TradeLogFA-pre-M86-20261202-084002-0f361464`. The checkpoint does not contain or back up journal databases. Do not downgrade the app onto a migrated database.
- **Verification (`--offline`):** `:app:testDebugUnitTest` passed 164 tests across 26 suites (0 failures/errors/skips); `:app:assembleDebug` succeeded; `:app:compileDebugAndroidTestKotlin` succeeded. The Debug APK was not installed. Four new Android migration/CRUD/attachment tests were compiled, not run.
- **Remaining checks:** Run the Android tests on a device approved for test fixtures, then verify Photo Picker + PIN resume, narrow RTL with large text, and local draft rotation. Drafts are not saved across process death. Interrupted writes may leave unreferenced private files rather than risking a saved attachment.
- **Git:** `main` at `40baf49`; pre-existing work retained alongside M86, with no stage, commit, reset, or push. No real journal data was opened or deleted during verification.

## Verified working tree — M84, then M85
- **M84:** The existing local journal is the default with no Firebase sign-in requirement. An existing PIN still gates journal access. Debug account mode is separate and requires fresh opt-in and confirmation; the local journal remains available if Firebase is unconfigured. No data ownership, Firebase implementation, or PIN storage changes in this task.
- **M85:** Native Persian RTL Material3 UI with dark fintech styling and system light-mode support. Dashboard derives totals, outcome counts, and recent journal days from observed trades. Added bottom navigation, a Gregorian month/year preview and current-month shortcut, and a journal level stepper with stale-submit protection. Jalali remains display-only.
- **Changed areas:** `app/routing/`, `app/AppContainer.kt`, `domain/scoring/DashboardStats.kt`, `presentation/{dashboard,calendar,journal,theme}/`, Android resources, and focused JVM tests under `app/src/test/`.
- **JVM:** M84 focused run: 15 passed. Final `:app:testDebugUnitTest --offline`: 152 passed across 24 suites, 0 failures/errors/skips. `:app:assembleDebug --offline` succeeded; `app/build/outputs/apk/debug/app-debug.apk` was not installed.
- **Data:** Room schema v1 is unchanged from HEAD (SHA-256 `dd7b5701b3f6bc30433634c66ec4b84a9f863df3ffd0a3a754a867501dbbea0f`). No migration, data reassignments, or cloud sync.
- **Git:** `main` at `40baf49`; working tree contains pre-existing and milestone changes. No staged files, commit, or push in this task.
- **Unverified:** Android instrumentation and visual/device review were not run. On an approved device, check narrow screens, large fonts/RTL, PIN resume, and Room/Jalali integration.

## Earlier user-reported MVP checkpoint (2026-11-18)
- Git HEAD reported: `ffe9c29b5de3ef67fdc151ebb42277d90e00324e`, branch `main`, clean worktree at latest read-only review.
- **57 passing JVM unit tests** and successful `:app:assembleDebug` as of this checkpoint.
- Debug APK was installed and opened by the user on a **Samsung Galaxy A51**; user reported basic flow looked okay. This is not comprehensive verification.
- Room schema v1 committed; SHA-256 `dd7b5701b3f6bc30433634c66ec4b84a9f863df3ffd0a3a754a867501dbbea0f`.
- Functional areas reported: Gregorian + Jalali calendar UI; previous/next month; daily journal; add/edit/delete TP/SL/BE/MC; Room Flow scores; manual DI.
- Actual Room and Jalali instrumentation tests were **not executed**; instrumentation dependency resolution had previous timeouts.

## Update after each milestone
Replace only confirmed fields below; do not invent test counts:
```text
Date:
Commit / working tree:
Milestone:
Files changed:
JVM tests actually run / result:
Debug APK build actually run / result:
Android/device tests actually run / result:
Room schema changed?:
Known blockers and next safe action:
```
