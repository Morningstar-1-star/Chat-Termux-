package com.example.termux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

enum class CommandRunState {
    IDLE,
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    TIMED_OUT,
    CANCELLED
}

enum class ExecutionBackend {
    TERMUX_RUN_COMMAND,
    LOCAL_ANDROID_SANDBOX
}

data class CommandExecutionResult(
    val executionId: Int,
    val command: String,
    val backend: ExecutionBackend,
    val state: CommandRunState,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val durationMs: Long,
    val errorMessage: String? = null
)

object TermuxCallbackRegistry {
    private val pendingResults = ConcurrentHashMap<Int, CompletableDeferred<CommandExecutionResult>>()
    private val commandInfo = ConcurrentHashMap<Int, Pair<String, Long>>()

    fun register(id: Int, command: String): CompletableDeferred<CommandExecutionResult> {
        val deferred = CompletableDeferred<CommandExecutionResult>()
        pendingResults[id] = deferred
        commandInfo[id] = command to System.currentTimeMillis()
        return deferred
    }

    fun complete(
        id: Int,
        stdout: String,
        stderr: String,
        exitCode: Int,
        errCode: Int,
        errMsg: String?
    ) {
        val deferred = pendingResults.remove(id) ?: return
        val (cmd, startMs) = commandInfo.remove(id) ?: ("" to System.currentTimeMillis())
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val failed = exitCode != 0 || errCode != 0 || !errMsg.isNullOrBlank()
        deferred.complete(
            CommandExecutionResult(
                executionId = id,
                command = cmd,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = if (failed && exitCode != 0) CommandRunState.FAILED else CommandRunState.COMPLETED,
                stdout = stdout,
                stderr = stderr,
                exitCode = exitCode,
                durationMs = elapsed,
                errorMessage = errMsg?.takeIf { it.isNotBlank() }
            )
        )
    }

    fun remove(id: Int) {
        pendingResults.remove(id)
        commandInfo.remove(id)
    }
}

class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val execId = intent.getIntExtra(EXTRA_EXECUTION_ID, -1)
        if (execId == -1) return

        val resultBundle = intent.getBundleExtra("result")
        if (resultBundle == null) {
            Log.w(TAG, "TermuxResultReceiver received callback without result bundle for id=$execId")
            TermuxCallbackRegistry.complete(
                id = execId,
                stdout = "",
                stderr = "Termux returned an empty result bundle.",
                exitCode = -1,
                errCode = 1,
                errMsg = "Missing result bundle from Termux RunCommandService."
            )
            return
        }

        val stdout = resultBundle.getString("stdout")
            ?: resultBundle.getString("com.termux.RUN_COMMAND_RESULT_STDOUT")
            ?: ""
        val stderr = resultBundle.getString("stderr")
            ?: resultBundle.getString("com.termux.RUN_COMMAND_RESULT_STDERR")
            ?: ""
        val exitCode = if (resultBundle.containsKey("exitCode")) {
            resultBundle.getInt("exitCode", 0)
        } else {
            resultBundle.getInt("com.termux.RUN_COMMAND_RESULT_EXIT_CODE", 0)
        }
        val err = resultBundle.getInt("err", 0)
        val errmsg = resultBundle.getString("errmsg")

        TermuxCallbackRegistry.complete(
            id = execId,
            stdout = stdout,
            stderr = stderr,
            exitCode = exitCode,
            errCode = err,
            errMsg = errmsg
        )
    }

    companion object {
        private const val TAG = "TermuxResultReceiver"
        const val EXTRA_EXECUTION_ID = "nova_execution_id"
    }
}
