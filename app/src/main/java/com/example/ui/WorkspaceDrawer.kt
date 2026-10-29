package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StepStatus
import com.example.termux.ExecutionBackend
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NovaCyan
import com.example.ui.theme.NovaDanger
import com.example.ui.theme.NovaSuccess
import com.example.ui.theme.NovaWarning

private data class WorkspaceTabMeta(
    val section: WorkspaceSection,
    val label: String,
    val icon: ImageVector
)

private val workspaceTabs = listOf(
    WorkspaceTabMeta(WorkspaceSection.OVERVIEW, "Overview", Icons.Default.Dashboard),
    WorkspaceTabMeta(WorkspaceSection.TERMINAL, "Terminal", Icons.Default.Terminal),
    WorkspaceTabMeta(WorkspaceSection.FILES, "Files", Icons.Default.Folder),
    WorkspaceTabMeta(WorkspaceSection.PACKAGES, "Packages", Icons.Default.Extension),
    WorkspaceTabMeta(WorkspaceSection.TASKS, "Tasks", Icons.Default.Timeline),
    WorkspaceTabMeta(WorkspaceSection.BROWSER, "Browser", Icons.Default.Language),
    WorkspaceTabMeta(WorkspaceSection.PROJECTS, "Projects", Icons.Default.Code),
    WorkspaceTabMeta(WorkspaceSection.ENVIRONMENT, "Environment", Icons.Default.Build)
)

@Composable
fun WorkspaceDrawerContent(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val activeSection by viewModel.activeWorkspaceSection.collectAsState()
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()
    val isAgentRunning by viewModel.isAgentRunning.collectAsState()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.92f)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("workspace_drawer_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Drawer Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "NOVA Workspace",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (termuxStatus.isReadyForExecution) NovaSuccess else NovaWarning
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (termuxStatus.isReadyForExecution) {
                                    "Termux Connected"
                                } else {
                                    "Local Sandbox • Termux Unconfigured"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(onClick = onCloseDrawer) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Workspace Drawer",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Section Selector Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                workspaceTabs.forEach { tab ->
                    val selected = activeSection == tab.section
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectWorkspaceSection(tab.section) },
                        label = { Text(tab.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        modifier = Modifier.testTag("drawer_tab_${tab.section.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                modifier = Modifier.padding(top = 4.dp)
            )

            // Active Section Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeSection) {
                    WorkspaceSection.OVERVIEW -> OverviewDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.TERMINAL -> LiveTerminalDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.FILES -> FilesDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.PACKAGES -> PackagesDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.TASKS -> RunningTasksDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.BROWSER -> BrowserDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.PROJECTS -> ProjectsDrawerSection(viewModel, onCloseDrawer)
                    WorkspaceSection.ENVIRONMENT -> EnvironmentDrawerSection(viewModel, onCloseDrawer)
                }
            }

            // Bottom Quick Navigation Strip
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        viewModel.navigateTo(MainDestination.FILE_EDITOR)
                        onCloseDrawer()
                    }
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Editor")
                }
                TextButton(
                    onClick = {
                        viewModel.navigateTo(MainDestination.BROWSER)
                        onCloseDrawer()
                    }
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Browser")
                }
                TextButton(
                    onClick = {
                        viewModel.navigateTo(MainDestination.MODEL_MANAGER)
                        onCloseDrawer()
                    }
                ) {
                    Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Models")
                }
                TextButton(
                    onClick = {
                        viewModel.navigateTo(MainDestination.SETTINGS)
                        onCloseDrawer()
                    }
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Settings")
                }
            }
        }
    }
}

