package com.example.notekeeper

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.MainAppActivity
import com.example.notekeeper.ui.auth.CreateAccountActivity
import com.example.notekeeper.ui.auth.SignInActivity
import com.example.notekeeper.ui.theme.applySystemBarsPadding

/**
 * Launcher: Lume Bank welcome screen leading to Create Account or Sign In. A saved session
 * (SharedPreferences) skips straight to the app; MainAppActivity checks the user still exists.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        AppPrefs(this).sessionUserId?.let { userId ->
            startActivity(Intent(this, MainAppActivity::class.java).putExtra(MainAppActivity.EXTRA_USER_ID, userId))
            finish()
            return
        }

        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.welcomeRoot).applySystemBarsPadding()

        bindFeature(R.id.featureInterest, R.drawable.ic_savings, "4.0% p.a. interest, credited every day")
        bindFeature(R.id.featureChat, R.drawable.ic_sparkle, "Pay, save and split bills by chatting")
        bindFeature(R.id.featureCard, R.drawable.ic_card, "Virtual Visa card with PayLater at 0%")

        findViewById<View>(R.id.btnGetStarted).setOnClickListener {
            startActivity(Intent(this, CreateAccountActivity::class.java))
        }
        findViewById<View>(R.id.btnSignIn).setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }
    }

    private fun bindFeature(rowId: Int, icon: Int, text: String) {
        val row = findViewById<View>(rowId)
        row.findViewById<ImageView>(R.id.featureIcon).setImageResource(icon)
        row.findViewById<TextView>(R.id.featureText).text = text
    }
}
