# TradeLog FA Product Decisions

Status: Approved for implementation milestone 1

## Product experience

- TradeLog FA is a native Android trading journal with a Persian RTL interface.
- The main product screen is a Gregorian monthly calendar.
- Every calendar day shows its Gregorian day number and corresponding Jalali date.
- Selecting a day opens that date's trading journal.
- The application is offline-first.

## Trade result model

- Users record only the final result of each completed trade.
- A take-profit result at level N (`TPN`) scores `+N`.
- A stop-loss result at level N (`SLN`) scores `-N`.
- Break Even scores `0`.
- Manual Close scores `0`.
- Every completed trade has exactly one final result and contributes exactly one score.
- Daily score is the sum of trade scores assigned to that journal date.
- Monthly score is the sum of scores assigned to dates in the selected Gregorian month.

## Explicit exclusions

- Partial closes and intermediate target events are not modeled.
- Monetary profit and loss is not calculated.
- Advanced trade details are outside this milestone.
- Authentication, cloud services, broker integrations, and network dependencies are excluded.

## Milestone 1 boundary

- Create the native Android project foundation.
- Implement pure Kotlin models for final results and Gregorian journal dates.
- Implement exact integer score calculation and daily/monthly aggregation.
- Cover the scoring rules with local unit tests.
- Keep persistence concerns outside the domain so Room can be added in the next milestone.

## Unverified build baseline

The following versions are pinned as a compatible baseline but could not be resolved or built in the current environment because Android SDK packages and Google-hosted dependencies are unavailable:

- Android Gradle Plugin: `8.10.1`
- Kotlin and Compose compiler plugin: `2.1.21`
- Compose BOM: `2025.05.01`
- Activity Compose: `1.10.1`
- KSP: `2.1.21-2.0.1`
- Room: `2.7.1`
- Kotlin Coroutines Test: `1.10.2`
- Compile SDK and target SDK: `36`
- Minimum SDK: `26`
- JUnit: `4.13.2`

These versions must be verified before the first successful build. No Gradle Wrapper JAR has been created or fabricated.

## Persistence milestone

- Every saved trade receives a stable, auto-generated integer primary key.
- Gregorian journal dates are stored as timezone-independent epoch-day integers.
- Final result types are stored as explicit stable codes: `TP`, `SL`, `BE`, and `MC`.
- TP and SL levels are positive integers; Break Even and Manual Close have no level.
- Multiple records may share the same journal date.
- Room stores the database in the application's private internal database directory.
- Production code does not prepopulate or replace user records with sample data.
- Android cloud backup and device-to-device transfer exclude all app data. Until an explicit export feature exists, uninstalling the app or losing the device permanently loses the journal.
