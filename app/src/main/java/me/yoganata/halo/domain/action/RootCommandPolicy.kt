package me.yoganata.halo.domain.action

/**
 * Builds the only shell commands Halo may run as root. Paths and package names are validated
 * before being single-quoted, so no free-form user input can reach the shell, and destructive
 * commands require an explicit confirmation.
 */
object RootCommandPolicy {
    private val SCREENSHOT_FILE = Regex("halo_screenshot_[0-9]+\\.png")
    private val SAFE_PATH = Regex("[A-Za-z0-9/._-]+")
    private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    fun isAuthorized(command: RootCommand, confirmed: Boolean): Boolean =
        !command.requiresConfirmation || confirmed

    fun screenshotPath(cacheDirectory: String, timestampMs: Long): String =
        "${cacheDirectory.trimEnd('/')}/halo_screenshot_$timestampMs.png"

    /**
     * Returns the fixed command list for [command], or null when an argument fails validation.
     * The list is executed by libsu as separate shell lines.
     */
    fun buildCommands(command: RootCommand, screenshotDirectory: String): List<String>? =
        when (command) {
            is RootCommand.Screenshot -> {
                val directory = screenshotDirectory.trimEnd('/')
                val directoryValid = directory.startsWith("/") &&
                    SAFE_PATH.matches(directory) &&
                    !directory.contains("..")
                val fileName = if (directoryValid) {
                    command.outputPath.removePrefix("$directory/")
                } else {
                    ""
                }
                val outputValid = directoryValid &&
                    command.outputPath == "$directory/$fileName" &&
                    SCREENSHOT_FILE.matches(fileName)
                if (outputValid) {
                    listOf(
                        "screencap -p '${command.outputPath}'",
                        "chmod 644 '${command.outputPath}'",
                    )
                } else {
                    null
                }
            }

            RootCommand.LockScreen -> listOf("input keyevent 223")
            RootCommand.ExpandNotifications -> listOf("cmd statusbar expand-notifications")
            RootCommand.Reboot -> listOf("reboot")
            is RootCommand.ForceStop ->
                if (PACKAGE_NAME.matches(command.packageName)) {
                    listOf("am force-stop '${command.packageName}'")
                } else {
                    null
                }
        }
}
