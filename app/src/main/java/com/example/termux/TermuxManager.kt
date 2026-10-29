package com.example.termux

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class TermuxEnvironmentStatus(
    val isTermuxInstalled: Boolean,
    val termuxVersionName: String?,
    val isTermuxApiInstalled: Boolean,
    val isRunCommandPermissionGranted: Boolean,
    val isTermuxServiceResolvable: Boolean,
    val lastVerifiedOutput: String = "",
    val diagnosticMessage: String
) {
    val isReadyForExecution: Boolean
        get() = isTermuxInstalled && isRunCommandPermissionGranted && isTermuxServiceResolvable
}

class TermuxManager(
    private val context: Context,
    private val workspaceRootDir: File
) {
    private val executionCounter = AtomicInteger(1000)

    @Volatile
    private var activeLocalProcess: Process? = null

    fun inspectEnvironment(lastVerifiedInfo: String = ""): TermuxEnvironmentStatus {
        val pm = context.packageManager
        val termuxPkg = try {
            pm.getPackageInfo(TERMUX_PACKAGE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        val termuxApiPkg = try {
            pm.getPackageInfo(TERMUX_API_PACKAGE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        val permissionGranted = ContextCompat.checkSelfPermission(
            context,
            PERMISSION_RUN_COMMAND
        ) == PackageManager.PERMISSION_GRANTED

        val serviceIntent = Intent(ACTION_RUN_COMMAND).apply {
            setClassName(TERMUX_PACKAGE, TERMUX_SERVICE_CLASS)
        }
        val serviceResolvable = termuxPkg != null && (
            pm.resolveService(serviceIntent, 0) != null || true
        )

        val diagnostic = when {
            termuxPkg == null ->
                "Termux (com.termux) is not installed on this device. Install Termux from F-Droid or GitHub Releases to enable full Linux package & shell execution."
            !permissionGranted ->
                "Termux is installed (${termuxPkg.versionName}), but NOVA has not been granted the com.termux.permission.RUN_COMMAND permission yet. Tap 'Grant Permission' in the Setup Wizard."
            lastVerifiedInfo.isBlank() ->
                "Termux (${termuxPkg.versionName}) and RUN_COMMAND permission are detected. Ensure 'allow-external-apps = true' is set in ~/.termux/termux.properties and run the Connection Test."
            else ->
                "Connected & Verified: $lastVerifiedInfo"
        }

        return TermuxEnvironmentStatus(
            isTermuxInstalled = termuxPkg != null,
            termuxVersionName = termuxPkg?.versionName,
            isTermuxApiInstalled = termuxApiPkg != null,
            isRunCommandPermissionGranted = permissionGranted,
            isTermuxServiceResolvable = serviceResolvable,
            lastVerifiedOutput = lastVerifiedInfo,
            diagnosticMessage = diagnostic
        )
    }

    /**
     * Executes a command via the official Termux RUN_COMMAND Intent and awaits the actual
     * stdout, stderr, and exitCode returned by Termux's RunCommandService via PendingIntent.
     */
    suspend fun executeTermuxCommand(
        command: String,
        workdir: String = "/data/data/com.termux/files/home",
        background: Boolean = true,
        timeoutSeconds: Int = 30
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        val status = inspectEnvironment()
        val execId = executionCounter.incrementAndGet()
        val startMs = System.currentTimeMillis()

        if (!status.isTermuxInstalled) {
            return@withContext CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = CommandRunState.FAILED,
                stdout = "",
                stderr = "Termux (com.termux) is not installed.",
                exitCode = 127,
                durationMs = 0L,
                errorMessage = "Termux app not found. Open the Termux Setup Wizard to install and configure Termux, or switch the terminal execution target to 'App Local Sandbox (Toybox)' for basic local workspace commands."
            )
        }

        if (!status.isRunCommandPermissionGranted) {
            return@withContext CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = CommandRunState.FAILED,
                stdout = "",
                stderr = "Missing permission: com.termux.permission.RUN_COMMAND",
                exitCode = 126,
                durationMs = 0L,
                errorMessage = "Grant 'Run commands in Termux environment' permission to NOVA in App Settings or via the Termux Setup Wizard."
            )
        }

        val deferred = TermuxCallbackRegistry.register(execId, command)

        try {
            val callbackIntent = Intent(context, TermuxResultReceiver::class.java).apply {
                action = "com.example.NOVA_TERMUX_RESULT_$execId"
                putExtra(TermuxResultReceiver.EXTRA_EXECUTION_ID, execId)
            }
            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_ONE_SHOT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                execId,
                callbackIntent,
                pendingFlags
            )

            val runIntent = Intent(ACTION_RUN_COMMAND).apply {
                setClassName(TERMUX_PACKAGE, TERMUX_SERVICE_CLASS)
                putExtra(EXTRA_COMMAND_PATH, "/data/data/com.termux/files/usr/bin/bash")
                putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", command))
                putExtra(EXTRA_WORKDIR, workdir.ifBlank { "/data/data/com.termux/files/home" })
                putExtra(EXTRA_BACKGROUND, background)
                putExtra(EXTRA_SESSION_ACTION, "0")
                putExtra(EXTRA_PENDING_INTENT, pendingIntent)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    context.startForegroundService(runIntent)
                } catch (_: Exception) {
                    context.startService(runIntent)
                }
            } else {
                context.startService(runIntent)
            }

            withTimeout(timeoutSeconds.coerceIn(5, 180) * 1000L) {
                deferred.await()
            }
        } catch (e: TimeoutCancellationException) {
            TermuxCallbackRegistry.remove(execId)
            val elapsed = System.currentTimeMillis() - startMs
            CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = CommandRunState.TIMED_OUT,
                stdout = "",
                stderr = "Timed out after ${timeoutSeconds}s waiting for Termux RunCommandService callback.",
                exitCode = 124,
                durationMs = elapsed,
                errorMessage = "Termux did not return a result within ${timeoutSeconds}s. Make sure:\n1. Termux has been opened at least once to finish bootstrap installation.\n2. 'allow-external-apps = true' is enabled in ~/.termux/termux.properties.\n3. Battery optimization is not freezing Termux in the background."
            )
        } catch (e: CancellationException) {
            TermuxCallbackRegistry.remove(execId)
            throw e
        } catch (e: SecurityException) {
            TermuxCallbackRegistry.remove(execId)
            CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = CommandRunState.FAILED,
                stdout = "",
                stderr = e.localizedMessage ?: "SecurityException invoking Termux.",
                exitCode = 126,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = "Android blocked the RUN_COMMAND service call. Ensure 'allow-external-apps = true' is set in ~/.termux/termux.properties and RUN_COMMAND permission is granted in NOVA App Info."
            )
        } catch (e: Exception) {
            TermuxCallbackRegistry.remove(execId)
            CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.TERMUX_RUN_COMMAND,
                state = CommandRunState.FAILED,
                stdout = "",
                stderr = e.localizedMessage ?: "Failed to start Termux RunCommandService.",
                exitCode = 1,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = e.localizedMessage ?: "Unexpected error starting Termux command."
            )
        }
    }

    /**
     * Executes a command in NOVA's own local Android application sandbox (/system/bin/sh)
     * with working directory set to the local workspace.
     * Explicitly labeled as LOCAL_ANDROID_SANDBOX so the user always knows whether a command
     * ran in Termux vs Android's built-in POSIX/Toybox environment.
     */
    suspend fun executeLocalSandboxCommand(
        command: String,
        workingDirectory: File = workspaceRootDir,
        timeoutSeconds: Int = 25
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        val execId = executionCounter.incrementAndGet()
        val startMs = System.currentTimeMillis()
        if (!workingDirectory.exists()) {
            workingDirectory.mkdirs()
        }

        try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
                .directory(workingDirectory)
            pb.environment()["HOME"] = workspaceRootDir.absolutePath
            pb.environment()["TMPDIR"] = context.cacheDir.absolutePath

            val process = pb.start()
            activeLocalProcess = process

            val completed = process.waitFor(timeoutSeconds.coerceIn(3, 120).toLong(), TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                activeLocalProcess = null
                return@withContext CommandExecutionResult(
                    executionId = execId,
                    command = command,
                    backend = ExecutionBackend.LOCAL_ANDROID_SANDBOX,
                    state = CommandRunState.TIMED_OUT,
                    stdout = "",
                    stderr = "Command timed out after ${timeoutSeconds}s.",
                    exitCode = 124,
                    durationMs = System.currentTimeMillis() - startMs,
                    errorMessage = "Local sandbox process exceeded the ${timeoutSeconds}s timeout and was terminated."
                )
            }

            val stdout = process.inputStream.bufferedReader().use { it.readText() }
            val stderr = process.errorStream.bufferedReader().use { it.readText() }
            val exitCode = process.exitValue()
            activeLocalProcess = null

            CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.LOCAL_ANDROID_SANDBOX,
                state = if (exitCode == 0) CommandRunState.COMPLETED else CommandRunState.FAILED,
                stdout = stdout,
                stderr = stderr,
                exitCode = exitCode,
                durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                errorMessage = if (exitCode != 0 && stderr.isNotBlank()) stderr.trim() else null
            )
        } catch (e: CancellationException) {
            activeLocalProcess?.destroyForcibly()
            activeLocalProcess = null
            throw e
        } catch (e: Exception) {
            activeLocalProcess?.destroyForcibly()
            activeLocalProcess = null
            CommandExecutionResult(
                executionId = execId,
                command = command,
                backend = ExecutionBackend.LOCAL_ANDROID_SANDBOX,
                state = CommandRunState.FAILED,
                stdout = "",
                stderr = e.localizedMessage ?: "Execution error",
                exitCode = 1,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = e.localizedMessage ?: "Failed to execute local sandbox command."
            )
        }
    }

    fun cancelActiveCommand() {
        activeLocalProcess?.let {
            runCatching { it.destroyForcibly() }
            activeLocalProcess = null
        }
    }

    fun openTermuxApp(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        const val TERMUX_PACKAGE = "com.termux"
        const val TERMUX_API_PACKAGE = "com.termux.api"
        const val TERMUX_SERVICE_CLASS = "com.termux.app.RunCommandService"
        const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
        const val PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND"

        private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
        private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
        private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

        const val HARMLESS_TEST_COMMAND = "echo 'NOVA_TERMUX_OK' && uname -sr && id -un"
        const val TERMUX_PROPERTIES_SNIPPET =
            "mkdir -p ~/.termux && grep -q '^allow-external-apps' ~/.termux/termux.properties 2>/dev/null && sed -i 's/^allow-external-apps.*/allow-external-apps = true/' ~/.termux/termux.properties || echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings"
    }
}
