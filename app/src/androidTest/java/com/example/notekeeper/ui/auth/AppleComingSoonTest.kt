package com.example.notekeeper.ui.auth

import android.app.Activity
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.notekeeper.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Until Apple sign-in is set up, its button explains that instead of failing.
 * Clicks views directly: Espresso 3.6.1 can't inject touches on the newest Android versions.
 */
@RunWith(AndroidJUnit4::class)
class AppleComingSoonTest {

    @Before
    fun onlyWhileAppleIsOff() = assumeFalse(SocialSignIn.APPLE_ENABLED)

    @Test
    fun signInShowsComingSoon() = tapAppleOn(SignInActivity::class.java)

    @Test
    fun createAccountShowsComingSoon() = tapAppleOn(CreateAccountActivity::class.java)

    private fun <A : Activity> tapAppleOn(screen: Class<A>) {
        ActivityScenario.launch(screen).use { scenario ->
            scenario.onActivity { it.findViewById<View>(R.id.cardApple).performClick() }
            Thread.sleep(1_000) // let the message slide in
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity {
                val message = it.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
                assertEquals(
                    "Sign in with Apple is coming soon. Use Google, Facebook or your email for now.",
                    message?.text?.toString(),
                )
                assertTrue(message.isShown)
                assertTrue("The button must stay usable", it.findViewById<View>(R.id.cardApple).isEnabled)
            }
        }
    }
}
