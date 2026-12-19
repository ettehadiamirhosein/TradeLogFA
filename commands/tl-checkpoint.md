---
description: Verify changes and request approval before a safe Git checkpoint
agent: build
---
Prepare a safe TradeLog FA checkpoint for: $ARGUMENTS

Use @tradelog-quality-gate. Inspect Git changes/secret risks, run JVM tests and assembleDebug if not already verified since final code change, check schema changes, and show intended tracked files and commit message. Do not stage arbitrary/unrelated files or commit until explicit user approval. Never push, rewrite history or alter global Git author config. Report concise Persian facts, then STOP for approval.
