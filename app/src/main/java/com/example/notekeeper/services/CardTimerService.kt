package com.example.notekeeper.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lab 7 Part 3: a background Service that counts down while the card details (number, expiry,
 * CVV) are visible and broadcasts each second. The Card screen listens with a BroadcastReceiver
 * and hides the details when the countdown reaches 0, even if the user switched tabs meanwhile.
 */
class CardTimerService : Service() {

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var countdown: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val seconds = intent?.getIntExtra(EXTRA_SECONDS, DEFAULT_SECONDS) ?: DEFAULT_SECONDS
        countdown?.cancel() // restarting the timer replaces the old countdown
        countdown = serviceScope.launch {
            for (i in seconds downTo 0) {
                // setPackage keeps the broadcast inside this app.
                sendBroadcast(Intent(ACTION_TIMER_UPDATE).setPackage(packageName).putExtra(EXTRA_COUNTDOWN, i))
                delay(1000)
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel() // clean up coroutines
    }

    companion object {
        const val ACTION_TIMER_UPDATE = "com.example.notekeeper.TIMER_UPDATE"
        const val EXTRA_COUNTDOWN = "countdown"
        const val EXTRA_SECONDS = "seconds"
        const val DEFAULT_SECONDS = 15

        fun start(context: Context, seconds: Int = DEFAULT_SECONDS) {
            context.startService(Intent(context, CardTimerService::class.java).putExtra(EXTRA_SECONDS, seconds))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CardTimerService::class.java))
        }
    }
}
