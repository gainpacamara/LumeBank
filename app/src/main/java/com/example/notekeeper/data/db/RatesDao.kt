package com.example.notekeeper.data.db

import android.content.ContentValues
import android.content.Context
import com.example.notekeeper.data.Currency
import com.example.notekeeper.data.ExchangeRate
import com.example.notekeeper.data.RateSheet
import com.example.notekeeper.data.RatesCache
import com.example.notekeeper.data.db.BankDbHelper.Companion.R_CODE
import com.example.notekeeper.data.db.BankDbHelper.Companion.R_PUBLISHED_AT
import com.example.notekeeper.data.db.BankDbHelper.Companion.R_RINGGIT
import com.example.notekeeper.data.db.BankDbHelper.Companion.T_RATES

/** Keeps the last downloaded rates in SQLite, so the screen still has numbers offline. */
class RatesDao(context: Context) : RatesCache {

    private val helper = BankDbHelper.get(context)

    override fun load(): RateSheet? {
        val rates = mutableListOf<ExchangeRate>()
        var publishedAt = 0L
        helper.readableDatabase.query(T_RATES, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val code = c.getString(c.getColumnIndexOrThrow(R_CODE))
                val currency = Currency.entries.firstOrNull { it.name == code } ?: continue
                rates += ExchangeRate(currency, c.getDouble(c.getColumnIndexOrThrow(R_RINGGIT)))
                publishedAt = c.getLong(c.getColumnIndexOrThrow(R_PUBLISHED_AT))
            }
        }
        return if (rates.isEmpty()) null else RateSheet(rates.sortedBy { it.currency.ordinal }, publishedAt)
    }

    override fun save(sheet: RateSheet) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(T_RATES, null, null)
            sheet.rates.forEach { rate ->
                val values = ContentValues().apply {
                    put(R_CODE, rate.currency.name)
                    put(R_RINGGIT, rate.ringgit)
                    put(R_PUBLISHED_AT, sheet.publishedAt)
                }
                db.insertOrThrow(T_RATES, null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
