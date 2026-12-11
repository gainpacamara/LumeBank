package com.example.notekeeper.data.prefs

import android.content.Context
import androidx.core.content.edit
import com.example.notekeeper.data.CardMode

/**
 * Small settings kept in SharedPreferences: the signed-in session, sign-in conveniences, and UI
 * choices. Card settings are stored per user so one account's choices don't carry into another.
 */
class AppPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // region Session

    /** The user to reopen on launch, or null when nobody chose to stay signed in. */
    var sessionUserId: Long?
        get() = prefs.getLong(KEY_SESSION_USER_ID, NO_USER).takeIf { it != NO_USER }
        set(value) = prefs.edit { putLong(KEY_SESSION_USER_ID, value ?: NO_USER) }

    var rememberMe: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER_ME, true)
        set(value) = prefs.edit { putBoolean(KEY_REMEMBER_ME, value) }

    var lastEmail: String
        get() = prefs.getString(KEY_LAST_EMAIL, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_EMAIL, value) }

    fun clearSession() = prefs.edit { remove(KEY_SESSION_USER_ID) }

    /**
     * The account that may sign in with fingerprint or face on this device, or null when biometric
     * sign-in is off. Kept on log out, since that is exactly when it's used.
     */
    var biometricUserId: Long?
        get() = prefs.getLong(KEY_BIOMETRIC_USER_ID, NO_USER).takeIf { it != NO_USER }
        set(value) = prefs.edit { if (value == null) remove(KEY_BIOMETRIC_USER_ID) else putLong(KEY_BIOMETRIC_USER_ID, value) }

    // endregion

    var balanceHidden: Boolean
        get() = prefs.getBoolean(KEY_BALANCE_HIDDEN, false)
        set(value) = prefs.edit { putBoolean(KEY_BALANCE_HIDDEN, value) }

    // region Card (per user)

    fun cardFrozen(userId: Long, default: Boolean): Boolean = prefs.getBoolean(KEY_CARD_FROZEN + userId, default)

    fun setCardFrozen(userId: Long, frozen: Boolean) = prefs.edit { putBoolean(KEY_CARD_FROZEN + userId, frozen) }

    fun cardMode(userId: Long, default: CardMode): CardMode =
        prefs.getString(KEY_CARD_MODE + userId, null)
            ?.let { saved -> CardMode.entries.firstOrNull { it.name == saved } }
            ?: default

    fun setCardMode(userId: Long, mode: CardMode) = prefs.edit { putString(KEY_CARD_MODE + userId, mode.name) }

    fun cardDailyLimitSen(userId: Long, default: Long): Long = prefs.getLong(KEY_CARD_LIMIT + userId, default)

    fun setCardDailyLimitSen(userId: Long, sen: Long) = prefs.edit { putLong(KEY_CARD_LIMIT + userId, sen) }

    // endregion

    companion object {
        const val NAME = "blubank_prefs"
        private const val NO_USER = -1L
        private const val KEY_SESSION_USER_ID = "session_user_id"
        private const val KEY_REMEMBER_ME = "remember_me"
        private const val KEY_LAST_EMAIL = "last_email"
        private const val KEY_BIOMETRIC_USER_ID = "biometric_user_id"
        private const val KEY_BALANCE_HIDDEN = "balance_hidden"
        private const val KEY_CARD_FROZEN = "card_frozen_"
        private const val KEY_CARD_MODE = "card_mode_"
        private const val KEY_CARD_LIMIT = "card_daily_limit_"
    }
}
