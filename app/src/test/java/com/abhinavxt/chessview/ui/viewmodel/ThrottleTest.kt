package com.abhinavxt.chessview.ui.viewmodel

import org.junit.Assert.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThrottleTest {
    @Test fun burstIsCollapsedButFirstAndLastArrive() = runTest {
        val out = flow { for (i in 1..100) { emit(i); delay(10) } }.throttled(300).toList() // 1s burst
        assertEquals(1, out.first())
        assertEquals(100, out.last())
        assertEquals(true, out.size <= 5)
        assertEquals(true, currentTime <= 1_500L)
    }
}
