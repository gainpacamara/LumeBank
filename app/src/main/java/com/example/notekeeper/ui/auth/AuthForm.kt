package com.example.notekeeper.ui.auth

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.util.Patterns
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.notekeeper.R
import com.example.notekeeper.data.User
import com.example.notekeeper.data.db.SocialResult
import com.example.notekeeper.data.db.UserRepository
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.MainAppActivity
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Validates a field on blur and on submit; clears the error as soon as the user edits it. */
class ValidatedField(private val layout: TextInputLayout, private val rule: (String) -> String?) {
    private var touched = false

    init {
        val edit = layout.editText!!
        edit.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && edit.text?.isNotEmpty() == true) {
                touched = true
                validate()
            }
        }
        edit.doAfterTextChanged { if (touched || layout.error != null) layout.error = null }
    }

    val text: String get() = layout.editText?.text?.toString()?.trim().orEmpty()

    fun validate(): Boolean {
        val message = rule(text)
        layout.error = message
        return message == null
    }
}

object AuthRules {
    fun name(value: String): String? = when {
        value.isEmpty() -> "Enter your full name"
        value.length < 3 -> "Name looks too short"
        else -> null
    }

    fun email(value: String): String? = when {
        value.isEmpty() -> "Enter your email"
        !Patterns.EMAIL_ADDRESS.matcher(value).matches() -> "Enter a valid email, like aisyah@gmail.com"
        else -> null
    }

    fun newPassword(value: String): String? = when {
        value.length < 8 -> "Use at least 8 characters"
        value.none { it.isLetter() } || value.none { it.isDigit() } -> "Include at least one letter and one number"
        else -> null
    }

    fun password(value: String): String? = if (value.isEmpty()) "Enter your password" else null

    fun confirmPassword(password: String, confirm: String): String? = when {
        confirm.isEmpty() -> "Type the new password again"
        confirm != password -> "Passwords don't match"
        else -> null
    }

    /** "aisyah.rahman@gmail.com" becomes "Aisyah Rahman". */
    fun nameFromEmail(email: String): String =
        email.substringBefore('@')
            .split('.', '_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.lowercase().replaceFirstChar { it.uppercase() } }
}

/**
 * Opens the signed-in app for [user]. With [remember] the session is saved, so the next launch
 * skips the welcome screen until the user logs out.
 */
fun Activity.enterMainApp(user: User, remember: Boolean) {
    AppPrefs(this).sessionUserId = if (remember) user.id else null
    startActivity(
        Intent(this, MainAppActivity::class.java)
            .putExtra(MainAppActivity.EXTRA_USER_ID, user.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
}

/**
 * What to say after a Google / Apple / Facebook sign-in. A provider email that already has an
 * account opens that account, which surprises someone who pressed the button on Create Account,
 * so that case says so. Kept short: Android cuts toasts off after two lines.
 */
fun socialSignInMessage(providerLabel: String, created: Boolean, fromCreateAccount: Boolean): String = when {
    created -> "Account created with $providerLabel"
    fromCreateAccount -> "This $providerLabel account is already registered, so we signed you in."
    else -> "Signed in with $providerLabel"
}

/**
 * Google / Apple / Facebook sign-in (Firebase Auth, see [SocialSignIn]). The provider's verified
 * identity is linked to a local SQLite account, then the app opens like a normal sign-in.
 * Must be called from onCreate: the Facebook flow registers for an activity result.
 */
fun AppCompatActivity.bindSocialButtons() {
    val activity = this
    val social = SocialSignIn(activity)
    val label = findViewById<TextView>(R.id.tvSocialLabel)
    val idleLabel = label.text
    val buttons = linkedMapOf(
        R.id.cardGoogle to SocialProvider.GOOGLE,
        R.id.cardApple to SocialProvider.APPLE,
        R.id.cardFacebook to SocialProvider.FACEBOOK,
    ).mapKeys { (id, _) -> findViewById<View>(id) }

    fun setBusy(provider: SocialProvider?) {
        buttons.keys.forEach {
            it.isEnabled = provider == null
            it.alpha = if (provider == null) 1f else 0.5f
        }
        label.text = provider?.let { "Connecting to ${it.label}…" } ?: idleLabel
    }

    fun showError(message: String) {
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG)
            .setTextMaxLines(4)
            .show()
    }

    buttons.forEach { (button, provider) ->
        button.setOnClickListener {
            if (provider == SocialProvider.APPLE && !SocialSignIn.APPLE_ENABLED) {
                showError("Sign in with Apple is coming soon. Use Google, Facebook or your email for now.")
                return@setOnClickListener
            }
            setBusy(provider)
            lifecycleScope.launch {
                try {
                    val identity = social.signIn(provider)
                    val result = withContext(Dispatchers.IO) {
                        UserRepository(activity).socialUser(identity.email, identity.name, identity.emailVerified)
                    }
                    when (result) {
                        is SocialResult.Success -> {
                            val prefs = AppPrefs(activity)
                            prefs.lastEmail = result.user.email
                            // Sign In has a "Keep me signed in" box; Create Account uses the saved choice.
                            val remember = findViewById<CheckBox?>(R.id.cbRememberMe)?.isChecked ?: prefs.rememberMe
                            val message = socialSignInMessage(
                                provider.label,
                                created = result.created,
                                fromCreateAccount = activity is CreateAccountActivity,
                            )
                            Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
                            enterMainApp(result.user, remember)
                        }
                        SocialResult.EmailInUse -> {
                            SocialSignIn.signOut(activity)
                            showError("${identity.email} already has a Lume Bank account. Sign in with your email and password.")
                        }
                    }
                } catch (e: SocialSignInException) {
                    if (!e.cancelled) showError(e.message.orEmpty())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("SocialSignIn", "${provider.label} sign-in failed", e)
                    showError("${provider.label} sign-in failed. Check your connection and try again.")
                } finally {
                    setBusy(null)
                }
            }
        }
    }
}
