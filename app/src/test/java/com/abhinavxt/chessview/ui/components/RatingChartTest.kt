package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.data.insights.RatingPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingChartTest {
    private fun pts(vararg r: Int) = r.mapIndexed { i, v -> RatingPoint(i.toLong(), v) }

    @Test fun empty() = assertTrue(chartPoints(emptyList(), 100f, 100f).isEmpty())

    @Test fun bounds() {
        val o = chartPoints(pts(100, 200, 150), 200f, 100f)
        assertEquals(0f, o.first().x, 0.001f)
        assertEquals(200f, o.last().x, 0.001f)
        assertEquals(100f, o[1].x, 0.001f)
        assertEquals(8f, o[1].y, 0.001f)   // max at 8% from top
        assertEquals(92f, o[0].y, 0.001f)  // min at 8% from bottom
        assertTrue(o.all { it.y in 0f..100f })
    }

    @Test fun singlePointCentred() {
        val o = chartPoints(pts(300), 200f, 100f).single()
        assertEquals(100f, o.x, 0.001f)
        assertEquals(50f, o.y, 0.001f)
    }

    @Test fun flatSeriesOnMiddleLine() {
        assertTrue(chartPoints(pts(300, 300, 300), 200f, 100f).all { it.y == 50f })
    }

    @Test fun sampling() {
        val s = sampleIndices(1000, 400, 123)
        assertTrue(s.size <= 402)
        assertEquals(0, s.first())
        assertEquals(999, s.last())
        assertTrue(123 in s)
        assertEquals((0 until 5).toList(), sampleIndices(5, 400, 2))
    }
}
