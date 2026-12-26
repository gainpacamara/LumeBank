package com.example.notekeeper.data.remote

import retrofit2.http.GET
import retrofit2.http.Path

/** Retrofit turns this interface into HTTP requests. */
interface ExchangeRateApi {

    @GET("v6/latest/{base}")
    suspend fun latest(@Path("base") base: String): RatesResponse
}
