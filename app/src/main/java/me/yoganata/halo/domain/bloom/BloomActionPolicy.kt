package me.yoganata.halo.domain.bloom

/**
 * Keeps the user's bloom pick ordered, unique, and within the fan's five action slots.
 * The same pure rules apply to stored settings, UI edits, and the live overlay.
 */
object BloomActionPolicy {
    const val MIN_ACTIONS = 1
    val MAX_ACTIONS: Int get() = BloomDefaults.MAX_ACTIONS

    fun normalize(actions: List<BloomActionId>): List<BloomActionId> {
        val unique = actions.distinct().take(MAX_ACTIONS)
        return unique.ifEmpty { BloomDefaults.DEFAULT_ACTIONS }
    }

    fun parseStorage(value: String?): List<BloomActionId> {
        if (value.isNullOrBlank()) return BloomDefaults.DEFAULT_ACTIONS
        val parsed = value
            .split(',')
            .mapNotNull { token -> actionForName(token.trim()) }
        return normalize(parsed)
    }

    fun storageValue(actions: List<BloomActionId>): String =
        normalize(actions).joinToString(separator = ",") { it.name }

    fun canAdd(actions: List<BloomActionId>): Boolean = normalize(actions).size < MAX_ACTIONS

    fun canRemove(actions: List<BloomActionId>): Boolean = normalize(actions).size > MIN_ACTIONS

    fun toggle(actions: List<BloomActionId>, actionId: BloomActionId): List<BloomActionId> {
        val current = normalize(actions)
        if (actionId in current) {
            return if (current.size > MIN_ACTIONS) current - actionId else current
        }
        return if (current.size < MAX_ACTIONS) current + actionId else current
    }

    fun move(actions: List<BloomActionId>, actionId: BloomActionId, offset: Int): List<BloomActionId> {
        val current = normalize(actions)
        val from = current.indexOf(actionId)
        if (from < 0) return current
        val to = (from + offset).coerceIn(0, current.lastIndex)
        if (to == from) return current
        return current.toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
    }

    private fun actionForName(name: String): BloomActionId? =
        BloomActionId.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
}
