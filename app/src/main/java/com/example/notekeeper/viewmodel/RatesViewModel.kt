package com.example.notekeeper.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.notekeeper.data.RateSheet
import com.example.notekeeper.data.RatesRepository
import com.example.notekeeper.data.db.RatesDao
import com.example.notekeeper.data.remote.RetrofitClient
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** Everything the exchange-rate card can show. [Error] keeps the saved rates, if there are any. */
sealed interface RatesUiState {
    data object Loading : RatesUiState
    data object Empty : RatesUiState
    data class Success(val sheet: RateSheet, val live: Boolean) : RatesUiState
    data class Error(val message: String, val saved: RateSheet?) : RatesUiState
}

class RatesViewModel(private val repository: RatesRepository) : ViewModel() {

    private val _state = MutableStateFlow<RatesUiState>(RatesUiState.Empty)
    val state: StateFlow<RatesUiState> = _state.asStateFlow()

    private var refreshed = false

    init {
        viewModelScope.launch {
            val saved = repository.saved() ?: return@launch
            // A refresh that started meanwhile has newer information.
            if (_state.value == RatesUiState.Empty) _state.value = RatesUiState.Success(saved, live = false)
        }
    }

    /** For the automatic refresh on Wi-Fi: at most one per visit to the screen. */
    fun refreshOnce() {
        if (!refreshed) refresh()
    }

    fun refresh() {
        if (_state.value == RatesUiState.Loading) return
        refreshed = true
        _state.value = RatesUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val sheet = repository.refresh()
                if (sheet.rates.isEmpty()) RatesUiState.Empty else RatesUiState.Success(sheet, live = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RatesUiState.Error(messageFor(e), repository.saved())
            }
        }
    }

    private fun messageFor(e: Exception): String = when (e) {
        is HttpException -> "The rates service returned an error (HTTP ${e.code()}). Try again later."
        is JsonDataException, is JsonEncodingException -> "The rates service sent data the app can't read."
        is IOException -> "Couldn't reach the rates service. Check your connection and try again."
        else -> "Couldn't load rates. Try again."
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                RatesViewModel(RatesRepository(RetrofitClient.exchangeRates, RatesDao(this[APPLICATION_KEY]!!)))
            }
        }
    }
}
