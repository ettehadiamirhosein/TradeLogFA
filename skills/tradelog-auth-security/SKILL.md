---
name: TradeLog FA Auth and Security
description: Design and implement account authentication, Firebase, credential manager, local PIN and biometrics, app lock, offline access, account isolation and safe legacy journal migration.
---
# Authentication and mobile security

- This skill concerns a **future design**, not already working features. Inspect actual code and latest approved decisions. Do not implement Firebase or change storage while open data-ownership decisions remain.
- Keep Domain contracts free of Android/Firebase classes. Identity login and local unlock are separate state machines; auth does not imply cloud sync, cloud backup or encryption.
- Proposed tools (verify official guidance and versions before adding): Firebase Auth for actual accounts, Credential Manager for Google Sign-In, AndroidX BiometricPrompt for biometric lock, Android Keystore for protecting local keys. Do not log/store raw passwords, IDs tokens, PINs or credentials.
- Existing Room v1 data is unowned legacy local data. Never silently assign to first signed-in UID or erase it. Before account switching, establish account-scoped storage and stop old account ViewModels, Flow collectors and DB resources. Never expose prior account's data.
- PIN requires an approved throttling/recovery policy and protected verifier. A cosmetic UI lock does NOT encrypt Room; SQLCipher/Keystore envelope designs need independent security review, device compatibility validation and recovery planning.
- Offline cached authentication cannot detect immediate remote revocation. Do not claim stronger guarantees than architecture supports.
- Treat logout, lost PIN, credential reset, account deletion, backup disabled, device replacement and failed migration as explicit data-loss/security cases.
- Require approval before Firebase project setup, credential configuration, network permissions, dependency additions, changing database files, account migration or user data deletion. Never put service account keys in repo/APK.
- Add negative-path tests: account isolation, invalid attempts, biometric cancel/fallback, process death, interrupted migration, failed reauth, offline mode. State which Android-only tests are not run.
