package com.example.notekeeper.data

import java.math.BigDecimal

/** What the assistant understood from a free-text message. */
sealed interface AiIntent {
    data class Pay(val handle: String, val amountSen: Long) : AiIntent
    data class MoveToPocket(val pocketQuery: String, val amountSen: Long) : AiIntent
    data object SnapBill : AiIntent
    data object Balance : AiIntent
    data object Spending : AiIntent
    data object Unknown : AiIntent
}

/**
 * A small rule-based parser standing in for an LLM. It understands the three demo prompts
 * and close variations ("send rm 20 to @hafiz", "save 100 into emergency fund").
 */
object AiIntentParser {

    private const val AMOUNT = """(?:rm\s*)?(\d[\d,]*(?:\.\d{1,2})?)"""
    private val payRegex = Regex("""\b(?:pay|send|transfer)\s+$AMOUNT\s+to\s+@?([a-z][a-z0-9_]*)""")
    private val moveRegex = Regex("""\b(?:move|save|put|add|transfer)\s+$AMOUNT\s+(?:to|into)\s+(?:my\s+)?(.+)""")

    fun parse(raw: String): AiIntent {
        val text = raw.trim().lowercase()

        payRegex.find(text)?.let { m ->
            val amount = toSen(m.groupValues[1]) ?: return AiIntent.Unknown
            return AiIntent.Pay(m.groupValues[2], amount)
        }
        moveRegex.find(text)?.let { m ->
            val amount = toSen(m.groupValues[1]) ?: return AiIntent.Unknown
            val target = m.groupValues[2].removeSuffix(".").removeSuffix(" pocket").trim()
            return AiIntent.MoveToPocket(target, amount)
        }
        return when {
            listOf("snap", "tnb", "bill", "scan").any { it in text } -> AiIntent.SnapBill
            "balance" in text || "how much do i have" in text -> AiIntent.Balance
            listOf("spend", "spent", "insight").any { it in text } -> AiIntent.Spending
            else -> AiIntent.Unknown
        }
    }

    private fun toSen(value: String): Long? = runCatching {
        BigDecimal(value.replace(",", "")).movePointRight(2).longValueExact()
    }.getOrNull()?.takeIf { it > 0 }
}
