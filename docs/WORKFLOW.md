# TradeLog FA — Efficient agent workflow

## Daily process (one milestone at a time)
1. New OpenCode session, workspace `C:\Users\User\TradeLogFA`.
2. Short task statement: `Implement milestone X. Follow AGENTS.md. Read only the relevant docs. Inspect actual source. Keep scope narrow.`
3. Before editing: `git status --short`, inspect only affected files and existing tests.
4. For work: Plan when architecture/security choices are unresolved; Build when implementation is approved.
5. Test actual modifications. On successful changes use minimal output; on failures inspect the failing task/log only.
6. Report files, test count, build result, schema status and remaining risks concisely. Update `PROJECT_STATUS.md` with confirmed results.
7. Commit only after explicit approval; never push automatically.

## Core Windows build commands
Run from repo root in PowerShell:
```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```
For an error, re-run only the failing task with `--stacktrace` if useful. Android tests require a device/emulator and separate test dependencies; do not claim they passed just because JVM tests passed.

## Short copyable task template
```text
Follow AGENTS.md. Task: <ONE SPECIFIC CHANGE>.
Read only relevant docs and affected code. Keep all other
behavior and existing user data unchanged. Ask before adding
dependencies, changing schema, deleting data or committing.
Run JVM tests and assembleDebug. Report concise actual results.
```

## Lower token / credit use
- `AGENTS.md` is loaded automatically; keep it short. Do NOT put the entire history into it.
- Reference files in `docs/` should be read on demand, NOT all pasted into prompts.
- Prefer a **fresh short session per milestone** to a multi-day conversation with huge history; update `PROJECT_STATUS.md` first.
- Avoid duplicate long prompts and repeated project introductions; ask to inspect only relevant files.
- Avoid verbose `--stacktrace` on successful builds and repeated expensive full tests when a fast focused test is sufficient; still run the full suite at milestone completion.
- Avoid unnecessary parallel agents, endless browsing loops, repeated downloads and full directory dumps.
- Compaction can shorten history but is not free and does NOT increase daily provider credits. Usage depends on model/provider billing and tool calls.
- Do not share secrets, keystores or private Firebase credentials with an AI agent.
