# TradeLog FA

TradeLog FA is an offline-first trading journal for Persian-speaking traders.

## Platform

Native Android

## Technology Stack

- Kotlin
- Jetpack Compose
- Material 3
- MVVM
- Room
- Coroutines
- StateFlow

## Initial MVP Scope

- Persian RTL Gregorian monthly calendar
- Jalali date display derived from Android ICU
- Daily trading journal for completed trades
- TP, SL, Break Even, and Manual Close results
- Create, edit, and delete workflows backed by Room
- Reactive daily and monthly integer score totals
- Offline application-private persistence

## Current Status

- Debug APK builds successfully with Gradle Wrapper 8.11.1.
- 57 JVM unit tests pass.
- Room schema version 1 is generated and tracked.
- Android device and instrumentation verification are still pending.

This checkpoint is the first device-testable MVP; it has not yet been installed or exercised on an Android device.
