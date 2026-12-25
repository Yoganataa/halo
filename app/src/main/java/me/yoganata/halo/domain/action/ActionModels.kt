package me.yoganata.halo.domain.action

import kotlinx.coroutines.flow.Flow

/** Recording session kinds supported by the bloom. Only one session runs at a time. */
enum class RecordingKind {
    SCREEN,
    VOICE,
}

sealed interface RecordingState {
    data object Idle : RecordingState

    data class Active(val kind: RecordingKind) : RecordingState
}

/** Permission or consent gate that an action needs before it can run. */
enum class ActionPermission {
    ACCESSIBILITY,
    MICROPHONE,
    SCREEN_CAPTURE,
    EXTERNAL_STORAGE,
}

/** Root mode only replaces actions that have a portable root implementation. */
enum class ActionBackend {
    STANDARD,
    ROOT,
}

enum class RootStatus {
    UNKNOWN,
    GRANTED,
    UNAVAILABLE,
}

sealed interface RootCommandResult {
    data object Success : RootCommandResult

    /** Refused before execution, for example an unconfirmed destructive command. */
    data class Rejected(val reason: String) : RootCommandResult

    data class Failed(val reason: String) : RootCommandResult
}

/**
 * Fixed root commands. Arguments are validated and quoted by [RootCommandPolicy]; nothing here
 * may ever contain free-form user input. Destructive commands need an explicit confirmation.
 */
sealed interface RootCommand {
    val requiresConfirmation: Boolean get() = false

    data class Screenshot(val outputPath: String) : RootCommand

    data object LockScreen : RootCommand

    data object ExpandNotifications : RootCommand

    data object Reboot : RootCommand {
        override val requiresConfirmation: Boolean get() = true
    }

    data class ForceStop(val packageName: String) : RootCommand {
        override val requiresConfirmation: Boolean get() = true
    }
}

/** Root shell abstraction so the policy stays JVM-testable and root access stays on IO threads. */
interface RootShell {
    val status: Flow<RootStatus>

    val currentStatus: RootStatus

    suspend fun requestAccess(): RootStatus

    suspend fun run(command: RootCommand, confirmed: Boolean = false): RootCommandResult
}

interface TorchController {
    val isOn: Flow<Boolean>

    fun toggle(): TorchResult
}

sealed interface TorchResult {
    data class Changed(val on: Boolean) : TorchResult

    data class Failed(val reason: String, val busy: Boolean = false) : TorchResult
}
