# TradeLog FA visual tokens — PROPOSAL, not yet confirmed in source

Design direction: calm premium fintech, legible Persian, high-information clarity. Read current project theme first; use this only when no approved `docs/DESIGN_SYSTEM.md` supersedes it.

| Role | Light | Dark |
|---|---|---|
| background | `#F7F9FC` | `#0B1220` |
| surface | `#FFFFFF` | `#121D30` |
| primary | `#007F75` | `#48D1C0` |
| success | `#087D53` | `#47D7A0` |
| error/negative | `#BD263F` | `#FF7D91` |
| main text | `#122033` | `#F3F6FC` |
| secondary text | `#55657D` | `#A9B8CD` |

- Use centralized Material3 theme, not literal hex colors in individual screens.
- Spacing: 4/8/12/16/24/32 dp; card corners about 12–16dp; dialogs about 20–24dp.
- Touch targets >=48dp; body type typically >=14sp; screen titles ~22–26sp. Test Persian truncation with large fonts.
- Calendar cell hierarchy: large Gregorian day, compact Jalali label, then score/count. No trades != zero score with trades.
- Never assume styles are already implemented. Seek product approval before redesigning existing screens.
