package com.example.notekeeper.ui.home

import android.content.Context
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.notekeeper.R
import com.example.notekeeper.data.MockData
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.data.TxResult
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputLayout

/** Builds the Home quick-action sheets. Each one moves money through [BankViewModel]. */
class ActionSheets(private val context: Context, private val vm: BankViewModel) {

    private data class Field(
        val hint: String,
        val inputType: Int = InputType.TYPE_CLASS_TEXT,
        val helper: String? = null,
        val validate: (String) -> String? = { null },
    )

    private data class FormSpec(
        val title: String,
        val subtitle: String,
        val submitLabel: String,
        val optionsLabel: String? = null,
        val options: List<String> = emptyList(),
        val optionRequiredMessage: String? = null,
        val onOptionPicked: ((String, TextInputLayout) -> Unit)? = null,
        val field1: Field? = null,
        val field2: Field? = null,
        val quickAmounts: List<Long> = listOf(1_000, 5_000, 10_000),
        val submit: (option: String?, f1: String, f2: String, amountSen: Long) -> TxResult,
    )

    fun duitNow() = open(
        FormSpec(
            title = "DuitNow Transfer",
            subtitle = "Instant and free to any Malaysian bank or e-wallet",
            submitLabel = "Transfer now",
            optionsLabel = "Recent",
            options = MockData.contacts.map { it.name },
            onOptionPicked = { name, til -> til.editText?.setText(name) },
            field1 = Field(
                hint = "Mobile no., NRIC, account no. or name",
                helper = "Example: 012-345 6789",
                validate = { v ->
                    val digits = v.filter(Char::isDigit)
                    when {
                        v.isEmpty() -> "Enter who you're sending to"
                        v.all { it.isDigit() || it == '-' || it == ' ' || it == '+' } && digits.length < 10 ->
                            "Enter a full mobile, NRIC or account number"
                        else -> null
                    }
                },
            ),
            field2 = Field(hint = "Recipient reference (optional)"),
            submit = { _, recipient, note, amount -> vm.sendDuitNow(recipient, amount, note) },
        ),
    )

    fun jomPay() = open(
        FormSpec(
            title = "JomPAY",
            subtitle = "Pay bills to over 7,000 billers nationwide",
            submitLabel = "Pay bill",
            optionsLabel = "Biller",
            options = MockData.billers,
            optionRequiredMessage = "Choose a biller",
            field1 = Field(
                hint = "Ref-1 (account number)",
                inputType = InputType.TYPE_CLASS_NUMBER,
                validate = { v -> if (v.length < 6) "Enter the account number shown on your bill" else null },
            ),
            quickAmounts = listOf(5_000, 10_000, 15_000),
            submit = { biller, ref, _, amount -> vm.payJomPay(biller!!, ref, amount) },
        ),
    )

    fun topUp() = open(
        FormSpec(
            title = "Instant Top-Up",
            subtitle = "Add money from another bank via FPX. Arrives instantly.",
            submitLabel = "Top up now",
            optionsLabel = "From",
            options = MockData.topUpSources,
            optionRequiredMessage = "Choose the bank to top up from",
            quickAmounts = listOf(10_000, 50_000, 100_000),
            submit = { bank, _, _, amount -> vm.topUp(bank!!, amount) },
        ),
    )

    fun addToPocket(pocket: Pocket) = open(
        FormSpec(
            title = "Add to ${pocket.name}",
            subtitle = "${Money.format(pocket.savedSen)} of ${Money.formatWhole(pocket.targetSen)} saved" + if (pocket.goal.isEmpty()) "" else " · ${pocket.goal}",
            submitLabel = "Add to pocket",
            quickAmounts = listOf(5_000, 10_000, 20_000),
            submit = { _, _, _, amount -> vm.addToPocket(pocket.id, amount) },
        ),
    )

