# Design system

> Status: `DEVICE_VALIDATION_REQUIRED`.

## Design goals

The settings app follows a compact Material 3 structure while its preview represents the Liquid Glass surface tokens shared with SystemUI. System drawing remains in One UI components; the module modifies selected colors, radii and notification rim only after signature validation.

## Liquid Glass model

`LiquidGlassTokens` is the single source for base tint, transparency limits, gradient coefficients, accent handling and rim calculations. Supported tint presets are `CLEAR`, `FROST`, `GRAPHITE` and `CUSTOM`.

`GlassColorMapper` distinguishes transparent colors, saturated active-state colors and neutral surfaces. Neutral surfaces map to the resolved glass fill. Active colors retain their hue and are adjusted to preserve contrast. `ContrastSolver` calculates minimum opacity and enforces the selected `AA` or `AAA` text target.

## Accessibility

- WCAG AA text target: 4.5:1.
- WCAG AAA text target: 7.0:1.
- Icon contrast targets are tracked separately by the core design model.
- Reduce-transparency mode raises the material opacity.
- Rim boost increases edge contrast without changing the foreground text target.

## Notification geometry

Notification corner scaling never reduces an existing radius. A zero radius remains zero so grouped rows can stay flush. The drawing overlay uses the registry's clipping fields and clips its canvas before drawing.

## Compose bridge

The current module bridges color overloads used under the registered `BoxWithOutline` method. The release runtime uses the solid-color fallback for the color overload path. Although the core tokens model gradient paints, a firmware-tested Brush construction and replacement path is not claimed in this release.

## Preview limitations

The app preview is representative, not a pixel-exact compositor preview. Android composition, wallpaper sampling, SystemUI theme selection and OEM drawing order can change the final result.

## Visual review checklist

- Check clear, frost and graphite presets in both system themes.
- Check inactive and active quick-setting tiles.
- Check white and dark icon contrast on active tints.
- Check slider thumb behavior.
- Check grouped notification join radii and clipping.
- Check notification rim contrast on light and dark backgrounds.
- Confirm all original gesture callbacks remain owned by One UI.
