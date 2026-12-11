package com.example.notekeeper.ui.auth

import android.content.DialogInterface
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.notekeeper.R
import com.example.notekeeper.data.User
import com.example.notekeeper.data.db.ResetResult
import com.example.notekeeper.data.db.UserRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Forgot password?" step two: the email is known to have an account, so the user picks a new
 * password. Only the password changes; the account keeps its balance and transactions.
 * The demo has no email server, so the new password is set here instead of through a mailed link.
 */
object ResetPasswordDialog {

    private const val TAG = "ResetPassword"

    fun show(activity: AppCompatActivity, email: String, repo: UserRepository, onReset: (User) -> Unit) {
        val view = activity.layoutInflater.inflate(R.layout.dialog_reset_password, null)
        view.findViewById<TextView>(R.id.tvResetFor).text =
            "For $email. Your balance and transactions stay the same."
        val tilNew = view.findViewById<TextInputLayout>(R.id.tilNewPassword)
        val tilConfirm = view.findViewById<TextInputLayout>(R.id.tilConfirmPassword)
        val newPassword = ValidatedField(tilNew, AuthRules::newPassword)
        val confirm = ValidatedField(tilConfirm) { AuthRules.confirmPassword(newPassword.text, it) }

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Set a new password")
            .setView(view)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save password", null) // set below so a failed check keeps the dialog open
            .create()

        val save = save@{
            val button = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            val valid = listOf(newPassword.validate(), confirm.validate()).all { it }
            if (!valid || !button.isEnabled) return@save
            button.isEnabled = false // hashing takes a moment; block double taps
            activity.lifecycleScope.launch {
                val result = try {
                    withContext(Dispatchers.IO) { repo.resetPassword(email, newPassword.text) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not save new password", e)
                    null
                }
                button.isEnabled = true
                when (result) {
                    is ResetResult.Success -> {
                        dialog.dismiss()
                        onReset(result.user)
                    }
                    ResetResult.SameAsCurrent ->
                        tilNew.error = "That's already your password. Sign in with it, or choose a different one."
                    ResetResult.NoAccount ->
                        tilNew.error = "This account no longer exists. Go back and create an account."
                    null -> tilNew.error = "Couldn't save your new password. Try again."
                }
            }
        }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { save() }
            tilNew.editText?.requestFocus()
        }
        tilConfirm.editText?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { save(); true } else false
        }
        dialog.show()
    }
}
