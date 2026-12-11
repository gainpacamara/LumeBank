package com.example.notekeeper.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_AMOUNT
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_CATEGORY
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_METHOD
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_POCKET_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_REFERENCE
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_STATUS
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_SUBTITLE
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_TIMESTAMP
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_TITLE
import com.example.notekeeper.data.db.BankDbHelper.Companion.TX_USER_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.T_TX
import com.example.notekeeper.data.db.BankDbHelper.Companion.T_USERS
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_BALANCE
import com.example.notekeeper.data.db.BankDbHelper.Companion.U_ID

/** Reads and writes one user's transactions. Blocking: call from a background thread. */
class TransactionRepository(context: Context) {

    private val helper = BankDbHelper.get(context)

    fun forUser(userId: Long): List<Transaction> =
        helper.readableDatabase.query(
            T_TX, null, "$TX_USER_ID = ?", arrayOf(userId.toString()),
            null, null, "$TX_TIMESTAMP DESC",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Transaction(
                            id = c.getString(c.getColumnIndexOrThrow(TX_ID)),
                            title = c.getString(c.getColumnIndexOrThrow(TX_TITLE)),
                            subtitle = c.getString(c.getColumnIndexOrThrow(TX_SUBTITLE)),
                            amountSen = c.getLong(c.getColumnIndexOrThrow(TX_AMOUNT)),
                            timestamp = c.getLong(c.getColumnIndexOrThrow(TX_TIMESTAMP)),
                            category = categoryOf(c.getString(c.getColumnIndexOrThrow(TX_CATEGORY))),
                            method = c.getString(c.getColumnIndexOrThrow(TX_METHOD)),
                            reference = c.getString(c.getColumnIndexOrThrow(TX_REFERENCE)),
                            status = c.getString(c.getColumnIndexOrThrow(TX_STATUS)),
                            pocketId = c.getColumnIndexOrThrow(TX_POCKET_ID).let { if (c.isNull(it)) null else c.getString(it) },
                        ),
                    )
                }
            }
        }

    /** How much each Save Pocket holds for [userId]: the pocket moves into it, keyed by pocket id. */
    fun pocketTotals(userId: Long): Map<String, Long> =
        helper.readableDatabase.rawQuery(
            "SELECT $TX_POCKET_ID, SUM(-$TX_AMOUNT) FROM $T_TX WHERE $TX_USER_ID = ? AND $TX_POCKET_ID IS NOT NULL GROUP BY $TX_POCKET_ID",
            arrayOf(userId.toString()),
        ).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
        }

    /**
     * Saves a new transaction and applies its amount to the user's stored balance in one DB
     * transaction. Adding the amount (rather than writing an absolute balance) keeps the result
     * right even if two writes finish out of order.
     */
    fun record(userId: Long, tx: Transaction) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            insert(db, userId, tx)
            db.execSQL("UPDATE $T_USERS SET $U_BALANCE = $U_BALANCE + ? WHERE $U_ID = ?", arrayOf<Any>(tx.amountSen, userId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insert(db: SQLiteDatabase, userId: Long, tx: Transaction) {
        val values = ContentValues().apply {
            put(TX_USER_ID, userId)
            put(TX_ID, tx.id)
            put(TX_TITLE, tx.title)
            put(TX_SUBTITLE, tx.subtitle)
            put(TX_AMOUNT, tx.amountSen)
            put(TX_TIMESTAMP, tx.timestamp)
            put(TX_CATEGORY, tx.category.name)
            put(TX_METHOD, tx.method)
            put(TX_REFERENCE, tx.reference)
            put(TX_STATUS, tx.status)
            put(TX_POCKET_ID, tx.pocketId)
        }
        db.insertOrThrow(T_TX, null, values)
    }

    private fun categoryOf(name: String): Category =
        Category.entries.firstOrNull { it.name == name } ?: Category.TRANSFER
}
