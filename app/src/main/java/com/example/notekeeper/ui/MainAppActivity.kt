package com.example.notekeeper.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.View
import android.content.Intent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.notekeeper.MainActivity
import com.example.notekeeper.R
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.services.BankNotifications
import com.example.notekeeper.ui.ai.BankAiFragment
import com.example.notekeeper.ui.card.CardFragment
import com.example.notekeeper.ui.home.HomeFragment
import com.example.notekeeper.ui.insights.InsightsFragment
import com.example.notekeeper.viewmodel.BankViewModel
import com.google.android.material.bottomnavigation.BottomNavigationView

/**
 * Hosts the four tabs. Fragments are shown/hidden rather than replaced so each tab keeps its
 * scroll position and chat history; they all share this activity's [BankViewModel].
 */
class MainAppActivity : AppCompatActivity() {

    private val vm: BankViewModel by viewModels()
    private lateinit var bottomNav: BottomNavigationView

    private val tabs = linkedMapOf<Int, () -> Fragment>(
        R.id.nav_home to ::HomeFragment,
        R.id.nav_ai to ::BankAiFragment,
        R.id.nav_card to ::CardFragment,
        R.id.nav_insights to ::InsightsFragment,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_app)

        val userId = intent.getLongExtra(EXTRA_USER_ID, -1L)
        if (userId == -1L) {
            backToWelcome()
            return
        }
        // A saved session can outlive its account (e.g. app data partly cleared); fall back to sign-in.
        vm.loadUser(userId, onMissing = ::backToWelcome)

        bottomNav = findViewById(R.id.bottomNav)
        applyInsets(findViewById(R.id.appRoot))

        bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        bottomNav.setOnItemReselectedListener { }

        if (savedInstanceState == null) showTab(R.id.nav_home)

        // Lab 8: channels must exist before posting; Android 13+ also needs runtime permission.
        BankNotifications.createChannels(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !BankNotifications.canPost(this)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun backToWelcome() {
        AppPrefs(this).clearSession()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    /** Lets other screens jump between tabs, e.g. Home's "Ask Solis AI" shortcut. */
    fun selectTab(itemId: Int) {
        bottomNav.selectedItemId = itemId
    }

    private fun showTab(itemId: Int) {
        val fm = supportFragmentManager
        val tag = "tab_$itemId"
        val tx = fm.beginTransaction().setReorderingAllowed(true)
        tabs.keys.forEach { id ->
            fm.findFragmentByTag("tab_$id")?.let { if (id == itemId) tx.show(it) else tx.hide(it) }
        }
        if (fm.findFragmentByTag(tag) == null) {
            tx.add(R.id.fragmentContainer, tabs.getValue(itemId).invoke(), tag)
        }
        tx.commit()
    }

    private fun applyInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            // While typing in Solis AI, hide the tab bar and lift content above the keyboard.
            v.setPadding(bars.left, bars.top, bars.right, if (imeVisible) maxOf(imeBottom, bars.bottom) else 0)
            bottomNav.isVisible = !imeVisible
            insets
        }
    }

    companion object {
        const val EXTRA_USER_ID = "extra_user_id"
    }
}
