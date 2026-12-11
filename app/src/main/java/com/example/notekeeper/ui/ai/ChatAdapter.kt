package com.example.notekeeper.ui.ai

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.data.ChatMessage
import com.example.notekeeper.data.ConfirmStatus
import com.example.notekeeper.data.MockData
import com.example.notekeeper.data.PendingAction
import com.example.notekeeper.ui.theme.Money
import com.google.android.material.button.MaterialButton

class ChatAdapter(
    private val onConfirm: (Long) -> Unit,
    private val onCancel: (Long) -> Unit,
    private val onViewReceipt: (String) -> Unit,
) : ListAdapter<ChatMessage, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is ChatMessage.User -> TYPE_USER
        is ChatMessage.Bot -> TYPE_BOT
        is ChatMessage.Typing -> TYPE_TYPING
        is ChatMessage.Confirm -> TYPE_CONFIRM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_USER -> TextHolder(inflater.inflate(R.layout.item_chat_user, parent, false))
            TYPE_BOT -> TextHolder(inflater.inflate(R.layout.item_chat_bot, parent, false))
            TYPE_TYPING -> TypingHolder(inflater.inflate(R.layout.item_chat_typing, parent, false))
            else -> ConfirmHolder(inflater.inflate(R.layout.item_chat_confirm, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val msg = getItem(position)) {
            is ChatMessage.User -> (holder as TextHolder).bind(msg.text)
            is ChatMessage.Bot -> (holder as TextHolder).bind(msg.text)
            is ChatMessage.Typing -> (holder as TypingHolder).bind()
            is ChatMessage.Confirm -> (holder as ConfirmHolder).bind(msg)
        }
    }

    private class TextHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val text: TextView = view.findViewById(R.id.tvMessage)
        fun bind(value: String) {
            text.text = value
        }
    }

    private class TypingHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val dots: View = view.findViewById(R.id.typingDots)
        fun bind() {
            dots.startAnimation(AlphaAnimation(0.35f, 1f).apply {
                duration = 600
                repeatMode = Animation.REVERSE
                repeatCount = Animation.INFINITE
            })
        }
    }

    private inner class ConfirmHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val kind: TextView = view.findViewById(R.id.tvConfirmKind)
        private val icon: ImageView = view.findViewById(R.id.ivConfirmIcon)
        private val title: TextView = view.findViewById(R.id.tvConfirmTitle)
        private val subtitle: TextView = view.findViewById(R.id.tvConfirmSubtitle)
        private val amount: TextView = view.findViewById(R.id.tvConfirmAmount)
        private val rows: LinearLayout = view.findViewById(R.id.confirmRows)
        private val actions: View = view.findViewById(R.id.confirmActions)
        private val confirm: MaterialButton = view.findViewById(R.id.btnConfirmAction)
        private val cancel: View = view.findViewById(R.id.btnCancelAction)
        private val statusRow: View = view.findViewById(R.id.confirmStatus)
        private val statusIcon: ImageView = view.findViewById(R.id.ivStatus)
        private val statusText: TextView = view.findViewById(R.id.tvStatus)
        private val receipt: View = view.findViewById(R.id.btnViewReceipt)

        fun bind(msg: ChatMessage.Confirm) {
            val ctx = itemView.context
            val from = "Main account •• ${MockData.ACCOUNT_NUMBER.takeLast(4)}"
            val details: List<Pair<String, String>>
            when (val a = msg.action) {
                is PendingAction.PayContact -> {
                    kind.text = "DuitNow Transfer"
                    icon.setImageResource(R.drawable.ic_transfer)
                    title.text = a.contact.name
                    subtitle.text = "@${a.contact.name.substringBefore(' ')} · ${a.contact.bank} ${a.contact.account}"
                    confirm.text = "Confirm & Pay"
                    details = listOf("From" to from, "Fee" to "Free", "Arrives" to "Instantly")
                }
                is PendingAction.MoveToPocket -> {
                    kind.text = "Save Pocket"
                    icon.setImageResource(R.drawable.ic_savings)
                    title.text = a.pocketName
                    subtitle.text = "Internal transfer"
                    confirm.text = "Confirm & Move"
                    details = listOf("From" to from, "To" to a.pocketName, "Interest" to "Keeps earning 4.0% p.a.")
                }
                is PendingAction.PayBill -> {
                    kind.text = "Snap & Pay · JomPAY"
                    icon.setImageResource(R.drawable.ic_camera)
                    title.text = "Tenaga Nasional (${a.biller})"
                    subtitle.text = "Account ${a.account}"
                    confirm.text = "Confirm & Pay"
                    details = listOf("Bill period" to a.billPeriod, "Due date" to a.dueDate, "From" to from)
                }
            }
            amount.text = Money.format(msg.action.amountSen)

            rows.removeAllViews()
            details.forEach { (label, value) ->
                val row = LayoutInflater.from(ctx).inflate(R.layout.item_detail_row, rows, false)
                row.findViewById<TextView>(R.id.tvRowLabel).text = label
                row.findViewById<TextView>(R.id.tvRowValue).text = value
                rows.addView(row)
            }

            val pending = msg.status == ConfirmStatus.PENDING
            actions.isVisible = pending
            statusRow.isVisible = !pending
            confirm.setOnClickListener { onConfirm(msg.id) }
            cancel.setOnClickListener { onCancel(msg.id) }

            val (iconRes, colorRes, label) = when (msg.status) {
                ConfirmStatus.CONFIRMED -> Triple(R.drawable.ic_check_circle, R.color.brand_success, "Completed\n${msg.resultNote.orEmpty()}")
                ConfirmStatus.CANCELLED -> Triple(R.drawable.ic_close, R.color.brand_muted, msg.resultNote.orEmpty())
                ConfirmStatus.FAILED -> Triple(R.drawable.ic_info, R.color.brand_error, msg.resultNote.orEmpty())
                ConfirmStatus.PENDING -> Triple(0, R.color.brand_navy, "")
            }
            if (!pending) {
                val color = ContextCompat.getColor(ctx, colorRes)
                statusIcon.setImageResource(iconRes)
                statusIcon.setColorFilter(color)
                statusText.text = label
                statusText.setTextColor(color)
            }
            receipt.isVisible = msg.status == ConfirmStatus.CONFIRMED && msg.transactionId != null
            receipt.setOnClickListener { msg.transactionId?.let(onViewReceipt) }
            itemView.alpha = if (msg.status == ConfirmStatus.CANCELLED) 0.7f else 1f
        }
    }

    private object Diff : DiffUtil.ItemCallback<ChatMessage>() {
        override fun areItemsTheSame(a: ChatMessage, b: ChatMessage) = a.id == b.id && a::class == b::class
        override fun areContentsTheSame(a: ChatMessage, b: ChatMessage) = a == b
    }

    private companion object {
        const val TYPE_USER = 0
        const val TYPE_BOT = 1
        const val TYPE_TYPING = 2
        const val TYPE_CONFIRM = 3
    }
}
