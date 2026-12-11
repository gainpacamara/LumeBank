package com.example.notekeeper.ui.insights

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.notekeeper.R
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.SpendingSummary
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.ui.home.ReceiptSheet
import com.example.notekeeper.ui.theme.Dates
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.ui.theme.colorRes
import com.example.notekeeper.ui.theme.iconRes
import com.example.notekeeper.viewmodel.BankViewModel

class InsightsFragment : Fragment(R.layout.fragment_insights) {

    private val vm: BankViewModel by activityViewModels()

    private var selected: Category? = null
    private var summary = SpendingSummary(emptyList())
    private var firstRender = true

    private lateinit var donut: DonutChartView
    private lateinit var categoryList: LinearLayout
    private lateinit var detailTitle: TextView
    private lateinit var detailSubtitle: TextView
    private lateinit var detailList: LinearLayout

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        donut = view.findViewById(R.id.donut)
        categoryList = view.findViewById(R.id.categoryList)
        detailTitle = view.findViewById(R.id.tvDetailTitle)
        detailSubtitle = view.findViewById(R.id.tvDetailSubtitle)
        detailList = view.findViewById(R.id.detailList)
        view.findViewById<TextView>(R.id.tvMonth).text = "${Dates.monthLabel(System.currentTimeMillis())} · month to date"

        donut.onSliceSelected = { index ->
            selected = index?.let { summary.totals[it].category }
            renderSelection()
        }

        vm.transactions.observe(viewLifecycleOwner) {
            summary = vm.moneyOutThisMonth()
            donut.setData(
                summary.totals.map {
                    DonutChartView.Slice(it.category.label, it.totalSen, ContextCompat.getColor(requireContext(), it.category.colorRes))
                },
                animate = firstRender,
            )
            firstRender = false
            renderCategories()
            renderSelection()
        }
    }

    private fun renderCategories() {
        categoryList.removeAllViews()
        val total = summary.totalSen.coerceAtLeast(1)
        summary.totals.forEach { ct ->
            val row = layoutInflater.inflate(R.layout.item_category, categoryList, false)
            row.tag = ct.category
            val color = ContextCompat.getColor(requireContext(), ct.category.colorRes)
            row.findViewById<View>(R.id.categoryDot).backgroundTintList =
                ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 0x2E))
            row.findViewById<ImageView>(R.id.ivCategoryIcon).apply {
                setImageResource(ct.category.iconRes)
                imageTintList = ColorStateList.valueOf(color)
            }
            row.findViewById<TextView>(R.id.tvCategoryName).text = ct.category.label
            row.findViewById<TextView>(R.id.tvCategoryCount).text =
                if (ct.count == 1) "1 transaction" else "${ct.count} transactions"
            row.findViewById<TextView>(R.id.tvCategoryAmount).text = Money.format(ct.totalSen)
            row.findViewById<TextView>(R.id.tvCategoryPercent).text = "${percent(ct.totalSen, total)}%"
            row.setOnClickListener {
                selected = if (selected == ct.category) null else ct.category
                renderSelection()
            }
            categoryList.addView(row)
        }
    }

    private fun renderSelection() {
        val index = summary.totals.indexOfFirst { it.category == selected }.takeIf { it >= 0 }
        donut.selectedIndex = index
        val total = summary.totalSen

        for (i in 0 until categoryList.childCount) {
            val row = categoryList.getChildAt(i)
            val isSelected = row.tag == selected
            row.setBackgroundResource(if (isSelected) R.drawable.bg_row_selected else 0)
            row.isSelected = isSelected
        }

        val monthTx = vm.transactions.value.orEmpty()
            .filter { it.amountSen < 0 && it.timestamp >= Dates.startOfMonth() && it.category in Category.MONEY_OUT }

        val items: List<Transaction>
        val current = index?.let { summary.totals[it] }
        if (current == null) {
            donut.setCenterText(Money.format(total), "Total money out")
            donut.contentDescription = "Money out chart. Total ${Money.format(total)} this month."
            detailTitle.text = "Largest expenses"
            detailSubtitle.text = "Across all categories this month"
            items = monthTx.sortedBy { it.amountSen }.take(5)
        } else {
            donut.setCenterText(Money.format(current.totalSen), "${current.category.label} · ${percent(current.totalSen, total.coerceAtLeast(1))}%")
            donut.contentDescription = "${current.category.label}: ${Money.format(current.totalSen)} of ${Money.format(total)}."
            detailTitle.text = current.category.label
            detailSubtitle.text = "${current.count} transactions · average ${Money.format(if (current.count == 0) 0 else current.totalSen / current.count)}"
            items = monthTx.filter { it.category == current.category }.sortedByDescending { it.timestamp }
        }

        detailList.removeAllViews()
        if (items.isEmpty()) {
            detailList.addView(TextView(requireContext()).apply {
                setTextAppearance(R.style.Blu_Text_Muted)
                text = "No spending here yet this month."
                setPadding(0, 24, 0, 24)
            })
        }
        items.forEach { tx -> detailList.addView(transactionRow(tx)) }
    }

    private fun transactionRow(tx: Transaction): View {
        val row = LayoutInflater.from(requireContext()).inflate(R.layout.item_transaction, detailList, false)
        row.findViewById<ImageView>(R.id.ivTxIcon).setImageResource(tx.category.iconRes)
        row.findViewById<TextView>(R.id.tvTxTitle).text = tx.title
        row.findViewById<TextView>(R.id.tvTxSubtitle).text = tx.subtitle
        row.findViewById<TextView>(R.id.tvTxAmount).text = Money.signed(tx.amountSen)
        row.findViewById<TextView>(R.id.tvTxDate).text = Dates.relative(tx.timestamp)
        row.setOnClickListener { ReceiptSheet.show(requireContext(), tx) }
        return row
    }

    private fun percent(part: Long, total: Long): Int = Math.round(part * 100.0 / total).toInt()
}
