package com.example.notekeeper.ui.home

import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.data.MockData
import com.example.notekeeper.ui.MainAppActivity
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.button.MaterialButton
import java.util.Calendar

class HomeFragment : Fragment(R.layout.fragment_home) {

    private val vm: BankViewModel by activityViewModels()
    private var showAll = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val sheets = ActionSheets(requireContext(), vm)

        // Header
        view.findViewById<TextView>(R.id.tvGreeting).text = greeting()
        vm.userName.observe(viewLifecycleOwner) { name ->
            view.findViewById<TextView>(R.id.tvUserName).text = name
            view.findViewById<TextView>(R.id.tvInitials).text = ProfileSheet.initials(name)
        }
        view.findViewById<View>(R.id.tvInitials).setOnClickListener { ProfileSheet.show(requireActivity(), vm) }
        view.findViewById<View>(R.id.btnNotifications).setOnClickListener {
            view.findViewById<View>(R.id.notificationDot).visibility = View.GONE
            sheets.notifications()
        }

        // Balance card
        val tvBalance = view.findViewById<TextView>(R.id.tvBalance)
        val tvInterest = view.findViewById<TextView>(R.id.tvInterestToday)
        val toggle = view.findViewById<ImageButton>(R.id.btnToggleBalance)
        view.findViewById<TextView>(R.id.tvAccount).text = "Acc ••••${MockData.ACCOUNT_NUMBER.takeLast(4)}"
        toggle.setOnClickListener { vm.toggleBalanceHidden() }

        // Pockets
        val pocketAdapter = PocketAdapter(
            onAdd = sheets::addToPocket,
            onEdit = { PocketSheet.show(requireContext(), vm, it) },
        )
        view.findViewById<View>(R.id.btnNewPocket).setOnClickListener { PocketSheet.show(requireContext(), vm) }
        val noPockets = view.findViewById<View>(R.id.tvNoPockets)
        view.findViewById<RecyclerView>(R.id.rvPockets).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = pocketAdapter
        }
        val tvPocketsTotal = view.findViewById<TextView>(R.id.tvPocketsTotal)
        vm.pockets.observe(viewLifecycleOwner) { pockets ->
            pocketAdapter.submitList(pockets)
            noPockets.visibility = if (pockets.isEmpty()) View.VISIBLE else View.GONE
            tvPocketsTotal.visibility = if (pockets.isEmpty()) View.GONE else View.VISIBLE
            tvPocketsTotal.text = "${Money.format(pockets.sumOf { it.savedSen })} saved"
        }

        // Transactions
        val txAdapter = TransactionAdapter { ReceiptSheet.show(requireContext(), it) }
        view.findViewById<RecyclerView>(R.id.rvTransactions).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = txAdapter
        }
        val seeAll = view.findViewById<MaterialButton>(R.id.btnSeeAll)
        val noTransactions = view.findViewById<TextView>(R.id.tvNoTransactions)
        val renderTransactions = {
            val all = vm.transactions.value.orEmpty()
            txAdapter.submitList(if (showAll) all else all.take(RECENT_COUNT))
            seeAll.text = if (showAll) "Show less" else "See all"
            seeAll.visibility = if (all.size > RECENT_COUNT) View.VISIBLE else View.GONE
            noTransactions.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        }
        seeAll.setOnClickListener { showAll = !showAll; renderTransactions() }
        vm.transactions.observe(viewLifecycleOwner) { renderTransactions() }

        val renderBalance = {
            val hidden = vm.balanceHidden.value == true
            val balance = vm.balance.value ?: 0L
            tvBalance.text = if (hidden) Money.MASKED else Money.format(balance)
            val earned = if (hidden) "+ RM ••••" else "+ " + Money.format(dailyInterestSen(balance))
            tvInterest.text = "4.0% p.a. · $earned earned today"
            toggle.setImageResource(if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye)
            toggle.contentDescription = if (hidden) "Show balance" else "Hide balance"
            txAdapter.amountsHidden = hidden
        }
        vm.balance.observe(viewLifecycleOwner) { renderBalance() }
        vm.balanceHidden.observe(viewLifecycleOwner) { renderBalance() }

        // Quick actions
        bindQuickAction(view, R.id.qaDuitNow, R.drawable.ic_duitnow, "DuitNow") { sheets.duitNow() }
        bindQuickAction(view, R.id.qaQr, R.drawable.ic_qr_scan, "Scan / My QR") { QrSheet.show(requireContext(), vm) }
        bindQuickAction(view, R.id.qaJompay, R.drawable.ic_jompay, "JomPAY") { sheets.jomPay() }
        bindQuickAction(view, R.id.qaTopUp, R.drawable.ic_wallet_add, "Top-Up") { sheets.topUp() }

        view.findViewById<View>(R.id.cardAskAi).setOnClickListener {
            (activity as? MainAppActivity)?.selectTab(R.id.nav_ai)
        }
    }

    private fun bindQuickAction(root: View, id: Int, icon: Int, label: String, onClick: () -> Unit) {
        val item = root.findViewById<View>(id)
        item.findViewById<ImageView>(R.id.qaIcon).setImageResource(icon)
        item.findViewById<TextView>(R.id.qaLabel).text = label
        item.contentDescription = label
        item.setOnClickListener { onClick() }
    }

    /** 4.0% p.a. accrued daily on the current balance. */
    private fun dailyInterestSen(balanceSen: Long): Long = Math.round(balanceSen * 0.04 / 365)

    private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..18 -> "Good afternoon"
        else -> "Good evening"
    }

    private companion object {
        const val RECENT_COUNT = 6
    }
}
