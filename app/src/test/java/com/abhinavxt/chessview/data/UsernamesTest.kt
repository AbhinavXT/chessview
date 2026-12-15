package com.abhinavxt.chessview.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernamesTest {
    @Test fun normaliseTrimsAndLowercases() = assertEquals("hikaru", normalise("  Hikaru\n"))

    @Test fun validNamesAccepted() {
        assertTrue(isValid(normalise("Hikaru")))
        assertTrue(isValid("a_b-1"))
        assertTrue(isValid("a".repeat(25)))
    }

    @Test fun invalidNamesRejected() {
        for (s in listOf("ab", "a".repeat(26), "a/b", "a b", "../x", "", "a?b", "Hikaru")) assertFalse(s, isValid(s))
    }
}
