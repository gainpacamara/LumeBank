package com.example.notekeeper.viewmodel

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.notekeeper.data.AiIntent
import com.example.notekeeper.data.AiIntentParser
import com.example.notekeeper.data.CardMode
import com.example.notekeeper.data.CardState
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.ChatMessage
import com.example.notekeeper.data.ConfirmStatus
import com.example.notekeeper.data.MockData
import com.example.notekeeper.data.PendingAction
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.data.SpendingSummary
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.data.TxResult
import com.example.notekeeper.data.User
import com.example.notekeeper.data.db.PocketRepository
import com.example.notekeeper.data.db.TransactionRepository
import com.example.notekeeper.data.db.UserRepository
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.ui.theme.Dates
import com.example.notekeeper.ui.theme.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the signed-in session. Every tab observes the same instance
 * (scoped to MainAppActivity), so a payment made in Solis AI updates Home, Card and Insights.
 *
 * The signed-in user's balance and transactions come from SQLite ([loadUser]); every new
 * transaction is written back. Card settings and the hidden-balance choice live in [AppPrefs].
 */
class BankViewModel(app: Application) : AndroidViewModel(app) {

    private val users = UserRepository(app)
    private val txRepo = TransactionRepository(app)
    private val pocketRepo = PocketRepository(app)
    private val prefs = AppPrefs(app)

    /** The stored account this session belongs to, or -1 until [loadUser] finishes. */
    private var userId = NO_USER

    /** The signed-in account's id (for settings such as biometric sign-in). */
    val currentUserId: Long get() = userId

    private val _userEmail = MutableLiveData("")
    val userEmail: LiveData<String> = _userEmail

    /** Empty until [loadUser] finishes, so no other name shows while the account loads. */
    private val _userName = MutableLiveData("")
    val userName: LiveData<String> = _userName

    private val _balance = MutableLiveData(0L)
    val balance: LiveData<Long> = _balance

    private val _balanceHidden = MutableLiveData(prefs.balanceHidden)
    val balanceHidden: LiveData<Boolean> = _balanceHidden

    private val _transactions = MutableLiveData<List<Transaction>>(emptyList())
    val transactions: LiveData<List<Transaction>> = _transactions

    private val _pockets = MutableLiveData<List<Pocket>>(emptyList())
    val pockets: LiveData<List<Pocket>> = _pockets

    private val _card = MutableLiveData(MockData.card(""))
    val card: LiveData<CardState> = _card

    private var nextMessageId = 1L
    private val _chat = MutableLiveData<List<ChatMessage>>(listOf(greeting("")))
    val chat: LiveData<List<ChatMessage>> = _chat

    private val handler = Handler(Looper.getMainLooper())

    val balanceSen: Long get() = _balance.value ?: 0L
    private val txList: List<Transaction> get() = _transactions.value.orEmpty()
    private val pocketList: List<Pocket> get() = _pockets.value.orEmpty()
    private val cardState: CardState get() = _card.value!!

    // region Session

