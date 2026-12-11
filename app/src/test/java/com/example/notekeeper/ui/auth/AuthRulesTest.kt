package com.example.notekeeper.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthRulesTest {

    @Test
    fun confirmPassword_emptyAsksToRetype() {
        assertEquals("Type the new password again", AuthRules.confirmPassword("newpass456", ""))
    }

    @Test
    fun confirmPassword_mismatchIsAnError() {
        assertEquals("Passwords don't match", AuthRules.confirmPassword("newpass456", "newpass457"))
    }

    @Test
    fun confirmPassword_matchIsValid() {
        assertNull(AuthRules.confirmPassword("newpass456", "newpass456"))
    }
}
