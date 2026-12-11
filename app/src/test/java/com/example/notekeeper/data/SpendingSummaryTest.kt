package com.example.notekeeper.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SpendingSummaryTest {

    private val monthStart = 1_000L

    private fun tx(amountSen: Long, category: Category, timestamp: Long = monthStart + 1) =
        Transaction("id-$amountSen-$category", "t", "s", amountSen, timestamp, category, "m", "ref")

    private fun SpendingSummary.totalFor(category: Category) = totals.first { it.category == category }

    @Test
    fun moneyOut_includesPocketMovesAndTransfers() {
        val txs = listOf(
            tx(-12_000, Category.SAVINGS), // moved to Travel Pocket
            tx(-10_000, Category.SAVINGS),
            tx(-5_000, Category.TRANSFER),
            tx(-3_000, Category.BILLS),
        )

        val summary = SpendingSummary.from(txs, monthStart, Category.MONEY_OUT)

        assertEquals(22_000, summary.totalFor(Category.SAVINGS).totalSen)
        assertEquals(2, summary.totalFor(Category.SAVINGS).count)
        assertEquals(5_000, summary.totalFor(Category.TRANSFER).totalSen)
        assertEquals(30_000, summary.totalSen)
    }

    @Test
    fun moneyOut_ignoresIncomeTopUpsAndLastMonth() {
        val txs = listOf(
            tx(110_000, Category.TRANSFER), // Instant Top-Up is money in
            tx(-4_000, Category.SAVINGS, timestamp = monthStart - 1),
            tx(-2_000, Category.FOOD),
        )

        val summary = SpendingSummary.from(txs, monthStart, Category.MONEY_OUT)

        assertEquals(0, summary.totalFor(Category.TRANSFER).totalSen)
        assertEquals(0, summary.totalFor(Category.SAVINGS).totalSen)
        assertEquals(2_000, summary.totalSen)
    }

    @Test
    fun defaultSummary_staysPureSpending() {
        val txs = listOf(tx(-12_000, Category.SAVINGS), tx(-3_000, Category.BILLS))

        val summary = SpendingSummary.from(txs, monthStart)

        assertEquals(Category.SPENDING, summary.totals.map { it.category })
        assertEquals(3_000, summary.totalSen)
    }
}
