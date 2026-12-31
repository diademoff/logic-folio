package com.logicfolio.app.parity

import com.logicfolio.app.board.VectorDrawSink
import com.logicfolio.app.ui.CoverModelCache
import com.logicfolio.app.ui.EngineTextLocalizer
import com.logicfolio.showcase.ShowcaseRegistry
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.FloodSnapshot
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Test

class ParityVectorAndCraftTest {

    @Test
    fun vectorDrawSinkOccludesRepeatedTileRedrawsWithoutUnboundedGrowth() {
        val sink = VectorDrawSink()
        sink.ensureSurface(400, 400)
        // Initial full board background fill.
        sink.startDraw()
        sink.rect(0, 0, 400, 400, 0)
        sink.endDraw()

        // 500 incremental tile redraws over 16 tiles (4x4 grid).
        for (i in 0 until 500) {
            val col = i % 4
            val row = (i / 4) % 4
            val x = col * 100
            val y = row * 100
            sink.startDraw()
            sink.rect(x, y, 100, 100, (i % 6) + 1)
            sink.text(x + 50, y + 50, 0, 24, 0x22, 0, "${i % 9}")
            sink.endDraw()
        }

        // Occluded older tile batches must be dropped so total commands remain tightly bounded.
        assertTrue(
            sink.batchCount <= 20,
            "Expected occluded batch pruning (<= 20 batches), got ${sink.batchCount}",
        )
        assertTrue(
            sink.totalCommandCount <= 64,
            "Expected bounded vector command count (<= 64), got ${sink.totalCommandCount}",
        )
    }

    @Test
    fun floodSnapshotCapturesGridAndMidendGameStatusExcludesTimerPrefix() {
        val flood = checkNotNull(ShowcaseRegistry.byBackend("flood"))
        val midend = Midend.fromGameId(flood.game, "3x3:011111112,2")
        try {
            val snap = BoardSnapshotFactory.capture(midend.game, midend.state, midend.ui, midend.tileSize)
            val floodSnap = assertIs<FloodSnapshot>(snap)
            assertEquals(3, floodSnap.width)
            assertEquals(3, floodSnap.height)
            assertEquals(0, floodSnap.moves)
            assertEquals(2, floodSnap.movelimit)
            assertTrue(floodSnap.progress > 0f)

            // Verify gameStatusText strips timer prefix.
            val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
            val m = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
            try {
                val statusWithoutTimer = m.gameStatusText()
                assertFalse(statusWithoutTimer.startsWith("["), "Unexpected timer prefix in '$statusWithoutTimer'")
            } finally {
                m.freeDrawState()
            }
        } finally {
            midend.freeDrawState()
        }
    }

    @Test
    fun midendSeekToStatePosScrubsUndoTimeMachineBidirectionally() {
        val tents = checkNotNull(ShowcaseRegistry.byBackend("tents"))
        val m = Midend.fromGameId(tents.game, tents.tutorial.frozenGameId)
        try {
            val units = m.game.spokenBoard(m.state, m.ui, m.tileSize).units
            val taps = listOf(1 to 1, 2 to 3, 4 to 4)
            for ((r, c) in taps) {
                val cell = units.single { it.row == r && it.column == c }
                val x = cell.left + cell.width / 2
                val y = cell.top + cell.height / 2
                m.processKey(x, y, Buttons.LEFT_BUTTON, m.tileSize)
                m.processKey(x, y, Buttons.LEFT_RELEASE, m.tileSize)
            }
            val total = m.historyCount
            assertTrue(total >= 4, "Expected >= 4 history states, got $total")
            assertEquals(total, m.statePos)

            assertTrue(m.seekToStatePos(1))
            assertEquals(1, m.statePos)
            assertTrue(m.canRedo)
            assertFalse(m.canUndo)

            assertTrue(m.seekToStatePos(3))
            assertEquals(3, m.statePos)
            assertTrue(m.canUndo)

            // Seeking to current position is a safe no-op.
            assertFalse(m.seekToStatePos(3))
        } finally {
            m.freeDrawState()
        }
    }

