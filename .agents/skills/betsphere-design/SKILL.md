---
name: betsphere-design
description: Design and update BetSphere screens and components using its existing theme, interaction patterns, responsive layouts and accessibility conventions.
---

# BetSphere interface design

Read [the live theme](../../../frontend/app/theme.css), [layout styles](../../../frontend/app/index.css) and the component or route being changed. For visual context, use the nearby implemented screen and the [0.1 screenshots](../../../docs/functionalities.md). The CSS cascade determines the current look.

- Use the theme variables for dark canvas and surfaces, light text, muted text and borders. The amber highlight currently lives in `--green`, despite the variable name. Use the existing brand button classes for primary actions and the red tokens where the theme already uses them. DM Sans is the body font and `--display` supplies Barlow Condensed for headings.
- Reuse existing page shells, Bootstrap and React Bootstrap patterns, form controls and feedback in `frontend/app`. Fit new elements into the page hierarchy so the key information and action are clear at each width.
- Check the real flow at phone and desktop widths. Verify keyboard navigation, visible focus, meaningful labels, readable contrast and reduced motion where applicable. Include the relevant loading, empty, error, disabled and success states. When browser validation is blocked, report the states still unverified.
