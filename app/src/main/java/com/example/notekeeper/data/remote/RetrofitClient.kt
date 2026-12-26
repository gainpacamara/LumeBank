package com.example.notekeeper.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/** One Retrofit instance for the whole app, so connections are reused between requests. */
object RetrofitClient {

    /** Free, HTTPS and needs no API key. Retrofit requires the trailing slash. */
    private const val BASE_URL = "https://open.er-api.com/"

    val exchangeRates: ExchangeRateApi by lazy { create(BASE_URL) }

    /** Tests pass a local server's address. */
    fun create(baseUrl: String): ExchangeRateApi {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ExchangeRateApi::class.java)
    }
}
