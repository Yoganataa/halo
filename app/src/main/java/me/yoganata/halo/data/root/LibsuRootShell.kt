package me.yoganata.halo.data.root

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.yoganata.halo.domain.action.RootCommand
import me.yoganata.halo.domain.action.RootCommandPolicy
import me.yoganata.halo.domain.action.RootCommandResult
import me.yoganata.halo.domain.action.RootShell
import me.yoganata.halo.domain.action.RootStatus

/**
 * libsu-backed root shell. Both the shell handshake and command execution run on
 * [Dispatchers.IO]; commands come only from [RootCommandPolicy].
 */
class LibsuRootShell(context: Context) : RootShell {
    private val appContext = context.applicationContext
    private val requestMutex = Mutex()
    private val statusFlow = MutableStateFlow(RootStatus.UNKNOWN)

    init {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Shell.enableVerboseLogging = true
        }
    }

    override val status: StateFlow<RootStatus> = statusFlow.asStateFlow()

    override val currentStatus: RootStatus get() = statusFlow.value

    override suspend fun requestAccess(): RootStatus = requestMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                discardCachedNonRootShell()
                val shell = Shell.getShell()
                val granted = shell.isAlive && shell.isRoot
                if (!granted) {
                    Log.w(TAG, "Root shell not granted (alive=${shell.isAlive}, root=${shell.isRoot}, status=${shell.status})")
                    runCatching { shell.close() }
                }
                val next = if (granted) RootStatus.GRANTED else RootStatus.UNAVAILABLE
                statusFlow.value = next
                next
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Root shell request failed: ${error.javaClass.simpleName}: ${error.message}", error)
                statusFlow.value = RootStatus.UNAVAILABLE
                RootStatus.UNAVAILABLE
            }
        }
    }

    /**
     * libsu caches whichever main shell it built, including a non-root fallback `sh`.
     * A cached non-root shell would make every later root request succeed without ever
     * invoking `su`, so close it before asking again.
     */
    private fun discardCachedNonRootShell() {
        val cached = Shell.getCachedShell() ?: return
        if (!cached.isAlive || !cached.isRoot) {
            Log.i(TAG, "Closing cached non-root shell before root request")
            runCatching { cached.close() }
                .onFailure { error -> Log.w(TAG, "Could not close cached shell: ${error.message}", error) }
        }
    }

    override suspend fun run(command: RootCommand, confirmed: Boolean): RootCommandResult {
        if (!RootCommandPolicy.isAuthorized(command, confirmed)) {
            Log.w(TAG, "Refused unconfirmed destructive command: ${command.javaClass.simpleName}")
            return RootCommandResult.Rejected("Confirmation required for ${command.javaClass.simpleName}")
        }
        val commands = RootCommandPolicy.buildCommands(command, appContext.cacheDir.absolutePath)
        if (commands == null) {
            Log.w(TAG, "Refused command with invalid arguments: ${command.javaClass.simpleName}")
            return RootCommandResult.Rejected("Command arguments rejected by root policy")
        }
        return withContext(Dispatchers.IO) {
            try {
                val shell = Shell.getShell()
                if (!shell.isAlive || !shell.isRoot) {
                    Log.w(TAG, "Root command rejected because the shell is not root (alive=${shell.isAlive}, root=${shell.isRoot})")
                    runCatching { shell.close() }
                    statusFlow.value = RootStatus.UNAVAILABLE
                    return@withContext RootCommandResult.Failed("Root shell unavailable")
                }
                val stdout = mutableListOf<String>()
                val stderr = mutableListOf<String>()
                val result = shell.newJob()
                    .add(*commands.toTypedArray())
                    .to(stdout, stderr)
                    .exec()
                if (result.isSuccess) {
                    RootCommandResult.Success
                } else {
                    val detail = stderr.joinToString(" ").trim().take(MAX_ERROR_LENGTH)
                    Log.w(TAG, "${command.javaClass.simpleName} failed with exit ${result.code}: $detail")
                    RootCommandResult.Failed("exit=${result.code}${if (detail.isEmpty()) "" else ": $detail"}")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "${command.javaClass.simpleName} could not run: ${error.javaClass.simpleName}: ${error.message}", error)
                if (Shell.getCachedShell()?.isAlive != true) {
                    statusFlow.value = RootStatus.UNAVAILABLE
                }
                RootCommandResult.Failed("${error.javaClass.simpleName}: ${error.message.orEmpty()}".take(MAX_ERROR_LENGTH))
            }
        }
    }

    private companion object {
        const val TAG = "HaloRootShell"
        const val MAX_ERROR_LENGTH = 200
    }
}
