package com.example.notekeeper.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.notekeeper.R
import com.example.notekeeper.data.db.UserRepository
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.theme.applySystemBarsPadding
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SignInActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)
        findViewById<View>(R.id.signInRoot).applySystemBarsPadding(includeIme = true)

        val prefs = AppPrefs(this)
        val tilEmail = findViewById<TextInputLayout>(R.id.tilEmail)
        val tilPassword = findViewById<TextInputLayout>(R.id.tilPassword)
        val remember = findViewById<MaterialCheckBox>(R.id.cbRememberMe)
        val button = findViewById<View>(R.id.btnSignIn)

        if (savedInstanceState == null && prefs.lastEmail.isNotEmpty()) {
            tilEmail.editText?.setText(prefs.lastEmail)
            tilPassword.editText?.requestFocus()
        }
        remember.isChecked = prefs.rememberMe

        val email = ValidatedField(tilEmail, AuthRules::email)
        val password = ValidatedField(tilPassword, AuthRules::password)
        val repo = UserRepository(this)

        val submit = {
            val results = listOf(email.validate(), password.validate())
            if (results.all { it } && button.isEnabled) {
                button.isEnabled = false // hashing takes a moment; block double taps
                lifecycleScope.launch {
                    val user = withContext(Dispatchers.IO) { repo.authenticate(email.text, password.text) }
                    button.isEnabled = true
                    if (user == null) {
                        // Same message for unknown email and wrong password, so it doesn't reveal which accounts exist.
                        tilPassword.error = "Email or password is incorrect"
                    } else {
                        prefs.lastEmail = user.email
                        prefs.rememberMe = remember.isChecked
                        enterMainApp(user, remember.isChecked)
                    }
                }
            }
        }

        button.setOnClickListener { submit() }
        findViewById<TextInputLayout>(R.id.tilPassword).editText?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        val forgot = findViewById<View>(R.id.btnForgot)
        forgot.setOnClickListener {
            tilPassword.error = null
            val typed = email.text
            val problem = if (typed.isEmpty()) "Enter your email, then tap Forgot password" else AuthRules.email(typed)
            if (problem != null) {
                tilEmail.error = problem
                tilEmail.editText?.requestFocus()
                return@setOnClickListener
            }
            if (!forgot.isEnabled) return@setOnClickListener
            forgot.isEnabled = false
            lifecycleScope.launch {
                val lookup = try {
                    Result.success(withContext(Dispatchers.IO) { repo.findByEmail(typed) })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("SignIn", "Could not look up account for password reset", e)
                    Result.failure(e)
                }
                forgot.isEnabled = true
                val user = lookup.getOrElse {
                    showMessage("Couldn't check this email right now. Try again.")
                    return@launch
                }
                if (user == null) {
                    tilEmail.error = "No Lume Bank account uses this email. Check the spelling, or create an account."
                    return@launch
                }
                ResetPasswordDialog.show(this@SignInActivity, user.email, repo) { updated ->
                    prefs.lastEmail = updated.email
                    tilEmail.editText?.setText(updated.email)
                    tilPassword.editText?.text = null
                    tilPassword.editText?.requestFocus()
                    showMessage("Password updated. Sign in with your new password.")
                }
            }
        }
        findViewById<View>(R.id.btnGoToCreate).setOnClickListener {
            startActivity(Intent(this, CreateAccountActivity::class.java))
            finish()
        }
        bindSocialButtons()

        findViewById<View>(R.id.btnBiometric).setOnClickListener { view ->
            if (!view.isEnabled) return@setOnClickListener
            val userId = prefs.biometricUserId
            if (userId == null) {
                showMessage("Biometric sign-in is off. Sign in with your password, then turn it on in Profile.")
                return@setOnClickListener
            }
            BiometricSignIn.problemMessage(this)?.let { showMessage(it); return@setOnClickListener }
            view.isEnabled = false
            lifecycleScope.launch {
                val user = withContext(Dispatchers.IO) { repo.findById(userId) }
                view.isEnabled = true
                if (user == null) {
                    // The account was removed; don't keep offering it.
                    prefs.biometricUserId = null
                    showMessage("That account is no longer on this phone. Sign in with your email and password.")
                    return@launch
                }
                BiometricSignIn.prompt(
                    this@SignInActivity,
                    title = "Sign in to Lume Bank",
                    subtitle = user.email,
                    onSuccess = {
                        prefs.lastEmail = user.email
                        prefs.rememberMe = remember.isChecked
                        enterMainApp(user, remember.isChecked)
                    },
                    onError = { showMessage(it) },
                )
            }
        }
    }

    private fun showMessage(text: String) {
        Snackbar.make(findViewById(android.R.id.content), text, Snackbar.LENGTH_LONG).setTextMaxLines(3).show()
    }
}
