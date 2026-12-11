package com.example.notekeeper.data

/** All money values are stored in sen (1 RM = 100 sen) to avoid floating-point drift. */

/** A stored account. The password hash never leaves [com.example.notekeeper.data.db.UserRepository]. */
data class User(val id: Long, val name: String, val email: String, val balanceSen: Long)

enum class Category(val label: String) {
    FOOD("Food & Dining"),
    BILLS("Bills & Utilities"),
    SHOPPING("Shopping"),
    TRANSPORT("Transport"),
    TRANSFER("Transfer"),
    SAVINGS("Savings"),
    INCOME("Income");

    companion object {
        val SPENDING = listOf(FOOD, BILLS, SHOPPING, TRANSPORT)

        /** Everything that leaves the main balance: spending plus DuitNow transfers and Save Pocket moves. */
        val MONEY_OUT = SPENDING + listOf(TRANSFER, SAVINGS)
    }
}

data class Transaction(
    val id: String,
    val title: String,
    val subtitle: String,
    /** Negative for money out, positive for money in. */
    val amountSen: Long,
    val timestamp: Long,
    val category: Category,
    val method: String,
    val reference: String,
    val status: String = "Successful",
    /** The Save Pocket this money moved into, or null when it isn't a pocket move. */
    val pocketId: String? = null,
) {
    val isCredit: Boolean get() = amountSen > 0
    val isCardSpend: Boolean get() = method.startsWith("Visa")
}

enum class PocketIcon { TRAVEL, SHIELD, LAPTOP }

data class Pocket(
    val id: String,
    val name: String,
    val goal: String,
    val savedSen: Long,
    val targetSen: Long,
    val icon: PocketIcon,
) {
    val progressPercent: Int
        get() = if (targetSen <= 0) 0 else ((savedSen * 100) / targetSen).toInt().coerceIn(0, 100)
}

data class Contact(val handle: String, val name: String, val bank: String, val account: String)

enum class CardMode { DEBIT, PAYLATER }

data class CardState(
    val holder: String,
    val number: String,
    val expiry: String,
    val cvv: String,
    val mode: CardMode,
    val frozen: Boolean,
    val dailyLimitSen: Long,
    val payLaterLimitSen: Long,
    val payLaterUsedSen: Long,
) {
    val last4: String get() = number.takeLast(4)
    val maskedNumber: String get() = "••••  ••••  ••••  $last4"
    val formattedNumber: String get() = number.chunked(4).joinToString("  ")
}

data class AppNotification(val title: String, val body: String, val timeLabel: String)

/** An action the AI assistant has prepared and is waiting for the user to approve. */
sealed interface PendingAction {
    val amountSen: Long

    data class PayContact(val contact: Contact, override val amountSen: Long) : PendingAction
    data class MoveToPocket(val pocketId: String, val pocketName: String, override val amountSen: Long) : PendingAction
    data class PayBill(
        val biller: String,
        val account: String,
        val billPeriod: String,
        val dueDate: String,
        override val amountSen: Long,
    ) : PendingAction
}

enum class ConfirmStatus { PENDING, CONFIRMED, CANCELLED, FAILED }

sealed interface ChatMessage {
    val id: Long

    data class User(override val id: Long, val text: String) : ChatMessage
    data class Bot(override val id: Long, val text: String) : ChatMessage
    data class Typing(override val id: Long) : ChatMessage
    data class Confirm(
        override val id: Long,
        val action: PendingAction,
        val status: ConfirmStatus = ConfirmStatus.PENDING,
        val resultNote: String? = null,
        val transactionId: String? = null,
    ) : ChatMessage
}

sealed interface TxResult {
    data class Success(val transaction: Transaction) : TxResult
    data class Failure(val message: String) : TxResult
}

data class CategoryTotal(val category: Category, val totalSen: Long, val count: Int)

data class SpendingSummary(val totals: List<CategoryTotal>) {
    val totalSen: Long get() = totals.sumOf { it.totalSen }

    companion object {
        /** Sums money-out transactions per category in [categories] since [sinceMillis]. */
        fun from(
            transactions: List<Transaction>,
            sinceMillis: Long,
            categories: List<Category> = Category.SPENDING,
        ): SpendingSummary {
            val relevant = transactions.filter {
                it.amountSen < 0 && it.timestamp >= sinceMillis && it.category in categories
            }
            val totals = categories.map { cat ->
                val items = relevant.filter { it.category == cat }
                CategoryTotal(cat, items.sumOf { -it.amountSen }, items.size)
            }
            return SpendingSummary(totals)
        }
    }
}