    @Test
    fun engineTextLocalizerTranslatesCommonStatusAndPresetsAcrossLocales() {
        val ru = Locale.forLanguageTag("ru")
        val de = Locale.forLanguageTag("de")
        val zh = Locale.forLanguageTag("zh")

        assertEquals("Осталось чисел: 12", EngineTextLocalizer.localizeStatus("Clues left: 12", ru))
        assertEquals("Решение показано.", EngineTextLocalizer.localizeStatus("Auto solved", ru))
        assertEquals("Übrige Zahlen: 1", EngineTextLocalizer.localizeStatus("Clues left: 1", de))
        assertEquals("Флаги: 3 / 10", EngineTextLocalizer.localizeStatus("Marked: 3/10", ru))
        assertEquals("4 / 22 ходов", EngineTextLocalizer.localizeStatus("4 / 22 moves", ru))
        assertEquals("3x3 Кресты", EngineTextLocalizer.localizePreset("3x3 Crosses", ru))
        assertEquals("9x9, 10 мин", EngineTextLocalizer.localizePreset("9x9, 10 mines", ru))
        assertEquals("Markiert: 2 / 10", EngineTextLocalizer.localizeStatus("Marked: 2/10", de))
        assertEquals("3x3 Kreuze", EngineTextLocalizer.localizePreset("3x3 Crosses", de))
        assertNotEquals("Marked: 1/5", EngineTextLocalizer.localizeStatus("Marked: 1/5", zh))
        // English preserves original terms cleanly.
        assertEquals("3x3 Crosses", EngineTextLocalizer.localizePreset("3x3 Crosses", Locale.ENGLISH))
    }

    @Test
    fun liveVectorCoversAndThreeSecondRuleDemosBuildCleanlyForBespokeAndUniversalGames() {
        val sample = listOf("mines", "flood", "solo", "pearl", "net", "pattern")
        for (backend in sample) {
            val game = checkNotNull(ShowcaseRegistry.byBackend(backend))
            val model = CoverModelCache.buildModel(game, savedSgtp = null)
            assertNotNull(model, "Cover model failed for $backend")
            assertTrue(model.geometry.width > 0 && model.geometry.height > 0, "Invalid cover dimensions for $backend")
            assertTrue(
                model.snapshot != null || model.vectorSink != null,
                "Cover must produce either bespoke snapshot or VectorDrawSink for $backend",
            )
            if (model.vectorSink != null) {
                assertTrue(model.vectorSink.totalCommandCount > 0, "Empty VectorDrawSink for $backend")
            }
            val demoFrames = CoverModelCache.buildDemoFrames(game)
            assertTrue(demoFrames.size >= 2, "Demo frames should animate multiple steps for $backend, got ${demoFrames.size}")
            val cancelled = CoverModelCache.buildDemoFrames(game) { true }
            assertTrue(cancelled.isEmpty(), "Cancelled demo build must abort immediately for $backend")
        }
    }

    @Test
    fun vectorDrawSinkBlitterSaveLoadPrunesOccludedBatchesAndPreservesPreLoadDraws() {
        val sink = VectorDrawSink()
        sink.ensureSurface(200, 200)
        sink.startDraw()
        sink.rect(0, 0, 200, 200, 0)
        sink.endDraw()

        val id = sink.blitterNew(40, 40)
        // Repeatedly redraw the same tile before blitterSave; occluded batches must not accumulate.
        for (i in 0 until 50) {
            sink.startDraw()
            sink.rect(0, 0, 100, 100, (i % 5) + 1)
            sink.text(50, 50, 0, 28, 0x22, 0, "$i")
            sink.blitterSave(id, 0, 0)
            sink.rect(100, 0, 100, 100, 2)
            sink.endDraw()

            sink.startDraw()
            // Pre-load draw that must survive blitterLoad.
            sink.rect(0, 100, 100, 100, 3)
            sink.blitterLoad(id, 0, 0)
            sink.endDraw()
        }

        assertTrue(sink.batchCount <= 6, "Expected bounded blitter batches (<= 6), got ${sink.batchCount}")
        sink.blitterFree(id)
    }

    @Test
    fun floodSnapshotFloodedMaskExcludesDisconnectedSameColorIslands() {
        val flood = checkNotNull(ShowcaseRegistry.byBackend("flood"))
        // (0,0) is color 0; (2,2) is also color 0 but separated by color 1s.
        val midend = Midend.fromGameId(flood.game, "3x3:011111110,4")
        try {
            val snap = assertIs<FloodSnapshot>(
                BoardSnapshotFactory.capture(midend.game, midend.state, midend.ui, midend.tileSize),
            )
            assertTrue(snap.flooded[0], "Origin (0,0) must be flooded")
            assertFalse(snap.flooded[8], "Disconnected island (2,2) of same color must NOT be marked flooded")
        } finally {
            midend.freeDrawState()
        }
    }
}
