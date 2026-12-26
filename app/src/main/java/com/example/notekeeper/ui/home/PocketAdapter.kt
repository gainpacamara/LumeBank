package com.example.notekeeper.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.ui.theme.Money
import com.google.android.material.progressindicator.CircularProgressIndicator

class PocketAdapter(
    private val onAdd: (Pocket) -> Unit,
    private val onEdit: (Pocket) -> Unit,
) : ListAdapter<Pocket, PocketAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_pocket, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val name: TextView = view.findViewById(R.id.tvPocketName)
        private val goal: TextView = view.findViewById(R.id.tvPocketGoal)
        private val amount: TextView = view.findViewById(R.id.tvPocketAmount)
        private val target: TextView = view.findViewById(R.id.tvPocketTarget)
        private val progress: CircularProgressIndicator = view.findViewById(R.id.pocketProgress)
        private val percent: TextView = view.findViewById(R.id.tvPocketPercent)
        private val add: View = view.findViewById(R.id.btnAddToPocket)

        fun bind(pocket: Pocket) {
            name.text = pocket.name
            goal.text = pocket.goal.ifEmpty { "Tap to add a goal" }
            amount.text = Money.format(pocket.savedSen)
            target.text = if (pocket.progressPercent >= 100) "Goal reached" else "of ${Money.formatWhole(pocket.targetSen)}"
            progress.setProgressCompat(pocket.progressPercent.coerceIn(0, 100), true)
            percent.text = "${pocket.progressPercent.coerceAtMost(100)}%"
            itemView.contentDescription = "${pocket.name}, ${Money.format(pocket.savedSen)} of ${Money.formatWhole(pocket.targetSen)}, ${pocket.progressPercent}% saved. Tap to edit"
            itemView.setOnClickListener { onEdit(pocket) }
            add.contentDescription = "Add money to ${pocket.name}"
            add.setOnClickListener { onAdd(pocket) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Pocket>() {
        override fun areItemsTheSame(a: Pocket, b: Pocket) = a.id == b.id
        override fun areContentsTheSame(a: Pocket, b: Pocket) = a == b
    }
}
