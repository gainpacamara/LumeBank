package com.example.notekeeper.data

import com.example.notekeeper.data.remote.ExchangeRateApi
import com.example.notekeeper.data.remote.RatesResponse
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where the last downloaded rates are kept. Blocking: call from a background thread. */
interface RatesCache {
    fun load(): RateSheet?
    fun save(sheet: RateSheet)
}

/** The API answered, but without usable rates. */
class RatesUnavailableException(message: String) : IOException(message)

/** Decides where rates come from: [refresh] uses the REST API, [saved] the copy in SQLite. */
class RatesRepository(private val api: ExchangeRateApi, private val cache: RatesCache) {

    suspend fun saved(): RateSheet? = withContext(Dispatchers.IO) { cache.load() }

    /** Downloads today's rates and saves them. Throws when the request fails. */
    suspend fun refresh(): RateSheet = withContext(Dispatchers.IO) {
        api.latest(BASE).toSheet().also(cache::save)
    }

    /** The API gives "1 MYR = x USD"; the app shows "1 USD = RM y", the way Malaysian banks quote. */
    private fun RatesResponse.toSheet(): RateSheet {
        if (result != "success") throw RatesUnavailableException("API error: ${errorType ?: "unknown"}")
        val list = Currency.entries.mapNotNull { currency ->
            rates?.get(currency.name)?.takeIf { it > 0 }?.let { ExchangeRate(currency, currency.unit / it) }
        }
        return RateSheet(list, (updatedAtSeconds ?: 0L) * 1000)
    }

    private companion object {
        const val BASE = "MYR"
    }
}
