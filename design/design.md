# Ipon design: Banknotes

Approved 2026-12-23. Screens: `mockups/app-screens.html`. Icon: `icon.svg`.

**Idea:** wallets are a stack of colour-coded banknotes with a printed swirl. That stack is the one bold
element. Everything else is quiet: plain rows and thin lines, not cards inside cards.

## Colours

| Role | Light | Dark |
|---|---|---|
| Background | `#F0EEF8` | `#19122E` |
| Bars and panels | `#FFFFFF` | `#221A3B` |
| Text | `#231942` | `#F1EDFC` |
| Quiet text | `#625A7C` | `#B3A9CF` |
| Lines | `#D8D3E8` | `#3A3058` |
| Main / on main | `#5A35AB` / `#FFFFFF` | `#BDA4FF` / `#221148` |
| Money in | `#14713F` | `#6FD79C` |
| Overdue, over budget | `#B3203C` | `#FF93A4` |
| Budget bar | `#E88A1A` | `#F5A742` |
| Chart: in / out | `#177A50` / `#7A4FD0` | `#2FA56F` / `#9A78EC` |

Chart pairs passed the colour-blind and contrast checks on their own backgrounds.

**Notes (same in both themes):** orange `#F3962F` with text `#2F1500`; violet `#6A45BD`, green `#177A50`
and blue `#1964AD` with white text. Colour alone never carries meaning: names and signs are always shown.

## Type

Archivo, bundled in the app. Digits line up in columns.

| Use | Size | Weight |
|---|---|---|
| Total balance | 38 | 800, wide |
| Amount being typed | 48 | 800, wide |
| Screen title | 28 | 750, wide |
| Section title | 19 | 700 |
| Body | 16 | 400, names and amounts 650 |
| Small | 14 | 400 |

## Spacing and shape

- Screen edge 20 on phones, 36 on tablets. Between sections 28. Rows at least 60 high.
- Tap targets at least 48.
- Corners: buttons 8, notes 10, tablet detail panel 14, add button 18.
- Notes show 54 of each note, with the last one fully visible.

## Layout

- Phone: bottom bar, add button centred above it.
- Tablet (700 dp and wider): side bar, two columns, add button bottom right.
