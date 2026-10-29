package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AgentOrchestrator
import com.example.ai.AiProviderClient
import com.example.ai.ProviderTestResult
import com.example.data.AgentStep
import com.example.data.AiProviderProfile
import com.example.data.AttachmentItem
import com.example.data.BrowserTabState
import com.example.data.ConversationEntity
import com.example.data.InteractiveCardPayload
import com.example.data.MessageEntity
import com.example.data.NovaDatabase
import com.example.data.NovaPreferences
import com.example.data.NovaRepository
import com.example.data.NovaSettingsState
import com.example.data.StepStatus
import com.example.data.TaskHistoryEntity
import com.example.files.ProjectDiagnosticIssue
import com.example.files.StorageStatsReport
import com.example.files.WorkspaceFileItem
import com.example.files.WorkspaceFileManager
import com.example.security.KeystoreSecretStore
import com.example.termux.CommandExecutionResult
import com.example.termux.ExecutionBackend
import com.example.termux.TermuxEnvironmentStatus
import com.example.termux.TermuxManager
import com.example.ui.theme.NovaThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class WorkspaceSection {
    OVERVIEW,
    TERMINAL,
    FILES,
    PACKAGES,
    TASKS,
    BROWSER,
    PROJECTS,
    ENVIRONMENT
}

enum class MainDestination {
    CHAT,
    BROWSER,
    FILE_EDITOR,
    MODEL_MANAGER,
    ACTIVITY_MONITOR,
    TERMUX_WIZARD,
    SETTINGS
}

