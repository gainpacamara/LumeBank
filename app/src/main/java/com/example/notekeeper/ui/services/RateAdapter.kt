package com.example.notekeeper.ui.services

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.data.ExchangeRate
import java.util.Locale

/** One row per currency: "100 JPY · Japanese Yen" and its price in ringgit. */
class RateAdapter : ListAdapter<ExchangeRate, RateAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_detail_row, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val label: TextView = view.findViewById(R.id.tvRowLabel)
        private val value: TextView = view.findViewById(R.id.tvRowValue)

        fun bind(rate: ExchangeRate) {
            label.text = "${rate.currency.unit} ${rate.currency.name} · ${rate.currency.label}"
            value.text = String.format(Locale.US, "RM %.4f", rate.ringgit)
        }
    }

    private object Diff : DiffUtil.ItemCallback<ExchangeRate>() {
        override fun areItemsTheSame(a: ExchangeRate, b: ExchangeRate) = a.currency == b.currency
        override fun areContentsTheSame(a: ExchangeRate, b: ExchangeRate) = a == b
    }
}
