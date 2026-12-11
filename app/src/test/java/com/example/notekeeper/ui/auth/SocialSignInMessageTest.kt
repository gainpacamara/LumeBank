package com.example.notekeeper.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialSignInMessageTest {

    @Test
    fun newAccount() {
        assertEquals("Account created with Google", socialSignInMessage("Google", created = true, fromCreateAccount = true))
    }

    @Test
    fun existingAccountFromCreateAccountSaysItWasAlreadyRegistered() {
        assertEquals(
            "This Google account is already registered, so we signed you in.",
            socialSignInMessage("Google", created = false, fromCreateAccount = true),
        )
    }

    @Test
    fun existingAccountFromSignInIsAPlainSignIn() {
        assertEquals("Signed in with Google", socialSignInMessage("Google", created = false, fromCreateAccount = false))
    }

    /** Android cuts toasts off after two lines (about 34 characters each on a phone). */
    @Test
    fun everyMessageFitsInATwoLineToast() {
        for (provider in listOf("Google", "Apple", "Facebook")) {
            for (created in listOf(true, false)) {
                for (fromCreate in listOf(true, false)) {
                    val message = socialSignInMessage(provider, created, fromCreate)
                    assertTrue("$message is too long for a toast", message.length <= 68)
                }
            }
        }
    }
}
