---
name: TradeLog FA Compose UI
description: Build and review high-quality Persian RTL Jetpack Compose interfaces, calendar, journal, accessibility and a consistent fintech design system. Use for ANY UI design or Compose screen change.
---
# Compose UI — TradeLog FA

Read `docs/DESIGN_SYSTEM.md` **if it exists** and is approved; otherwise read `references/design-tokens.md` in this skill (proposal only). Do not silently treat proposed colors as adopted app theme.

- Start with current theme and component APIs. Stateless Composables, hoisted state/events, minimal navigation wiring, lifecycle-aware StateFlow collecting. Never instantiate Room in Composables.
- Persian RTL is primary. The month grid is Gregorian, Saturday–Friday; Jalali is a secondary validated label. Keep numbers legible and readable with Persian screen-reader semantics. Do not alter grouping or identity to Jalali.
- Cover loading, error, empty, positive, negative, no-trades, zero-score-with-trades, saving, confirmation and duplicate-tap protection as relevant. Clearly distinguish score from money.
- Centralize semantic color tokens, typography, spacing and shape; use minimum ~48dp touch targets; support font scaling and narrow screens (Galaxy A51). Avoid visually appealing but nonfunctional buttons.
- Always preserve existing CRUD and selection state; use existing Domain scorer and repository; ensure cancellation/dismiss does not mutate committed state.
- Before claiming 'professional design', inspect existing screenshots if supplied. Build success is NOT visual/runtime approval. Add focused pure UI/layout tests when practical.
- Do not add Compose libraries, fonts or theme changes without approval. Report source files changed, test/build outcomes and what still needs physical-device review.
