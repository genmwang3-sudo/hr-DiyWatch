package com.thrall.band

import com.thrall.band.ble.DiagnosticLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticLogTest {
    @Test
    fun linesCarryATimestampAndStayInArrivalOrder() {
        val log = DiagnosticLog()
        log.append("LINK_PARAMS proto=2")

        val line = log.lines.value.single()

        assertTrue(line, line.matches(Regex("\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} LINK_PARAMS proto=2")))
    }

    @Test
    fun onlyTheNewestLinesAreKept() {
        val log = DiagnosticLog()
        repeat(130) { log.append("m${it + 1}") }

        val lines = log.lines.value

        assertEquals(120, lines.size)
        assertTrue(lines.first().endsWith(" m11"))
        assertTrue(lines.last().endsWith(" m130"))
    }

    @Test
    fun aCustomCapacityIsHonouredAndClearEmptiesTheLog() {
        val log = DiagnosticLog(capacity = 2)
        log.append("a")
        log.append("b")
        log.append("c")
        assertEquals(listOf("b", "c"), log.lines.value.map { it.substringAfterLast(' ') })

        log.clear()

        assertEquals(emptyList<String>(), log.lines.value)
    }
}
