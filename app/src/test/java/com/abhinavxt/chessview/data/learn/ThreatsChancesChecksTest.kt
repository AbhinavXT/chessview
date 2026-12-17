package com.abhinavxt.chessview.data.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreatsChancesChecksTest {
    private val threat = CHECKS.getValue(LessonId.ANSWER_THREATS)
    private val chance = CHECKS.getValue(LessonId.TAKE_CHANCES)

    // My rook on a1 (a8) is attacked by the enemy rook and attacks it back: I either take it or play a king move.
    private fun position(white: Boolean, answered: Boolean): LessonInput {
        val fen = "r3k3/8/8/8/8/8/8/R3K3 ${if (white) "w" else "b"} - - 0 1"
        val sans = when {
            white && answered -> "Rxa8+ Kd7 Ra7+ Kc6"
            white -> "Kd2 Rxa1 Kc3 Ra4"
            answered -> "Rxa1+ Kd2 Ra4 Kc3"
            else -> "Kd7 Rxa8 Kc7 Ra7+"
        }.split(' ')
        val good = if (white) 300 else -300
        val bad = if (white) -600 else 600
        return inputOf(sans, white = white, initialFen = fen,
            cp = { if (answered || it == 0) good else bad },
            best = if (white) mapOf(0 to "a1a8", 1 to "a8a1") else mapOf(0 to "a8a1", 1 to "a1a8"),
            pv = if (white) mapOf(1 to "a8a1 d2c3") else mapOf(1 to "a1a8 d2c3"))!!
    }

    @Test fun ignoringAThreatIsWrongForBothColours() {
        for (white in listOf(true, false)) {
            val v = threat.check(position(white, answered = false))
            assertTrue("$white $v", v.applicable && !v.success)
            assertEquals(listOf(0), v.evidence.map { it.ply })
            assertTrue(v.message, v.message.startsWith(if (white) "✗ 1. Kd2" else "✗ 1... Kd7"))
            assertTrue(v.message, v.message.endsWith("did not answer their threat of a piece."))
        }
    }

    @Test fun answeringAThreatIsRightForBothColours() {
        for (white in listOf(true, false)) {
            val v = threat.check(position(white, answered = true))
            assertTrue("$white $v", v.applicable && v.success)
            assertTrue(v.message, v.message.startsWith("✓ You did not ignore "))
            assertTrue(v.evidence.all { it.good } && v.evidence.size <= 2)
        }
    }

    @Test fun threatsNotApplicableWhenNothingIsThreatened() {
        assertFalse(threat.check(inputOf(SHUFFLED)!!).applicable)
    }

    // The opponent blunders on ply 1 (row 1 -> eval at row 2); mirrored for Black on ply 0.
    private fun chances(white: Boolean, taken: Boolean) = inputOf(DEVELOPED, white = white, cp = {
        when {
            white -> if (it < 2) 0 else if (it == 2 || taken) 800 else 0
            else -> if (it < 1) 0 else if (it == 1 || taken) -800 else 0
        }
    })!!

    @Test fun takingAChanceIsRightForBothColours() {
        for (white in listOf(true, false)) {
            val v = chance.check(chances(white, taken = true))
            assertTrue("$white $v", v.applicable && v.success)
            assertEquals("✓ 1 of 1 chances taken.", v.message)
            assertEquals(listOf(true), v.evidence.map { it.good })
        }
    }

    @Test fun missingAChanceIsWrongForBothColours() {
        for (white in listOf(true, false)) {
            val v = chance.check(chances(white, taken = false))
            assertTrue("$white $v", v.applicable && !v.success)
            assertTrue(v.message, v.message.startsWith("✗ 0 of 1 chances taken; ${if (white) "2. Nf3" else "1... e5"}"))
            assertEquals(listOf(false), v.evidence.map { it.good })
        }
    }

    @Test fun noChanceWhenTheOpponentPlaysWell() {
        assertFalse(chance.check(inputOf(DEVELOPED)!!).applicable)
    }
}
