package com.example.notekeeper.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.MockData

/**
 * SQLite storage for accounts and their transactions. Save Pocket balances are not stored
 * separately: they are the sum of the transactions tagged with that pocket's [TX_POCKET_ID]. One instance per process: callers use
 * [get] and run queries off the main thread.
 */
class BankDbHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $T_USERS (
                $U_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $U_NAME TEXT NOT NULL,
                $U_EMAIL TEXT NOT NULL UNIQUE COLLATE NOCASE,
                $U_PASSWORD_HASH TEXT NOT NULL,
                $U_SALT TEXT NOT NULL,
                $U_BALANCE INTEGER NOT NULL,
                $U_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        // Seeded ids repeat for every account, so a transaction is unique per user, not globally.
        db.execSQL(
            """
            CREATE TABLE $T_TX (
                $TX_USER_ID INTEGER NOT NULL REFERENCES $T_USERS($U_ID) ON DELETE CASCADE,
                $TX_ID TEXT NOT NULL,
                $TX_TITLE TEXT NOT NULL,
                $TX_SUBTITLE TEXT NOT NULL,
                $TX_AMOUNT INTEGER NOT NULL,
                $TX_TIMESTAMP INTEGER NOT NULL,
                $TX_CATEGORY TEXT NOT NULL,
                $TX_METHOD TEXT NOT NULL,
                $TX_REFERENCE TEXT NOT NULL,
                $TX_STATUS TEXT NOT NULL,
                $TX_POCKET_ID TEXT,
                PRIMARY KEY ($TX_USER_ID, $TX_ID)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_tx_user_time ON $T_TX($TX_USER_ID, $TX_TIMESTAMP DESC)")
    }

    /** Upgrades in place: accounts, balances and history must survive an app update. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        migrate(db, oldVersion)
    }

    companion object {
        const val DB_NAME = "blubank.db"
        private const val DB_VERSION = 2

        const val T_USERS = "users"
        const val U_ID = "id"
        const val U_NAME = "name"
        const val U_EMAIL = "email"
        const val U_PASSWORD_HASH = "password_hash"
        const val U_SALT = "salt"
        const val U_BALANCE = "balance_sen"
        const val U_CREATED_AT = "created_at"

        const val T_TX = "transactions"
        const val TX_USER_ID = "user_id"
        const val TX_ID = "id"
        const val TX_TITLE = "title"
        const val TX_SUBTITLE = "subtitle"
        const val TX_AMOUNT = "amount_sen"
        const val TX_TIMESTAMP = "timestamp"
        const val TX_CATEGORY = "category"
        const val TX_METHOD = "method"
        const val TX_REFERENCE = "reference"
        const val TX_STATUS = "status"
        /** Which Save Pocket a pocket move went to; null for every other transaction. Added in version 2. */
        const val TX_POCKET_ID = "pocket_id"

        /** Runs every schema step after [fromVersion]. Callers wrap it in the open helper's transaction. */
        internal fun migrate(db: SQLiteDatabase, fromVersion: Int) {
            if (fromVersion < 2) {
                db.execSQL("ALTER TABLE $T_TX ADD COLUMN $TX_POCKET_ID TEXT")
                // Version 1 lost pocket balances on restart; rebuild them from the pocket moves already saved.
                MockData.pockets().forEach { pocket ->
                    db.execSQL(
                        "UPDATE $T_TX SET $TX_POCKET_ID = ? WHERE $TX_CATEGORY = ? AND $TX_TITLE = ?",
                        arrayOf<Any>(pocket.id, Category.SAVINGS.name, MockData.pocketMoveTitle(pocket.name)),
                    )
                }
            }
        }

        @Volatile private var instance: BankDbHelper? = null

        fun get(context: Context): BankDbHelper =
            instance ?: synchronized(this) { instance ?: BankDbHelper(context).also { instance = it } }
    }
}
