package com.example.notekeeper.data.remote

import com.squareup.moshi.Json

/**
 * The JSON object returned by GET v6/latest/{base}. [rates] maps a currency code to how much of it
 * one unit of [baseCode] buys. Fields the API leaves out when it reports an error are nullable.
 */
data class RatesResponse(
    val result: String,
    @Json(name = "base_code") val baseCode: String? = null,
    @Json(name = "time_last_update_unix") val updatedAtSeconds: Long? = null,
    val rates: Map<String, Double>? = null,
    @Json(name = "error-type") val errorType: String? = null,
)
