package me.yoganata.halo.domain.model

/** One installed app that has a launcher entry, used by the bloom app shortcut picker. */
data class LaunchableApp(
    val packageName: String,
    val label: String,
)
