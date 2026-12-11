package com.example.notekeeper.ui.auth

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import com.example.notekeeper.MainActivity
import com.example.notekeeper.data.prefs.AppPrefs

/**
 * Ends the session: forgets the saved sign-in and clears the task so Back can't return to the
 * signed-in screens. Balance and transactions stay in the database for the next sign-in.
 */
fun Activity.logOut() {
    AppPrefs(this).clearSession()
    SocialSignIn.signOut(this)
    startActivity(
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
    Toast.makeText(this, "You've been logged out", Toast.LENGTH_SHORT).show()
}
