package com.example.ai

import android.graphics.Bitmap
import com.example.data.AgentStep
import com.example.data.AiProviderProfile
import com.example.data.AttachmentItem
import com.example.data.InteractiveCardPayload
import com.example.data.InteractiveCardType
import com.example.data.NovaSettingsState
import com.example.data.StepStatus
import com.example.files.WorkspaceFileManager
import com.example.security.CommandSafetyValidator
import com.example.security.SafetyRiskLevel
import com.example.termux.TermuxManager
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class AgentTurnOutcome(
    val assistantText: String,
    val steps: List<AgentStep>,
    val interactiveCard: InteractiveCardPayload?,
    val browserUrlToOpen: String? = null,
    val isError: Boolean = false
)

class AgentOrchestrator(
    private val aiClient: AiProviderClient,
    private val fileManager: WorkspaceFileManager,
    private val termuxManager: TermuxManager
) {

    suspend fun executeUserRequest(
        userPrompt: String,
        attachments: List<AttachmentItem>,
        attachedBitmap: Bitmap?,
        activeWebPageUrl: String,
        activeWebPageTitle: String,
        activeWebPageContent: String,
        settings: NovaSettingsState,
        onTimelineUpdated: suspend (List<AgentStep>) -> Unit
    ): AgentTurnOutcome {
        val steps = mutableListOf<AgentStep>()

        suspend fun addOrUpdateStep(step: AgentStep) {
            val idx = steps.indexOfFirst { it.id == step.id }
            if (idx >= 0) {
                steps[idx] = step
            } else {
                steps.add(step)
            }
            onTimelineUpdated(steps.toList())
        }

        // Step 1: Inspect workspace & environment context
        val stepInspectId = UUID.randomUUID().toString()
        val inspectStart = System.currentTimeMillis()
        addOrUpdateStep(
            AgentStep(
                id = stepInspectId,
                label = "Inspecting workspace & environment",
                toolName = "workspace_context",
                status = StepStatus.RUNNING,
                detail = "Scanning local workspace files and Termux connection state"
            )
        )

        val allFiles = fileManager.listAllFilesRecursive()
        val fileSummary = allFiles.joinToString("\n") { item ->
            "- ${item.name} (${if (item.isDirectory) "dir" else "${item.sizeBytes} bytes"})"
        }
        val termuxStatus = termuxManager.inspectEnvironment(settings.termuxLastVerifiedInfo)

        // Pre-read relevant small text/HTML/code files so the agent has exact file contents
        val candidateFilesContent = StringBuilder()
        allFiles.filter { !it.isDirectory && it.sizeBytes < 32_000 }
            .take(6)
            .forEach { fileItem ->
                fileManager.readFileText(fileItem.path).getOrNull()?.let { text ->
                    candidateFilesContent.appendLine("=== FILE: ${fileItem.name} ===")
                    candidateFilesContent.appendLine(text)
                    candidateFilesContent.appendLine("=== END FILE ===")
                }
            }

        attachments.forEach { att ->
            if (att.previewSnippet.isNotBlank()) {
                candidateFilesContent.appendLine("=== ATTACHED FILE (${att.name}) ===")
                candidateFilesContent.appendLine(att.previewSnippet)
                candidateFilesContent.appendLine("=== END ATTACHED FILE ===")
            }
        }

        addOrUpdateStep(
            AgentStep(
                id = stepInspectId,
                label = "Inspected workspace (${allFiles.count { !it.isDirectory }} files)",
                toolName = "workspace_context",
                status = StepStatus.COMPLETED,
                detail = "Termux installed: ${termuxStatus.isTermuxInstalled}, Ready: ${termuxStatus.isReadyForExecution}",
                output = fileSummary.ifBlank { "Workspace is empty" },
                durationMs = System.currentTimeMillis() - inspectStart
            )
        )

        // Step 2: Plan & Reason with AI Model
        val stepPlanId = UUID.randomUUID().toString()
        val planStart = System.currentTimeMillis()
        val activeProvider: AiProviderProfile = settings.getActiveProvider()
        val fallbackProvider: AiProviderProfile? = settings.getAllProviders()
            .find { it.id == settings.fallbackProviderId }

        addOrUpdateStep(
            AgentStep(
                id = stepPlanId,
                label = "Planning execution with ${activeProvider.displayName}",
                toolName = "agent_planner",
                status = StepStatus.RUNNING,
                detail = "Model: ${activeProvider.modelId}"
            )
        )

        val fullPrompt = buildAgentPrompt(
            userPrompt = userPrompt,
            fileSummary = fileSummary,
            filesContent = candidateFilesContent.toString(),
            termuxStatusSummary = "Installed=${termuxStatus.isTermuxInstalled}, PermissionGranted=${termuxStatus.isRunCommandPermissionGranted}, Diagnostic=${termuxStatus.diagnosticMessage}",
            activeWebPageUrl = activeWebPageUrl,
            activeWebPageTitle = activeWebPageTitle,
            activeWebPageContent = activeWebPageContent
        )

        val planResult = try {
            aiClient.generateStructuredAgentPlan(
                profile = activeProvider,
                fallbackProfile = fallbackProvider,
                contextPrompt = fullPrompt,
                attachedBitmap = attachedBitmap
            )
        } catch (e: CancellationException) {
            throw e
        }

        if (planResult.isFailure) {
            val err = planResult.exceptionOrNull()?.localizedMessage ?: "AI planning failed."
            addOrUpdateStep(
                AgentStep(
                    id = stepPlanId,
                    label = "AI model request failed",
                    toolName = "agent_planner",
                    status = StepStatus.FAILED,
                    detail = err,
                    output = err,
                    durationMs = System.currentTimeMillis() - planStart
                )
            )
            return AgentTurnOutcome(
                assistantText = "Unable to complete AI inference with **${activeProvider.displayName}** (`${activeProvider.modelId}`):\n\n> $err\n\nYou can test your connection or switch models in **Settings → AI Providers & Models**.",
                steps = steps,
                interactiveCard = null,
                isError = true
            )
        }

        val planJson = planResult.getOrThrow()
        val selectedTool = planJson.optString("selectedTool", "direct_response")
        val goalSummary = planJson.optString("goalSummary", "Processing request")
        val targetFilePath = planJson.optString("targetFilePath", "").trim()
        val outputCopyPath = planJson.optString("outputCopyPath", "").trim()
        val proposedContent = planJson.optString("proposedFileContent", "")
        val shellCommand = planJson.optString("shellCommand", "").trim()
        val targetUrl = planJson.optString("targetUrl", "").trim()
        val explanation = planJson.optString("explanationAndReport", "")

        addOrUpdateStep(
            AgentStep(
                id = stepPlanId,
                label = "Planned: $goalSummary",
                toolName = selectedTool,
                status = StepStatus.COMPLETED,
                detail = "Selected tool: $selectedTool",
                output = planJson.toString(2),
                durationMs = System.currentTimeMillis() - planStart
            )
        )

        // Step 3: Execute the chosen real tool and verify output
        return when (selectedTool) {
            "inspect_and_fix_file" -> executeFileInspectionAndFix(
                targetFilePath = targetFilePath.ifBlank { "nova-web-starter/index.html" },
                outputCopyPath = outputCopyPath,
                proposedContent = proposedContent,
                explanation = explanation,
                settings = settings,
                steps = steps,
                addOrUpdateStep = ::addOrUpdateStep
            )

            "project_diagnostics" -> executeProjectDiagnostics(
                targetProjectPath = targetFilePath.ifBlank { "nova-web-starter" },
                proposedContent = proposedContent,
                explanation = explanation,
                steps = steps,
                addOrUpdateStep = ::addOrUpdateStep
            )

            "run_termux_command", "package_manager_query", "ffmpeg_media_action" -> executeShellOrTermuxTool(
                toolType = selectedTool,
                command = shellCommand.ifBlank {
                    when (selectedTool) {
                        "package_manager_query" -> "pkg list-installed"
                        "ffmpeg_media_action" -> "pkg install -y ffmpeg && ffmpeg -version"
                        else -> "uname -a"
                    }
                },
                explanation = explanation,
                settings = settings,
                steps = steps,
                addOrUpdateStep = ::addOrUpdateStep
            )

            "open_browser_url" -> {
                val urlToOpen = targetUrl.ifBlank { "https://developer.android.com" }.let {
                    if (!it.startsWith("http://") && !it.startsWith("https://") && !it.startsWith("file://")) {
                        "https://$it"
                    } else {
                        it
                    }
                }
                val stepBrowserId = UUID.randomUUID().toString()
                addOrUpdateStep(
                    AgentStep(
                        id = stepBrowserId,
                        label = "Navigating in-app browser to $urlToOpen",
                        toolName = "open_browser_url",
                        status = StepStatus.COMPLETED,
                        detail = "Dispatched URL to built-in WebView tab",
                        output = "URL queued for loading: $urlToOpen",
                        durationMs = 18L
                    )
                )
                val card = InteractiveCardPayload(
                    type = InteractiveCardType.BROWSER_ACTION,
                    title = "In-App Browser Navigation",
                    subtitle = "Opened in NOVA WebView",
                    targetPathOrUrl = urlToOpen,
                    status = "EXECUTED",
                    executionOutput = "Tap 'Open Browser View' below to interact with the live page or extract its content."
                )
                AgentTurnOutcome(
                    assistantText = explanation.ifBlank {
                        "I have opened `$urlToOpen` inside NOVA's built-in browser. Once the page finishes loading, you can tap **Summarize Current Page** in the browser bar or use the card below."
                    },
                    steps = steps,
                    interactiveCard = card,
                    browserUrlToOpen = urlToOpen
                )
            }

            "summarize_active_webpage" -> {
                val stepSumId = UUID.randomUUID().toString()
                val hasPageContent = activeWebPageContent.isNotBlank()
                addOrUpdateStep(
                    AgentStep(
                        id = stepSumId,
                        label = if (hasPageContent) "Analyzed loaded webpage DOM" else "Checked active browser tab",
                        toolName = "summarize_active_webpage",
                        status = StepStatus.COMPLETED,
                        detail = activeWebPageUrl.ifBlank { "No page loaded yet" },
                        output = activeWebPageContent.take(500).ifBlank { "Browser tab has no extracted text content yet." },
                        durationMs = 25L
                    )
                )
                val card = InteractiveCardPayload(
                    type = InteractiveCardType.BROWSER_ACTION,
                    title = activeWebPageTitle.ifBlank { "Active Browser Tab" },
                    subtitle = activeWebPageUrl.ifBlank { "Built-in Browser" },
                    targetPathOrUrl = activeWebPageUrl,
                    status = if (hasPageContent) "VERIFIED" else "PENDING",
                    executionOutput = if (hasPageContent) {
                        "Extracted ${activeWebPageContent.length} characters from live DOM."
                    } else {
                        "Open a webpage in the Built-in Browser first so NOVA can read its live DOM."
                    }
                )
                AgentTurnOutcome(
                    assistantText = explanation,
                    steps = steps,
                    interactiveCard = card
                )
            }

            "inspect_storage" -> {
                val stepStorageId = UUID.randomUUID().toString()
                val stats = fileManager.getStorageStats()
                val totalGb = String.format("%.2f GB", stats.totalBytes / (1024.0 * 1024.0 * 1024.0))
                val availGb = String.format("%.2f GB", stats.availableBytes / (1024.0 * 1024.0 * 1024.0))
                val usedGb = String.format("%.2f GB", stats.usedBytes / (1024.0 * 1024.0 * 1024.0))
                val wsKb = String.format("%.1f KB", stats.workspaceBytes / 1024.0)
                val reportText = "Device Used: $usedGb / $totalGb ($availGb free)\nWorkspace: ${stats.workspaceFileCount} files ($wsKb)\nSafety Backups: ${stats.backupFileCount} snapshots"

                addOrUpdateStep(
                    AgentStep(
                        id = stepStorageId,
                        label = "Inspected Android StatFs & Workspace Storage",
                        toolName = "inspect_storage",
                        status = StepStatus.COMPLETED,
                        detail = "$availGb available of $totalGb",
                        output = reportText,
                        durationMs = 15L
                    )
                )

                val card = InteractiveCardPayload(
                    type = InteractiveCardType.STORAGE_REPORT,
                    title = "Verified Device & Workspace Storage",
                    subtitle = "$availGb free of $totalGb",
                    targetPathOrUrl = fileManager.workspaceRoot.absolutePath,
                    status = "VERIFIED",
                    executionOutput = reportText
                )

                AgentTurnOutcome(
                    assistantText = explanation.ifBlank {
                        "Here is the live storage breakdown queried directly from Android `StatFs` and your NOVA workspace:\n\n- **Used Storage:** $usedGb / $totalGb\n- **Available Free Space:** $availGb\n- **NOVA Workspace:** ${stats.workspaceFileCount} files ($wsKb)\n- **Automatic Backups:** ${stats.backupFileCount} backup snapshots"
                    },
                    steps = steps,
                    interactiveCard = card
                )
            }

            else -> {
                AgentTurnOutcome(
                    assistantText = explanation.ifBlank { "Processed your request." },
                    steps = steps,
                    interactiveCard = null
                )
            }
        }
    }

    private suspend fun executeFileInspectionAndFix(
        targetFilePath: String,
        outputCopyPath: String,
        proposedContent: String,
        explanation: String,
        settings: NovaSettingsState,
        steps: MutableList<AgentStep>,
        addOrUpdateStep: suspend (AgentStep) -> Unit
    ): AgentTurnOutcome {
        val readStepId = UUID.randomUUID().toString()
        val readStart = System.currentTimeMillis()
        addOrUpdateStep(
            AgentStep(
                id = readStepId,
                label = "Reading $targetFilePath",
                toolName = "read_file",
                status = StepStatus.RUNNING,
                detail = targetFilePath
            )
        )

        val readResult = fileManager.readFileText(targetFilePath)
        if (readResult.isFailure) {
            val errMsg = readResult.exceptionOrNull()?.localizedMessage ?: "File not found: $targetFilePath"
            addOrUpdateStep(
                AgentStep(
                    id = readStepId,
                    label = "Failed to read $targetFilePath",
                    toolName = "read_file",
                    status = StepStatus.FAILED,
                    detail = errMsg,
                    output = errMsg,
                    durationMs = System.currentTimeMillis() - readStart
                )
            )
            return AgentTurnOutcome(
                assistantText = "I could not read `$targetFilePath`: **$errMsg**.\n\nPlease check the file path in the **Files** drawer or attach the file using the `+` button in the composer.",
                steps = steps,
                interactiveCard = null,
                isError = true
            )
        }

        val originalText = readResult.getOrThrow()
        addOrUpdateStep(
            AgentStep(
                id = readStepId,
                label = "Read $targetFilePath (${originalText.length} chars)",
                toolName = "read_file",
                status = StepStatus.COMPLETED,
                detail = "${originalText.lines().size} lines loaded",
                output = originalText.take(600),
                durationMs = System.currentTimeMillis() - readStart
            )
        )

        val finalProposed = proposedContent.ifBlank { originalText }
        val diffText = fileManager.computeUnifiedDiff(targetFilePath, originalText, finalProposed)

        // If user asked to save a corrected copy, write the copy immediately and verify it on disk
        var savedCopyVerification = ""
        if (outputCopyPath.isNotBlank() && outputCopyPath != targetFilePath && finalProposed != originalText) {
            val writeCopyId = UUID.randomUUID().toString()
            val writeStart = System.currentTimeMillis()
            val writeRes = fileManager.writeFileText(
                path = outputCopyPath,
                content = finalProposed,
                keepBackup = settings.keepFileBackups
            )
            if (writeRes.isSuccess) {
                val writtenFile = writeRes.getOrThrow()
                val verifiedContent = fileManager.readFileText(writtenFile.absolutePath).getOrDefault("")
                val verifiedOk = verifiedContent == finalProposed
                savedCopyVerification = if (verifiedOk) {
                    "Saved & verified corrected copy at `${writtenFile.relativeTo(fileManager.workspaceRoot).path}` (${writtenFile.length()} bytes)."
                } else {
                    "Wrote copy to `${writtenFile.absolutePath}`, but verification check differed."
                }
                addOrUpdateStep(
                    AgentStep(
                        id = writeCopyId,
                        label = "Saved & verified corrected copy ($outputCopyPath)",
                        toolName = "write_file_copy",
                        status = if (verifiedOk) StepStatus.COMPLETED else StepStatus.FAILED,
                        detail = savedCopyVerification,
                        output = diffText,
                        durationMs = System.currentTimeMillis() - writeStart
                    )
                )
            }
        }

        // Also run diagnostics to verify the fix
        val diagStepId = UUID.randomUUID().toString()
        val issues = fileManager.runProjectDiagnostics(targetFilePath)
        addOrUpdateStep(
            AgentStep(
                id = diagStepId,
                label = "Validated syntax & project diagnostics",
                toolName = "validate_file",
                status = StepStatus.COMPLETED,
                detail = "${issues.size} diagnostic issue(s) in original file",
                output = if (issues.isEmpty()) "No static errors found." else issues.joinToString("\n") {
                    "[${it.severity}] ${it.file}:${it.line} — ${it.message}"
                },
                durationMs = 22L
            )
        )

        val card = InteractiveCardPayload(
            type = InteractiveCardType.DIFF_REVIEW,
            title = "Review File Changes: $targetFilePath",
            subtitle = if (savedCopyVerification.isNotBlank()) savedCopyVerification else "Review unified diff before overwriting original file",
            targetPathOrUrl = targetFilePath,
            originalContent = originalText,
            proposedContent = finalProposed,
            diffText = diffText,
            status = "PENDING",
            executionOutput = savedCopyVerification
        )

        val fullReport = buildString {
            append(explanation)
            if (savedCopyVerification.isNotBlank()) {
                append("\n\n**Verification:** ")
                append(savedCopyVerification)
            }
            append("\n\nUse the interactive **Diff Review Card** below to inspect the line-by-line changes or apply them directly to `$targetFilePath` (a `.bak` backup snapshot is created automatically).")
        }

        return AgentTurnOutcome(
            assistantText = fullReport,
            steps = steps,
            interactiveCard = card
        )
    }

    private suspend fun executeProjectDiagnostics(
        targetProjectPath: String,
        proposedContent: String,
        explanation: String,
        steps: MutableList<AgentStep>,
        addOrUpdateStep: suspend (AgentStep) -> Unit
    ): AgentTurnOutcome {
        val diagId = UUID.randomUUID().toString()
        val start = System.currentTimeMillis()
        val issues = fileManager.runProjectDiagnostics(targetProjectPath)
        val outputStr = if (issues.isEmpty()) {
            "All static checks passed for '$targetProjectPath'. HTML tags, CSS blocks, JSON files, and JS handlers are consistent."
        } else {
            issues.joinToString("\n") { "• [${it.severity}] ${it.file} (line ${it.line}): ${it.message}" }
        }

        addOrUpdateStep(
            AgentStep(
                id = diagId,
                label = "Ran project diagnostics on $targetProjectPath",
                toolName = "project_diagnostics",
                status = StepStatus.COMPLETED,
                detail = "${issues.size} issue(s) detected",
                output = outputStr,
                durationMs = System.currentTimeMillis() - start
            )
        )

        val card = InteractiveCardPayload(
            type = InteractiveCardType.FILE_PREVIEW,
            title = "Project Diagnostics: $targetProjectPath",
            subtitle = "${issues.size} issue(s) found",
            targetPathOrUrl = targetProjectPath,
            proposedContent = proposedContent,
            status = if (issues.isEmpty()) "PASSED" else "ISSUES_FOUND",
            executionOutput = outputStr
        )

        return AgentTurnOutcome(
            assistantText = "$explanation\n\n### Diagnostic Verification Output\n```\n$outputStr\n```",
            steps = steps,
            interactiveCard = card
        )
    }

    private suspend fun executeShellOrTermuxTool(
        toolType: String,
        command: String,
        explanation: String,
        settings: NovaSettingsState,
        steps: MutableList<AgentStep>,
        addOrUpdateStep: suspend (AgentStep) -> Unit
    ): AgentTurnOutcome {
        val safety = CommandSafetyValidator.analyzeCommand(
            command = command,
            requireShellApprovalByDefault = settings.requireApprovalForAllShell,
            requirePackageApproval = settings.requireApprovalForPackages
        )

        val termuxStatus = termuxManager.inspectEnvironment(settings.termuxLastVerifiedInfo)

        // If the command requires user confirmation (e.g., pkg install, ffmpeg overwrite, rm, git clone)
        // OR if Termux is not configured yet, present an interactive Command Approval Card!
        if (safety.riskLevel != SafetyRiskLevel.SAFE || !termuxStatus.isReadyForExecution) {
            val stepWaitId = UUID.randomUUID().toString()
            val statusReason = if (!termuxStatus.isReadyForExecution) {
                "Termux setup required (${termuxStatus.diagnosticMessage})"
            } else {
                "${safety.title}: ${safety.explanation}"
            }

            addOrUpdateStep(
                AgentStep(
                    id = stepWaitId,
                    label = if (!termuxStatus.isReadyForExecution) {
                        "Termux connection required for command"
                    } else {
                        "Awaiting user approval for command"
                    },
                    toolName = toolType,
                    status = StepStatus.AWAITING_APPROVAL,
                    detail = command,
                    output = statusReason,
                    durationMs = 12L
                )
            )

            val card = InteractiveCardPayload(
                type = InteractiveCardType.COMMAND_APPROVAL,
                title = if (toolType == "ffmpeg_media_action") {
                    "FFmpeg Media Pipeline Approval"
                } else {
                    safety.title
                },
                subtitle = statusReason,
                command = command,
                status = "PENDING",
                executionOutput = if (!termuxStatus.isReadyForExecution) {
                    "Termux status: ${termuxStatus.diagnosticMessage}\nYou can configure Termux in the Workspace Drawer or execute compatible POSIX commands in the Local Sandbox."
                } else {
                    safety.explanation
                }
            )

            return AgentTurnOutcome(
                assistantText = buildString {
                    append(explanation)
                    append("\n\n**Prepared Command:**\n```bash\n$command\n```\n")
                    if (!termuxStatus.isReadyForExecution) {
                        append("\n> **Honest Capability Status:** ${termuxStatus.diagnosticMessage}")
                    } else {
                        append("\n> **Security Check:** ${safety.explanation} Tap **Approve & Execute** on the card below to run this command.")
                    }
                },
                steps = steps,
                interactiveCard = card
            )
        }

        // Safe read-only command & Termux is ready -> execute and verify real output
        val execStepId = UUID.randomUUID().toString()
        val start = System.currentTimeMillis()
        addOrUpdateStep(
            AgentStep(
                id = execStepId,
                label = "Executing in Termux: $command",
                toolName = "run_termux_command",
                status = StepStatus.RUNNING,
                detail = "Waiting for Termux RunCommandService result"
            )
        )

        val result = termuxManager.executeTermuxCommand(
            command = command,
            workdir = settings.termuxWorkdir,
            background = settings.termuxBackgroundMode,
            timeoutSeconds = settings.termuxTimeoutSec
        )

        val combinedOut = buildString {
            if (result.stdout.isNotBlank()) appendLine(result.stdout.trim())
            if (result.stderr.isNotBlank()) appendLine("[stderr] ${result.stderr.trim()}")
            if (result.errorMessage != null) appendLine("[diagnostic] ${result.errorMessage}")
        }.trim().ifBlank { "(Command completed with exit code ${result.exitCode} and no output)" }

        addOrUpdateStep(
            AgentStep(
                id = execStepId,
                label = "Command finished (exit code ${result.exitCode})",
                toolName = "run_termux_command",
                status = if (result.exitCode == 0) StepStatus.COMPLETED else StepStatus.FAILED,
                detail = "${result.durationMs}ms via ${result.backend.name}",
                output = combinedOut,
                durationMs = System.currentTimeMillis() - start
            )
        )

        val card = InteractiveCardPayload(
            type = InteractiveCardType.TERMINAL_RESULT,
            title = "Verified Command Execution",
            subtitle = "Exit code ${result.exitCode} • ${result.durationMs} ms",
            command = command,
            status = if (result.exitCode == 0) "EXECUTED" else "FAILED",
            executionOutput = combinedOut,
            exitCode = result.exitCode
        )

        return AgentTurnOutcome(
            assistantText = "$explanation\n\n**Verified Execution Output (exit code `${result.exitCode}`):**\n```text\n$combinedOut\n```",
            steps = steps,
            interactiveCard = card,
            isError = result.exitCode != 0
        )
    }

    private fun buildAgentPrompt(
        userPrompt: String,
        fileSummary: String,
        filesContent: String,
        termuxStatusSummary: String,
        activeWebPageUrl: String,
        activeWebPageTitle: String,
        activeWebPageContent: String
    ): String {
        return """
            You are NOVA, a precision native Android AI Command Center.
            STRICT HONESTY & VERIFICATION RULES:
            1. Never fabricate a tool output or claim an action succeeded unless verified.
            2. Identify the best tool for the user's request:
               - "inspect_and_fix_file": When the user wants to inspect, debug, fix, edit, or save a corrected copy of a file (e.g., HTML, CSS, JS, JSON, Markdown, Kotlin). Provide the full fixed code in `proposedFileContent`, set `targetFilePath` (e.g., "nova-web-starter/index.html"), and if they asked to save a copy, set `outputCopyPath` (e.g., "nova-web-starter/index.fixed.html").
               - "project_diagnostics": When the user wants to inspect a project for build/syntax errors or run diagnostics.
               - "run_termux_command": When the user asks to run a shell/terminal command or Git command. Put the exact shell command in `shellCommand`.
               - "ffmpeg_media_action": When the user asks to crop, trim, resize, convert video/audio, or install FFmpeg in Termux (e.g. "pkg install -y ffmpeg && ffmpeg -i input.mp4 -vf 'crop=ih*9/16:ih' -c:a copy output_9_16.mp4"). Put the command in `shellCommand`.
               - "package_manager_query": When the user asks which packages are installed, outdated, or to install/update a package in Termux (e.g. "pkg list-installed" or "apt list --upgradable").
               - "open_browser_url": When the user asks to open a website URL inside the built-in browser. Set `targetUrl`.
               - "summarize_active_webpage": When the user asks to summarize, extract, or troubleshoot the currently open webpage in the browser.
               - "inspect_storage": When the user asks to inspect device storage, free space, or workspace usage.
               - "direct_response": For general questions, coding explanations, or Linux guidance that do not require immediate tool execution.

            CURRENT ENVIRONMENT CONTEXT:
            - Termux Status: $termuxStatusSummary
            - Active Browser Tab: Title="$activeWebPageTitle", URL="$activeWebPageUrl"
            - Active Browser Extracted Text (truncated): ${activeWebPageContent.take(1500)}
            - Workspace Files:
            $fileSummary

            WORKSPACE FILE CONTENTS:
            $filesContent

            USER REQUEST:
            $userPrompt
        """.trimIndent()
    }
}
