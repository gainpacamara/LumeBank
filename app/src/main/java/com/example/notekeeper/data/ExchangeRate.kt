package com.example.notekeeper.data

/** A currency the app lists. Banks quote small-value currencies per 100, so [unit] is 1 or 100. */
enum class Currency(val label: String, val unit: Int) {
    USD("US Dollar", 1),
    SGD("Singapore Dollar", 1),
    EUR("Euro", 1),
    GBP("British Pound", 1),
    AUD("Australian Dollar", 1),
    JPY("Japanese Yen", 100),
    THB("Thai Baht", 100),
}

/** [ringgit] is what [Currency.unit] of the currency costs in RM. */
data class ExchangeRate(val currency: Currency, val ringgit: Double)

/** Rates published together at [publishedAt] (epoch milliseconds). */
data class RateSheet(val rates: List<ExchangeRate>, val publishedAt: Long)
