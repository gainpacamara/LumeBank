package com.example.notekeeper.ui.card

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.notekeeper.R
import com.example.notekeeper.data.CardMode
import com.example.notekeeper.data.CardState
import com.example.notekeeper.services.CardTimerService
import com.example.notekeeper.ui.theme.Money
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider

class CardFragment : Fragment(R.layout.fragment_card) {

    private val vm: BankViewModel by activityViewModels()

    private lateinit var container: View
    private lateinit var front: ImageView
    private lateinit var back: View
    private lateinit var flipButton: MaterialButton
    private var showingBack = false
    private var flipping = false

    /** Lab 7: receives the CardTimerService countdown and hides the details at 0. */
    private val timerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val time = intent?.getIntExtra(CardTimerService.EXTRA_COUNTDOWN, 0) ?: 0
            if (!showingBack) return
            if (time == 0) {
                flip()
                Toast.makeText(requireContext(), "Card details hidden for your security", Toast.LENGTH_SHORT).show()
            } else {
                flipButton.text = "Hide card details (${time}s)"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            requireContext(), timerReceiver,
            IntentFilter(CardTimerService.ACTION_TIMER_UPDATE), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onPause() {
        super.onPause()
        requireContext().unregisterReceiver(timerReceiver)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        // Leaving the Card tab hides the details straight away.
        if (hidden && showingBack) flip()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        container = view.findViewById(R.id.cardContainer)
        front = view.findViewById(R.id.cardFront)
        back = view.findViewById(R.id.cardBack)
        flipButton = view.findViewById(R.id.btnFlip)
        container.cameraDistance = 9_000 * resources.displayMetrics.density

        val backNumber = view.findViewById<TextView>(R.id.tvBackNumber)
        val backHolder = view.findViewById<TextView>(R.id.tvBackHolder)
        val expiry = view.findViewById<TextView>(R.id.tvExpiry)
        val cvv = view.findViewById<TextView>(R.id.tvCvv)
        val overlay = view.findViewById<View>(R.id.frozenOverlay)
        val modeToggle = view.findViewById<MaterialButtonToggleGroup>(R.id.modeToggle)
        val modeInfo = view.findViewById<TextView>(R.id.tvModeInfo)
        val freeze = view.findViewById<MaterialSwitch>(R.id.switchFreeze)
        val freezeInfo = view.findViewById<TextView>(R.id.tvFreezeInfo)
        val slider = view.findViewById<Slider>(R.id.sliderLimit)
        val limitText = view.findViewById<TextView>(R.id.tvLimit)
        val spentProgress = view.findViewById<LinearProgressIndicator>(R.id.spentProgress)
        val spentText = view.findViewById<TextView>(R.id.tvSpentToday)

        container.setOnClickListener { flip() }
        flipButton.setOnClickListener { flip() }

        view.findViewById<View>(R.id.btnCopyNumber).setOnClickListener {
            val card = vm.card.value ?: return@setOnClickListener
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Card number", card.number))
            Toast.makeText(requireContext(), "Card number copied", Toast.LENGTH_SHORT).show()
        }

        modeToggle.addOnButtonCheckedListener { _, id, checked ->
            if (checked) vm.setCardMode(if (id == R.id.btnModePayLater) CardMode.PAYLATER else CardMode.DEBIT)
        }
        // The ViewModel ignores no-op updates, so re-applying observed state can't loop.
        freeze.setOnCheckedChangeListener { _, isChecked -> vm.setCardFrozen(isChecked) }
        slider.setLabelFormatter { Money.formatWhole((it * 100).toLong()) }
        slider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) vm.setDailyLimit((value * 100).toLong())
        }

        val renderSpend = { card: CardState ->
            val spent = vm.cardSpentTodaySen()
            spentProgress.setProgressCompat(((spent * 100) / card.dailyLimitSen.coerceAtLeast(1)).toInt().coerceIn(0, 100), true)
            spentText.text = "Spent today: ${Money.format(spent)} of ${Money.formatWhole(card.dailyLimitSen)}"
        }

        vm.card.observe(viewLifecycleOwner) { card ->
            // Portrait card back: card number in two rows of two groups.
            backNumber.text = card.number.chunked(4).chunked(2).joinToString("\n") { it.joinToString("  ") }
            backNumber.contentDescription = card.formattedNumber
            backHolder.text = card.holder
            expiry.text = card.expiry
            cvv.text = card.cvv

            val payLater = card.mode == CardMode.PAYLATER
            // Lume card art: pearl Debit card or orange PayLater card.
            front.setImageResource(if (payLater) R.drawable.lume_card_paylater else R.drawable.lume_card_debit)
            val target = if (payLater) R.id.btnModePayLater else R.id.btnModeDebit
            if (modeToggle.checkedButtonId != target) modeToggle.check(target)
            modeInfo.text = if (payLater) {
                "Split purchases into 3 monthly payments at 0% interest. " +
                    "Limit ${Money.format(card.payLaterLimitSen)} · Used ${Money.format(card.payLaterUsedSen)}."
            } else {
                "Card payments come straight from your account balance of ${Money.format(vm.balanceSen)}."
            }

            if (freeze.isChecked != card.frozen) freeze.isChecked = card.frozen
            freezeInfo.text = if (card.frozen) "Frozen. Tap to unfreeze instantly." else "Temporarily block all card payments"
            overlay.isVisible = card.frozen
            applyFrozenLook(card.frozen)
            if (card.frozen && showingBack) flip()
            flipButton.isEnabled = !card.frozen
            container.isClickable = !card.frozen

            val limitRm = (card.dailyLimitSen / 100).toFloat()
            if (slider.value != limitRm) slider.value = limitRm
            limitText.text = Money.formatWhole(card.dailyLimitSen)
            renderSpend(card)
        }
        vm.transactions.observe(viewLifecycleOwner) { vm.card.value?.let(renderSpend) }
        vm.balance.observe(viewLifecycleOwner) {
            if (vm.card.value?.mode == CardMode.DEBIT) {
                modeInfo.text = "Card payments come straight from your account balance of ${Money.format(it)}."
            }
        }
    }

    private fun applyFrozenLook(frozen: Boolean) {
        val faces = listOf(front, back)
        if (frozen) {
            val grey = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
            faces.forEach { it.setLayerType(View.LAYER_TYPE_HARDWARE, grey); it.alpha = 0.55f }
        } else {
            faces.forEach { it.setLayerType(View.LAYER_TYPE_NONE, null); it.alpha = 1f }
        }
    }

    private fun flip() {
        if (flipping) return
        val toBack = !showingBack
        // Lab 7: details stay visible only while the background countdown runs.
        if (toBack) CardTimerService.start(requireContext()) else CardTimerService.stop(requireContext())
        val swap = {
            front.isVisible = !toBack
            back.isVisible = toBack
            showingBack = toBack
            flipButton.text = if (toBack) "Hide card details" else "Show card details"
            container.contentDescription = if (toBack) "Card details shown. Tap to hide." else getString(R.string.cd_flip_card)
        }
        val animate = Settings.Global.getFloat(requireContext().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        if (!animate) { swap(); return }

        flipping = true
        val direction = if (toBack) 1f else -1f
        ObjectAnimator.ofFloat(container, View.ROTATION_Y, 0f, 90f * direction).apply {
            duration = 180
            interpolator = AccelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    swap()
                    ObjectAnimator.ofFloat(container, View.ROTATION_Y, -90f * direction, 0f).apply {
                        duration = 180
                        interpolator = DecelerateInterpolator()
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                flipping = false
                            }
                        })
                    }.start()
                }
            })
        }.start()
    }
}
