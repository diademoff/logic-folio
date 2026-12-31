package com.logicfolio.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import name.boyle.chris.sgtpuzzles.engine.ConfigItem

class ConfigNumberTest {
    @Test
    fun localizedDecimalsAndPercentsPreserveTheIntendedValue() {
        fun check(name: String, raw: String, expected: String) {
            val text = ConfigItem.Text(name, raw, "id")
            assertEquals(text.copy(value = expected), text.forEngineInput())
            assertEquals(raw, text.value)
        }
        check("Barrier probability", "0,5", "0.5")
        check("Expansion factor", "\u0660\u066B\u0665", "0.5")
        check("Mines", "\u0661\u0669\u066A", "19%")
        check("Width", "\uFF11\uFF10", "10")
        check("No. of balls", "3-5", "3-5")
        val flag = ConfigItem.Bool("Ensure solubility", true)
        assertSame(flag, flag.forEngineInput())
    }
}
