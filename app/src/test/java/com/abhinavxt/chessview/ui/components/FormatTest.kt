package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.data.insights.EndReason
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FormatTest {
    @Before fun locale() = Locale.setDefault(Locale.UK)

    private val noon = LocalDate.of(2025, 12, 31).atTime(12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    @Test fun dates() {
        assertEquals("31 Dec 2025", formatDate(noon))
        assertEquals("December 2025", formatMonth(noon))
    }

    @Test fun delta() {
        assertEquals("+8", formatDelta(8))
        assertEquals("−6", formatDelta(-6))
        assertEquals("±0", formatDelta(0))
        assertEquals("", formatDelta(null))
    }

    @Test fun accuracy() {
        assertEquals("84%", formatAccuracy(83.6))
        assertEquals("–", formatAccuracy(null))
    }

    @Test fun endReasonLabel() = assertEquals("50-move rule", EndReason.FiftyMove.label())
}
