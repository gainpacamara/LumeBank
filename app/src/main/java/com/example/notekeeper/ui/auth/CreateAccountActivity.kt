package com.example.notekeeper.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.notekeeper.R
import com.example.notekeeper.data.db.RegisterResult
import com.example.notekeeper.data.db.UserRepository
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.theme.applySystemBarsPadding
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CreateAccountActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)
        findViewById<View>(R.id.createRoot).applySystemBarsPadding(includeIme = true)

        val name = ValidatedField(findViewById<TextInputLayout>(R.id.tilFullName), AuthRules::name)
        val email = ValidatedField(findViewById<TextInputLayout>(R.id.tilEmail), AuthRules::email)
        val password = ValidatedField(findViewById<TextInputLayout>(R.id.tilPassword), AuthRules::newPassword)

        val tilEmail = findViewById<TextInputLayout>(R.id.tilEmail)
        val button = findViewById<View>(R.id.btnCreateAccount)
        val repo = UserRepository(this)

        val submit = {
            // Run every rule so all problems show at once, not one per tap.
            val results = listOf(name.validate(), email.validate(), password.validate())
            if (results.all { it } && button.isEnabled) {
                button.isEnabled = false // hashing takes a moment; block double taps
                lifecycleScope.launch {
                    val result = withContext(Dispatchers.IO) { repo.register(name.text, email.text, password.text) }
                    button.isEnabled = true
                    when (result) {
                        is RegisterResult.Success -> {
                            AppPrefs(this@CreateAccountActivity).lastEmail = result.user.email
                            Toast.makeText(this@CreateAccountActivity, "Welcome to Lume Bank, ${name.text.substringBefore(' ')}", Toast.LENGTH_SHORT).show()
                            enterMainApp(result.user, remember = true)
                        }
                        RegisterResult.EmailTaken -> tilEmail.error = "An account with this email already exists. Sign in instead."
                    }
                }
            }
        }

        button.setOnClickListener { submit() }
        findViewById<TextInputLayout>(R.id.tilPassword).editText?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        findViewById<View>(R.id.avatarPicker).setOnClickListener {
            Toast.makeText(this, "You can add a profile photo after sign-up", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnGoToSignIn).setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
            finish()
        }
        bindSocialButtons()
    }
}
