# Contributing to Logic Folio

A reproducible puzzle is the most useful starting point for a bug report.
For a change to the rules, save format or controls, please describe a
concrete example before proposing a large patch.

## Report a problem

[Open an issue](https://github.com/diademoff/logic-folio/issues/new/choose)
with the puzzle name, app version or commit, Android version and the
shortest sequence of moves that shows the problem.

- For the original board, use **Puzzle menu → Share or import… → Copy Game ID**.
- If the position matters, **Copy Save** includes the moves. Check the
  text before sharing it. A Game ID alone is enough for many reports.
- For a layout or accessibility issue, include the app language, theme,
  font scale and input method. Crop personal information out of screenshots.

## Make a change

Start from `master`. Keep the puzzle rules and save format in
[`:engine`](engine/README.md), shared lessons and gesture logic in
[`:core:showcase-api`](core/showcase-api/), and Android code in [`:app`](app/).
Use the [architecture guide](docs/ARCHITECTURE.md) to find the relevant tests.

1. Reproduce the behavior with a small deterministic test. Use a fixed
   seed, a Game ID or a sequence of input events.
2. Keep the change local to the behavior under review. Cover the result,
   including cancellation or undo when relevant.
3. For visible changes, exercise both themes, large text and right-to-left
   layout. Attach screenshots to the pull request. Keep generated images,
   APKs, signing keys and device logs out of Git.
4. For text changes, update the eight [resource sets](app/src/main/res/)
   together. Keep format arguments and their positions consistent.

## Run checks

The [build instructions](README.md#build-the-app) cover the Android SDK and
JDK. Repository checks also use Python 3.11+, Bash and GNU Make.

| Command | What it checks |
| --- | --- |
| `make ci-spec` | Python tests, module boundaries, manifest, file size and color rules |
| `./gradlew :engine:jvmTest` | Puzzle logic, generation and saved games |
| `./gradlew :core:showcase-api:jvmTest` | Catalog, gesture states and tutorial completion |
| `./gradlew :app:testDebugUnitTest` | Android unit tests and native graphics tests on the JVM |
| `make ci` | All of the above, plus the release APK and final manifest |

Once the dependencies are cached, run `make ci GRADLE_FLAGS=--offline`.
A release APK built here is unsigned. Keep signing credentials outside
the project.

## Submit a pull request

Target the `master` branch of **diademoff/logic-folio**. GitHub may offer
the original project as the base, so check the destination before submitting.
Explain what changes for the player, how to reproduce it and which checks
you ran. Include the relevant Game ID or input steps.

Use short imperative [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/)
subjects such as `feat(board): support pinch zoom`. Keep the subject at
72 characters or fewer and group a behavior with its tests.

See the [engineering principles](PHILOSOPHY.md), [design guide](docs/DESIGN.md)
and [performance budgets](docs/PERFORMANCE.md) for the reasoning behind
these checks.
