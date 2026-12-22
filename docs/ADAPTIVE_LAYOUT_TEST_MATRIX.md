# Responsive launcher test matrix

The app is landscape-only. Layout decisions must consider both available width and height in dp.

| Device profile | Typical landscape constraint | Expected behavior |
|---|---|---|
| Compact phone | width below 700dp or height below 420dp | compact header, reduced padding and typography, scrollable social links, stacked account/settings sections |
| Standard phone | width below 900dp or height below 500dp | phone-first layout with compact spacing and readable touch targets |
| Tablet | width 900dp+ and height 500dp+ | expanded two-column layouts with comfortable spacing |
| Foldable | use current unfolded/folded available bounds | reflow immediately when available bounds change |

## Acceptance checks

- Forced landscape orientation remains enabled.
- No content is clipped or overlaps at compact phone dimensions.
- Social links can be reached by horizontal scrolling instead of being squeezed.
- Navigation remains legible and touchable.
- Home content fits the short landscape height.
- Account and settings pages use a single column when either dimension is constrained.
- Long pages scroll to the final control.
- Theme, colors, animation, background, and saved preferences remain intact.
- CI build succeeds; emulator failures are recorded separately from app failures.
