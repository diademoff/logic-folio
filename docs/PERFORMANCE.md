# Performance budgets and profiling

Logic Folio targets smooth play at the display’s active refresh rate.
The 90 Hz and 120 Hz targets still need measurements on physical devices.
A passing build or an emulator recording cannot establish frame pacing
on a phone.

## Budgets

| Metric | 120 Hz target | 60 Hz target | Scenario |
| --- | --- | --- | --- |
| Frame time | P99 ≤ 8.3 ms | P99 ≤ 16.6 ms | Play, pan and zoom |
| Janky frames | < 1% | < 1% | Five minutes of gallery and play |
| Cold start to initial display | P90 ≤ 800 ms | P90 ≤ 1,200 ms | With a Baseline Profile installed |
| Warm start | ≤ 250 ms | ≤ 350 ms | Resume a saved game |
| Main thread work | ≤ 8 ms | ≤ 16 ms | No puzzle generation or file I/O on the UI thread |
| Generation cancellation | ≤ 150 ms | ≤ 150 ms | Cancel a running request |
| Save flush | ≤ 30 ms | ≤ 30 ms | Serialized write off the main thread |
| Draw allocations | 0 | 0 | Steady frames with retained bitmaps and paths |

At 90 Hz the display has about 11.1 ms per refresh. Record the active
mode during the run, including any rate changes.

## Reproduce a session

Use the non-debuggable `profileable` variant. It inherits release shrinking,
keeps readable symbols and uses the local debug key. Use a test device
or profile where the app can be installed with that key.

```sh
./gradlew :app:installProfileable
adb shell am start -W -n com.logicfolio.app/.MainActivity
adb shell dumpsys gfxinfo com.logicfolio.app reset
```

1. Record the device, Android version, build revision, display mode,
   compiler mode, thermal state and concurrent load.
2. Scroll the gallery, open a puzzle, play, pinch, undo and return.
   Include both a specialized renderer and a board with a retained bitmap.
   Use the same Game IDs and gestures in comparison runs.
3. Record the summary and frame timestamps. For a longer session, use
   a system trace to retain frames beyond the device’s rolling buffer.

```sh
adb shell dumpsys gfxinfo com.logicfolio.app
adb shell dumpsys gfxinfo com.logicfolio.app framestats
```

Report sample size, P95, P99, the worst frame and jank rate. Measure launch
separately. Include the installation and compilation state for cold starts.
Keep traces, device logs and screenshots outside Git.

## Investigate a slow frame

- Check whether a camera, feedback or timer update recomposes the whole
  screen. Read animation state as late as possible in the drawing pass.
- Reuse the backing surface and drawing paths. Look for large bitmap
  allocations during resize, rotation or a game switch.
- Confirm that generation, solving and imports run on a worker and that
  canceled tasks stop consuming resources.
- `MainActivity` requests the highest supported display mode at the current
  resolution. Verify the mode the device actually used.

For Compose stability reports, run
`./gradlew :app:compileReleaseKotlin -PcomposeMetrics=true`. Inspect the
output in `app/build/compose-metrics/` and `app/build/compose-reports/`.
Check the board, camera and toolbar parameters before changing stability
annotations.

Baseline Profile generation and device verification remain on the
[roadmap](../ROADMAP.md).