data class CodeEditorState(
    val filePath: String = "",
    val fileName: String = "",
    val originalContent: String = "",
    val currentContent: String = "",
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val searchQuery: String = "",
    val replaceQuery: String = "",
    val showFindReplace: Boolean = false,
    val showDiffPreview: Boolean = false,
    val showLineNumbers: Boolean = true,
    val isModified: Boolean = false,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class NovaViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val database = NovaDatabase.getInstance(context)
    val repository = NovaRepository(database)
    val preferences = NovaPreferences(context)
    val secretStore = KeystoreSecretStore(context)
    val fileManager = WorkspaceFileManager(context)
    val termuxManager = TermuxManager(context, fileManager.workspaceRoot)
    val aiClient = AiProviderClient(secretStore)
    private val orchestrator = AgentOrchestrator(aiClient, fileManager, termuxManager)

    val settingsState: StateFlow<NovaSettingsState> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NovaSettingsState())

    private val _currentDestination = MutableStateFlow(MainDestination.CHAT)
    val currentDestination: StateFlow<MainDestination> = _currentDestination.asStateFlow()

    private val _activeWorkspaceSection = MutableStateFlow(WorkspaceSection.OVERVIEW)
    val activeWorkspaceSection: StateFlow<WorkspaceSection> = _activeWorkspaceSection.asStateFlow()

    private val _conversationSearchQuery = MutableStateFlow("")
    val conversationSearchQuery: StateFlow<String> = _conversationSearchQuery.asStateFlow()

    val conversations: StateFlow<List<ConversationEntity>> = _conversationSearchQuery
        .flatMapLatest { q ->
            if (q.isBlank()) repository.conversations
            else database.conversationDao().searchConversations(q.trim())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeMessages: StateFlow<List<MessageEntity>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList())
            else repository.getMessages(convId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val taskHistory: StateFlow<List<TaskHistoryEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Composer & Attachment State
    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentItem>> = _pendingAttachments.asStateFlow()

    private val _pendingBitmap = MutableStateFlow<Bitmap?>(null)
    val pendingBitmap: StateFlow<Bitmap?> = _pendingBitmap.asStateFlow()

    // Live Agent Activity State
    private val _isAgentRunning = MutableStateFlow(false)
    val isAgentRunning: StateFlow<Boolean> = _isAgentRunning.asStateFlow()

    private val _liveAgentSteps = MutableStateFlow<List<AgentStep>>(emptyList())
    val liveAgentSteps: StateFlow<List<AgentStep>> = _liveAgentSteps.asStateFlow()

    private var activeAgentJob: Job? = null

    // Terminal State
    private val _terminalBackend = MutableStateFlow(ExecutionBackend.TERMUX_RUN_COMMAND)
    val terminalBackend: StateFlow<ExecutionBackend> = _terminalBackend.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<CommandExecutionResult>>(emptyList())
    val terminalLogs: StateFlow<List<CommandExecutionResult>> = _terminalLogs.asStateFlow()

    private val _isTerminalBusy = MutableStateFlow(false)
    val isTerminalBusy: StateFlow<Boolean> = _isTerminalBusy.asStateFlow()

    private val _termuxEnvStatus = MutableStateFlow(termuxManager.inspectEnvironment())
    val termuxEnvStatus: StateFlow<TermuxEnvironmentStatus> = _termuxEnvStatus.asStateFlow()

    private var activeTerminalJob: Job? = null

    // File Explorer & Code Editor State
    private val _currentDirectoryPath = MutableStateFlow(fileManager.workspaceRoot.absolutePath)
    val currentDirectoryPath: StateFlow<String> = _currentDirectoryPath.asStateFlow()

    private val _directoryFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val directoryFiles: StateFlow<List<WorkspaceFileItem>> = _directoryFiles.asStateFlow()

    private val _editorState = MutableStateFlow(CodeEditorState())
    val editorState: StateFlow<CodeEditorState> = _editorState.asStateFlow()

    private val _projectDiagnostics = MutableStateFlow<List<ProjectDiagnosticIssue>>(emptyList())
    val projectDiagnostics: StateFlow<List<ProjectDiagnosticIssue>> = _projectDiagnostics.asStateFlow()

    private val _storageStats = MutableStateFlow(fileManager.getStorageStats())
    val storageStats: StateFlow<StorageStatsReport> = _storageStats.asStateFlow()

    // Built-in Browser State
    private val _browserTabs = MutableStateFlow(
        listOf(
            BrowserTabState(
                id = "tab_1",
                title = "NOVA Starter Preview",
                url = "file://${File(fileManager.workspaceRoot, "nova-web-starter/index.html").absolutePath}"
            ),
            BrowserTabState(
                id = "tab_2",
                title = "Android Developers",
                url = "https://developer.android.com"
            )
        )
    )
    val browserTabs: StateFlow<List<BrowserTabState>> = _browserTabs.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow("tab_1")
    val activeBrowserTabId: StateFlow<String> = _activeBrowserTabId.asStateFlow()

    // Provider Connection Test State
    private val _providerTestResults = MutableStateFlow<Map<String, ProviderTestResult>>(emptyMap())
    val providerTestResults: StateFlow<Map<String, ProviderTestResult>> = _providerTestResults.asStateFlow()

    private val _isTestingProvider = MutableStateFlow<String?>(null)
    val isTestingProvider: StateFlow<String?> = _isTestingProvider.asStateFlow()

    private val _uiToastMessage = MutableStateFlow<String?>(null)
    val uiToastMessage: StateFlow<String?> = _uiToastMessage.asStateFlow()

    init {
        refreshWorkspaceFiles()
        refreshTermuxStatus()
        openFileInEditor(File(fileManager.workspaceRoot, "nova-web-starter/index.html").absolutePath)

        viewModelScope.launch {
            combine(repository.conversations, _activeConversationId) { convs, activeId ->
                if (activeId == null && convs.isNotEmpty()) {
                    _activeConversationId.value = convs.first().id
                }
            }.collect {}
        }
    }

    fun clearToastMessage() {
        _uiToastMessage.value = null
    }

    fun showToast(message: String) {
        _uiToastMessage.value = message
    }

    fun navigateTo(destination: MainDestination) {
        _currentDestination.value = destination
        if (destination == MainDestination.TERMUX_WIZARD) {
            refreshTermuxStatus()
        }
    }

    fun selectWorkspaceSection(section: WorkspaceSection) {
        _activeWorkspaceSection.value = section
        when (section) {
            WorkspaceSection.FILES, WorkspaceSection.PROJECTS -> refreshWorkspaceFiles()
            WorkspaceSection.ENVIRONMENT, WorkspaceSection.OVERVIEW, WorkspaceSection.PACKAGES -> refreshTermuxStatus()
            else -> {}
        }
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
    }

    fun updateConversationSearch(query: String) {
        _conversationSearchQuery.value = query
    }

    fun startNewConversation() {
        viewModelScope.launch {
            val activeProv = settingsState.value.getActiveProvider()
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val conv = ConversationEntity(
                id = newId,
                title = "New Command Session",
                createdAt = now,
                updatedAt = now,
                providerId = activeProv.id,
                modelId = activeProv.modelId
            )
            repository.upsertConversation(conv)
            _activeConversationId.value = newId
            _currentDestination.value = MainDestination.CHAT
        }
    }

    fun selectConversation(id: String) {
        _activeConversationId.value = id
        _currentDestination.value = MainDestination.CHAT
    }

    fun renameConversation(id: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.renameConversation(id, newTitle.trim())
            showToast("Conversation renamed")
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_activeConversationId.value == id) {
                _activeConversationId.value = null
            }
            showToast("Conversation deleted")
        }
    }

    suspend fun exportConversationMarkdown(conversationId: String): String {
        val conv = conversations.value.find { it.id == conversationId }
        val msgs = repository.getMessagesSnapshot(conversationId)
        return buildString {
            appendLine("# ${conv?.title ?: "NOVA Conversation"}")
            appendLine("Exported from NOVA AI Command Center")
            appendLine()
            msgs.forEach { m ->
                appendLine("### ${m.role.uppercase()}")
                appendLine(m.content)
                appendLine()
            }
        }
    }

    fun attachSafDocument(uri: Uri) {
        viewModelScope.launch {
            val imported = fileManager.importSafUriToWorkspace(uri)
            if (imported.isSuccess) {
                val file = imported.getOrThrow()
                val category = fileManager.classifyFile(file)
                val snippet = if (category == com.example.files.WorkspaceFileCategory.CODE_OR_TEXT ||
                    category == com.example.files.WorkspaceFileCategory.HTML
                ) {
                    fileManager.readFileText(file.absolutePath).getOrDefault("").take(8000)
                } else {
                    ""
                }
                if (category == com.example.files.WorkspaceFileCategory.IMAGE) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            _pendingBitmap.value = BitmapFactory.decodeStream(stream)
                        }
                    }
                }
                val item = AttachmentItem(
                    name = file.name,
                    uriOrPath = file.absolutePath,
                    mimeType = category.name,
                    sizeBytes = file.length(),
                    previewSnippet = snippet
                )
                _pendingAttachments.update { it + item }
                refreshWorkspaceFiles()
                showToast("Attached ${file.name} to workspace")
            } else {
                showToast("Could not import attachment: ${imported.exceptionOrNull()?.localizedMessage}")
            }
        }
    }

    fun removePendingAttachment(item: AttachmentItem) {
        _pendingAttachments.update { list -> list.filterNot { it.uriOrPath == item.uriOrPath } }
        if (_pendingAttachments.value.none { it.mimeType == "IMAGE" }) {
            _pendingBitmap.value = null
        }
    }

    fun handleIncomingShareIntent(sharedText: String?, sharedUri: Uri?) {
        if (!sharedText.isNullOrBlank()) {
            _composerText.update { current ->
                if (current.isBlank()) sharedText else "$current\n$sharedText"
            }
            _currentDestination.value = MainDestination.CHAT
        }
        if (sharedUri != null) {
            attachSafDocument(sharedUri)
            _currentDestination.value = MainDestination.CHAT
        }
    }

    /**
     * Sends a prompt to NOVA, persists user message, executes the Agent tool-calling loop,
     * records task history, and updates the assistant response with interactive cards.
     */
    fun sendPrompt(overridePrompt: String? = null) {
        val prompt = (overridePrompt ?: _composerText.value).trim()
        val attachments = _pendingAttachments.value
        val bitmap = _pendingBitmap.value
        if (prompt.isEmpty() && attachments.isEmpty()) return

        if (overridePrompt == null) {
            _composerText.value = ""
            _pendingAttachments.value = emptyList()
            _pendingBitmap.value = null
        }

        activeAgentJob?.cancel()
        activeAgentJob = viewModelScope.launch {
            _isAgentRunning.value = true
            _liveAgentSteps.value = emptyList()

            val settings = settingsState.value
            val activeProv = settings.getActiveProvider()
            val now = System.currentTimeMillis()

            // Ensure an active conversation exists
            var convId = _activeConversationId.value
            if (convId == null) {
                convId = UUID.randomUUID().toString()
                val title = prompt.take(42).ifBlank { "Attachment Analysis" }
                repository.upsertConversation(
                    ConversationEntity(
                        id = convId,
                        title = title,
                        createdAt = now,
                        updatedAt = now,
                        providerId = activeProv.id,
                        modelId = activeProv.modelId
                    )
                )
                _activeConversationId.value = convId
            } else {
                val existingConv = conversations.value.find { it.id == convId }
                if (existingConv != null && existingConv.title == "New Command Session") {
                    repository.renameConversation(convId, prompt.take(42))
                }
            }

            // Save User Message
            val userMsg = MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = convId,
                role = "user",
                content = prompt,
                timestamp = now,
                attachmentsJson = AttachmentItem.listToJson(attachments)
            )
            repository.upsertMessage(userMsg)

            // Create Assistant placeholder message showing real-time agent steps
            val assistantMsgId = UUID.randomUUID().toString()
            val taskId = UUID.randomUUID().toString()
            val taskStart = System.currentTimeMillis()

            repository.upsertMessage(
                MessageEntity(
                    id = assistantMsgId,
                    conversationId = convId,
                    role = "assistant",
                    content = "Analyzing request and inspecting workspace...",
                    timestamp = now + 1,
                    isStreaming = true
                )
            )

            val activeTab = getActiveBrowserTab()

            try {
                val outcome = orchestrator.executeUserRequest(
                    userPrompt = prompt,
                    attachments = attachments,
                    attachedBitmap = bitmap,
                    activeWebPageUrl = activeTab?.url.orEmpty(),
                    activeWebPageTitle = activeTab?.title.orEmpty(),
                    activeWebPageContent = activeTab?.pageTextContent.orEmpty(),
                    settings = settings,
                    onTimelineUpdated = { steps ->
                        _liveAgentSteps.value = steps
                        repository.upsertMessage(
                            MessageEntity(
                                id = assistantMsgId,
                                conversationId = convId,
                                role = "assistant",
                                content = steps.lastOrNull()?.label ?: "Working...",
                                timestamp = now + 1,
                                toolTimelineJson = AgentStep.listToJson(steps),
                                isStreaming = true
                            )
                        )
                    }
                )

                // If the agent opened a URL in the built-in browser, update the active browser tab
                if (!outcome.browserUrlToOpen.isNullOrBlank()) {
                    openUrlInBrowser(outcome.browserUrlToOpen, switchScreen = false)
                }

                repository.upsertMessage(
                    MessageEntity(
                        id = assistantMsgId,
                        conversationId = convId,
                        role = "assistant",
                        content = outcome.assistantText,
                        timestamp = System.currentTimeMillis(),
                        toolTimelineJson = AgentStep.listToJson(outcome.steps),
                        interactiveCardJson = outcome.interactiveCard?.toJsonString().orEmpty(),
                        isStreaming = false,
                        isError = outcome.isError
                    )
                )

                repository.upsertTask(
                    TaskHistoryEntity(
                        id = taskId,
                        conversationId = convId,
                        title = prompt.take(60),
                        status = if (outcome.isError) "FAILED" else "COMPLETED",
                        stepsJson = AgentStep.listToJson(outcome.steps),
                        startedAt = taskStart,
                        completedAt = System.currentTimeMillis(),
                        summary = outcome.assistantText.take(180),
                        errorText = if (outcome.isError) outcome.assistantText.take(180) else null
                    )
                )

                refreshWorkspaceFiles()
            } catch (e: CancellationException) {
                val cancelledSteps = _liveAgentSteps.value.map {
                    if (it.status == StepStatus.RUNNING) it.copy(status = StepStatus.CANCELLED) else it
                }
                repository.upsertMessage(
                    MessageEntity(
                        id = assistantMsgId,
                        conversationId = convId,
                        role = "assistant",
                        content = "Task cancelled by user.",
                        timestamp = System.currentTimeMillis(),
                        toolTimelineJson = AgentStep.listToJson(cancelledSteps),
                        isStreaming = false,
                        isError = true
                    )
                )
                repository.upsertTask(
                    TaskHistoryEntity(
                        id = taskId,
                        conversationId = convId,
                        title = prompt.take(60),
                        status = "CANCELLED",
                        stepsJson = AgentStep.listToJson(cancelledSteps),
                        startedAt = taskStart,
                        completedAt = System.currentTimeMillis(),
                        summary = "Task stopped by user."
                    )
                )
                throw e
            } finally {
                _isAgentRunning.value = false
            }
        }
    }

    fun stopActiveAgentTask() {
        activeAgentJob?.cancel()
        activeTerminalJob?.cancel()
        termuxManager.cancelActiveCommand()
        _isAgentRunning.value = false
        _isTerminalBusy.value = false
        showToast("Stopped active execution")
    }

    /**
     * Interactive Card Action 1: Applies a reviewed unified diff to the target workspace file,
     * keeping a .bak backup first and verifying the saved bytes on disk.
     */
    fun approveAndApplyDiffCard(messageId: String, card: InteractiveCardPayload) {
        viewModelScope.launch {
            val keepBackup = settingsState.value.keepFileBackups
            val writeRes = fileManager.writeFileText(
                path = card.targetPathOrUrl,
                content = card.proposedContent,
                keepBackup = keepBackup
            )
            val msg = repository.getMessageById(messageId) ?: return@launch

            if (writeRes.isSuccess) {
                val savedFile = writeRes.getOrThrow()
                val diskCheck = fileManager.readFileText(savedFile.absolutePath).getOrDefault("")
                val verified = diskCheck == card.proposedContent
                val updatedCard = card.copy(
                    status = if (verified) "APPLIED_VERIFIED" else "FAILED",
                    executionOutput = if (verified) {
                        "Verified: Wrote ${savedFile.length()} bytes to ${savedFile.name} (Backup saved in /backups)."
                    } else {
                        "Verification mismatch after writing ${savedFile.name}."
                    }
                )
                repository.upsertMessage(
                    msg.copy(interactiveCardJson = updatedCard.toJsonString())
                )
                openFileInEditor(savedFile.absolutePath)
                refreshWorkspaceFiles()
                showToast("Applied & verified changes to ${savedFile.name}")
            } else {
                val err = writeRes.exceptionOrNull()?.localizedMessage ?: "Write failed"
                val updatedCard = card.copy(
                    status = "FAILED",
                    executionOutput = "Error writing file: $err"
                )
                repository.upsertMessage(
                    msg.copy(interactiveCardJson = updatedCard.toJsonString())
                )
                showToast("Failed to write file: $err")
            }
        }
    }

    /**
     * Interactive Card Action 2: Executes an approved shell command in Termux or Local Sandbox
     * and updates the card with real stdout, stderr, and exitCode.
     */
    fun approveAndExecuteCommandCard(
        messageId: String,
        card: InteractiveCardPayload,
        runInLocalSandbox: Boolean = false
    ) {
        viewModelScope.launch {
            val msg = repository.getMessageById(messageId) ?: return@launch
            val runningCard = card.copy(
                status = "RUNNING",
                executionOutput = "Executing command..."
            )
            repository.upsertMessage(msg.copy(interactiveCardJson = runningCard.toJsonString()))

            val settings = settingsState.value
            val result = if (runInLocalSandbox) {
                termuxManager.executeLocalSandboxCommand(
                    command = card.command,
                    workingDirectory = fileManager.workspaceRoot,
                    timeoutSeconds = settings.termuxTimeoutSec
                )
            } else {
                termuxManager.executeTermuxCommand(
                    command = card.command,
                    workdir = settings.termuxWorkdir,
                    background = settings.termuxBackgroundMode,
                    timeoutSeconds = settings.termuxTimeoutSec
                )
            }

            _terminalLogs.update { listOf(result) + it }

            val outText = buildString {
                appendLine("[Backend: ${result.backend.name} • Exit code: ${result.exitCode} • ${result.durationMs}ms]")
                if (result.stdout.isNotBlank()) appendLine(result.stdout.trim())
                if (result.stderr.isNotBlank()) appendLine("[stderr] ${result.stderr.trim()}")
                if (!result.errorMessage.isNullOrBlank()) appendLine("[diagnostic] ${result.errorMessage}")
            }.trim()

            val finalCard = card.copy(
                status = if (result.exitCode == 0) "EXECUTED" else "FAILED",
                executionOutput = outText,
                exitCode = result.exitCode
            )
            repository.upsertMessage(msg.copy(interactiveCardJson = finalCard.toJsonString()))
            refreshWorkspaceFiles()
        }
    }

    fun rejectInteractiveCard(messageId: String, card: InteractiveCardPayload) {
        viewModelScope.launch {
            val msg = repository.getMessageById(messageId) ?: return@launch
            val rejected = card.copy(
                status = "REJECTED",
                executionOutput = "Action declined by user. No files or packages were modified."
            )
            repository.upsertMessage(msg.copy(interactiveCardJson = rejected.toJsonString()))
        }
    }

    // Live Terminal Operations
    fun setTerminalBackend(backend: ExecutionBackend) {
        _terminalBackend.value = backend
    }

    fun refreshTermuxStatus() {
        val lastVerified = settingsState.value.termuxLastVerifiedInfo
        _termuxEnvStatus.value = termuxManager.inspectEnvironment(lastVerified)
    }

    fun executeTerminalCommand(command: String, forceBackend: ExecutionBackend? = null) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return

        activeTerminalJob?.cancel()
        activeTerminalJob = viewModelScope.launch {
            _isTerminalBusy.value = true
            try {
                val targetBackend = forceBackend ?: _terminalBackend.value
                val settings = settingsState.value
                val res = when (targetBackend) {
                    ExecutionBackend.TERMUX_RUN_COMMAND -> {
                        termuxManager.executeTermuxCommand(
                            command = trimmed,
                            workdir = settings.termuxWorkdir,
                            background = settings.termuxBackgroundMode,
                            timeoutSeconds = settings.termuxTimeoutSec
                        )
                    }
                    ExecutionBackend.LOCAL_ANDROID_SANDBOX -> {
                        termuxManager.executeLocalSandboxCommand(
                            command = trimmed,
                            workingDirectory = File(_currentDirectoryPath.value),
                            timeoutSeconds = settings.termuxTimeoutSec
                        )
                    }
                }
                _terminalLogs.update { listOf(res) + it }

                if (targetBackend == ExecutionBackend.TERMUX_RUN_COMMAND &&
                    res.exitCode == 0 &&
                    res.stdout.contains("NOVA_TERMUX_OK")
                ) {
                    val cleanInfo = res.stdout.replace("NOVA_TERMUX_OK", "").trim().lines().joinToString(" • ")
                    preferences.recordTermuxVerified(cleanInfo.ifBlank { "Termux OK" })
                    refreshTermuxStatus()
                }
                refreshWorkspaceFiles()
            } finally {
                _isTerminalBusy.value = false
            }
        }
    }

    fun runHarmlessTermuxConnectionTest() {
        executeTerminalCommand(
            command = TermuxManager.HARMLESS_TEST_COMMAND,
            forceBackend = ExecutionBackend.TERMUX_RUN_COMMAND
        )
    }

    fun clearTerminalLogs() {
        _terminalLogs.value = emptyList()
    }

    // File Explorer & Code Editor Operations
    fun refreshWorkspaceFiles(dirPath: String = _currentDirectoryPath.value) {
        viewModelScope.launch {
            val validDir = File(dirPath).let {
                if (it.exists() && it.isDirectory) it else fileManager.workspaceRoot
            }
            _currentDirectoryPath.value = validDir.absolutePath
            _directoryFiles.value = fileManager.listDirectory(validDir.absolutePath)
            _storageStats.value = fileManager.getStorageStats()
            _projectDiagnostics.value = fileManager.runProjectDiagnostics(validDir.absolutePath)
        }
    }

    fun navigateUpDirectory() {
        val current = File(_currentDirectoryPath.value)
        val root = fileManager.workspaceRoot
        if (current.canonicalPath != root.canonicalPath && current.parentFile != null) {
            refreshWorkspaceFiles(current.parentFile!!.absolutePath)
        }
    }

    fun openFileInEditor(path: String) {
        viewModelScope.launch {
            val file = fileManager.resolveWorkspaceFile(path)
            if (file.isDirectory) {
                refreshWorkspaceFiles(file.absolutePath)
                return@launch
            }
            val readRes = fileManager.readFileText(file.absolutePath)
            if (readRes.isSuccess) {
                val text = readRes.getOrThrow()
                _editorState.value = CodeEditorState(
                    filePath = file.absolutePath,
                    fileName = file.name,
                    originalContent = text,
                    currentContent = text,
                    isModified = false,
                    statusBanner = "Loaded ${file.name} (${file.length()} bytes)"
                )
            } else {
                showToast(readRes.exceptionOrNull()?.localizedMessage ?: "Cannot open file as text")
            }
        }
    }

    fun updateEditorContent(newContent: String) {
        _editorState.update { state ->
            if (newContent == state.currentContent) return@update state
            val updatedUndo = (state.undoStack + state.currentContent).takeLast(35)
            state.copy(
                currentContent = newContent,
                undoStack = updatedUndo,
                redoStack = emptyList(),
                isModified = newContent != state.originalContent,
                statusBanner = null
            )
        }
    }

    fun undoEditor() {
        _editorState.update { state ->
            if (state.undoStack.isEmpty()) return@update state
            val previous = state.undoStack.last()
            state.copy(
                currentContent = previous,
                undoStack = state.undoStack.dropLast(1),
                redoStack = state.redoStack + state.currentContent,
                isModified = previous != state.originalContent
            )
        }
    }

    fun redoEditor() {
        _editorState.update { state ->
            if (state.redoStack.isEmpty()) return@update state
            val next = state.redoStack.last()
            state.copy(
                currentContent = next,
                redoStack = state.redoStack.dropLast(1),
                undoStack = state.undoStack + state.currentContent,
                isModified = next != state.originalContent
            )
        }
    }

    fun toggleEditorFindReplace() {
        _editorState.update { it.copy(showFindReplace = !it.showFindReplace) }
    }

    fun toggleEditorDiffPreview() {
        _editorState.update { it.copy(showDiffPreview = !it.showDiffPreview) }
    }

    fun toggleEditorLineNumbers() {
        _editorState.update { it.copy(showLineNumbers = !it.showLineNumbers) }
    }

    fun updateEditorSearchReplace(search: String, replace: String) {
        _editorState.update { it.copy(searchQuery = search, replaceQuery = replace) }
    }

    fun performEditorReplaceAll() {
        val state = _editorState.value
        if (state.searchQuery.isEmpty()) return
        val count = Regex(Regex.escape(state.searchQuery)).findAll(state.currentContent).count()
        if (count == 0) {
            showToast("No matches found for '${state.searchQuery}'")
            return
        }
        val updated = state.currentContent.replace(state.searchQuery, state.replaceQuery)
        updateEditorContent(updated)
        showToast("Replaced $count occurrence(s)")
    }

    fun saveCurrentEditorFile() {
        val state = _editorState.value
        if (state.filePath.isBlank()) return
        viewModelScope.launch {
            val res = fileManager.writeFileText(
                path = state.filePath,
                content = state.currentContent,
                keepBackup = settingsState.value.keepFileBackups
            )
            if (res.isSuccess) {
                val file = res.getOrThrow()
                _editorState.update {
                    it.copy(
                        originalContent = state.currentContent,
                        isModified = false,
                        statusBanner = "Saved ${file.name} (${file.length()} bytes) with .bak backup"
                    )
                }
                refreshWorkspaceFiles()
                showToast("Saved ${file.name}")
            } else {
                showToast("Failed to save: ${res.exceptionOrNull()?.localizedMessage}")
            }
        }
    }

    fun saveEditorContentToSafUri(uri: Uri) {
        val content = _editorState.value.currentContent
        viewModelScope.launch {
            val res = fileManager.saveTextToSafUri(uri, content)
            if (res.isSuccess) {
                showToast("Saved copy to selected external destination")
            } else {
                showToast("Save As failed: ${res.exceptionOrNull()?.localizedMessage}")
            }
        }
    }

    fun createNewWorkspaceItem(name: String, isDirectory: Boolean, templateContent: String = "") {
        viewModelScope.launch {
            val res = fileManager.createNewFileOrFolder(
                parentDirPath = _currentDirectoryPath.value,
                name = name,
                isDirectory = isDirectory,
                initialContent = templateContent
            )
            if (res.isSuccess) {
                val created = res.getOrThrow()
                refreshWorkspaceFiles()
                if (!isDirectory) {
                    openFileInEditor(created.absolutePath)
                }
                showToast("Created ${created.name}")
            } else {
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Failed to create item")
            }
        }
    }

    fun deleteWorkspaceItem(path: String) {
        viewModelScope.launch {
            val res = fileManager.deleteFileOrFolder(path)
            if (res.isSuccess) {
                refreshWorkspaceFiles()
                showToast("Deleted item (backup preserved if file)")
            } else {
                showToast("Failed to delete item")
            }
        }
    }

    fun renameWorkspaceItem(path: String, newName: String) {
        viewModelScope.launch {
            val res = fileManager.renameFile(path, newName)
            if (res.isSuccess) {
                refreshWorkspaceFiles()
                showToast("Renamed to $newName")
            } else {
                showToast("Rename failed")
            }
        }
    }

    // Built-in Browser Operations
    fun getActiveBrowserTab(): BrowserTabState? {
        val activeId = _activeBrowserTabId.value
        return _browserTabs.value.find { it.id == activeId } ?: _browserTabs.value.firstOrNull()
    }

    fun selectBrowserTab(tabId: String) {
        _activeBrowserTabId.value = tabId
    }

    fun createNewBrowserTab(initialUrl: String? = null) {
        val url = initialUrl ?: settingsState.value.browserHomeUrl
        val newTab = BrowserTabState(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            title = "New Tab",
            url = url
        )
        _browserTabs.update { it + newTab }
        _activeBrowserTabId.value = newTab.id
    }

    fun closeBrowserTab(tabId: String) {
        _browserTabs.update { list ->
            val remaining = list.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fallback = BrowserTabState(
                    id = "tab_${UUID.randomUUID().toString().take(6)}",
                    title = "Home",
                    url = settingsState.value.browserHomeUrl
                )
                _activeBrowserTabId.value = fallback.id
                listOf(fallback)
            } else {
                if (_activeBrowserTabId.value == tabId) {
                    _activeBrowserTabId.value = remaining.last().id
                }
                remaining
            }
        }
    }

    fun openUrlInBrowser(rawUrlOrQuery: String, switchScreen: Boolean = true) {
        val trimmed = rawUrlOrQuery.trim()
        if (trimmed.isEmpty()) return
        val formattedUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("file://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }

        val activeId = _activeBrowserTabId.value
        _browserTabs.update { tabs ->
            tabs.map { tab ->
                if (tab.id == activeId) {
                    tab.copy(url = formattedUrl, isLoading = true, lastError = null)
                } else {
                    tab
                }
            }
        }
        if (switchScreen) {
            _currentDestination.value = MainDestination.BROWSER
        }
    }

    fun previewWorkspaceHtmlInBrowser(filePath: String) {
        val file = fileManager.resolveWorkspaceFile(filePath)
        if (!file.exists()) {
            showToast("HTML file does not exist")
            return
        }
        openUrlInBrowser("file://${file.absolutePath}", switchScreen = true)
    }

    fun updateActiveBrowserTabMetadata(
        tabId: String,
        title: String? = null,
        url: String? = null,
        isLoading: Boolean? = null,
        progress: Int? = null,
        pageTextContent: String? = null,
        lastError: String? = null,
        canGoBack: Boolean? = null,
        canGoForward: Boolean? = null
    ) {
        _browserTabs.update { tabs ->
            tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        title = title ?: tab.title,
                        url = url ?: tab.url,
                        isLoading = isLoading ?: tab.isLoading,
                        progress = progress ?: tab.progress,
                        pageTextContent = pageTextContent ?: tab.pageTextContent,
                        lastError = lastError,
                        canGoBack = canGoBack ?: tab.canGoBack,
                        canGoForward = canGoForward ?: tab.canGoForward
                    )
                } else {
                    tab
                }
            }
        }
    }

    fun sendActivePageToAi(customInstruction: String = "Summarize the currently open webpage and highlight key technical details.") {
        val tab = getActiveBrowserTab()
        _currentDestination.value = MainDestination.CHAT
        sendPrompt(
            overridePrompt = "$customInstruction (Page Title: '${tab?.title}', URL: ${tab?.url})"
        )
    }

    // AI Provider & Model Management
    fun selectActiveProvider(providerId: String) {
        viewModelScope.launch {
            preferences.updateActiveProvider(providerId)
            showToast("Switched active AI model")
        }
    }

    fun selectFallbackProvider(providerId: String) {
        viewModelScope.launch {
            preferences.updateFallbackProvider(providerId)
            showToast("Updated fallback provider")
        }
    }

    fun saveCustomProviderWithKey(profile: AiProviderProfile, apiKey: String) {
        viewModelScope.launch {
            if (apiKey.isNotBlank()) {
                secretStore.saveApiKey(profile.id, apiKey)
            }
            preferences.saveCustomProvider(profile)
            preferences.updateActiveProvider(profile.id)
            showToast("Saved provider '${profile.displayName}' (API key encrypted in Android Keystore)")
        }
    }

    fun deleteCustomProvider(providerId: String) {
        viewModelScope.launch {
            secretStore.deleteApiKey(providerId)
            preferences.deleteCustomProvider(providerId)
            showToast("Removed custom provider")
        }
    }

    fun testProvider(profile: AiProviderProfile) {
        viewModelScope.launch {
            _isTestingProvider.value = profile.id
            try {
                val res = aiClient.testProviderConnection(profile)
                _providerTestResults.update { it + (profile.id to res) }
            } finally {
                _isTestingProvider.value = null
            }
        }
    }

    // Settings & Data Management
    fun setThemeMode(mode: NovaThemeMode) {
        viewModelScope.launch { preferences.updateThemeMode(mode) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { preferences.updateReducedMotion(enabled) }
    }

    fun eraseAllHistoryAndReset() {
        viewModelScope.launch {
            repository.eraseAllLocalData()
            _activeConversationId.value = null
            _terminalLogs.value = emptyList()
            _liveAgentSteps.value = emptyList()
            showToast("Erased local chat history and task logs")
        }
    }
}