    /**
     * Loads [id]'s account from the database. Calls [onMissing] when no such user exists (for
     * example a stale saved session). Safe to call again after a configuration change.
     */
    fun loadUser(id: Long, onMissing: () -> Unit) {
        if (id == userId) return
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                users.findById(id)?.let { Triple(it, txRepo.forUser(id), pocketRepo.forUser(id)) }
            }
            if (loaded == null) {
                onMissing()
                return@launch
            }
            applyUser(loaded.first, loaded.second, loaded.third)
        }
    }

    private fun applyUser(user: User, history: List<Transaction>, pockets: List<Pocket>) {
        userId = user.id
        _userEmail.value = user.email
        _balance.value = user.balanceSen
        _transactions.value = history
        _pockets.value = pockets
        setUserName(user.name)
        val base = cardState
        _card.value = base.copy(
            mode = prefs.cardMode(user.id, base.mode),
            frozen = prefs.cardFrozen(user.id, base.frozen),
            dailyLimitSen = prefs.cardDailyLimitSen(user.id, base.dailyLimitSen),
        )
    }

    fun setUserName(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || clean == _userName.value) return
        _userName.value = clean
        _card.value = cardState.copy(holder = clean.uppercase())
        val messages = _chat.value.orEmpty()
        if (messages.size == 1) _chat.value = listOf(greeting(clean))
    }

    fun toggleBalanceHidden() {
        val hidden = !(_balanceHidden.value ?: false)
        _balanceHidden.value = hidden
        prefs.balanceHidden = hidden
    }

    fun transactionById(id: String): Transaction? = txList.firstOrNull { it.id == id }

    fun spendingThisMonth(): SpendingSummary = SpendingSummary.from(txList, Dates.startOfMonth())

    /** What Insights charts: spending plus transfers and Save Pocket moves this month. */
    fun moneyOutThisMonth(): SpendingSummary = SpendingSummary.from(txList, Dates.startOfMonth(), Category.MONEY_OUT)

    // endregion

    // region Money movement

    fun sendDuitNow(recipient: String, amountSen: Long, note: String): TxResult {
        val sub = if (note.isBlank()) "To $recipient" else "To $recipient · $note"
        return debit("DuitNow Transfer", sub, amountSen, Category.TRANSFER, "DuitNow")
    }

    fun payJomPay(biller: String, reference: String, amountSen: Long): TxResult =
        debit("$biller Bill", "JomPAY · Ref-1 $reference", amountSen, Category.BILLS, "JomPAY")

    fun payQr(merchant: String, amountSen: Long): TxResult =
        debit(merchant, "DuitNow QR payment", amountSen, Category.FOOD, "DuitNow QR")

    fun topUp(source: String, amountSen: Long): TxResult {
        if (amountSen > MAX_TOP_UP_SEN) {
            return TxResult.Failure("Instant Top-Up is limited to ${Money.formatWhole(MAX_TOP_UP_SEN)} per transaction.")
        }
        val tx = newTransaction("Instant Top-Up", "From $source via FPX", amountSen, Category.TRANSFER, "FPX")
        _balance.value = balanceSen + amountSen
        record(tx)
        return TxResult.Success(tx)
    }

    fun addToPocket(pocketId: String, amountSen: Long): TxResult {
        val pocket = pocketList.firstOrNull { it.id == pocketId }
            ?: return TxResult.Failure("That pocket no longer exists.")
        val result = debit(
            MockData.pocketMoveTitle(pocket.name), pocketSubtitle(pocket), amountSen, Category.SAVINGS, "Internal transfer",
            pocketId = pocket.id,
        )
        if (result is TxResult.Success) {
            _pockets.value = pocketList.map { if (it.id == pocketId) it.copy(savedSen = it.savedSen + amountSen) else it }
        }
        return result
    }

    /** The signed-in user's pockets, for the form's duplicate-name check. */
    fun otherPockets(id: String?): List<Pocket> = pocketList.filter { it.id != id }

    fun createPocket(name: String, goal: String, targetSen: Long) {
        val pocket = Pocket("pocket-${System.nanoTime()}", name.trim(), goal.trim(), 0L, targetSen)
        _pockets.value = pocketList + pocket
        save("create pocket") { owner -> pocketRepo.create(owner, pocket) }
    }

    fun updatePocket(id: String, name: String, goal: String, targetSen: Long) {
        val updated = pocketList.firstOrNull { it.id == id }
            ?.copy(name = name.trim(), goal = goal.trim(), targetSen = targetSen) ?: return
        _pockets.value = pocketList.map { if (it.id == id) updated else it }
        save("update pocket") { owner -> pocketRepo.update(owner, updated) }
    }

    /** Deletes a pocket and returns what it held to the main balance. */
    fun deletePocket(id: String) {
        val pocket = pocketList.firstOrNull { it.id == id } ?: return
        val refund = pocket.savedSen.takeIf { it > 0 }?.let {
            newTransaction("Returned from ${pocket.name}", "Pocket deleted", it, Category.SAVINGS, "Internal transfer")
                .copy(pocketId = id)
        }
        _pockets.value = otherPockets(id)
        if (refund != null) {
            _balance.value = balanceSen + refund.amountSen
            _transactions.value = listOf(refund) + txList
        }
        save("delete pocket") { owner -> pocketRepo.delete(owner, id, refund) }
    }

    private fun pocketSubtitle(pocket: Pocket) =
        if (pocket.goal.isEmpty()) "Save Pocket" else "Save Pocket · ${pocket.goal}"

    private fun debit(
        title: String,
        subtitle: String,
        amountSen: Long,
        category: Category,
        method: String,
        pocketId: String? = null,
    ): TxResult {
        if (amountSen <= 0) return TxResult.Failure("Enter an amount above RM 0.00.")
        if (amountSen > balanceSen) {
            return TxResult.Failure("Insufficient balance. Available: ${Money.format(balanceSen)}")
        }
        val tx = newTransaction(title, subtitle, -amountSen, category, method).copy(pocketId = pocketId)
        _balance.value = balanceSen - amountSen
        record(tx)
        return TxResult.Success(tx)
    }

    private fun newTransaction(title: String, subtitle: String, signedSen: Long, category: Category, method: String) =
        Transaction(
            id = "tx-${System.nanoTime()}",
            title = title,
            subtitle = subtitle,
            amountSen = signedSen,
            timestamp = System.currentTimeMillis(),
            category = category,
            method = method,
            reference = newReference(),
        )

    /** Shows the transaction at once, then saves it (and its effect on the balance) to SQLite. */
    private fun record(tx: Transaction) {
        _transactions.value = listOf(tx) + txList
        save("save transaction ${tx.reference}") { owner -> txRepo.record(owner, tx) }
    }

    /** Runs a database write for the signed-in user off the main thread. */
    private fun save(what: String, write: (owner: Long) -> Unit) {
        val owner = userId
        if (owner == NO_USER) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { write(owner) }.onFailure { Log.e(TAG, "Could not $what", it) }
        }
    }

    private fun newReference(): String =
        "LUM" + SimpleDateFormat("yyMMdd", Locale.US).format(Date()) + Random.nextInt(100_000, 999_999)

    // endregion

    // region Card

    fun setCardMode(mode: CardMode) {
        if (cardState.mode == mode) return
        _card.value = cardState.copy(mode = mode)
        if (userId != NO_USER) prefs.setCardMode(userId, mode)
    }

    fun setCardFrozen(frozen: Boolean) {
        if (cardState.frozen == frozen) return
        _card.value = cardState.copy(frozen = frozen)
        if (userId != NO_USER) prefs.setCardFrozen(userId, frozen)
    }

    fun setDailyLimit(sen: Long) {
        if (cardState.dailyLimitSen == sen) return
        _card.value = cardState.copy(dailyLimitSen = sen)
        if (userId != NO_USER) prefs.setCardDailyLimitSen(userId, sen)
    }

    fun cardSpentTodaySen(now: Long = System.currentTimeMillis()): Long =
        txList.filter { it.isCardSpend && it.amountSen < 0 && Dates.isSameDay(it.timestamp, now) }
            .sumOf { -it.amountSen }

    // endregion

    // region Solis AI chat

    fun sendChat(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val typingId = nextMessageId++
        append(ChatMessage.User(nextMessageId++, clean), ChatMessage.Typing(typingId))
        handler.postDelayed({
            _chat.value = _chat.value.orEmpty().filterNot { it.id == typingId }
            respond(clean)
        }, TYPING_DELAY_MS)
    }

    private fun respond(text: String) {
        when (val intent = AiIntentParser.parse(text)) {
            is AiIntent.Pay -> {
                val contact = MockData.contacts.firstOrNull { it.handle == intent.handle }
                    ?: MockData.contacts.firstOrNull { it.handle.startsWith(intent.handle) || it.name.lowercase().startsWith(intent.handle) }
                if (contact == null) {
                    bot("I couldn't find @${intent.handle} in your DuitNow contacts. Try ${contactHandles()}.")
                } else {
                    bot("Here's the transfer I've prepared. Check the details, then confirm.")
                    append(ChatMessage.Confirm(nextMessageId++, PendingAction.PayContact(contact, intent.amountSen)))
                }
            }

            is AiIntent.MoveToPocket -> {
                val pocket = findPocket(intent.pocketQuery)
                if (pocketList.isEmpty()) {
                    bot("You don't have a Save Pocket yet. Tap New pocket on Home to create one.")
                } else if (pocket == null) {
                    bot("I couldn't match \"${intent.pocketQuery}\" to a pocket. Your pockets are ${pocketList.joinToString { it.name }}.")
                } else {
                    bot("Moving money into ${pocket.name}. It's at ${pocket.progressPercent}% of its ${Money.formatWhole(pocket.targetSen)} goal.")
                    append(ChatMessage.Confirm(nextMessageId++, PendingAction.MoveToPocket(pocket.id, pocket.name, intent.amountSen)))
                }
            }

            AiIntent.SnapBill -> {
                bot("I read your TNB bill from the photo. Amount and account number are filled in below.")
                append(
                    ChatMessage.Confirm(
                        nextMessageId++,
                        PendingAction.PayBill("TNB", "2200 1834 5671", "November 2026", "10 Dec 2026", 15_685),
                    ),
                )
            }

            AiIntent.Balance -> {
                val saved = pocketList.sumOf { it.savedSen }
                bot("Your available balance is ${Money.format(balanceSen)}, and your Save Pockets hold another ${Money.format(saved)}.")
            }

            AiIntent.Spending -> {
                val summary = spendingThisMonth()
                val top = summary.totals.maxByOrNull { it.totalSen }
                val topText = top?.let { " Most of it went to ${it.category.label} (${Money.format(it.totalSen)})." }.orEmpty()
                bot("You've spent ${Money.format(summary.totalSen)} this month.$topText")
            }

            AiIntent.Unknown -> bot(
                "I can send DuitNow transfers, move money into your pockets, pay bills and check your balance. " +
                    "Try a suggestion below, or type something like \"Pay RM20 to @Hafiz\".",
            )
        }
    }

    fun confirmAction(messageId: Long) {
        val msg = _chat.value.orEmpty().firstOrNull { it.id == messageId } as? ChatMessage.Confirm ?: return
        if (msg.status != ConfirmStatus.PENDING) return

        val result = when (val action = msg.action) {
            is PendingAction.PayContact -> debit(
                action.contact.name,
                "DuitNow to ${action.contact.bank} ${action.contact.account}",
                action.amountSen,
                Category.TRANSFER,
                "DuitNow",
            )
            is PendingAction.MoveToPocket -> addToPocket(action.pocketId, action.amountSen)
            is PendingAction.PayBill -> payJomPay(action.biller, action.account, action.amountSen)
        }

        when (result) {
            is TxResult.Success -> {
                updateMessage(messageId) {
                    it.copy(status = ConfirmStatus.CONFIRMED, resultNote = "Ref ${result.transaction.reference}", transactionId = result.transaction.id)
                }
                bot("Done. Your new balance is ${Money.format(balanceSen)}.")
            }
            is TxResult.Failure -> {
                updateMessage(messageId) { it.copy(status = ConfirmStatus.FAILED, resultNote = result.message) }
                bot("That didn't go through: ${result.message}")
            }
        }
    }

    fun cancelAction(messageId: Long) {
        val msg = _chat.value.orEmpty().firstOrNull { it.id == messageId } as? ChatMessage.Confirm ?: return
        if (msg.status != ConfirmStatus.PENDING) return
        updateMessage(messageId) { it.copy(status = ConfirmStatus.CANCELLED, resultNote = "Cancelled. No money was moved.") }
    }

    private fun findPocket(query: String): Pocket? {
        val q = query.lowercase().trim()
        return pocketList.firstOrNull { it.name.lowercase() == q || it.name.lowercase().removeSuffix(" pocket") == q }
            ?: pocketList.firstOrNull { it.name.lowercase().contains(q) }
            ?: pocketList.firstOrNull { p -> p.name.lowercase().split(' ').any { w -> w.length > 3 && q.contains(w) } }
    }

    private fun contactHandles() = MockData.contacts.joinToString { "@" + it.name.substringBefore(' ') }

    private fun greeting(name: String) = ChatMessage.Bot(
        0L,
        "Hi${name.substringBefore(' ').let { if (it.isEmpty()) "" else " $it" }}, I'm Solis AI. Tell me what you'd like to do, for example paying a friend, " +
            "topping up a pocket or settling a bill, and I'll prepare it for you to confirm.",
    )

    private fun bot(text: String) = append(ChatMessage.Bot(nextMessageId++, text))

    private fun append(vararg messages: ChatMessage) {
        _chat.value = _chat.value.orEmpty() + messages
    }

    private fun updateMessage(id: Long, transform: (ChatMessage.Confirm) -> ChatMessage.Confirm) {
        _chat.value = _chat.value.orEmpty().map { if (it.id == id && it is ChatMessage.Confirm) transform(it) else it }
    }

    // endregion

    override fun onCleared() {
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        private const val TAG = "BankViewModel"
        private const val NO_USER = -1L
        private const val TYPING_DELAY_MS = 750L
        private const val MAX_TOP_UP_SEN = 1_000_000L
    }
}
