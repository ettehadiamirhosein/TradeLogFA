---
name: TradeLog FA Quality Gate
description: Verify Kotlin/Compose/Room feature work with focused tests, Android Gradle build, schema integrity, Git review and a concise factual completion report; no invented verification.
---
# Efficient verification and Git hygiene

1. Inspect `git status --short`, changed files and relevant tests. Do not recursively read whole project/doc set unless necessary.
2. Run focused JVM tests while iterating; after the implementation is complete, run **once**:
   - `gradlew.bat :app:testDebugUnitTest`
   - `gradlew.bat :app:assembleDebug`
   Use `--stacktrace` only when investigating a failure, and `--rerun-tasks` only when results truly need invalidation.
3. If touching Room or migrations, check actual generated schema files and compare against committed schema. For pure UI changes, merely confirm schema diff stays clean.
4. Do not run Android instrumentation, invoke an emulator, install APK, accept licenses or fetch dependencies unless explicitly requested/approved. Label any unexecuted tests unverified.
5. Never create Git commits, push, amend, reset, delete untracked files or change Git identity without approval. Do not stage `.gradle`, `build`, APK, `local.properties`, secrets or signing keys.
6. Finish in **at most 10 compact Persian lines**: milestone, changed paths, test command + actual count/result, assemble result, schema status, Git status, blockers, and next proposed action. Never include long logs on success.
7. Stop after requested scope, especially when outcome is good; do not autonomously start the next milestone.
