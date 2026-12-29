# ![Logic Folio — 40 offline puzzles for Android](docs/art/logic-folio.svg)

[Build](#build-the-app) · [Try Loopy](#play-the-cover-puzzle) · [Catalog](#all-40-puzzles) · [Contribute](CONTRIBUTING.md)

**Logic Folio** is a Kotlin fork of [Simon Tatham’s puzzles for Android](https://github.com/chrisboyle/sgtpuzzles).
It runs on **Android 8.0+** without an account, ads, analytics or internet access.

Tap **New** on a puzzle card for a guided lesson, or tap the card itself
to play. The daily challenge has its own save, so trying today’s puzzle
won’t replace your regular game.

## Play the cover puzzle

In **Loopy**, join neighboring dots to draw one closed loop. Each number
counts the lines around its square. The loop cannot branch or cross itself.

1. Open **Loopy → Puzzle menu → Share or import…**.
2. To keep your current board, tap **Copy Save** and paste the text into
   a note before copying the Game ID below.
3. Paste the Game ID into the import field and tap **Load**. The puzzle
   starts with just the clues and replaces the regular Loopy board.

```text
4x4t0:31a1a2a02a2b3a3
```

<details>
<summary>See the starting board</summary>

<img src="docs/art/loopy.svg" width="300" alt="Four rows, left to right. A dot means an empty cell. 31.1, .2.0, 2.2., .3.3.">

</details>

<details>
<summary>Why is the first line beside the top-right 1?</summary>

The **1** in the top right sits above a **0**, so its bottom edge must
stay empty. A line through the outer corner would use two edges. That
leaves only the left edge of the **1**.

</details>

<details>
<summary>Show the completed loop</summary>

<img src="docs/art/loopy-solution.svg" width="300" alt="From the top left, move right 3, down, left, down, right, down, right, down, left 2, up, left, down, left, up 2, right, up, left, up.">

</details>

## All 40 puzzles

| Category | Games |
| --- | --- |
| Deduction | Black Box, Guess, Light Up, Magnets, Mines, Mosaic, Pattern, Range, Singles, Tents, Undead, Unruly |
| Loops & Links | Bridges, Loopy, Net, Netslide, Pearl, Signpost, Slant, Tracks, Untangle |
| Numbers | Filling, Keen, Solo, Towers, Unequal |
| Regions | Dominosa, Flood, Galaxies, Map, Palisade, Rectangles |
| Spatial | Cube, Fifteen, Flip, Inertia, Pegs, Same Game, Sixteen, Twiddle |

- **Share a puzzle.** Copy a Game ID to share the starting board. Copy a
  `.sgtp` save to include your moves and undo history.
- **Make it comfortable.** Switch between light paper and dark graphite,
  zoom in on dense boards or adjust sound, haptics and motion. Board
  descriptions and actions are available to TalkBack.
- **Choose a language.** The interface and lessons support English, Arabic,
  Brazilian Portuguese, French, German, Russian, Simplified Chinese and
  Spanish. Some puzzle messages, presets and board descriptions use English.

## Build the app

This repository distributes source code. Install **JDK 17** and **Android
SDK Platform 36**. Open the project in Android Studio or use the Gradle
wrapper from a terminal with `ANDROID_HOME` set to your SDK directory.

```sh
git clone https://github.com/diademoff/logic-folio.git
cd logic-folio
./gradlew :app:assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug/app-debug.apk`. With a
device or emulator connected, run `./gradlew :app:installDebug` and open
**Logic Folio**. The first build downloads dependencies. The installed
app works offline.

## Inside the project

| Module | Responsibility |
| --- | --- |
| [`:engine`](engine/) | Kotlin rules, generators, solvers, seeded replay and portable saves |
| [Showcase API](core/showcase-api/) | Puzzle catalog, guided lessons, palettes and touch gestures |
| [`:app`](app/) | Jetpack Compose screens, board drawing, feedback and local storage |

Run `make ci` with Python 3.11+ and GNU Make to check module boundaries,
run the tests, build an unsigned release APK and verify its merged manifest.
See [Contributing](CONTRIBUTING.md) for focused checks and offline builds.

[Architecture](docs/ARCHITECTURE.md) · [Design](docs/DESIGN.md) · [Performance](docs/PERFORMANCE.md) · [Roadmap](ROADMAP.md) · [Changelog](CHANGELOG.md)

## Credits and license

[diademoff](https://github.com/diademoff) maintains Logic Folio as a fork
of [Chris Boyle’s Android port](https://github.com/chrisboyle/sgtpuzzles)
of [Simon Tatham’s Portable Puzzle Collection](https://www.chiark.greenend.org.uk/~sgtatham/puzzles/).
The puzzle rules and save format share that history. See the [engine
notes](engine/README.md) and [MIT license](LICENSE) for details and credits.
