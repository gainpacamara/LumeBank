package com.example.notekeeper.ui.home

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.notekeeper.R
import com.example.notekeeper.data.MockData
import com.example.notekeeper.data.TxResult
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.ui.theme.dp
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.textfield.TextInputLayout

/** Scan QR (simulated camera) and My QR (receive money) in one sheet. */
object QrSheet {

    private val merchants = listOf("Kedai Kopi Ah Seng", "Nasi Lemak Wanjo", "Village Park Restaurant", "Mydin Mart")

    fun show(context: Context, vm: BankViewModel, openMyQr: Boolean = false) {
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.sheet_qr, null)
        dialog.setContentView(view)

        val scanPanel = view.findViewById<View>(R.id.panelScan)
        val myPanel = view.findViewById<View>(R.id.panelMyQr)
        val scanLine = view.findViewById<View>(R.id.scanLine)
        val result = view.findViewById<View>(R.id.scanResult)
        val simulate = view.findViewById<View>(R.id.btnSimulateScan)
        val tilAmount = view.findViewById<TextInputLayout>(R.id.tilQrAmount)
        val merchantText = view.findViewById<TextView>(R.id.tvMerchant)

        view.findViewById<TextView>(R.id.tvMyQrName).text = vm.userName.value
        view.findViewById<TextView>(R.id.tvMyQrAccount).text = "Lume Bank · ${MockData.ACCOUNT_NUMBER}"

        val animationsOn = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val scanAnim = ObjectAnimator.ofFloat(scanLine, View.TRANSLATION_Y, 0f, context.dp(150f)).apply {
            duration = 1_600
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
        if (animationsOn) scanAnim.start()
        dialog.setOnDismissListener { scanAnim.cancel() }

        view.findViewById<MaterialButtonToggleGroup>(R.id.qrToggle).addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val scan = id == R.id.btnModeScan
            scanPanel.isVisible = scan
            myPanel.isVisible = !scan
            if (scan && animationsOn && !result.isVisible) scanAnim.start() else scanAnim.pause()
        }

        if (openMyQr) view.findViewById<MaterialButtonToggleGroup>(R.id.qrToggle).check(R.id.btnModeMyQr)

        var merchant = merchants.first()
        simulate.setOnClickListener {
            merchant = merchants.random()
            merchantText.text = merchant
            scanAnim.cancel()
            scanLine.isVisible = false
            simulate.isVisible = false
            result.isVisible = true
            tilAmount.editText?.requestFocus()
        }

        tilAmount.editText?.doAfterTextChanged { tilAmount.error = null }
        val pay = {
            val amount = Money.parseToSen(tilAmount.editText?.text)
            if (amount == null) {
                tilAmount.error = "Enter an amount, like 8.50"
            } else when (val r = vm.payQr(merchant, amount)) {
                is TxResult.Success -> {
                    dialog.dismiss()
                    ReceiptSheet.show(context, r.transaction, justCompleted = true)
                }
                is TxResult.Failure -> tilAmount.error = r.message
            }
        }
        view.findViewById<View>(R.id.btnQrPay).setOnClickListener { pay() }
        tilAmount.editText?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { pay(); true } else false
        }
        dialog.show()
    }
}
