# Engineering principles

## Preserve the puzzle

The same parameters, seed and sequence of moves should reproduce a position.
Keep Game IDs and portable saves compatible. Changing the theme, animation
speed or text direction must leave the rules and history intact.

A hint can point out a conflict or a next step. A full solution belongs
behind an explicit action. Once a game ends, keep ordinary board input
locked until the player chooses a valid action such as Undo or New puzzle.

## Keep play offline

Generate daily puzzles from the local date. Store progress locally and let
the player choose when to copy a Game ID or a save. Keep accounts,
telemetry, network permissions and remote assets out of the app.

## Share mechanisms across games

Use the common engine interface, gesture state machine, palette mapping
and tutorial runner. Specialize rendering when the board geometry or
feedback needs it. Pin any exception to a test and document why a shared
path would give the wrong behavior.

## Make each game teachable

A gallery entry needs rules, a playable lesson, light and dark palettes,
spoken actions and input that works at different board sizes. Check that
a player can finish the lesson, switch languages and resume the game.
Use shape and text as well as color to convey state.

## Check the result

- Model the legal states and transitions of requests, gestures, undo and
  tutorials. Include interruption and recovery in tests.
- Measure frame pacing with a non-debuggable, profileable build at the
  active device refresh rate. Record cold start, frame percentiles,
  memory use and build size alongside the test conditions.
- Review phone and tablet layouts in both themes with text up to 200%.
  Keep private notes and device captures out of the source tree.
- Prefer the Kotlin standard library and Android platform tools. Keep
  application files under 500 lines and test fixtures within 50 KiB.
  Document justified exceptions in [the size limits](tools/ci/long-modules.toml).

Read the [architecture](docs/ARCHITECTURE.md), [design standard](docs/DESIGN.md)
and [performance budgets](docs/PERFORMANCE.md) for the corresponding checks.