@Composable
private fun OverviewDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()
    val settings by viewModel.settingsState.collectAsState()
    val currentDir by viewModel.currentDirectoryPath.collectAsState()
    val storage by viewModel.storageStats.collectAsState()
    val isAgentRunning by viewModel.isAgentRunning.collectAsState()
    val liveSteps by viewModel.liveAgentSteps.collectAsState()
    val activeProvider = settings.getActiveProvider()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatusCard(
                title = "Termux & Linux Execution",
                badgeText = if (termuxStatus.isReadyForExecution) "READY" else "SETUP NEEDED",
                badgeColor = if (termuxStatus.isReadyForExecution) NovaSuccess else NovaWarning,
                body = termuxStatus.diagnosticMessage,
                actionLabel = "Termux Setup Wizard",
                onAction = {
                    viewModel.navigateTo(MainDestination.TERMUX_WIZARD)
                    onCloseDrawer()
                }
            )
        }

        item {
            StatusCard(
                title = "Active AI Model",
                badgeText = activeProvider.modelId,
                badgeColor = NovaCyan,
                body = "${activeProvider.displayName}\nContext window: ${activeProvider.contextLimitTokens / 1000}K tokens • Tool execution enabled",
                actionLabel = "Manage Providers & Models",
                onAction = {
                    viewModel.navigateTo(MainDestination.MODEL_MANAGER)
                    onCloseDrawer()
                }
            )
        }

        item {
            StatusCard(
                title = "Active Agent Task",
                badgeText = if (isAgentRunning) "RUNNING" else "IDLE",
                badgeColor = if (isAgentRunning) NovaCyan else NovaSuccess,
                body = if (isAgentRunning) {
                    liveSteps.lastOrNull()?.label ?: "Executing step..."
                } else {
                    "No background AI task is currently running."
                },
                actionLabel = "Open Activity Monitor",
                onAction = {
                    viewModel.navigateTo(MainDestination.ACTIVITY_MONITOR)
                    onCloseDrawer()
                }
            )
        }

        item {
            val availGb = String.format("%.2f GB", storage.availableBytes / (1024.0 * 1024.0 * 1024.0))
            StatusCard(
                title = "Workspace & Storage",
                badgeText = "${storage.workspaceFileCount} FILES",
                badgeColor = MaterialTheme.colorScheme.primary,
                body = "Directory: $currentDir\nFree device space: $availGb • Backups: ${storage.backupFileCount}",
                actionLabel = "Open File Manager & Editor",
                onAction = {
                    viewModel.navigateTo(MainDestination.FILE_EDITOR)
                    onCloseDrawer()
                }
            )
        }
    }
}

