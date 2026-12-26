package com.example.notekeeper.ui.home

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.notekeeper.R
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.data.PocketRules
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import java.math.BigDecimal

/** The form that creates a Save Pocket, or edits and deletes an existing one. */
object PocketSheet {

    fun show(context: Context, vm: BankViewModel, pocket: Pocket? = null) {
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.sheet_pocket_form, null)
        dialog.setContentView(view)

        val name = view.findViewById<TextInputLayout>(R.id.tilPocketName)
        val goal = view.findViewById<TextInputLayout>(R.id.tilPocketGoal)
        val target = view.findViewById<TextInputLayout>(R.id.tilPocketTarget)
        val save = view.findViewById<MaterialButton>(R.id.btnSavePocket)
        val delete = view.findViewById<View>(R.id.btnDeletePocket)

        view.findViewById<TextView>(R.id.tvPocketSheetTitle).text = if (pocket == null) "New pocket" else "Edit pocket"
        view.findViewById<TextView>(R.id.tvPocketSheetSubtitle).text =
            if (pocket == null) "Set a goal, then move money in whenever you like" else "${Money.format(pocket.savedSen)} saved so far"
        save.text = if (pocket == null) "Create pocket" else "Save changes"
        delete.isVisible = pocket != null

        if (pocket != null) {
            name.editText?.setText(pocket.name)
            goal.editText?.setText(pocket.goal)
            target.editText?.setText(BigDecimal.valueOf(pocket.targetSen, 2).stripTrailingZeros().toPlainString())
            delete.setOnClickListener { confirmDelete(context, vm, pocket) { dialog.dismiss() } }
        }
        listOf(name, target).forEach { til -> til.editText?.doAfterTextChanged { til.error = null } }

        val submit = {
            val newName = name.editText?.text.toString()
            val newGoal = goal.editText?.text.toString()
            val newTarget = Money.parseToSen(target.editText?.text)
            name.error = PocketRules.name(newName, vm.otherPockets(pocket?.id))
            target.error = PocketRules.target(newTarget)
            if (name.error == null && target.error == null && newTarget != null) {
                if (pocket == null) vm.createPocket(newName, newGoal, newTarget)
                else vm.updatePocket(pocket.id, newName, newGoal, newTarget)
                dialog.dismiss()
            }
        }
        save.setOnClickListener { submit() }
        target.editText?.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_DONE).also { if (it) submit() }
        }
        dialog.show()
    }

    private fun confirmDelete(context: Context, vm: BankViewModel, pocket: Pocket, onDeleted: () -> Unit) {
        MaterialAlertDialogBuilder(context)
            .setTitle("Delete ${pocket.name}?")
            .setMessage(
                if (pocket.savedSen > 0) "${Money.format(pocket.savedSen)} goes back to your main balance."
                else "This pocket is empty, so no money moves.",
            )
            .setNegativeButton("Keep pocket", null)
            .setPositiveButton("Delete") { _, _ -> vm.deletePocket(pocket.id); onDeleted() }
            .show()
    }
}
