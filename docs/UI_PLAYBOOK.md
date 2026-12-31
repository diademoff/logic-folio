# Interface playbook

Use this checklist when changing a screen or reviewing a pull request.
The [design guide](DESIGN.md) covers color, typography and motion.

## Gallery

- One tap on the daily challenge opens today’s board. The card and its
  Play label share one click action. On narrow screens the label can sit
  below the summary.
- The category row scrolls horizontally. Check All, Deduction, Loops &
  Links, Numbers, Regions and Spatial in both reading directions.
- Tap a cover or its caption to play. Hold the cover for a silent demo.
  Open the lesson from the game or use the tutorial accessibility action
  on the cover. Check the saved game dot and the spoken progress label.
- Settings covers language, theme, dynamic color on supported devices,
  haptics, sound and reduced motion. Verify changes in the open screen
  and again after restarting the app.

See [GalleryScreen](../app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt)
and [SettingsSheet](../app/src/main/kotlin/com/logicfolio/app/ui/SettingsSheet.kt).

## Playing a game

| Control | Expected behavior |
| --- | --- |
| Back | Dismiss the active dialog or return to the gallery with progress saved. |
| Preset | Show a readable size and difficulty. Commit a new choice only when the player applies it. |
| Tutorial | Open the lesson and return to the active game without replacing its board. |
| Puzzle menu | Offer the applicable actions for a new game, restart, configuration, sharing, tutorial and solution. |
| Board | Route taps, long presses and drags through the current camera transform. Pinching must cancel any pending move. |
| Reset zoom | Fit the board to the viewport while zoomed. Hide the control during generation. |
| Undo and Redo | Traverse a completed stroke as one move. Follow the actual history when enabling each control. |
| Mode and Hint | Offer supported actions only. Disable actions that would modify an ended game. |
| Finish banner | Offer another puzzle on a win. Offer Undo on a loss when a move is available. |

Use [PlayScreen](../app/src/main/kotlin/com/logicfolio/app/ui/PlayScreen.kt)
for screen behavior and [PlayChrome](../app/src/main/kotlin/com/logicfolio/app/ui/PlayChrome.kt)
for the surrounding controls. Exercise long text, landscape orientation,
the Solo keypad and narrow windows. The board and the focused action must
remain reachable when controls wrap.

## Sharing

**Copy Game ID** shares a starting position. **Copy Save** includes history.
Loading valid text opens a regular board. Keep the previous position on
invalid input and show an actionable error. Check that long input, keyboard
navigation and a second Load press do not start a second request.

## Guided play

1. **Explain.** Present one rule and a single action to continue. Leave
   board controls inactive until the player acknowledges the rule.
2. **Ask.** Highlight the relevant board positions and accept the intended
   actions. Give a gentle cue after a misplaced tap.
3. **Free finish.** Let the player finish the small board, undo or reset.
   A step without a question may go straight here.
4. **Complete.** Offer to play the full game. Back and Skip respect the
   route that opened the lesson.

See [TutorialScreen](../app/src/main/kotlin/com/logicfolio/app/ui/TutorialScreen.kt)
and the [lesson controller](../app/src/main/kotlin/com/logicfolio/app/tutorial/TutorialSessionController.kt).

## Review a change

Run `./gradlew :app:testDebugUnitTest`. Start with
[NavigationAndControlsTest](../app/src/test/kotlin/com/logicfolio/app/NavigationAndControlsTest.kt)
and [VisualQaAndInteractionTest](../app/src/test/kotlin/com/logicfolio/app/VisualQaAndInteractionTest.kt).
Check the corresponding layout, session and accessibility tests for the
screen you touched. Use a valid game position for each screenshot. Ensure
clues, marks, victory state and available controls agree.
