# Roadmap

Logic Folio has 40 playable puzzles, one lesson per puzzle and eight
interface languages. The next steps focus on the experience of playing
the existing collection. [Contributions](CONTRIBUTING.md) should include
a way to reproduce the behavior they change.

## Open work

| Area | Work | Evidence for completion |
| --- | --- | --- |
| Frame pacing | Measure play, zoom and gallery scroll on physical 90 Hz and 120 Hz devices. | Record the device, active refresh rate, frame percentiles and jank against the [budgets](docs/PERFORMANCE.md). |
| Startup | Generate a Baseline Profile covering launch, gallery, game entry and a drag. | Verify installation and compare cold and warm starts on the same hardware. |
| Localization | Translate the remaining engine status text, preset names and spoken descriptions. | Exercise representative clues, errors and actions in all eight languages. Check Arabic reading order independently of board coordinates. |
| Accessibility | Review spoken focus, available moves and navigation on a device with TalkBack. | Complete a lesson and a game using spoken feedback, including zoom, undo and a return from Settings. |
| Screen coverage | Extend repeatable visual checks across phone and tablet sizes, themes and font scales. | Review the gallery, play, tutorial and finish states at up to 200% text size. Keep captures outside the source tree. |

## Guardrails for future work

- Keep all gameplay offline. Preserve Game IDs, portable saves and undo.
- Add a puzzle to the gallery only when its rules, controls, lesson,
  palettes, translations and accessibility behavior are ready together.
- Treat measured improvements as device-specific until another device
  reproduces them. Publish the conditions alongside the result.

The [changelog](CHANGELOG.md) covers completed work. The
[engineering principles](PHILOSOPHY.md) explain the tradeoffs.
