# TradeLog FA — Authentication & data safety (PLANNED, not implemented)

## Goals
- Real accounts (email/password + Google) AND optional local lock (PIN/fingerprint).
- Existing local trades must survive introduction of login; no accidental cross-account exposure.
- Authentication ≠ cloud sync ≠ encrypted database. Treat these as separate deliverables.

## Candidate architecture (requires approval)
- Domain-owned `AuthRepository`, `AuthUser`, `AuthSession` with no Firebase/Activity types.
- Android Data layer: Firebase Authentication; Google Sign-In via Credential Manager + verified provider credentials.
- Startup/session gate: don't show Calendar/Journal before account ownership is resolved and appropriate local lock is satisfied.
- Account-scoped Room database/vault per Firebase UID via opaque local ID mapping; never concatenate raw UID into filenames. Current `trade_log.db` is legacy, shared and unowned.
- Account switch/logout must cancel active Flow collectors and ViewModels, then close old DB before exposing a different account's DB.

## Legacy data and protection
- Never assign the legacy `trade_log.db` automatically to the first account.
- Obtain explicit confirmation, make recoverable backup/snapshot, validate count and contents after a crash-resumable import. Do not remove source automatically without a separately verified recovery option.
- App uninstall/clear data can destroy journals because backup is disabled. Build export/recovery separately before promising multi-device data restoration.
- Sign-out must never silently wipe local journal; account deletion must clarify remote vs local deletion and handle reauthentication.

## Local lock
- PIN is separate from Firebase password. Never store plaintext PIN, password or ID token in files/logs/Room.
- Store only properly salted, slow KDF verification material if using app PIN; limit guessing attempts and provide a recovery policy.
- Use supported `BiometricPrompt` and Keystore correctly; a lock overlay alone does not encrypt the database.
- Don't claim Keystore or PIN protection provides encrypted Room at rest unless an actual verified encryption integration is implemented.
- Test background/resume, process death, biometrics cancellation and user switching; never show old account data behind a lock gate.

## Safe implementation ordering
1. Approve product policies and preserve last stable Git checkpoint.
2. Introduce Firebase-independent Domain auth models, contracts and fake JVM tests.
3. Implement adapter and authentication flow with legitimate provider configuration.
4. Implement user-scoped DB factory and safe legacy migration with independent rollback.
5. Gate application access and implement logout/account switching without data leakage.
6. Add optional PIN and fingerprint local lock.
7. Design real encrypted-vault recovery separately if required.
8. Run device/instrumentation/security tests before releasing to real users.

## Never do implicitly
- Do not change existing DB filename, wipe data, enable cloud upload, build fake login, collect secrets, create production Firebase resources, or introduce security dependencies without approval.
