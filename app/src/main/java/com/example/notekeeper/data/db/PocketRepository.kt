package com.example.notekeeper.data.db

import android.content.ContentValues
import android.content.Context
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_CREATED_AT
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_GOAL
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_NAME
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_TARGET
import com.example.notekeeper.data.db.BankDbHelper.Companion.P_USER_ID
import com.example.notekeeper.data.db.BankDbHelper.Companion.T_POCKETS

/** Create, read, update and delete for one user's Save Pockets. Blocking: call from a background thread. */
class PocketRepository(context: Context) {

    private val helper = BankDbHelper.get(context)
    private val transactions = TransactionRepository(context)

    fun create(userId: Long, pocket: Pocket) {
        val values = ContentValues().apply {
            put(P_USER_ID, userId)
            put(P_ID, pocket.id)
            put(P_NAME, pocket.name)
            put(P_GOAL, pocket.goal)
            put(P_TARGET, pocket.targetSen)
            put(P_CREATED_AT, System.currentTimeMillis())
        }
        helper.writableDatabase.insertOrThrow(T_POCKETS, null, values)
    }

    /** The user's pockets, oldest first. What each one holds is summed from its transactions. */
    fun forUser(userId: Long): List<Pocket> {
        val saved = transactions.pocketTotals(userId)
        return helper.readableDatabase.query(
            T_POCKETS, null, "$P_USER_ID = ?", arrayOf(userId.toString()),
            null, null, "$P_CREATED_AT ASC",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(c.getColumnIndexOrThrow(P_ID))
                    add(
                        Pocket(
                            id = id,
                            name = c.getString(c.getColumnIndexOrThrow(P_NAME)),
                            goal = c.getString(c.getColumnIndexOrThrow(P_GOAL)),
                            savedSen = saved[id] ?: 0L,
                            targetSen = c.getLong(c.getColumnIndexOrThrow(P_TARGET)),
                        ),
                    )
                }
            }
        }
    }

    /** Saves a pocket's new name, goal and target. Returns false when the pocket no longer exists. */
    fun update(userId: Long, pocket: Pocket): Boolean {
        val values = ContentValues().apply {
            put(P_NAME, pocket.name)
            put(P_GOAL, pocket.goal)
            put(P_TARGET, pocket.targetSen)
        }
        return helper.writableDatabase.update(
            T_POCKETS, values, "$P_USER_ID = ? AND $P_ID = ?", arrayOf(userId.toString(), pocket.id),
        ) == 1
    }

    /**
     * Deletes a pocket. [refund] moves what it held back to the main balance; both happen in one
     * database transaction, so money can't disappear with the pocket.
     */
    fun delete(userId: Long, pocketId: String, refund: Transaction?) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(T_POCKETS, "$P_USER_ID = ? AND $P_ID = ?", arrayOf(userId.toString(), pocketId))
            refund?.let { transactions.record(userId, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
