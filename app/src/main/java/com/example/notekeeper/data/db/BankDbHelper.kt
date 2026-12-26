package com.example.notekeeper.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.MockData

/**
 * SQLite storage for accounts, their transactions and Save Pockets, plus the last exchange rates.
 * A pocket's balance is not stored: it is the sum of the transactions tagged with its
 * [TX_POCKET_ID]. One instance per process: callers use [get] and run queries off the main thread.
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
        createPockets(db)
        createRates(db)
    }

    /** Upgrades in place: accounts, balances and history must survive an app update. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        migrate(db, oldVersion)
    }

    companion object {
        const val DB_NAME = "blubank.db"
        private const val DB_VERSION = 3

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

        /** Save Pockets. Added in version 3; before that every account had the same three. */
        const val T_POCKETS = "pockets"
        const val P_USER_ID = "user_id"
        const val P_ID = "id"
        const val P_NAME = "name"
        const val P_GOAL = "goal"
        const val P_TARGET = "target_sen"
        const val P_CREATED_AT = "created_at"

        /** The last exchange rates downloaded, so they still show offline. Added in version 3. */
        const val T_RATES = "exchange_rates"
        const val R_CODE = "code"
        const val R_RINGGIT = "ringgit"
        const val R_PUBLISHED_AT = "published_at"

        private fun createPockets(db: SQLiteDatabase) = db.execSQL(
            """
            CREATE TABLE $T_POCKETS (
                $P_USER_ID INTEGER NOT NULL REFERENCES $T_USERS($U_ID) ON DELETE CASCADE,
                $P_ID TEXT NOT NULL,
                $P_NAME TEXT NOT NULL,
                $P_GOAL TEXT NOT NULL,
                $P_TARGET INTEGER NOT NULL,
                $P_CREATED_AT INTEGER NOT NULL,
                PRIMARY KEY ($P_USER_ID, $P_ID)
            )
            """.trimIndent(),
        )

        private fun createRates(db: SQLiteDatabase) = db.execSQL(
            """
            CREATE TABLE $T_RATES (
                $R_CODE TEXT PRIMARY KEY,
                $R_RINGGIT REAL NOT NULL,
                $R_PUBLISHED_AT INTEGER NOT NULL
            )
            """.trimIndent(),
        )

        /** Runs every schema step after [fromVersion]. Callers wrap it in the open helper's transaction. */
        internal fun migrate(db: SQLiteDatabase, fromVersion: Int) {
            if (fromVersion < 2) {
                db.execSQL("ALTER TABLE $T_TX ADD COLUMN $TX_POCKET_ID TEXT")
                // Version 1 lost pocket balances on restart; rebuild them from the pocket moves already saved.
                MockData.legacyPockets().forEach { pocket ->
                    db.execSQL(
                        "UPDATE $T_TX SET $TX_POCKET_ID = ? WHERE $TX_CATEGORY = ? AND $TX_TITLE = ?",
                        arrayOf<Any>(pocket.id, Category.SAVINGS.name, MockData.pocketMoveTitle(pocket.name)),
                    )
                }
            }
            if (fromVersion < 3) {
                createPockets(db)
                createRates(db)
                // Accounts made before version 3 keep the pockets they already had.
                MockData.legacyPockets().forEachIndexed { order, pocket ->
                    db.execSQL(
                        "INSERT INTO $T_POCKETS SELECT $U_ID, ?, ?, ?, ?, ? FROM $T_USERS",
                        arrayOf<Any>(pocket.id, pocket.name, pocket.goal, pocket.targetSen, order),
                    )
                }
            }
        }

        @Volatile private var instance: BankDbHelper? = null

        fun get(context: Context): BankDbHelper =
            instance ?: synchronized(this) { instance ?: BankDbHelper(context).also { instance = it } }
    }
}
