# Architecture

The rules and the drawing code meet at a board position. A move changes the
engine state. A theme switch, a zoom gesture or an animation must leave that
position and its undo history intact.

## Module boundaries

```text
:app ──→ :core:showcase-api ──→ :engine
  └───────────────────────────→ :engine
```

- [`:engine`](../engine/README.md) contains the rules for 40 games, generators,
  solvers, `Midend`, portable saves and drawing contracts. It targets the
  JVM and requires no native code.
- [`:core:showcase-api`](../core/showcase-api/src/commonMain/kotlin/com/logicfolio/showcase/)
  connects games to palettes, catalog entries, input modes, gestures,
  text keys and playable lessons.
- [`:app`](../app/src/main/kotlin/com/logicfolio/app/) owns Android lifecycle
  events, navigation, Compose UI, drawing surfaces, feedback and storage.

The first two modules cannot import Android, Compose or generated Android
resources. [The layer checks](../tools/ci/check_layers.py) enforce these
boundaries, color token use and size limits. `make ci` checks the merged
release manifest for network permissions as well.

## Opening a board

1. The gallery selects a game by backend name. For a daily challenge,
   the local date selects the game and contributes to the seed. The
   selected date travels with the route.
2. [SessionLoader](../app/src/main/kotlin/com/logicfolio/app/session/SessionLoader.kt)
   validates dimensions and parameters, restores a save or calls
   `Midend.newGame` on a worker. It cancels the last request and checks
   the current token before accepting a result.
3. [PuzzleSessionController](../app/src/main/kotlin/com/logicfolio/app/session/PuzzleSessionController.kt)
   owns the live `Midend`. This object has mutable history, input and
   drawing state. Keep access serialized. Solving and the first Mines
   reveal use isolated copies so the worker cannot change a live game.
4. Save the session before navigation. Release the old draw state and
   buffers when the session closes.

A failed import leaves the active position intact. A successful import
opens a regular game. Imports check both the input size and the resulting
board geometry before allocating a backing surface.

## Input and history

[BoardGestureStateMachine](../core/showcase-api/src/commonMain/kotlin/com/logicfolio/showcase/BoardGestureStateMachine.kt)
tracks six states. A pending single touch can become a tap, long press or
drag. A second pointer cancels the current stroke and starts pinch and pan.
After a pinch, the remaining finger cannot accidentally play a move. A
second pinch can start before all pointers lift.

Each pending long press has a token. A delayed timer cannot act on a later
touch that reuses the same pointer ID. Drag painting and native engine
drags keep separate input semantics.

[PaintStroke](../app/src/main/kotlin/com/logicfolio/app/session/PaintStroke.kt)
keeps the position from the start of a gesture. A canceled stroke restores
that position. A completed stroke groups the moves it actually made so a
single Undo reverses the gesture.

## Drawing and accessibility

[PuzzleBoardCanvas](../app/src/main/kotlin/com/logicfolio/app/board/PuzzleBoardCanvas.kt)
has two rendering paths.

- Mines, Loopy, Bridges, Net, Solo, Tents, Slant and Galaxies use typed
  snapshots and specialized vector renderers. Solo boards with Killer
  cages use the second path to draw cage outlines and sums.
- All remaining boards issue incremental `DrawSink` operations. A retained
  bitmap keeps unchanged tiles and supports saving and restoring regions.
  A palette maps engine color indices to the current theme.

Use the same tile size and board geometry for drawing, input and spoken
actions. The camera transforms the board and its accessibility bounds
together. The interface can mirror for Arabic while puzzle coordinates
stay fixed. [SpokenBoardDiff](../app/src/main/kotlin/com/logicfolio/app/board/SpokenBoardDiff.kt)
matches grid positions or bounds across moves to identify visual feedback.

## Saves and tutorials

[FolioStorage](../app/src/main/kotlin/com/logicfolio/app/storage/FolioStorage.kt)
stores regular games separately from daily challenges. A session combines
portable `.sgtp` text with local metadata for elapsed time, stroke groups,
scoring and the challenge date. Save requests are ordered per slot so an
older delayed write cannot overwrite a newer flush.

[TutorialSessionController](../app/src/main/kotlin/com/logicfolio/app/tutorial/TutorialSessionController.kt)
opens a fixed Game ID. Lessons can explain a rule, ask for a move and
then let the player finish freely. A lesson can skip a phase when the
step allows it. Tests check the guided actions and the path to completion.

See [Contributing](../CONTRIBUTING.md) for focused checks and
[Performance](PERFORMANCE.md) for measurements on a device.
