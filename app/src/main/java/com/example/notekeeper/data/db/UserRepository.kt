package com.example.notekeeper.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.example.notekeeper.data.User
import com.example.notekeeper.data.db.BankDbHelper.Companion.T_USERS
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_BALANCE
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_CREATED_AT
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_EMAIL
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_NAME
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_PASSWORD_HASH
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_SALT

sealed interface RegisterResult {
    data class Success(val user: User) : RegisterResult
    data object EmailTaken : RegisterResult
}

sealed interface SocialResult {
    data class Success(val user: User, val created: Boolean) : SocialResult
    /** A password account already uses this email, and the provider has not verified the email. */
    data object EmailInUse : SocialResult
}

sealed interface ResetResult {
    data class Success(val user: User) : ResetResult
    data object NoAccount : ResetResult
    /** The new password is the one the account already has. */
    data object SameAsCurrent : ResetResult
}

/** Accounts: sign-up, sign-in and balance. Blocking: call from a background thread. */
class UserRepository(context: Context) {

    private val helper = BankDbHelper.get(context)

    /** Creates the account with a zero balance and no history: money only arrives through Top-Up. */
    fun register(name: String, email: String, password: String): RegisterResult {
        if (findByEmail(email) != null) return RegisterResult.EmailTaken

        val salt = PasswordHasher.newSalt()
        val values = ContentValues().apply {
            put(U_NAME, name.trim())
            put(U_EMAIL, email.trim())
            put(U_PASSWORD_HASH, PasswordHasher.hash(password, salt))
            put(U_SALT, salt)
            put(U_BALANCE, OPENING_BALANCE_SEN)
            put(U_CREATED_AT, System.currentTimeMillis())
        }

        val id = helper.writableDatabase.insert(T_USERS, null, values)
        if (id == -1L) return RegisterResult.EmailTaken // lost a race on the UNIQUE email
        return RegisterResult.Success(User(id, name.trim(), email.trim(), OPENING_BALANCE_SEN))
    }

    /** Returns the user only when the email exists and the password matches its stored hash. */
    fun authenticate(email: String, password: String): User? {
        // Android's PBKDF2 throws on an empty password, and no stored password is empty.
        if (password.isEmpty()) return null
        return helper.readableDatabase.query(
            T_USERS, null, "$U_EMAIL = ?", arrayOf(email.trim()), null, null, null,
        ).use { c ->
            if (!c.moveToFirst()) return null
            val salt = c.getString(c.getColumnIndexOrThrow(U_SALT))
            val hash = c.getString(c.getColumnIndexOrThrow(U_PASSWORD_HASH))
            if (PasswordHasher.verify(password, salt, hash)) c.toUser() else null
        }
    }

    /**
     * Replaces the password of the account with [email]. Only the hash and salt change: the account
     * keeps its id, balance and transactions. Also gives a Google/Apple/Facebook account a password.
     */
    fun resetPassword(email: String, newPassword: String): ResetResult {
        require(newPassword.isNotEmpty()) { "New password is empty" } // the form checks AuthRules.newPassword first
        val db = helper.writableDatabase
        val (user, salt, hash) = db.query(T_USERS, null, "$U_EMAIL = ?", arrayOf(email.trim()), null, null, null)
            .use { c ->
                if (!c.moveToFirst()) return ResetResult.NoAccount
                Triple(c.toUser(), c.getString(c.getColumnIndexOrThrow(U_SALT)), c.getString(c.getColumnIndexOrThrow(U_PASSWORD_HASH)))
            }
        if (PasswordHasher.verify(newPassword, salt, hash)) return ResetResult.SameAsCurrent

        val newSalt = PasswordHasher.newSalt()
        val values = ContentValues().apply {
            put(U_PASSWORD_HASH, PasswordHasher.hash(newPassword, newSalt))
            put(U_SALT, newSalt)
        }
        val updated = db.update(T_USERS, values, "$U_ID = ?", arrayOf(user.id.toString()))
        return if (updated == 1) ResetResult.Success(user) else ResetResult.NoAccount
    }

    fun findById(id: Long): User? =
        helper.readableDatabase.query(T_USERS, null, "$U_ID = ?", arrayOf(id.toString()), null, null, null)
            .use { c -> if (c.moveToFirst()) c.toUser() else null }

    fun findByEmail(email: String): User? =
        helper.readableDatabase.query(T_USERS, null, "$U_EMAIL = ?", arrayOf(email.trim()), null, null, null)
            .use { c -> if (c.moveToFirst()) c.toUser() else null }

    /**
     * Finds or creates the local account for someone who signed in with Google, Apple or Facebook.
     *
     * An existing account with the same email is reused only when the provider verified that email
     * ([emailVerified]); otherwise anyone could create a Facebook account with a victim's email and
     * take over their Lume Bank account. A new social account gets a random, discarded password, so it
     * can't be opened with email and password.
     */
    fun socialUser(email: String, name: String, emailVerified: Boolean): SocialResult {
        findByEmail(email)?.let { existing ->
            return if (emailVerified) SocialResult.Success(existing, created = false) else SocialResult.EmailInUse
        }
        return when (val result = register(name, email, PasswordHasher.newSalt())) {
            is RegisterResult.Success -> SocialResult.Success(result.user, created = true)
            // Lost a race with another sign-in for the same email: treat it like the existing-account case.
            RegisterResult.EmailTaken -> findByEmail(email)
                ?.takeIf { emailVerified }
                ?.let { SocialResult.Success(it, created = false) }
                ?: SocialResult.EmailInUse
        }
    }

    private fun Cursor.toUser() = User(
        id = getLong(getColumnIndexOrThrow(U_ID)),
        name = getString(getColumnIndexOrThrow(U_NAME)),
        email = getString(getColumnIndexOrThrow(U_EMAIL)),
        balanceSen = getLong(getColumnIndexOrThrow(U_BALANCE)),
    )

    companion object {
        const val OPENING_BALANCE_SEN = 0L
    }
}
