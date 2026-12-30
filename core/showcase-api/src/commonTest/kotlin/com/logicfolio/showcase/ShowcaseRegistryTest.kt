package com.logicfolio.showcase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.PortedGames

class ShowcaseRegistryTest {
    @Test
    fun secondaryDragLabelsMatchTheOperation() {
        fun label(backend: String) = requireNotNull(ShowcaseRegistry.byBackend(backend)).secondaryActionLabelKey.value
        assertEquals("action_pencil", label("map"))
        assertEquals("action_slide_back", label("signpost"))
        assertEquals("action_clear", label("rect"))
    }


    @Test
    fun `showcase registry matches full 40-game engine exactly`() {
        assertEquals(40, ShowcaseRegistry.all.size)
        assertEquals(
            PortedGames.all.map { it.backendName }.toSet(),
            ShowcaseRegistry.all.map { it.backendName }.toSet(),
        )
    }

    @Test
    fun `all 40 interactive mini-tutorials pass exhaustive liveness verification`() {
        for (item in ShowcaseRegistry.all) {
            TutorialLivenessVerifier.verify(item.game, item.tutorial)
        }
    }

    @Test
    fun `warm paper palettes map every game cleanly in light and dark modes`() {
        for (item in ShowcaseRegistry.all) {
            val light = item.paletteMapper.resolve(item.game, isDark = false)
            val dark = item.paletteMapper.resolve(item.game, isDark = true)
            assertTrue(light.size > 0, "light palette non-empty for ${item.backendName}")
            assertTrue(dark.size > 0, "dark palette non-empty for ${item.backendName}")
            assertNotEquals(light.surfaceArgb, dark.surfaceArgb)
            assertNotEquals(light.inkArgb, light.surfaceArgb)
            assertNotEquals(dark.inkArgb, dark.surfaceArgb)
        }
    }

    @Test
    fun `daily seed is deterministic and distinct across dates and games`() {
        val a1 = DailySeed.forDate("mines", "2026-12-29")
        val a2 = DailySeed.forDate("mines", "2026-12-29")
        val b = DailySeed.forDate("mines", "2026-12-30")
        val c = DailySeed.forDate("loopy", "2026-12-29")
        assertEquals(a1, a2)
        assertNotEquals(a1, b)
        assertNotEquals(a1, c)
        val m1 = Midend.newGame(ShowcaseRegistry.byBackend("slant")!!.game, "5x5", a1)
        val m2 = Midend.newGame(ShowcaseRegistry.byBackend("slant")!!.game, "5x5", a2)
        assertEquals(m1.id(), m2.id())
    }
}
