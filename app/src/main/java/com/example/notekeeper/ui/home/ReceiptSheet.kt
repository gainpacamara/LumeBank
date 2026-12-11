package com.example.notekeeper.ui.home

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.notekeeper.R
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.services.BankNotifications
import com.example.notekeeper.ui.theme.Dates
import com.example.notekeeper.ui.theme.Money
import com.google.android.material.bottomsheet.BottomSheetDialog

/** Bottom-sheet receipt for any transaction: tapped from a list, or shown after a payment. */
object ReceiptSheet {

    fun show(context: Context, tx: Transaction, justCompleted: Boolean = false) {
        // Lab 8: a completed payment also posts a system notification.
        if (justCompleted) BankNotifications.transactionDone(context, tx)
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.sheet_receipt, null)
        dialog.setContentView(view)

        val headline = when {
            tx.isCredit -> "Money received"
            justCompleted -> "Payment successful"
            else -> "Money sent"
        }
        view.findViewById<TextView>(R.id.tvReceiptHeadline).text = headline
        view.findViewById<TextView>(R.id.tvReceiptAmount).text = Money.format(tx.amountSen)
        view.findViewById<TextView>(R.id.tvReceiptTitle).text = tx.title
        if (!tx.isCredit) {
            view.findViewById<android.view.View>(R.id.receiptIconBg).setBackgroundResource(R.drawable.bg_icon_circle)
            view.findViewById<ImageView>(R.id.ivReceiptIcon)
                .setColorFilter(ContextCompat.getColor(context, R.color.brand_primary))
        }

        val rows = view.findViewById<LinearLayout>(R.id.receiptRows)
        val details = listOf(
            "Status" to tx.status,
            "Date & time" to Dates.full(tx.timestamp),
            "Details" to tx.subtitle,
            "Category" to tx.category.label,
            (if (tx.isCredit) "Received via" else "Paid with") to tx.method,
            "Reference no." to tx.reference,
        )
        details.forEach { (label, value) ->
            val row = LayoutInflater.from(context).inflate(R.layout.item_detail_row, rows, false)
            row.findViewById<TextView>(R.id.tvRowLabel).text = label
            row.findViewById<TextView>(R.id.tvRowValue).apply {
                text = value
                if (label == "Status") setTextColor(ContextCompat.getColor(context, R.color.brand_success))
            }
            rows.addView(row)
        }

        view.findViewById<android.view.View>(R.id.btnShareReceipt).setOnClickListener {
            val text = buildString {
                appendLine("Lume Bank receipt")
                appendLine("${tx.title}: ${Money.signed(tx.amountSen)}")
                details.forEach { (l, v) -> appendLine("$l: $v") }
            }
            val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(share, "Share receipt"))
        }
        view.findViewById<android.view.View>(R.id.btnReceiptDone).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