@Composable
private fun LiveTerminalDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val backend by viewModel.terminalBackend.collectAsState()
    val logs by viewModel.terminalLogs.collectAsState()
    val isBusy by viewModel.isTerminalBusy.collectAsState()
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()
    var commandInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        // Execution Backend Selector
        Text(
            text = "EXECUTION BACKEND (NO FAKE PTY)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = backend == ExecutionBackend.TERMUX_RUN_COMMAND,
                onClick = { viewModel.setTerminalBackend(ExecutionBackend.TERMUX_RUN_COMMAND) },
                label = { Text("Termux RUN_COMMAND") }
            )
            FilterChip(
                selected = backend == ExecutionBackend.LOCAL_ANDROID_SANDBOX,
                onClick = { viewModel.setTerminalBackend(ExecutionBackend.LOCAL_ANDROID_SANDBOX) },
                label = { Text("App Sandbox (Toybox)") }
            )
        }

        if (backend == ExecutionBackend.TERMUX_RUN_COMMAND && !termuxStatus.isReadyForExecution) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = NovaWarning.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = termuxStatus.diagnosticMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            viewModel.navigateTo(MainDestination.TERMUX_WIZARD)
                            onCloseDrawer()
                        }
                    ) {
                        Text("Setup")
                    }
                }
            }
        }

        // Quick Harmless Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "uname -a",
                "ls -la",
                "df -h",
                "id",
                "pkg list-installed"
            ).forEach { preset ->
                OutlinedButton(
                    onClick = {
                        commandInput = preset
                        viewModel.executeTerminalCommand(preset)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(preset, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                }
            }
        }

        // Command Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = {
                    Text(
                        if (backend == ExecutionBackend.TERMUX_RUN_COMMAND) {
                            "Enter Termux command..."
                        } else {
                            "Enter local POSIX command..."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (isBusy) {
                IconButton(
                    onClick = { viewModel.stopActiveAgentTask() },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NovaDanger)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop command", tint = MaterialTheme.colorScheme.onError)
                }
            } else {
                IconButton(
                    onClick = { viewModel.executeTerminalCommand(commandInput) },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("terminal_run_button")
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Run command",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Real Terminal Output Log List
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EXECUTION LOGS (${logs.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (logs.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearTerminalLogs() }) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No commands executed in this session yet.\nTap a preset above or enter a command to capture real stdout, stderr, and exit codes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(logs, key = { it.executionId }) { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$ ${entry.command}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = NovaCyan,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            val ok = entry.exitCode == 0
                            Text(
                                text = "exit ${entry.exitCode} • ${entry.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) NovaSuccess else NovaDanger
                            )
                        }
                        Text(
                            text = "Backend: ${entry.backend.name} • State: ${entry.state.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        if (entry.stdout.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = entry.stdout.trimEnd(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (entry.stderr.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "[stderr] ${entry.stderr.trimEnd()}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = NovaDanger
                            )
                        }
                        if (!entry.errorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = entry.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaWarning
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val files by viewModel.directoryFiles.collectAsState()
    val currentDir by viewModel.currentDirectoryPath.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Workspace Files",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = currentDir,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = {
                    viewModel.navigateTo(MainDestination.FILE_EDITOR)
                    onCloseDrawer()
                }
            ) {
                Text("Full Editor")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { viewModel.navigateUpDirectory() }) {
                Text("↑ Up Folder")
            }
            OutlinedButton(onClick = { viewModel.refreshWorkspaceFiles() }) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(files, key = { it.path }) { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (item.isDirectory) {
                                viewModel.refreshWorkspaceFiles(item.path)
                            } else {
                                viewModel.openFileInEditor(item.path)
                                viewModel.navigateTo(MainDestination.FILE_EDITOR)
                                onCloseDrawer()
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.Code,
                                contentDescription = item.name,
                                tint = if (item.isDirectory) NovaWarning else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (item.isDirectory) {
                                        "${item.sizeBytes} items"
                                    } else {
                                        "${item.sizeBytes} bytes • ${item.category.name}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (item.extension == "html") {
                            TextButton(
                                onClick = {
                                    viewModel.previewWorkspaceHtmlInBrowser(item.path)
                                    onCloseDrawer()
                                }
                            ) {
                                Text("Preview")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackagesDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()
    val logs by viewModel.terminalLogs.collectAsState()
    var packageNameInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Termux Package Manager",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Inspect installed packages, check updates, or install tools (FFmpeg, Git, Python, Node.js) through your connected Termux environment.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!termuxStatus.isReadyForExecution) {
            item {
                StatusCard(
                    title = "Termux Required for Package Management",
                    badgeText = "NOT CONNECTED",
                    badgeColor = NovaWarning,
                    body = termuxStatus.diagnosticMessage,
                    actionLabel = "Open Termux Setup Wizard",
                    onAction = {
                        viewModel.navigateTo(MainDestination.TERMUX_WIZARD)
                        onCloseDrawer()
                    }
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.executeTerminalCommand(
                            "pkg list-installed",
                            ExecutionBackend.TERMUX_RUN_COMMAND
                        )
                    }
                ) {
                    Text("List Installed")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeTerminalCommand(
                            "apt list --upgradable",
                            ExecutionBackend.TERMUX_RUN_COMMAND
                        )
                    }
                ) {
                    Text("Check Outdated")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.sendPrompt("Install FFmpeg and Git in Termux after showing me a confirmation card.")
                        onCloseDrawer()
                    }
                ) {
                    Text("Install FFmpeg / Git via AI")
                }
            }
        }

        item {
            OutlinedTextField(
                value = packageNameInput,
                onValueChange = { packageNameInput = it },
                placeholder = { Text("Package name (e.g. ffmpeg, git, python, jq)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (packageNameInput.isNotBlank()) {
                            viewModel.executeTerminalCommand(
                                "pkg search ${packageNameInput.trim()}",
                                ExecutionBackend.TERMUX_RUN_COMMAND
                            )
                        }
                    }
                ) {
                    Text("Search")
                }
                Button(
                    onClick = {
                        if (packageNameInput.isNotBlank()) {
                            viewModel.sendPrompt("Install package '${packageNameInput.trim()}' in Termux with confirmation.")
                            onCloseDrawer()
                        }
                    }
                ) {
                    Text("Install (With Approval)")
                }
                OutlinedButton(
                    onClick = {
                        if (packageNameInput.isNotBlank()) {
                            viewModel.sendPrompt("Remove package '${packageNameInput.trim()}' in Termux with confirmation.")
                            onCloseDrawer()
                        }
                    }
                ) {
                    Text("Remove")
                }
            }
        }

        val latestPkgLog = logs.firstOrNull()
        if (latestPkgLog != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Latest Command: ${latestPkgLog.command} (exit ${latestPkgLog.exitCode})",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaCyan
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = latestPkgLog.stdout.ifBlank {
                                latestPkgLog.errorMessage ?: latestPkgLog.stderr
                            }.take(1200),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RunningTasksDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val isRunning by viewModel.isAgentRunning.collectAsState()
    val liveSteps by viewModel.liveAgentSteps.collectAsState()
    val tasks by viewModel.taskHistory.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI Activity Monitor",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isRunning) {
                Button(
                    onClick = { viewModel.stopActiveAgentTask() }
                ) {
                    Text("Stop Active Task")
                }
            } else {
                TextButton(
                    onClick = {
                        viewModel.navigateTo(MainDestination.ACTIVITY_MONITOR)
                        onCloseDrawer()
                    }
                ) {
                    Text("Full View")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isRunning && liveSteps.isNotEmpty()) {
            Text(
                text = "LIVE EXECUTION STEPS",
                style = MaterialTheme.typography.labelSmall,
                color = NovaCyan
            )
            Spacer(modifier = Modifier.height(6.dp))
            liveSteps.forEach { step ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${step.label} (${step.status.name})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tasks, key = { it.id }) { task ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = task.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (task.status == "COMPLETED") NovaSuccess else NovaWarning
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = task.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val tabs by viewModel.browserTabs.collectAsState()
    val activeTabId by viewModel.activeBrowserTabId.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Built-in Browser Tabs (${tabs.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = {
                    viewModel.navigateTo(MainDestination.BROWSER)
                    onCloseDrawer()
                }
            ) {
                Text("Open Browser")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs, key = { it.id }) { tab ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (tab.id == activeTabId) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.selectBrowserTab(tab.id)
                            viewModel.navigateTo(MainDestination.BROWSER)
                            onCloseDrawer()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { "Untitled Tab" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = tab.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { viewModel.closeBrowserTab(tab.id) }) {
                            Icon(Icons.Default.Close, contentDescription = "Close tab", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val diagnostics by viewModel.projectDiagnostics.collectAsState()
    var newProjectName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Workspace Projects & Diagnostics",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Inspect project folders, run static validation tests, edit source code, or launch live HTML previews.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "nova-web-starter",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "HTML5 + CSS3 + JavaScript Interactive Project",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.openFileInEditor("nova-web-starter/index.html")
                                viewModel.navigateTo(MainDestination.FILE_EDITOR)
                                onCloseDrawer()
                            }
                        ) {
                            Text("Edit Source")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.previewWorkspaceHtmlInBrowser("nova-web-starter/index.html")
                                onCloseDrawer()
                            }
                        ) {
                            Text("Preview in Browser")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.sendPrompt("Inspect my nova-web-starter project, identify build errors, fix the source files, and run validation tests.")
                                onCloseDrawer()
                            }
                        ) {
                            Text("AI Auto-Fix")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "STATIC VALIDATION LOGS (${diagnostics.size} ISSUES)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (diagnostics.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = NovaSuccess.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NovaSuccess)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "All project files passed static validation checks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    diagnostics.forEach { issue ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = NovaDanger.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "[${issue.severity}] ${issue.file} (Line ${issue.line})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaDanger
                                )
                                Text(
                                    text = issue.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = newProjectName,
                onValueChange = { newProjectName = it },
                placeholder = { Text("New project folder name...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    if (newProjectName.isNotBlank()) {
                        viewModel.createNewWorkspaceItem(newProjectName.trim(), isDirectory = true)
                        newProjectName = ""
                    }
                }
            ) {
                Text("+ Create Project Folder")
            }
        }
    }
}

@Composable
private fun EnvironmentDrawerSection(
    viewModel: NovaViewModel,
    onCloseDrawer: () -> Unit
) {
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()
    val storage by viewModel.storageStats.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatusCard(
                title = "Termux Backend (com.termux)",
                badgeText = if (termuxStatus.isTermuxInstalled) "INSTALLED" else "NOT INSTALLED",
                badgeColor = if (termuxStatus.isTermuxInstalled) NovaSuccess else NovaWarning,
                body = buildString {
                    appendLine("Termux App: ${if (termuxStatus.isTermuxInstalled) "Installed (${termuxStatus.termuxVersionName})" else "Not found"}")
                    appendLine("Termux:API App: ${if (termuxStatus.isTermuxApiInstalled) "Installed" else "Optional (Not installed)"}")
                    appendLine("RUN_COMMAND Permission: ${if (termuxStatus.isRunCommandPermissionGranted) "Granted" else "Not granted"}")
                    append("Status: ${termuxStatus.diagnosticMessage}")
                },
                actionLabel = "Launch Termux Setup Wizard",
                onAction = {
                    viewModel.navigateTo(MainDestination.TERMUX_WIZARD)
                    onCloseDrawer()
                }
            )
        }

        item {
            StatusCard(
                title = "Isolated App Sandbox (Android POSIX)",
                badgeText = "ACTIVE",
                badgeColor = NovaCyan,
                body = "Provides local workspace storage (${storage.workspaceFileCount} files) and basic Android Toybox utilities (sh, ls, cat, df, uname). Note: Full Linux packages (FFmpeg, Git, Python, apt/pkg) require the Termux backend above; NOVA never fakes an Alpine/Linux install when Termux is absent.",
                actionLabel = "Test Local Sandbox (uname -a)",
                onAction = {
                    viewModel.selectWorkspaceSection(WorkspaceSection.TERMINAL)
                    viewModel.setTerminalBackend(ExecutionBackend.LOCAL_ANDROID_SANDBOX)
                    viewModel.executeTerminalCommand("uname -a && df -h", ExecutionBackend.LOCAL_ANDROID_SANDBOX)
                }
            )
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    badgeText: String,
    badgeColor: androidx.compose.ui.graphics.Color,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
    }
}
