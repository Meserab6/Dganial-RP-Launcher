# Adaptive launcher verification matrix

The launcher remains locked to landscape orientation. Layout breakpoints use the available width in dp, not the physical diagonal.

## Required manual/device coverage

| Profile | Available width | Expected layout |
|---|---:|---|
| Compact phone in landscape | below 720 dp | Settings and account sections stack vertically |
| Standard phone in landscape | 720–839 dp | Wider content with safe horizontal padding |
| Large phone / small tablet | 840–1199 dp | Two-column settings and account layout where space permits |
| Tablet / foldable unfolded | 1200 dp and above | Content width is capped and centered; cards do not stretch excessively |

## Checks

- Launcher starts in landscape and does not rotate to portrait.
- Settings tiles switch between one and two columns at the responsive breakpoint.
- Account profile and security sections stack when the available width is compact.
- Navigation labels, buttons, and cards remain within the visible content area.
- Scrollable pages remain reachable at reduced height.
- Current page and authentication sub-screen survive activity recreation.
- Theme, accent, and background behavior remain unchanged.

Automated CI compilation and emulator startup are required before calling this point complete. Emulator boot failures must be recorded separately from application failures.
