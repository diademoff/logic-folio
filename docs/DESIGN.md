# Design, motion and accessibility

Logic Folio uses a two-dimensional **Warm Paper & Ink** palette with
Material 3 Expressive controls. Keep the playing surface easy to scan.
Use depth to show what can be pressed and reserve the strongest contrast
for clues, moves and feedback.

## Color and type

| Role | Warm Paper | Warm Graphite |
| --- | --- | --- |
| Background | `#F2ECE2` | `#17140F` |
| Raised control | `#FFFCF7` | `#2B261E` |
| Card | `#F9F4EC` | `#211D17` |
| Tray | `#E4DCCE` | `#332D24` |
| Main ink | `#1C1A17` | `#F3ECE1` |
| Secondary text | `#524C44` | `#B3A99A` |
| Primary action | `#C4452B` | `#EA7E63` |
| Hint and rule | `#8C5E30` | `#D9AD74` |
| Hint background | `#F0E3CC` | `#3C2F20` |
| Success | `#286E4A` | `#6EC896` |

Use serif display headings, sans serif controls and readable numerals.
Prefer tabular figures for changing numbers. Keep clue text legible at
normal zoom and aim for at least 4.5:1 contrast for ordinary text and
3:1 for essential graphics.

[Theme.kt](../app/src/main/kotlin/com/logicfolio/app/theme/Theme.kt) owns
the app colors and typography. [BoardColors.kt](../app/src/main/kotlin/com/logicfolio/app/theme/BoardColors.kt)
holds the board roles. Use the same theme fraction for related colors
during transitions. Keep the window background and system bar icons in
sync with the app, including a live theme switch.

Dynamic color is optional on Android 12 and later. Preserve puzzle colors
when the surrounding interface follows the wallpaper. Keep color literals
in theme and palette files. `make ci-spec` enforces this separation.

## Surface and controls

- Keep unopened tiles lighter and raised above the board in both themes.
  Open tiles sit lower in a darker well. Use a border, symbol or shape
  alongside color for conflicts, selections and solved cells.
- Give board tiles about 4 dp of visual depth and primary controls about
  3 dp. Use flat tonal controls for Back, Tutorial, the puzzle menu and
  Settings. Keep the gallery emblems simple and frameless.
- [Tactile controls](../app/src/main/kotlin/com/logicfolio/app/ui/TactileControls.kt)
  use ceramic shading. [The material renderer](../app/src/main/kotlin/com/logicfolio/app/ui/AgslMaterials.kt)
  uses an AGSL shader on supported hardware from API 33 and a gradient
  fallback on older devices and software canvases.
- Aim for touch targets at least 48 dp wide and tall. In short, wide
  windows, move controls beside the board. Let the controls and the Solo
  keypad scroll independently so the board stays in place.

## Motion and feedback

Use spatial springs for key travel, camera bounds and the mode switch.
Use critically damped springs for alpha, color and scrims. Animate opacity
without changing the underlying hue. Respect both the reduced motion
setting and the system animation scale.

Share one [lighting sensor](../app/src/main/kotlin/com/logicfolio/app/motion/LightRig.kt)
at the theme root. Stop listening when the activity stops. Check the
fallback on a device without a rotation sensor.

Sound and haptics have independent settings. The app synthesizes short
PCM effects for keys, moves and results. Use platform haptic feedback on
older devices and supported touch vibration effects on API 33 and later.
A player must be able to understand the result with both channels off.

## Lessons and accessible input

Use a small playable board for each lesson. Introduce a rule, direct
attention to a relevant move and let the player finish. Keep spotlights
aligned with board geometry. A lesson can move directly from an explanation
to free play.

Expose meaningful button labels and selected or disabled states. Give
the mode switch a selectable group and give changing numbers one spoken
value. Keep spoken board actions aligned with their cells after pan and
zoom. Preserve puzzle coordinates in right-to-left layouts.

The interface and lessons support English, Arabic, Brazilian Portuguese,
French, German, Russian, Simplified Chinese and Spanish.
`TextKeyCompletenessTest` checks resource keys and placeholders. Some
engine messages, preset names and descriptions still use English.

## Review

Use the [interface playbook](UI_PLAYBOOK.md) to check touch, keyboard and
spoken input. Inspect light, dark and live-switched themes on phone and
tablet screens with text up to 200%. Verify the board, tutorial, conflicts
and end states. Check light background luminance above 0.78 and dark
background luminance below 0.18 in the default themes. Include a physical
device for motion, TalkBack and [frame pacing](PERFORMANCE.md).
