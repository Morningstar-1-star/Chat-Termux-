package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentStep
import com.example.data.AiProviderProfile
import com.example.data.ProviderBackendType
import com.example.termux.TermuxManager
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NovaCyan
import com.example.ui.theme.NovaDanger
import com.example.ui.theme.NovaSuccess
import com.example.ui.theme.NovaThemeMode
import com.example.ui.theme.NovaWarning
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun TermuxSetupWizardScreen(
    viewModel: NovaViewModel
) {
    val context = LocalContext.current
    val status by viewModel.termuxEnvStatus.collectAsState()
    val logs by viewModel.terminalLogs.collectAsState()
    val isBusy by viewModel.isTerminalBusy.collectAsState()

    BackHandler {
        viewModel.navigateTo(MainDestination.CHAT)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshTermuxStatus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopHeader(
            title = "Termux & Linux Setup Wizard",
            subtitle = "Zero-PC Android 15 compatible configuration",
            onBack = { viewModel.navigateTo(MainDestination.CHAT) },
            trailing = {
                IconButton(onClick = { viewModel.refreshTermuxStatus() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh status")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Connection Status Banner
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (status.isReadyForExecution) NovaSuccess else NovaWarning,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (status.isReadyForExecution) NovaSuccess else NovaWarning)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (status.isReadyForExecution) {
                                    "Termux Detected & Permission Ready"
                                } else {
                                    "Termux Setup Incomplete"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = status.diagnosticMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Step 1: Install Termux from Trusted Source
            item {
                WizardStepCard(
                    stepNumber = "STEP 1",
                    title = "Install Termux from a Trusted Source",
                    passed = status.isTermuxInstalled,
                    description = "Install the official Termux app (F-Droid or GitHub Releases) on your phone and open it once so its Linux bootstrap finishes extracting."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.openUrlInBrowser(
                                    "https://github.com/termux/termux-app/releases",
                                    switchScreen = true
                                )
                            }
                        ) {
                            Text("Open GitHub Releases")
                        }
                        if (status.isTermuxInstalled) {
                            Button(onClick = { viewModel.termuxManager.openTermuxApp() }) {
                                Text("Launch Termux")
                            }
                        }
                    }
                }
            }

            // Step 2: Enable allow-external-apps in ~/.termux/termux.properties
            item {
                WizardStepCard(
                    stepNumber = "STEP 2",
                    title = "Enable External Command Execution in Termux",
                    passed = status.lastVerifiedOutput.isNotBlank(),
                    description = "Termux blocks external apps from running commands by default. Copy the harmless one-line command below, paste it inside Termux once, and press Enter:"
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = TermuxManager.TERMUX_PROPERTIES_SNIPPET,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = NovaCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "Termux Config",
                                        TermuxManager.TERMUX_PROPERTIES_SNIPPET
                                    )
                                )
                                viewModel.showToast("Copied setup command! Paste it in Termux.")
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Command")
                        }
                        if (status.isTermuxInstalled) {
                            OutlinedButton(onClick = { viewModel.termuxManager.openTermuxApp() }) {
                                Text("Open Termux to Paste")
                            }
                        }
                    }
                }
            }

            // Step 3: Grant RUN_COMMAND Permission to NOVA
            item {
                WizardStepCard(
                    stepNumber = "STEP 3",
                    title = "Grant RUN_COMMAND Permission to NOVA",
                    passed = status.isRunCommandPermissionGranted,
                    description = "Grant 'com.termux.permission.RUN_COMMAND' so Android 15 allows NOVA to send commands to Termux's RunCommandService."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(TermuxManager.PERMISSION_RUN_COMMAND)
                            }
                        ) {
                            Text(if (status.isRunCommandPermissionGranted) "Permission Granted ✓" else "Request Permission")
                        }
                        OutlinedButton(
                            onClick = { viewModel.termuxManager.openAppDetailsSettings() }
                        ) {
                            Text("Open App Settings")
                        }
                    }
                }
            }

            // Step 4: Verify with a Harmless Test Command
            item {
                WizardStepCard(
                    stepNumber = "STEP 4",
                    title = "Verify Connection with Harmless Test Command",
                    passed = status.lastVerifiedOutput.isNotBlank(),
                    description = "Runs `${TermuxManager.HARMLESS_TEST_COMMAND}` via Termux RUN_COMMAND Intent and awaits the real stdout, stderr, and exit code."
                ) {
                    Button(
                        onClick = { viewModel.runHarmlessTermuxConnectionTest() },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("test_termux_connection_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Waiting for Termux...")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Harmless Connection Test")
                        }
                    }

                    val latest = logs.firstOrNull()
                    if (latest != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Test Result: ${latest.state.name} (exit ${latest.exitCode} • ${latest.durationMs}ms)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (latest.exitCode == 0) NovaSuccess else NovaDanger
                                )
                                if (latest.stdout.isNotBlank()) {
                                    Text(
                                        text = latest.stdout.trim(),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (!latest.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = latest.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NovaWarning,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardStepCard(
    stepNumber: String,
    title: String,
    passed: Boolean,
    description: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (passed) "COMPLETED" else "REQUIRED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (passed) NovaSuccess else NovaWarning
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun ModelManagerScreen(
    viewModel: NovaViewModel
) {
    val settings by viewModel.settingsState.collectAsState()
    val testResults by viewModel.providerTestResults.collectAsState()
    val testingId by viewModel.isTestingProvider.collectAsState()
    val allProviders = remember(settings) { settings.getAllProviders() }

    var showCustomDialog by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("Custom OpenAI-Compatible") }
    var customBaseUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var customModelId by remember { mutableStateOf("gpt-4o-mini") }
    var customApiKey by remember { mutableStateOf("") }

    BackHandler {
        viewModel.navigateTo(MainDestination.CHAT)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopHeader(
            title = "AI Providers & Models",
            subtitle = "Firebase AI Logic (App Check) & Keystore-Encrypted Endpoints",
            onBack = { viewModel.navigateTo(MainDestination.CHAT) },
            trailing = {
                IconButton(onClick = { showCustomDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Custom Provider")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Gemini models use Firebase AI Logic with App Check attestation (no client-side API key needed). Custom OpenAI-compatible API keys are encrypted in Android Keystore (AES-256-GCM).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(allProviders, key = { it.id }) { profile ->
                val isActive = settings.activeProviderId == profile.id
                val isFallback = settings.fallbackProviderId == profile.id
                val testRes = testResults[profile.id]
                val isTesting = testingId == profile.id
                val hasKey = viewModel.secretStore.hasApiKey(profile.id)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Model ID: ${profile.modelId} • ${if (profile.isOnDevice) "On-Device" else "Cloud"} • ${profile.contextLimitTokens / 1000}K ctx",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = NovaSuccess.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaSuccess,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            } else if (isFallback) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = NovaCyan.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "FALLBACK",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (profile.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = profile.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (profile.backendType == ProviderBackendType.OPENAI_COMPATIBLE) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Endpoint: ${profile.baseUrl} • Keystore Secret: ${if (hasKey) "Configured ✓" else "Not set"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasKey) NovaSuccess else NovaWarning
                            )
                        }

                        if (testRes != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = (if (testRes.success) NovaSuccess else NovaDanger).copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = testRes.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (testRes.success) NovaSuccess else NovaDanger,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isActive) {
                                Button(onClick = { viewModel.selectActiveProvider(profile.id) }) {
                                    Text("Use as Primary")
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.testProvider(profile) },
                                enabled = !isTesting
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Testing...")
                                } else {
                                    Text("Test Connection")
                                }
                            }
                            if (!isFallback) {
                                OutlinedButton(onClick = { viewModel.selectFallbackProvider(profile.id) }) {
                                    Text("Set Fallback")
                                }
                            }
                            if (profile.backendType == ProviderBackendType.OPENAI_COMPATIBLE) {
                                OutlinedButton(
                                    onClick = {
                                        customName = profile.displayName
                                        customBaseUrl = profile.baseUrl
                                        customModelId = profile.modelId
                                        showCustomDialog = true
                                    }
                                ) {
                                    Text("Configure Key/URL")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("Configure OpenAI-Compatible Provider") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Display Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customBaseUrl,
                        onValueChange = { customBaseUrl = it },
                        label = { Text("Base URL (e.g. https://api.openai.com/v1)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customModelId,
                        onValueChange = { customModelId = it },
                        label = { Text("Manual Model ID") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customApiKey,
                        onValueChange = { customApiKey = it },
                        label = { Text("API Key (Saved to Android Keystore)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val profile = AiProviderProfile(
                            id = "custom_openai_compatible",
                            displayName = customName.trim().ifBlank { "Custom OpenAI Provider" },
                            backendType = ProviderBackendType.OPENAI_COMPATIBLE,
                            baseUrl = customBaseUrl.trim().ifBlank { "https://api.openai.com/v1" },
                            modelId = customModelId.trim().ifBlank { "gpt-4o-mini" },
                            contextLimitTokens = 128_000,
                            supportsTools = true,
                            supportsVision = false,
                            isOnDevice = customBaseUrl.contains("127.0.0.1") || customBaseUrl.contains("localhost"),
                            isBuiltIn = false,
                            notes = "Custom user-configured OpenAI-compatible provider."
                        )
                        viewModel.saveCustomProviderWithKey(profile, customApiKey)
                        customApiKey = ""
                        showCustomDialog = false
                    }
                ) {
                    Text("Save Securely")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ActivityMonitorScreen(
    viewModel: NovaViewModel
) {
    val isRunning by viewModel.isAgentRunning.collectAsState()
    val liveSteps by viewModel.liveAgentSteps.collectAsState()
    val tasks by viewModel.taskHistory.collectAsState()
    val scope = rememberCoroutineScope()

    BackHandler {
        viewModel.navigateTo(MainDestination.CHAT)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopHeader(
            title = "AI Activity Monitor",
            subtitle = "Real-time agent execution timeline & audit history",
            onBack = { viewModel.navigateTo(MainDestination.CHAT) },
            trailing = {
                if (isRunning) {
                    Button(
                        onClick = { viewModel.stopActiveAgentTask() },
                        colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
                    ) {
                        Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause / Stop")
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isRunning || liveSteps.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isRunning) "ACTIVE AGENT PIPELINE" else "MOST RECENT PIPELINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            CollapsibleToolTimeline(steps = liveSteps, isStreaming = isRunning)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TASK & ACTION HISTORY (${tasks.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (tasks.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                scope.launch { viewModel.repository.clearTaskHistory() }
                            }
                        ) {
                            Text("Clear History")
                        }
                    }
                }
            }

            items(tasks, key = { it.id }) { task ->
                val steps = remember(task.stepsJson) { AgentStep.listFromJson(task.stepsJson) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = task.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (task.status == "COMPLETED") NovaSuccess else NovaWarning
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = task.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (steps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            CollapsibleToolTimeline(steps = steps, isStreaming = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: NovaViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settingsState.collectAsState()
    val storage by viewModel.storageStats.collectAsState()
    val termuxStatus by viewModel.termuxEnvStatus.collectAsState()

    var showEraseDialog by remember { mutableStateOf(false) }
    var termuxWorkdirInput by remember(settings.termuxWorkdir) { mutableStateOf(settings.termuxWorkdir) }
    var browserHomeInput by remember(settings.browserHomeUrl) { mutableStateOf(settings.browserHomeUrl) }

    BackHandler {
        viewModel.navigateTo(MainDestination.CHAT)
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!json.isNullOrBlank()) {
                    val res = viewModel.preferences.importSettingsJson(json)
                    if (res.isSuccess) {
                        viewModel.showToast("Settings imported successfully")
                    } else {
                        viewModel.showToast("Invalid settings JSON")
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopHeader(
            title = "NOVA Settings",
            subtitle = "Appearance, Models, Termux, Security & Backups",
            onBack = { viewModel.navigateTo(MainDestination.CHAT) }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance
            item {
                SettingsGroupCard(title = "1. Appearance & Motion") {
                    Text(
                        text = "Theme Mode",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NovaThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.name) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = "Reduced Motion",
                        subtitle = "Minimize animations and transitions across the interface",
                        checked = settings.reducedMotion,
                        onCheckedChange = { viewModel.setReducedMotion(it) }
                    )
                }
            }

            // 2. AI Providers & Models
            item {
                SettingsGroupCard(title = "2. AI Providers & Models") {
                    Text(
                        text = "Active Model: ${settings.getActiveProvider().displayName} (${settings.getActiveProvider().modelId})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { viewModel.navigateTo(MainDestination.MODEL_MANAGER) }) {
                        Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open AI Provider & Model Manager")
                    }
                }
            }

            // 3. Termux & Linux
            item {
                SettingsGroupCard(title = "3. Termux & Linux Environment") {
                    OutlinedTextField(
                        value = termuxWorkdirInput,
                        onValueChange = { termuxWorkdirInput = it },
                        label = { Text("Default Termux Working Directory") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = "Background Service Execution",
                        subtitle = "Run commands quietly via Termux RunCommandService without opening Termux window",
                        checked = settings.termuxBackgroundMode,
                        onCheckedChange = { bg ->
                            scope.launch {
                                viewModel.preferences.updateTermuxSettings(
                                    termuxWorkdirInput,
                                    bg,
                                    settings.termuxTimeoutSec
                                )
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    viewModel.preferences.updateTermuxSettings(
                                        termuxWorkdirInput,
                                        settings.termuxBackgroundMode,
                                        settings.termuxTimeoutSec
                                    )
                                    viewModel.showToast("Saved Termux directory")
                                }
                            }
                        ) {
                            Text("Save Directory")
                        }
                        OutlinedButton(onClick = { viewModel.navigateTo(MainDestination.TERMUX_WIZARD) }) {
                            Text("Setup Wizard")
                        }
                    }
                }
            }

            // 4. Browser
            item {
                SettingsGroupCard(title = "4. Built-in Browser") {
                    OutlinedTextField(
                        value = browserHomeInput,
                        onValueChange = { browserHomeInput = it },
                        label = { Text("Home URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = "Enable JavaScript in WebView",
                        subtitle = "Web content remains strictly isolated from shell execution and API credentials",
                        checked = settings.browserEnableJs,
                        onCheckedChange = { js ->
                            scope.launch {
                                viewModel.preferences.updateBrowserSettings(browserHomeInput, js)
                            }
                        }
                    )
                }
            }

            // 5. Files & Storage
            item {
                val freeGb = String.format("%.2f GB", storage.availableBytes / (1024.0 * 1024.0 * 1024.0))
                SettingsGroupCard(title = "5. Files & Storage") {
                    Text(
                        text = "Workspace Path: ${viewModel.fileManager.workspaceRoot.absolutePath}\nFiles: ${storage.workspaceFileCount} • Backups: ${storage.backupFileCount} • Free Space: $freeGb",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = "Automatic .bak Backups Before Edits",
                        subtitle = "Create a timestamped snapshot in /backups before overwriting any file",
                        checked = settings.keepFileBackups,
                        onCheckedChange = { keep ->
                            scope.launch {
                                viewModel.preferences.updateSecuritySettings(
                                    settings.requireApprovalForPackages,
                                    settings.requireApprovalForFileOverwrite,
                                    settings.requireApprovalForAllShell,
                                    keep
                                )
                            }
                        }
                    )
                }
            }

            // 6. Tools & Permissions + 7. Privacy & Security
            item {
                SettingsGroupCard(title = "6 & 7. Tools, Permissions & Security Controls") {
                    SettingsToggleRow(
                        label = "Require Confirmation for Package Install/Remove",
                        subtitle = "Prompt before running pkg, apt, pip, or npm install/remove commands",
                        checked = settings.requireApprovalForPackages,
                        onCheckedChange = { req ->
                            scope.launch {
                                viewModel.preferences.updateSecuritySettings(
                                    req,
                                    settings.requireApprovalForFileOverwrite,
                                    settings.requireApprovalForAllShell,
                                    settings.keepFileBackups
                                )
                            }
                        }
                    )
                    SettingsToggleRow(
                        label = "Require Confirmation for All Shell Commands",
                        subtitle = "Always display an interactive approval card before executing any shell command",
                        checked = settings.requireApprovalForAllShell,
                        onCheckedChange = { reqAll ->
                            scope.launch {
                                viewModel.preferences.updateSecuritySettings(
                                    settings.requireApprovalForPackages,
                                    settings.requireApprovalForFileOverwrite,
                                    reqAll,
                                    settings.keepFileBackups
                                )
                            }
                        }
                    )
                }
            }

            // 8. Notifications
            item {
                SettingsGroupCard(title = "8. Notifications") {
                    SettingsToggleRow(
                        label = "Task Completion Alerts",
                        subtitle = "Show in-app status banners when long-running agent or terminal tasks finish",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { viewModel.preferences.updateNotifications(enabled) }
                        }
                    )
                }
            }

            // 9. Data & Backups
            item {
                SettingsGroupCard(title = "9. Data & Backups (No Secret Exposure)") {
                    Text(
                        text = "Export or import your NOVA settings as JSON. Hardware-backed API keys in Android Keystore are strictly excluded from exported files.",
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
                                scope.launch {
                                    val json = viewModel.preferences.exportSettingsJson()
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_TEXT, json)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Export NOVA Settings JSON"))
                                }
                            }
                        ) {
                            Text("Export Settings JSON")
                        }
                        OutlinedButton(
                            onClick = { importSettingsLauncher.launch(arrayOf("application/json", "text/*")) }
                        ) {
                            Text("Import Settings JSON")
                        }
                        OutlinedButton(
                            onClick = { showEraseDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaDanger)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Erase Local Data")
                        }
                    }
                }
            }

            // 10. About & Honest Capability Matrix
            item {
                SettingsGroupCard(title = "10. About NOVA & Capability Matrix") {
                    Text(
                        text = buildString {
                            appendLine("• Native Android Command Center (Kotlin + Jetpack Compose)")
                            appendLine("• AI Inference: Firebase AI Logic (Gemini 3.8 Flash / 3.5 Lite / 4 Argon) + OpenAI-Compatible Endpoints")
                            appendLine("• Secret Storage: Android Keystore AES-256-GCM hardware-backed encryption")
                            appendLine("• File Editor & Diff Engine: Full local workspace + Android SAF document picker + automatic .bak backups")
                            appendLine("• Built-in Browser: Android WebView with multi-tab management & DOM text extraction")
                            append("• Termux Backend: Official com.termux.RUN_COMMAND Intent (${if (termuxStatus.isReadyForExecution) "Connected" else "Setup Wizard Ready"})")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            title = { Text("Erase Local Chat History & Data?") },
            text = {
                Text("This permanently deletes all local conversations, messages, task history, and stored provider API keys from this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.secretStore.clearAllSecrets()
                        viewModel.eraseAllHistoryAndReset()
                        showEraseDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
                ) {
                    Text("Erase All Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ScreenTopHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trailing()
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
