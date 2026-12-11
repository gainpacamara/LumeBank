package com.example.notekeeper.ui.ai

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.notekeeper.R
import com.example.notekeeper.ui.home.ReceiptSheet
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

class BankAiFragment : Fragment(R.layout.fragment_bank_ai) {

    private val vm: BankViewModel by activityViewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.rvChat)
        val input = view.findViewById<EditText>(R.id.etChat)

        val adapter = ChatAdapter(
            onConfirm = vm::confirmAction,
            onCancel = vm::cancelAction,
            onViewReceipt = { id -> vm.transactionById(id)?.let { ReceiptSheet.show(requireContext(), it) } },
        )
        list.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        list.adapter = adapter
        list.itemAnimator?.changeDuration = 150

        val emptyState = view.findViewById<View>(R.id.aiEmptyState)
        val chipsScroll = view.findViewById<View>(R.id.chipsScroll)
        vm.chat.observe(viewLifecycleOwner) { messages ->
            // Only Solis AI's greeting so far: show the suggestions instead of the conversation.
            val started = messages.size > 1
            emptyState.isVisible = !started
            list.isVisible = started
            chipsScroll.isVisible = started
            val grew = messages.size > adapter.itemCount
            adapter.submitList(messages) {
                if (grew) list.smoothScrollToPosition(messages.lastIndex.coerceAtLeast(0))
            }
        }

        val hello = view.findViewById<TextView>(R.id.tvAiHello)
        vm.userName.observe(viewLifecycleOwner) { name ->
            val first = name.substringBefore(' ').trim()
            hello.text = if (first.isEmpty()) "What should we do today?" else "Hi $first, what should we do today?"
        }
        SUGGESTIONS.forEach { s ->
            val card = view.findViewById<View>(s.viewId)
            card.findViewById<ImageView>(R.id.sugIcon).apply {
                setImageResource(s.icon)
                if (s.tint) setColorFilter(requireContext().getColor(R.color.brand_primary))
            }
            card.findViewById<TextView>(R.id.sugTitle).text = s.title
            card.findViewById<TextView>(R.id.sugSubtitle).text = s.prompt
            card.contentDescription = "${s.title}: ${s.prompt}"
            card.setOnClickListener { vm.sendChat(s.prompt) }
        }

        val balance = view.findViewById<TextView>(R.id.tvAiBalance)
        vm.balance.observe(viewLifecycleOwner) { balance.text = "Available ${Money.format(it)}" }

        val chips = view.findViewById<ChipGroup>(R.id.chipsPrompts)
        PROMPTS.forEach { prompt ->
            val chip = layoutInflater.inflate(R.layout.item_chip_action, chips, false) as Chip
            chip.text = prompt
            chip.setOnClickListener { vm.sendChat(prompt) }
            chips.addView(chip)
        }

        val send = {
            val text = input.text.toString()
            if (text.isNotBlank()) {
                vm.sendChat(text)
                input.text.clear()
            }
        }
        view.findViewById<View>(R.id.btnSend).setOnClickListener { send() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) { send(); true } else false
        }
    }

    private data class Suggestion(val viewId: Int, val icon: Int, val tint: Boolean, val title: String, val prompt: String)

    private companion object {
        val SUGGESTIONS = listOf(
            Suggestion(R.id.sugPay, R.drawable.ic_transfer, true, "Pay someone", "Pay RM50 to @Amelia"),
            Suggestion(R.id.sugPocket, R.drawable.ic_wallet_add, false, "Top up a pocket", "Move RM200 to Travel Pocket"),
            Suggestion(R.id.sugBill, R.drawable.ic_receipt, true, "Pay a bill", "Snap & Pay my TNB bill"),
            Suggestion(R.id.sugMoney, R.drawable.ic_pie, true, "Check my money", "How much did I spend this month?"),
        )
        val PROMPTS = listOf("Pay RM50 to @Amelia", "Move RM200 to Travel Pocket", "Snap & Pay TNB Bill", "What's my balance?")
    }
}
