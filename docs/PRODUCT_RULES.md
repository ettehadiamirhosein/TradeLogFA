# TradeLog FA — Product rules (approved scope)

## Audience / outcome
- Initial audience: Persian-speaking traders.
- Core use case: quickly register **the final outcome** of each completed trade, see score by Gregorian day and month, and review/edit/delete records.
- Quick entry first; advanced details only after explicit product decisions.

## Final result model
| Outcome | Stored stable code | Valid level | Score |
|---|---|---|---|
| Take Profit | `TP` | positive `Int` | `+level` as `Long` |
| Stop Loss | `SL` | positive `Int` | `-level` as `Long` |
| Break Even | `BE` | `null` | `0L` |
| Manual Close | `MC` | `null` | `0L` |

- One record = one completed trade and exactly one final outcome. No partial closes or fractional scores in v1.
- Multiple records per Gregorian day; daily/monthly scores are sums of underlying records, **never cached as separate DB rows**.
- UI must distinguish **no trade** from **one or more trades totaling zero**.
- Use checked Long aggregation; do not silently clamp/wrap.
- Reject invalid combinations of result type/level; unknown storage codes must fail visibly, not silently turn into BE.

## Calendar and interaction
- Primary month: Gregorian `YearMonth`. Each cell has primary Gregorian day and smaller Jalali day label.
- Weeks are visually Saturday to Friday in Persian RTL layout.
- Tap a day to open that day's Journal; show trade count, score, CRUD actions.
- Month selection: previous/next plus **planned direct month/year picker**; as of last confirmed state, picker was NOT implemented. Read `PROJECT_STATUS.md` and actual code.
- The display Jalali calendar must not affect DB date identity, queries or monthly aggregation.

## Non-goals until explicitly approved
- Monetary Net P&L, account balance, lot size, broker APIs, automatic import, partial closes, social features.
- Auth/Google Sign-In, PIN, biometric, account-separated DBs and cloud sync are **planned**, not current features.

## Critical user data rules
- Treat user journal as irreplaceable. Automatic Android backup/device transfer is disabled in current app; warn before uninstall or clearing storage.
- Do not invent sample trades in production DB.
- No automatic reassignment of existing legacy trades to a new account.
