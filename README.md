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

## Supabase connection setup

Copy `supabase.properties.example` to the git-ignored `supabase.properties` in the project root. Set `SUPABASE_URL` to the HTTPS project origin (without `/rest/v1/`) and `SUPABASE_PUBLISHABLE_KEY` to the project's `sb_publishable_...` client key. CI can set the same two environment variables, which take precedence over the file. Leave both unset for a local-only build. Service-role and secret keys must stay on the server.

The Android client uses Supabase Kotlin 3.1.4 with Ktor OkHttp 3.1.2 for the Kotlin 2.1.21 / Gradle 8.11.1 build.

### Supabase Auth

In a debug build, open the experimental account mode from the local journal to sign up or sign in. Enable the **Email** provider in Supabase Auth. When email confirmation is enabled, users follow the confirmation link in their email, then return to the app to sign in. Configure your Supabase Site URL and email delivery for that confirmation flow.

Password recovery uses an email code entered in the app. In **Authentication → Email Templates → Reset Password**, include `{{ .Token }}` in the message and tell users to enter it in TradeLogFA. For example:

```html
<p>Enter this code in TradeLogFA to reset your password: <strong>{{ .Token }}</strong></p>
```

To enable Google Sign-In, configure the Google provider in Supabase Auth and set `SUPABASE_GOOGLE_WEB_CLIENT_ID` in `supabase.properties` or the environment. Use the same OAuth Web Client ID in the provider configuration and register the Android package `com.tradelogfa` with the signing certificate used for the build. Keep nonce verification enabled. The OAuth client secret belongs in Supabase, never in Android.

Signed-in Supabase sessions are encrypted with Android Keystore outside device backups. Recovery credentials are kept in memory and cleared after the reset attempt; the user signs in with the new password.

### Online journal

The debug account mode reads and writes `public.completed_trades` through Supabase under the signed-in account's RLS policies. Deploy the [baseline schema and policies](supabase/migrations/20261211000000_create_completed_trades.sql) before using account mode. The day and month views and dashboard use one account-scoped Supabase snapshot per device. The app refreshes it on foreground entry, reconnect, manual retry, and write confirmation, and polls every 30 seconds while the online journal is visible. Read failures delay the next attempt rather than replacing the journal with an empty list.

If the connection fails, the app labels the last successful snapshot as older data and keeps it in that account session's memory. Core writes require a connection and are never queued in Room. An interrupted write with an unconfirmed result refreshes the journal for reconciliation; check the journal before retrying it. Signing out or switching accounts discards the snapshot.

The default offline journal continues to use Room. Existing Room journals and Firebase vaults are not uploaded automatically.

#### Online trade photos

Apply [`20261211000500_trade_image_storage.sql`](supabase/migrations/20261211000500_trade_image_storage.sql) after the baseline to enable online photo uploads and deletion. Photos stay in the private `trade-images` bucket under `{user_id}/{trade_id}/{image_id}`. The signed-in editor accepts up to five photos per trade (20 MiB each), validates them locally, uploads them under reserved paths, and publishes their UUIDs with the trade. On a second device, the same user opens the online journal to view these photos via authenticated downloads.

Removing a photo or deleting a trade unlinks the photo before requesting Storage deletion. RLS lets the account delete its unlinked files and protects attached and in-progress images. If Storage is temporarily unavailable after a confirmed trade write, cleanup is retried on the next write in that account session.
