# Changelog

The Android app identifies this source version as **1.1.0** (version code 7).
See [Build the app](README.md#build-the-app) to run it.

## December 29, 2026 · Logic Folio

- Browse 40 puzzles in five categories. Each has a playable tutorial,
  a gallery emblem and light and dark board colors.
- Play a daily board without overwriting a regular game. Resume local
  sessions with their move history, elapsed time and grouped gestures.
- Share a starting position by Game ID or exchange a complete `.sgtp`
  save as text.
- Switch between eight interface languages, including right-to-left
  Arabic. Adjust sound, haptics, motion and theme.
- Add specialized renderers for eight games. A retained surface handles
  the remaining boards, including Solo with Killer cages. Both paths
  support touch input and spoken board descriptions.

## November 14–19, 2026 · Portable engine

- Port the game rules to Kotlin, including seeded generation, solvers,
  input handling and portable saves.
- Bring all 40 games into a JVM catalog with shared checks for
  cancellation, configuration and saved games.
- Describe board elements and actions for screen readers.

## Origins

Logic Folio continues [Chris Boyle’s Android port](https://github.com/chrisboyle/sgtpuzzles)
of [Simon Tatham’s Portable Puzzle Collection](https://www.chiark.greenend.org.uk/~sgtatham/puzzles/).
The [engine notes](engine/README.md) identify the shared revision.
