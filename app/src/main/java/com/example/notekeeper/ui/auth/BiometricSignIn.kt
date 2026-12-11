package com.example.notekeeper.ui.auth

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Fingerprint / face sign-in with the system BiometricPrompt.
 *
 * The prompt only answers "is this the phone's owner?". The account it opens is the one the user
 * switched on in Profile (stored in AppPrefs.biometricUserId); no password is stored. A real bank
 * would also unlock a Keystore key with a CryptoObject; this demo keeps it to the prompt.
 */
object BiometricSignIn {

    enum class Availability { READY, NOT_ENROLLED, UNSUPPORTED }

    fun availability(context: Context): Availability =
        when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Availability.READY
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Availability.NOT_ENROLLED
            else -> Availability.UNSUPPORTED
        }

    /** What to tell the user when the device can't do biometrics yet, or null when it can. */
    fun problemMessage(context: Context): String? = when (availability(context)) {
        Availability.READY -> null
        Availability.NOT_ENROLLED -> "Add a fingerprint or face in your phone's Settings first, then try again."
        Availability.UNSUPPORTED -> "This phone doesn't support fingerprint or face sign-in."
    }

    /**
     * Shows the system prompt. [onSuccess] runs after a recognised fingerprint or face; [onError]
     * gets a message for real failures, but not when the user simply backs out.
     */
    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                if (!cancelled) onError(errString.toString())
            }
            // onAuthenticationFailed (an unrecognised finger) is shown inside the prompt itself.
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .setNegativeButtonText("Use password")
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}
