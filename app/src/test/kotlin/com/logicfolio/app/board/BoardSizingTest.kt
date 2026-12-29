package com.logicfolio.app.board

import com.logicfolio.showcase.ShowcaseRegistry
import name.boyle.chris.sgtpuzzles.engine.Cube
import name.boyle.chris.sgtpuzzles.engine.Fifteen
import name.boyle.chris.sgtpuzzles.engine.Flip
import name.boyle.chris.sgtpuzzles.engine.Guess
import name.boyle.chris.sgtpuzzles.engine.Lightup
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.Net
import name.boyle.chris.sgtpuzzles.engine.Pegs
import name.boyle.chris.sgtpuzzles.engine.SameGame
import name.boyle.chris.sgtpuzzles.engine.SaveRecord
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardSizingTest {
    @Test
    fun rejectAnImportedHistoryThatWouldAllocateThousandsOfLargeGrids() {
        val initial = Midend.fromGameId(Fifteen, "84x84:" + (0 until 7056).joinToString(",")).serialise()
        val records = initial.records.map {
            if (it.key == "NSTATES" || it.key == "STATEPOS") SaveRecord(it.key, "10001") else it
        } + List(10_000) { SaveRecord("SOLVE", "S") }
        val save = SgtpSave.of(records)
        // Check the import budget only. Never allocate the replayed states in this test.
        assertThrows(BoardSizeException::class.java) { requireBoardFits(Fifteen, save) }
    }


    @Test
    fun countFlipMatricesOnRestartButNotOnEveryMove() {
        fun history(action: String) = SgtpSave.of(
            listOf(
                SaveRecord("GAME", Flip.name),
                SaveRecord("PARAMS", "64x64c"),
                SaveRecord("CPARAMS", "64x64c"),
                SaveRecord("NSTATES", "4"),
            ) + List(3) { SaveRecord(action, "") },
        )
        // Check the budget before decoding any of the four 16 MiB matrices.
        requireBoardFits(Flip, history("MOVE"))
        assertThrows(BoardSizeException::class.java) { requireBoardFits(Flip, history("RESTART")) }
    }

    @Test
    fun rejectBoardsThatCannotFitEvenAtMinimumTileSize() {
        for ((width, height) in listOf(1024 to 1024, 85 to 8, 8 to 85)) {
            val params = Mines.Params(width, height, 10, true, -1, -1)
            assertNull(Mines.validateParams(params, true))
            assertThrows(BoardSizeException::class.java) { requireBoardFits(Mines, params) }
            assertThrows(BoardSizeException::class.java) {
                computeCrispTileSize(Mines, params, Mines.Ui(), 1080)
            }
        }
    }

    @Test
    fun acceptBoardsJustInsideTheLimit() {
        val params = Mines.Params(84, 84, 10, true, -1, -1)
        requireBoardFits(Mines, params)
        val tile = computeCrispTileSize(Mines, params, Mines.Ui(), 2200)
        val size = Mines.computeSize(params, tile)
        assertTrue(size.width in 1..2048 && size.height in 1..2048)
    }

    @Test
    fun rejectDimensionsBeforeGenerationOrDescriptionParsing() {
        val params = Mines.Params(1024, 1024, 10, true, -1, -1)
        for (full in listOf(true, false)) {
            assertThrows(BoardSizeException::class.java) {
                requireBoardFits(Mines, Mines.encodeParams(params, full), full)
            }
        }
        val cube = (Cube.defaultParams() as Cube.Params).copy(d1 = 1024, d2 = 1024)
        assertThrows(BoardSizeException::class.java) { requireBoardFits(Cube, cube) }
    }

    @Test
    fun rejectAnIntOverflowThatProducesSmallPositivePixelDimensions() {
        val params = Fifteen.Params(536_870_912, 2)
        assertNull(Fifteen.validateParams(params, true))
        assertTrue(Fifteen.computeSize(params, 24).width in 1..2048)
        assertThrows(BoardSizeException::class.java) { requireBoardFits(Fifteen, params) }
    }

    @Test
    fun rejectGuessWhenTheSolutionRowWouldOverflowTheRowCount() {
        val text = "c6p4g2147483647Bm"
        for (full in listOf(true, false)) {
            assertThrows(BoardSizeException::class.java) { requireBoardFits(Guess, text, full) }
        }
        assertTrue(Guess.computeSize(Guess.decodeParams(text), 24).height > 2048)
    }

    @Test
    fun rejectFlipDescriptionsTooLargeToReloadBeforeGeneratingTheMatrix() {
        // The closest boards on either side of the record limit have 5,776 and 5,796 cells.
        requireBoardFits(Flip, "76x76c", full = true)
        requireBoardFits(Flip, "76x76", full = false)
        for (text in listOf("84x69c", "80x80c", "80x80r")) {
            val size = Flip.computeSize(Flip.decodeParams(text), 24)
            requireSurfaceFits(size.width, size.height)
            assertThrows(BoardSizeException::class.java) { requireBoardFits(Flip, text, full = true) }
        }
    }

    @Test
    fun checkBothSavedParameterSetsAndHistoryBeforeReplay() {
        val lesson = ShowcaseRegistry.all.first { it.game === Mines }.tutorial
        val save = Midend.fromGameId(Mines, lesson.frozenGameId).serialise()
        fun replacing(key: String, value: String) = SgtpSave.of(
            save.records.map { if (it.key == key) it.copy(value = value) else it },
        )
        requireBoardFits(Mines, save)
        val params = Mines.encodeParams(Mines.Params(1024, 1024, 10, true, -1, -1), true)
        for (key in listOf("PARAMS", "CPARAMS")) {
            assertThrows(BoardSizeException::class.java) { requireBoardFits(Mines, replacing(key, params)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            requireBoardFits(Mines, replacing("NSTATES", Int.MAX_VALUE.toString()))
        }
    }

    @Test
    fun oldSavesWithOmittedGenerationSettingsCanStillBeRestored() {
        val cases = listOf(
            Triple(Pegs, "5x5random", "5x5cross"),
            Triple(Mines, "2x10n1a", "2x10n2"),
            Triple(Net, "2x5wa", "2x5w"),
            Triple(Lightup, "2x2b90s0d0", "2x2b20s3d0"),
            Triple(SameGame, "5x5c2s2r", "5x5c2s2"),
        )
        for ((game, full, legacy) in cases) {
            val original = Midend.newGame(game, full, "42")
            requireBoardFits(game, original.id().substringBefore(':'), full = false)
            val oldSave = SgtpSave.of(original.serialise().records.map {
                if (it.key == "PARAMS") it.copy(value = legacy) else it
            })
            requireBoardFits(game, oldSave)
            assertEquals(original.id(), Midend.fromSave(game, oldSave).id())
        }
    }

    @Test
    fun everyPresetAndTutorialFitsTheSurfaceBudget() {
        for (entry in ShowcaseRegistry.all) {
            val game = entry.game
            val lesson = Midend.fromGameId(game, entry.tutorial.frozenGameId)
            requireBoardFits(game, entry.tutorial.frozenGameId.substringBefore(':'), full = false)
            requireBoardFits(game, game.defaultParams())
            for (preset in game.presets()) requireBoardFits(game, preset.params, full = true)
            val variants = game.presets().map { game.decodeParams(it.params) } + lesson.params + game.defaultParams()
            for (params in variants) {
                for (viewport in listOf(720, 1080, 2200)) {
                    val tile = computeCrispTileSize(game, params, lesson.ui, viewport)
                    val size = game.computeSize(params, lesson.ui, tile)
                    val label = "${game.name} ${game.encodeParams(params, true)} at $viewport px"
                    assertTrue(label, size.width in 1..2048 && size.height in 1..2048)
                    assertTrue(label, size.width.toLong() * size.height * 4 <= 16L * 1024 * 1024)
                }
            }
        }
    }
}