    fun notifications() {
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.sheet_notifications, null)
        val list = view.findViewById<LinearLayout>(R.id.notificationList)
        MockData.notifications.forEach { n ->
            val row = LayoutInflater.from(context).inflate(R.layout.item_notification, list, false)
            row.findViewById<TextView>(R.id.tvNotifTitle).text = n.title
            row.findViewById<TextView>(R.id.tvNotifBody).text = n.body
            row.findViewById<TextView>(R.id.tvNotifTime).text = n.timeLabel
            list.addView(row)
        }
        dialog.setContentView(view)
        dialog.show()
    }

    private fun open(spec: FormSpec) {
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.sheet_payment_form, null)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.tvSheetTitle).text = spec.title
        view.findViewById<TextView>(R.id.tvSheetSubtitle).text = spec.subtitle
        view.findViewById<TextView>(R.id.tvAvailable).text = "Available balance: ${Money.format(vm.balanceSen)}"

        val til1 = view.findViewById<TextInputLayout>(R.id.tilField1)
        val til2 = view.findViewById<TextInputLayout>(R.id.tilField2)
        val tilAmount = view.findViewById<TextInputLayout>(R.id.tilAmount)
        bindField(til1, spec.field1)
        bindField(til2, spec.field2)

        // Options (contacts / billers / banks)
        val optionsLabel = view.findViewById<TextView>(R.id.tvOptionsLabel)
        val chips = view.findViewById<ChipGroup>(R.id.chipsOptions)
        val hasOptions = spec.options.isNotEmpty()
        optionsLabel.isVisible = hasOptions
        view.findViewById<View>(R.id.optionsScroller).isVisible = hasOptions
        optionsLabel.text = spec.optionsLabel
        spec.options.forEach { label ->
            chips.addView(inflateChip(R.layout.item_chip_choice, chips).apply {
                text = label
                id = View.generateViewId()
            })
        }
        fun selectedOption(): String? =
            chips.checkedChipId.takeIf { it != View.NO_ID }?.let { view.findViewById<Chip>(it).text.toString() }
        chips.setOnCheckedStateChangeListener { _, _ ->
            optionsLabel.setTextColor(ContextCompat.getColor(context, R.color.brand_navy))
            optionsLabel.text = spec.optionsLabel
            selectedOption()?.let { spec.onOptionPicked?.invoke(it, til1) }
        }

        // Amount + quick amounts
        val amountEdit = tilAmount.editText!!
        amountEdit.doAfterTextChanged { tilAmount.error = null }
        val quick = view.findViewById<ChipGroup>(R.id.chipsQuickAmount)
        spec.quickAmounts.forEach { sen ->
            quick.addView(inflateChip(R.layout.item_chip_action, quick).apply {
                text = Money.formatWhole(sen)
                setOnClickListener { amountEdit.setText((sen / 100).toString()); amountEdit.setSelection(amountEdit.length()) }
            })
        }

        val submit = view.findViewById<MaterialButton>(R.id.btnSheetSubmit)
        submit.text = spec.submitLabel
        val doSubmit = submit@{
            var ok = true
            val option = selectedOption()
            if (spec.optionRequiredMessage != null && option == null) {
                optionsLabel.text = spec.optionRequiredMessage
                optionsLabel.setTextColor(ContextCompat.getColor(context, R.color.brand_error))
                ok = false
            }
            val v1 = til1.editText?.text?.toString()?.trim().orEmpty()
            val v2 = til2.editText?.text?.toString()?.trim().orEmpty()
            spec.field1?.validate?.invoke(v1)?.let { til1.error = it; ok = false }
            spec.field2?.validate?.invoke(v2)?.let { til2.error = it; ok = false }
            val amount = Money.parseToSen(amountEdit.text)
            if (amount == null) {
                tilAmount.error = "Enter an amount, like 50 or 12.90"
                ok = false
            }
            if (!ok || amount == null) return@submit

            when (val result = spec.submit(option, v1, v2, amount)) {
                is TxResult.Success -> {
                    dialog.dismiss()
                    ReceiptSheet.show(context, result.transaction, justCompleted = true)
                }
                is TxResult.Failure -> tilAmount.error = result.message
            }
        }
        submit.setOnClickListener { doSubmit() }
        amountEdit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { doSubmit(); true } else false
        }
        dialog.show()
    }

    private fun bindField(til: TextInputLayout, field: Field?) {
        til.isVisible = field != null
        if (field == null) return
        til.hint = field.hint
        til.helperText = field.helper
        til.editText?.inputType = field.inputType
        til.editText?.doAfterTextChanged { til.error = null }
    }

    private fun inflateChip(layout: Int, parent: ChipGroup): Chip =
        LayoutInflater.from(context).inflate(layout, parent, false) as Chip
}
