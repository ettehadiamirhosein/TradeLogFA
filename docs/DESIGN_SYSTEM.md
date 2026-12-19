# TradeLog FA — Proposed UI/UX Design System v0.1

**Status: design PROPOSAL, not a claim about styles currently coded.** Before changing the current theme, present the design direction for approval and then implement it consistently. Focus: premium, trustworthy, calm financial analytics — not flashy casino/trading visuals.

## 1. Design principles
- **Clarity over decoration:** calendar, results, and actions understandable in a glance.
- **Fast registration:** minimal taps to save one completed trade; advanced data never blocks quick entry.
- **RTL first:** Persian reading order and right-aligned prose; Gregorian numbers retain stable numeric orientation.
- **Consistent feedback:** loading, empty, success, error, disabled and pressed states; no nonfunctional controls.
- **Data honesty:** distinguish no trades from zero score. A TP/SL *score* is NOT monetary profit/loss.
- **Accessible:** touch, contrast, font scaling, screen readers, and small-screen handling.

## 2. Suggested semantic color tokens (review before first adoption)
Use centralized Material3 `ColorScheme`; do not scatter hex codes in Composables. Respect user dark/light mode.

| Token | Light | Dark | Role |
|---|---|---|---|
| background | `#F7F9FC` | `#0B1220` | App canvas |
| surface | `#FFFFFF` | `#121D30` | Cards, dialogs |
| onSurface | `#122033` | `#F3F6FC` | Main text |
| onSurfaceVariant | `#55657D` | `#A9B8CD` | Secondary text |
| primary | `#007F75` | `#48D1C0` | Focus/selected/actions |
| success | `#087D53` | `#47D7A0` | Positive score |
| error | `#BD263F` | `#FF7D91` | Negative score/errors |
| outline | `#DFE5EF` | `#26354D` | Borders/dividers |

- Confirm contrast in actual UI; color alone must never convey a result.
- Neutral zero-score state must not look identical to no-trade. Add count/dot/label alongside color.
- Avoid neon charts, gradients as primary information carriers, or red/green without text.

## 3. Typography
- Base text 14–16sp; body at least 14sp where feasible; buttons 14–16sp; screen title 22–26sp.
- Scale via `sp`; do not suppress font scale. Allow wrap and avoid clipped Persian labels.
- Use one reliable Persian-capable font family; don't bundle paid/unknown-license font files. Evaluate Vazirmatn under its license separately if approved; use system fallback meanwhile.
- Numeric scores use `tabularNums`-like consistent visual alignment where practical; keep leading `+`/`−` explicit. Currency must never be implied.
- Date hierarchy: big Gregorian day number, smaller Jalali day label, then score/count if relevant.

## 4. Spacing, shape, elevation
- Base spacing scale (dp): `4, 8, 12, 16, 24, 32`.
- Screen horizontal padding usually 16dp; dense calendar cells use 4–8dp internally.
- Card radius 12–16dp; dialog/sheet radius 20–24dp; buttons 10–12dp.
- Prefer borders/subtle surface contrast to excessive elevation/shadows.
- Interactive targets at least 48×48dp even if the visual icon is smaller.

## 5. Calendar screen
- Seven columns Saturday→Friday in RTL order; never change Gregorian day identity or real weekday alignment.
- Header displays Gregorian month/year and an obvious button/chevron for direct month/year selection (Milestone 75).
- Picker must show all 12 months, current year selection, Confirm/Cancel; no changes on Cancel/Back/dismiss.
- Selected day shows a visible border/fill and accessible selected state; today gets distinct, non-confusing styling.
- Score formatting: positive `+N`, negative `−N`, trade count where useful; only show score if trades exist.
- Keep both Gregorian and Jalali labels legible at narrow widths (test Galaxy A51 and smallest supported screen).
- Summary for selected day and monthly summary should be easily discoverable without long scrolling.

## 6. Journal / Trade form
- Keep TP, SL, BE, MC visually and semantically distinct. Default level for TP/SL may be 1; don't store level for BE/MC.
- Use a numeric field or stepper with clear positive-Int validation; show validation near the field before write.
- Distinguish Add vs Edit modes with explicit title and submit button label.
- Disable/guard saving while write is running; success only after Repository confirmation.
- Delete uses a confirmation dialog with a safe cancel action. Preserve input on write errors.
- Use IDs, not row positions, for edit/delete and stable list keys.

## 7. Future auth and local security screens
- Login UI is future-only until auth and data ownership are implemented; never create fake login.
- Do not display sensitive details underneath a locked overlay or in Android Recents where avoidable.
- PIN/fingerprint flows must have clear cancel/error/recovery states; don't claim local PIN encrypts Room.

## 8. Implementation rules
- Compose Material3 and shared theme/components; hoist state to ViewModels and send events down/up.
- UI Composables should be previewable and stateless where practical; business arithmetic belongs to Domain.
- Support light/dark, TalkBack semantic labels, empty/error/loading, long Persian translations, rotation/process recreation where feasible.
- UI acceptance requires screenshots from an Android device; successful `assembleDebug` alone is not a visual review.

## 9. Design review checklist
- [ ] Correct RTL alignment and Gregorian/Jalali date hierarchy
- [ ] All buttons work and have 48dp hit targets and accessible labels
- [ ] Clear positive, negative, zero-with-trades and no-trades states
- [ ] Loading, empty, error and confirmation states
- [ ] No clipping with large font settings or narrower screens
- [ ] Consistent spacing, corners, text and semantic color tokens
- [ ] Layout checked on a physical Android device
