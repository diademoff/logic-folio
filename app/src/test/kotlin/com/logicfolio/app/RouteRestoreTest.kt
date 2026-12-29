package com.logicfolio.app

import androidx.compose.runtime.saveable.SaverScope
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import org.junit.Test

class RouteRestoreTest {
    @Test
    fun restoringALessonKeepsTheOriginalBoardAndChallengeDate() {
        val scope = SaverScope { true }
        val game = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val daily = Route.Play(game, "2026-03-20")
        val regular = Route.Play(game)
        val routes = listOf(
            Route.Gallery,
            regular,
            daily,
            Route.Tutorial(game),
            Route.Tutorial(game, regular),
            Route.Tutorial(game, daily),
        )
        for (route in routes) {
            val encoded = with(Route.saver) { checkNotNull(scope.save(route)) }
            val restored = checkNotNull(Route.saver.restore(encoded))
            assertEquals(route, restored)
            assertEquals(route.back(), restored.back())
        }
        assertEquals(Route.Gallery, Route.saver.restore(arrayListOf("play", "unknown", "")))
    }
}
