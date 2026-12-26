package com.example.notekeeper.ui.services

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.services.BankNotifications
import com.example.notekeeper.services.BillReminderReceiver
import com.example.notekeeper.services.StatementSyncJobService
import com.example.notekeeper.ui.theme.Dates
import com.example.notekeeper.ui.theme.applySystemBarsPadding
import com.example.notekeeper.viewmodel.RatesUiState
import com.example.notekeeper.viewmodel.RatesViewModel
import kotlinx.coroutines.launch

/**
 * Labs 7, 8 and 12 in one screen: exchange rates from a REST API, connectivity and battery monitoring,
 * an AlarmManager bill reminder, a JobScheduler statement sync and notification permission.
 */
class SmartServicesActivity : AppCompatActivity() {

    private lateinit var tvRatesStatus: TextView
    private lateinit var btnFetch: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvNetwork: TextView
    private lateinit var tvBattery: TextView
    private lateinit var tvDataAdvice: TextView
    private lateinit var tvAlarmStatus: TextView
    private lateinit var tvSyncStatus: TextView
    private lateinit var tvNotifStatus: TextView
    private lateinit var btnAllowNotif: Button

    private val ratesViewModel: RatesViewModel by viewModels { RatesViewModel.Factory }
    private val rateAdapter = RateAdapter()

    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private var onUnmetered = false
    private var batteryOk = true

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { renderNotifStatus() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_smart_services)
        findViewById<View>(R.id.servicesRoot).applySystemBarsPadding()

        tvRatesStatus = findViewById(R.id.tvRatesStatus)
        btnFetch = findViewById(R.id.btnFetch)
        progressBar = findViewById(R.id.progressBar)
        tvNetwork = findViewById(R.id.tvNetwork)
        tvBattery = findViewById(R.id.tvBattery)
        tvDataAdvice = findViewById(R.id.tvDataAdvice)
        tvAlarmStatus = findViewById(R.id.tvAlarmStatus)
        tvSyncStatus = findViewById(R.id.tvSyncStatus)
        tvNotifStatus = findViewById(R.id.tvNotifStatus)
        btnAllowNotif = findViewById(R.id.btnAllowNotif)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        btnFetch.setOnClickListener { ratesViewModel.refresh() }
        findViewById<RecyclerView>(R.id.rvRates).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = rateAdapter
        }
        observeRates()
        findViewById<View>(R.id.btnRemind).setOnClickListener { scheduleBillReminder() }
        findViewById<View>(R.id.btnSync).setOnClickListener { scheduleStatementSync() }
        btnAllowNotif.setOnClickListener { requestNotifications() }
    }

    override fun onStart() {
        super.onStart()
        connectivity.registerDefaultNetworkCallback(networkCallback)
        if (connectivity.activeNetwork == null) renderNetwork(null)
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        renderNotifStatus()
        renderSyncStatus()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(batteryReceiver)
    }

    override fun onStop() {
        super.onStop()
        connectivity.unregisterNetworkCallback(networkCallback)
    }

    // region Week 12: exchange rates (MVVM)

    /** Redraws the rates card whenever the ViewModel's state changes, while the screen is visible. */
    private fun observeRates() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ratesViewModel.state.collect(::renderRates)
            }
        }
    }

    private fun renderRates(state: RatesUiState) {
        progressBar.isVisible = state is RatesUiState.Loading
        btnFetch.isEnabled = state !is RatesUiState.Loading
        when (state) {
            RatesUiState.Loading -> tvRatesStatus.text = "Loading…"
            RatesUiState.Empty -> tvRatesStatus.text = "No rates yet. Tap Refresh to load today's rates."
            is RatesUiState.Success -> {
                rateAdapter.submitList(state.sheet.rates)
                val source = if (state.live) "Live" else "Saved on this phone"
                tvRatesStatus.text = "$source · published ${Dates.full(state.sheet.publishedAt)}"
            }
            is RatesUiState.Error -> {
                rateAdapter.submitList(state.saved?.rates.orEmpty())
                tvRatesStatus.text = state.message +
                    state.saved?.let { " Showing rates saved from ${Dates.full(it.publishedAt)}." }.orEmpty()
            }
        }
    }

    // endregion

    // region Lab 8: connectivity & battery

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            runOnUiThread { renderNetwork(caps) }
        }

        override fun onLost(network: Network) {
            runOnUiThread {
                renderNetwork(null)
                Toast.makeText(this@SmartServicesActivity, "Network disconnected", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderNetwork(caps: NetworkCapabilities?) {
        onUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        tvNetwork.text = when {
            caps == null -> "Network: offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Network: Wi-Fi (unmetered)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                "Network: mobile data" + if (onUnmetered) " (unmetered)" else " (metered)"
            else -> "Network: connected"
        }
        renderAdvice()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (scale > 0) level * 100 / scale else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            batteryOk = charging || pct >= LOW_BATTERY
            tvBattery.text = "Battery: $pct%" + if (charging) " · charging" else " · on battery"
            renderAdvice()
        }
    }

    /** Efficient data transfer: auto-refresh only on unmetered networks with enough battery. */
    private fun renderAdvice() {
        val autoRefresh = onUnmetered && batteryOk
        tvDataAdvice.text = if (autoRefresh) {
            "Rates refresh automatically on Wi-Fi when battery is above $LOW_BATTERY%."
        } else {
            "Saving data and battery: rates refresh only when you tap Refresh."
        }
        if (autoRefresh) ratesViewModel.refreshOnce()
    }

    // endregion

    // region Lab 8: AlarmManager, JobScheduler, notifications

    private fun scheduleBillReminder() {
        val exact = BillReminderReceiver.schedule(this, "TNB", 15_685, "10 Dec", delayMillis = 10_000)
        val at = Dates.clock(System.currentTimeMillis() + 10_000)
        tvAlarmStatus.text = "Due 10 Dec 2026 · reminder set for $at" + if (exact) " (exact alarm)" else " (inexact alarm)"
        Toast.makeText(this, "Reminder set. You can close the app.", Toast.LENGTH_SHORT).show()
    }

    private fun scheduleStatementSync() {
        StatementSyncJobService.schedule(this)
        tvSyncStatus.text = "Scheduled · waiting for network and battery conditions"
        tvSyncStatus.postDelayed({ renderSyncStatus() }, 7_000)
    }

    private fun renderSyncStatus() {
        val prefs = getSharedPreferences(StatementSyncJobService.PREFS, MODE_PRIVATE)
        val last = prefs.getLong(StatementSyncJobService.KEY_LAST_SYNC, 0L)
        tvSyncStatus.text = when {
            StatementSyncJobService.isPending(this) -> "Scheduled · waiting for network and battery conditions"
            last > 0 -> "Last synced ${Dates.clock(last)} · ${prefs.getInt(StatementSyncJobService.KEY_LAST_COUNT, 0)} transactions"
            else -> "Runs in the background when online and battery is not low"
        }
    }

    private fun renderNotifStatus() {
        val on = BankNotifications.canPost(this)
        tvNotifStatus.text = if (on) "Payment alerts and reminders are on" else "Notifications are off"
        btnAllowNotif.visibility = if (on) View.GONE else View.VISIBLE
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    // endregion

    private companion object {
        const val LOW_BATTERY = 20
    }
}
