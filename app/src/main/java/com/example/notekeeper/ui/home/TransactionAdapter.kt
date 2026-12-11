package com.example.notekeeper.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.ui.theme.Dates
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.ui.theme.iconRes

class TransactionAdapter(
    private val onClick: (Transaction) -> Unit,
) : ListAdapter<Transaction, TransactionAdapter.Holder>(Diff) {

    /** When true, amounts are masked to match the hidden balance. */
    var amountsHidden: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                notifyItemRangeChanged(0, itemCount)
            }
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_transaction, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: ImageView = view.findViewById(R.id.ivTxIcon)
        private val title: TextView = view.findViewById(R.id.tvTxTitle)
        private val subtitle: TextView = view.findViewById(R.id.tvTxSubtitle)
        private val amount: TextView = view.findViewById(R.id.tvTxAmount)
        private val date: TextView = view.findViewById(R.id.tvTxDate)

        fun bind(tx: Transaction) {
            val ctx = itemView.context
            icon.setImageResource(tx.category.iconRes)
            title.text = tx.title
            subtitle.text = tx.subtitle
            amount.text = if (amountsHidden) "RM ••••" else Money.signed(tx.amountSen)
            amount.setTextColor(ContextCompat.getColor(ctx, if (tx.isCredit) R.color.brand_success else R.color.brand_navy))
            date.text = Dates.relative(tx.timestamp)
            itemView.contentDescription = "${tx.title}, ${Money.signed(tx.amountSen)}, ${Dates.relative(tx.timestamp)}"
            itemView.setOnClickListener { onClick(tx) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(a: Transaction, b: Transaction) = a.id == b.id
        override fun areContentsTheSame(a: Transaction, b: Transaction) = a == b
    }
}
