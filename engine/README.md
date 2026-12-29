# Portable puzzle engine

This module contains the Kotlin rules, generators and solvers behind
Logic Folio. It uses Kotlin Multiplatform with a JVM target and runs
without Android, Compose, the NDK or a native library.

## Where the code comes from

The algorithms and save format come from
[Simon Tatham’s Portable Puzzle Collection](https://www.chiark.greenend.org.uk/~sgtatham/puzzles/).
This fork builds on [Chris Boyle’s Android port](https://github.com/chrisboyle/sgtpuzzles)
at [`d1e10eb`](https://github.com/chrisboyle/sgtpuzzles/tree/d1e10eb57dd80af4999e698a9ab31f546e9a0b9d).
The original [puzzle sources](https://github.com/chrisboyle/sgtpuzzles/tree/d1e10eb57dd80af4999e698a9ab31f546e9a0b9d/app/src/main/jni)
are a useful reference when checking a rule or tracing a saved move.

Logic Folio ports the rules to Kotlin and keeps the original backend names.
The Android application has its own package, renderer, lessons and storage.
The [MIT license and contributor credits](../LICENSE) apply to the engine.

## Reading the engine

| Entry point | Start here to understand |
| --- | --- |
| [Game](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/Game.kt) | The contract for parameters, moves, solving and drawing |
| [PortedGames](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/PortedGames.kt) | Lookup by backend name across all 40 games |
| [Midend](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/Midend.kt) | Starting a position, processing input and navigating history |
| [SgtpSave](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/SgtpSave.kt) | Reading and writing portable saves |
| [SpokenBoard](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/SpokenBoard.kt) | Cell descriptions, geometry and available actions |
| [BoardSnapshot](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/BoardSnapshot.kt) | Data for eight specialized Android renderers |

## Reproduce a position

From the repository root, run `./gradlew :engine:jvmTest` with JDK 17.
A [game description](src/commonMain/kotlin/name/boyle/chris/sgtpuzzles/engine/Loopy.kt)
lets a test start from fixed clues without running the generator.

```kotlin
val board = Midend.fromGameId(Loopy, "4x4t0:31a1a2a02a2b3a3")
val text = board.serialise().serialise()
val restored = Midend.fromSave(Loopy, SgtpSave.parse(text))
```

A Game ID describes a starting board. A save also records the move
history. Keep each mutable `Midend` confined to one session. See the
[Android integration notes](../docs/ARCHITECTURE.md) for the handoff
between a worker and a live board.
