package com.example.notekeeper.data

/** Checks the New pocket / Edit pocket form. Each function returns the message to show, or null when valid. */
object PocketRules {
    const val NAME_MAX = 30

    /** [others] are the user's other pockets: Solis AI finds a pocket by name, so names must differ. */
    fun name(value: String, others: List<Pocket>): String? {
        val clean = value.trim()
        return when {
            clean.isEmpty() -> "Enter a name for the pocket"
            clean.length > NAME_MAX -> "Use $NAME_MAX characters or fewer"
            others.any { it.name.equals(clean, ignoreCase = true) } -> "You already have a pocket with this name"
            else -> null
        }
    }

    fun target(sen: Long?): String? = if (sen == null || sen <= 0) "Enter a target, like 500 or 1200" else null
}
