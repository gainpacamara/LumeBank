package com.example.notekeeper.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PocketRulesTest {

    private val others = listOf(Pocket("a", "Travel Pocket", "", 0, 100))

    @Test
    fun nameMustBeFilledShortAndUnique() {
        assertEquals("Enter a name for the pocket", PocketRules.name("  ", others))
        assertEquals("You already have a pocket with this name", PocketRules.name(" travel pocket ", others))
        assertNotNull(PocketRules.name("x".repeat(31), others))
        assertNull(PocketRules.name("x".repeat(30), others))
        assertNull(PocketRules.name("Umrah Fund", others))
    }

    @Test
    fun targetMustBePositive() {
        assertNotNull(PocketRules.target(null))
        assertNotNull(PocketRules.target(0))
        assertNull(PocketRules.target(1))
    }
}
