package com.example.notekeeper.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

/**
 * Lab 8: AlarmManager fires this receiver at the reminder time, and it posts the bill
 * reminder notification. It works even when Lume Bank is closed.
 */
class BillReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        BankNotifications.billReminder(
            context,
            biller = intent.getStringExtra(EXTRA_BILLER) ?: "TNB",
            amountSen = intent.getLongExtra(EXTRA_AMOUNT, 0L),
            dueDate = intent.getStringExtra(EXTRA_DUE) ?: "soon",
        )
    }

    companion object {
        private const val EXTRA_BILLER = "biller"
        private const val EXTRA_AMOUNT = "amount_sen"
        private const val EXTRA_DUE = "due_date"

        /**
         * Schedules a one-time reminder [delayMillis] from now. Uses an exact alarm when the user
         * allows it (Android 12+ asks for "Alarms & reminders"), otherwise an inexact one that the
         * system may batch with other alarms to save battery.
         * @return true if the alarm is exact.
         */
        fun schedule(context: Context, biller: String, amountSen: Long, dueDate: String, delayMillis: Long): Boolean {
            val intent = Intent(context, BillReminderReceiver::class.java)
                .putExtra(EXTRA_BILLER, biller)
                .putExtra(EXTRA_AMOUNT, amountSen)
                .putExtra(EXTRA_DUE, dueDate)
            val pending = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val triggerAt = SystemClock.elapsedRealtime() + delayMillis
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            }
            return exact
        }

        fun cancel(context: Context) {
            val pending = PendingIntent.getBroadcast(
                context, 0, Intent(context, BillReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return
            context.getSystemService(AlarmManager::class.java).cancel(pending)
        }
    }
}
