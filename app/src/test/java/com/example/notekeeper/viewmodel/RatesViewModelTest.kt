package com.example.notekeeper.viewmodel

import com.example.notekeeper.data.Currency
import com.example.notekeeper.data.ExchangeRate
import com.example.notekeeper.data.RateSheet
import com.example.notekeeper.data.RatesCache
import com.example.notekeeper.data.RatesRepository
import com.example.notekeeper.data.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Runs the real Retrofit, OkHttp and Moshi code against a local web server. */
@OptIn(ExperimentalCoroutinesApi::class)
class RatesViewModelTest {

    private class MemoryCache(var sheet: RateSheet? = null) : RatesCache {
        override fun load() = sheet
        override fun save(sheet: RateSheet) { this.sheet = sheet }
    }

    private val server = MockWebServer()
    private val saved = RateSheet(listOf(ExchangeRate(Currency.USD, 4.5)), publishedAt = 1_000)

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun viewModel(cache: RatesCache) =
        RatesViewModel(RatesRepository(RetrofitClient.create(server.url("/").toString()), cache))

    private fun RatesViewModel.refreshAndWait(): RatesUiState = runBlocking {
        refresh()
        withTimeout(5_000) { state.first { it != RatesUiState.Loading } }
    }

    private fun respond(code: Int, body: String) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    @Test
    fun successConvertsRatesToRinggitAndSavesThem() {
        respond(200, """{"result":"success","base_code":"MYR","time_last_update_unix":1700000000,"rates":{"MYR":1,"USD":0.25,"JPY":40,"XYZ":9}}""")
        val cache = MemoryCache()
        val state = viewModel(cache).refreshAndWait() as RatesUiState.Success

        assertTrue(state.live)
        assertEquals(
            listOf(ExchangeRate(Currency.USD, 4.0), ExchangeRate(Currency.JPY, 2.5)),
            state.sheet.rates,
        )
        assertEquals(1_700_000_000_000, state.sheet.publishedAt)
        assertEquals(state.sheet, cache.sheet)
        assertEquals("/v6/latest/MYR", server.takeRequest().path)
    }

    @Test
    fun httpErrorKeepsSavedRates() {
        respond(404, "not found")
        val state = viewModel(MemoryCache(saved)).refreshAndWait() as RatesUiState.Error
        assertTrue(state.message, state.message.contains("HTTP 404"))
        assertEquals(saved, state.saved)
    }

    @Test
    fun wrongJsonShapeAndBrokenJsonAreReported() {
        respond(200, """{"result":"success","rates":["USD"]}""")
        respond(200, "<html>oops</html>")
        val vm = viewModel(MemoryCache())
        repeat(2) {
            val state = vm.refreshAndWait() as RatesUiState.Error
            assertTrue(state.message, state.message.contains("can't read"))
            assertNull(state.saved)
        }
    }

    @Test
    fun apiErrorDoesNotReplaceSavedRates() {
        respond(200, """{"result":"error","error-type":"unsupported-code"}""")
        val cache = MemoryCache(saved)
        assertTrue(viewModel(cache).refreshAndWait() is RatesUiState.Error)
        assertEquals(saved, cache.sheet)
    }

    @Test
    fun noConnectionIsReported() {
        val vm = viewModel(MemoryCache(saved))
        server.shutdown()
        val state = vm.refreshAndWait() as RatesUiState.Error
        assertTrue(state.message, state.message.startsWith("Couldn't reach"))
        assertEquals(saved, state.saved)
    }

    @Test
    fun savedRatesShowBeforeAnyRequest() = runBlocking {
        val vm = viewModel(MemoryCache(saved))
        val state = withTimeout(5_000) { vm.state.first { it is RatesUiState.Success } } as RatesUiState.Success
        assertEquals(saved, state.sheet)
        assertEquals(false, state.live)
        assertEquals(0, server.requestCount)
    }
}
