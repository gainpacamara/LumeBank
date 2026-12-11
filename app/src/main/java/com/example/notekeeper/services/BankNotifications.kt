package com.example.notekeeper.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.notekeeper.R
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.ui.MainAppActivity
import com.example.notekeeper.ui.theme.Money

/**
 * Lab 8: one place for Lume Bank's notification channels and the notifications it posts.
 * Users can mute each channel separately in system settings.
 */
object BankNotifications {

    const val CHANNEL_PAYMENTS = "payments"
    const val CHANNEL_REMINDERS = "bill_reminders"
    const val CHANNEL_SYNC = "statement_sync"

    private const val ID_REMINDER = 2001
    private const val ID_SYNC = 3001

    /** Creates the channels once; safe to call on every app start (API 26+ only). */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_PAYMENTS, "Payment alerts", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Money sent, received and moved between pockets" },
                NotificationChannel(CHANNEL_REMINDERS, "Bill reminders", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Reminders you set for upcoming bills" },
                NotificationChannel(CHANNEL_SYNC, "Statement sync", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Background statement downloads" },
            ),
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Basic notification after a successful transaction. */
    fun transactionDone(context: Context, tx: Transaction) {
        val title = if (tx.isCredit) "Money received" else "Payment successful"
        val text = "${Money.signed(tx.amountSen)} · ${tx.title}"
        post(
            context,
            tx.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL_PAYMENTS)
                .setSmallIcon(R.drawable.ic_check_circle)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n${tx.subtitle}\nRef: ${tx.reference}"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(openApp(context))
                .setAutoCancel(true),
        )
    }

    /** Actionable notification fired by the AlarmManager bill reminder. */
    fun billReminder(context: Context, biller: String, amountSen: Long, dueDate: String) {
        post(
            context,
            ID_REMINDER,
            NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle("$biller bill due $dueDate")
                .setContentText("${Money.format(amountSen)} is due soon. Pay with JomPAY in Lume Bank.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(openApp(context))
                .addAction(R.drawable.ic_receipt, "Pay now", openApp(context))
                .setAutoCancel(true),
        )
    }

    /** Posted by the JobScheduler job when the statement sync finishes. */
    fun statementSynced(context: Context, transactions: Int) {
        post(
            context,
            ID_SYNC,
            NotificationCompat.Builder(context, CHANNEL_SYNC)
                .setSmallIcon(R.drawable.ic_receipt)
                .setContentTitle("Statement synced")
                .setContentText("$transactions transactions downloaded for November 2026.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openApp(context))
                .setAutoCancel(true),
        )
    }

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!canPost(context)) return
        @Suppress("MissingPermission") // checked in canPost()
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    /** Brings the signed-in tabs back to the front (reusing the open screen instead of stacking a new one). */
    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainAppActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
