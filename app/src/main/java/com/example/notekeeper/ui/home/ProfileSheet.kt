package com.example.notekeeper.ui.home

import android.app.Activity
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.example.notekeeper.R
import com.example.notekeeper.data.MockData
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.auth.BiometricSignIn
import com.example.notekeeper.ui.auth.logOut
import com.google.android.material.materialswitch.MaterialSwitch
import com.example.notekeeper.ui.services.SmartServicesActivity
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Profile summary opened from the Home avatar, with Log out behind a confirmation. */
object ProfileSheet {

    fun show(activity: Activity, vm: BankViewModel) {
        val dialog = BottomSheetDialog(activity)
        val view = LayoutInflater.from(activity).inflate(R.layout.sheet_profile, null)
        dialog.setContentView(view)

        val name = vm.userName.value.orEmpty()
        view.findViewById<TextView>(R.id.tvProfileInitials).text = initials(name)
        view.findViewById<TextView>(R.id.tvProfileName).text = name
        view.findViewById<TextView>(R.id.tvProfileAccount).text =
            vm.userEmail.value.orEmpty().ifEmpty { "Savings account" }
        view.findViewById<TextView>(R.id.tvProfileCardAcc).text = "•••• ${MockData.ACCOUNT_NUMBER.takeLast(4)}"
        view.findViewById<TextView>(R.id.tvProfileBalance).text = Money.format(vm.balanceSen)

        val rows = view.findViewById<LinearLayout>(R.id.profileRows)
        listOf(
            "Account number" to MockData.ACCOUNT_NUMBER,
            "In Save Pockets" to Money.format(vm.pockets.value.orEmpty().sumOf { it.savedSen }),
            "Card" to "Visa •• ${vm.card.value?.last4.orEmpty()}" + if (vm.card.value?.frozen == true) " (frozen)" else "",
        ).forEach { (label, value) ->
            val row = LayoutInflater.from(activity).inflate(R.layout.item_detail_row, rows, false)
            row.findViewById<TextView>(R.id.tvRowLabel).text = label
            row.findViewById<TextView>(R.id.tvRowValue).text = value
            rows.addView(row)
        }

        bindRow(view, R.id.btnMyQr, R.drawable.ic_qr_scan, "My QR Code")
        bindRow(view, R.id.btnSmartServices, R.drawable.ic_bolt, "Smart Services")
        bindRow(view, R.id.btnLogOut, R.drawable.ic_logout, "Log out", danger = true)

        view.findViewById<android.view.View>(R.id.btnMyQr).setOnClickListener {
            dialog.dismiss()
            QrSheet.show(activity, vm, openMyQr = true)
        }

        bindBiometric(activity, view, vm)

        view.findViewById<android.view.View>(R.id.btnSmartServices).setOnClickListener {
            dialog.dismiss()
            activity.startActivity(android.content.Intent(activity, SmartServicesActivity::class.java))
        }

        view.findViewById<android.view.View>(R.id.btnLogOut).setOnClickListener {
            MaterialAlertDialogBuilder(activity)
                .setTitle("Log out of Lume Bank?")
                .setMessage("You'll need to sign in again to access your account. Your balance and transactions stay saved on this device.")
                .setNegativeButton("Stay signed in", null)
                .setPositiveButton("Log out") { _, _ ->
                    dialog.dismiss()
                    activity.logOut()
                }
                .show()
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setTextColor(androidx.core.content.ContextCompat.getColor(activity, R.color.brand_error))
        }
        dialog.show()
    }

    /** Profile switch for fingerprint / face sign-in. Turning it on asks for a fingerprint first. */
    private fun bindBiometric(activity: Activity, root: android.view.View, vm: BankViewModel) {
        val prefs = AppPrefs(activity)
        val switch = root.findViewById<MaterialSwitch>(R.id.switchBiometric)
        val info = root.findViewById<TextView>(R.id.tvBiometricInfo)
        val userId = vm.currentUserId
        var updating = false

        fun render() {
            updating = true
            val on = prefs.biometricUserId == userId
            switch.isChecked = on
            info.text = when {
                on -> "On. Use your fingerprint on the sign-in screen."
                BiometricSignIn.availability(activity) == BiometricSignIn.Availability.UNSUPPORTED -> "Not available on this phone"
                else -> "Sign in with your fingerprint or face"
            }
            updating = false
        }
        render()

        switch.setOnCheckedChangeListener { _, checked ->
            if (updating) return@setOnCheckedChangeListener
            if (!checked) {
                prefs.biometricUserId = null
                render()
                Toast.makeText(activity, "Biometric sign-in turned off", Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            val problem = BiometricSignIn.problemMessage(activity)
            val host = activity as? FragmentActivity
            if (problem != null || host == null) {
                render()
                Toast.makeText(activity, problem ?: "Biometric sign-in isn't available here", Toast.LENGTH_LONG).show()
                return@setOnCheckedChangeListener
            }
            BiometricSignIn.prompt(
                host,
                title = "Turn on biometric sign-in",
                subtitle = "Confirm it's you to use your fingerprint for Lume Bank",
                onSuccess = {
                    prefs.biometricUserId = userId
                    render()
                    Toast.makeText(activity, "Biometric sign-in is on", Toast.LENGTH_SHORT).show()
                },
                onError = { render(); Toast.makeText(activity, it, Toast.LENGTH_LONG).show() },
            )
            // Until the prompt succeeds the switch shows the saved state.
            render()
        }
    }

    private fun bindRow(root: android.view.View, id: Int, icon: Int, title: String, danger: Boolean = false) {
        val row = root.findViewById<android.view.View>(id)
        row.findViewById<android.widget.ImageView>(R.id.rowIcon).setImageResource(icon)
        val text = row.findViewById<TextView>(R.id.rowTitle)
        text.text = title
        row.contentDescription = title
        if (danger) {
            val red = androidx.core.content.ContextCompat.getColor(root.context, R.color.brand_error)
            text.setTextColor(red)
            row.findViewById<android.widget.ImageView>(R.id.rowIcon).setColorFilter(red)
            row.findViewById<android.view.View>(R.id.rowChevron).visibility = android.view.View.GONE
        }
    }

    fun initials(name: String): String =
        name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
}
