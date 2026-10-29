package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentStep
import com.example.data.AttachmentItem
import com.example.data.InteractiveCardPayload
import com.example.data.InteractiveCardType
import com.example.data.MessageEntity
import com.example.data.StepStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NovaCyan
import com.example.ui.theme.NovaDanger
import com.example.ui.theme.NovaSuccess
import com.example.ui.theme.NovaVioletLight
import com.example.ui.theme.NovaWarning

@Composable
fun ChatMessageBubble(
    message: MessageEntity,
    onApproveDiff: (String, InteractiveCardPayload) -> Unit,
    onApproveCommand: (String, InteractiveCardPayload, Boolean) -> Unit,
    onRejectCard: (String, InteractiveCardPayload) -> Unit,
    onOpenFileInEditor: (String) -> Unit,
    onPreviewHtmlInBrowser: (String) -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onOpenTermuxWizard: () -> Unit,
    onToast: (String) -> Unit
) {
    val isUser = message.role == "user"
    val steps = remember(message.toolTimelineJson) {
        AgentStep.listFromJson(message.toolTimelineJson)
    }
    val attachments = remember(message.attachmentsJson) {
        AttachmentItem.listFromJson(message.attachmentsJson)
    }
    val interactiveCard = remember(message.interactiveCardJson) {
        InteractiveCardPayload.fromJsonString(message.interactiveCardJson)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        // Sender label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            if (!isUser) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (message.isError) NovaDanger else MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "NOVA",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "YOU",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Attachments chips if any
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachments.forEach { att ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onOpenFileInEditor(att.uriOrPath) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = "Attachment",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = att.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Agent Activity Timeline
        if (!isUser && steps.isNotEmpty()) {
            CollapsibleToolTimeline(steps = steps, isStreaming = message.isStreaming)
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Message body container
        Surface(
            shape = RoundedCornerShape(
                topStart = if (isUser) 18.dp else 6.dp,
                topEnd = if (isUser) 6.dp else 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 18.dp
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                message.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surface
            },
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.88f else 0.98f)
                .border(
                    width = 1.dp,
                    color = when {
                        isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        message.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    },
                    shape = RoundedCornerShape(
                        topStart = if (isUser) 18.dp else 6.dp,
                        topEnd = if (isUser) 6.dp else 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    )
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (message.isStreaming && message.content.isBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Running agent pipeline...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    RichMessageContent(
                        rawText = message.content,
                        isUser = isUser,
                        onToast = onToast
                    )
                }
            }
        }

        // Interactive Card (Diff Review, Command Approval, Browser Preview, Storage Report)
        if (!isUser && interactiveCard != null && interactiveCard.type != InteractiveCardType.NONE) {
            Spacer(modifier = Modifier.height(8.dp))
            InteractiveActionCardView(
                messageId = message.id,
                card = interactiveCard,
                onApproveDiff = onApproveDiff,
                onApproveCommand = onApproveCommand,
                onRejectCard = onRejectCard,
                onOpenFileInEditor = onOpenFileInEditor,
                onPreviewHtmlInBrowser = onPreviewHtmlInBrowser,
                onOpenUrlInBrowser = onOpenUrlInBrowser,
                onOpenTermuxWizard = onOpenTermuxWizard
            )
        }
    }
}

@Composable
fun CollapsibleToolTimeline(
    steps: List<AgentStep>,
    isStreaming: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    val activeOrLast = steps.lastOrNull()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { expanded = !expanded }
            .testTag("tool_timeline_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        val anyFailed = steps.any { it.status == StepStatus.FAILED }
                        Icon(
                            imageVector = if (anyFailed) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = "Step status",
                            modifier = Modifier.size(15.dp),
                            tint = if (anyFailed) NovaDanger else NovaSuccess
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isStreaming) {
                            activeOrLast?.label ?: "Executing..."
                        } else {
                            steps.joinToString(" → ") { it.label.take(22) }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${steps.size} step${if (steps.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse timeline" else "Expand timeline",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    steps.forEach { step ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val dotColor = when (step.status) {
                                        StepStatus.COMPLETED -> NovaSuccess
                                        StepStatus.FAILED, StepStatus.CANCELLED -> NovaDanger
                                        StepStatus.AWAITING_APPROVAL -> NovaWarning
                                        else -> NovaCyan
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = step.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (step.durationMs > 0) {
                                    Text(
                                        text = "${step.durationMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (step.detail.isNotBlank()) {
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            if (step.output.isNotBlank()) {
                                Text(
                                    text = step.output.take(400),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveActionCardView(
    messageId: String,
    card: InteractiveCardPayload,
    onApproveDiff: (String, InteractiveCardPayload) -> Unit,
    onApproveCommand: (String, InteractiveCardPayload, Boolean) -> Unit,
    onRejectCard: (String, InteractiveCardPayload) -> Unit,
    onOpenFileInEditor: (String) -> Unit,
    onPreviewHtmlInBrowser: (String) -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onOpenTermuxWizard: () -> Unit
) {
    var showFullDiff by remember { mutableStateOf(true) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("interactive_action_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val icon = when (card.type) {
                        InteractiveCardType.DIFF_REVIEW, InteractiveCardType.FILE_PREVIEW -> Icons.Default.Code
                        InteractiveCardType.COMMAND_APPROVAL -> Icons.Default.Security
                        InteractiveCardType.TERMINAL_RESULT -> Icons.Default.Terminal
                        InteractiveCardType.STORAGE_REPORT -> Icons.Default.Storage
                        else -> Icons.AutoMirrored.Filled.OpenInNew
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = card.title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (card.subtitle.isNotBlank()) {
                            Text(
                                text = card.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Status badge
                val badgeColor = when (card.status) {
                    "APPLIED_VERIFIED", "EXECUTED", "VERIFIED", "PASSED" -> NovaSuccess
                    "FAILED", "REJECTED" -> NovaDanger
                    else -> NovaWarning
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = card.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (card.type) {
                InteractiveCardType.DIFF_REVIEW -> {
                    if (card.diffText.isNotBlank() && showFullDiff) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = highlightUnifiedDiff(card.diffText),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (card.executionOutput.isNotBlank()) {
                        Text(
                            text = card.executionOutput,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaSuccess,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (card.status == "PENDING") {
                            Button(
                                onClick = { onApproveDiff(messageId, card) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("approve_diff_button")
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Apply changes",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Overwrite Original (With Backup)")
                            }
                            OutlinedButton(
                                onClick = { onRejectCard(messageId, card) }
                            ) {
                                Text("Keep Original")
                            }
                        }
                        OutlinedButton(
                            onClick = { onOpenFileInEditor(card.targetPathOrUrl) }
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Open in Editor")
                        }
                        if (card.targetPathOrUrl.endsWith(".html", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = { onPreviewHtmlInBrowser(card.targetPathOrUrl) }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Preview HTML")
                            }
                        }
                    }
                }

                InteractiveCardType.COMMAND_APPROVAL, InteractiveCardType.TERMINAL_RESULT -> {
                    if (card.command.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "$ ${card.command}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = NovaCyan
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (card.executionOutput.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = card.executionOutput,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (card.status == "PENDING") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApproveCommand(messageId, card, false) },
                                modifier = Modifier.testTag("approve_termux_cmd_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run in Termux")
                            }
                            OutlinedButton(
                                onClick = { onApproveCommand(messageId, card, true) },
                                modifier = Modifier.testTag("run_local_sandbox_button")
                            ) {
                                Text("Run in App Sandbox")
                            }
                            OutlinedButton(
                                onClick = onOpenTermuxWizard
                            ) {
                                Text("Termux Setup")
                            }
                            OutlinedButton(
                                onClick = { onRejectCard(messageId, card) }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cancel")
                            }
                        }
                    }
                }

                InteractiveCardType.BROWSER_ACTION -> {
                    if (card.executionOutput.isNotBlank()) {
                        Text(
                            text = card.executionOutput,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = { onOpenUrlInBrowser(card.targetPathOrUrl) },
                        modifier = Modifier.testTag("open_browser_card_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Built-in Browser")
                    }
                }

                InteractiveCardType.STORAGE_REPORT, InteractiveCardType.FILE_PREVIEW -> {
                    if (card.executionOutput.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = card.executionOutput,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                InteractiveCardType.NONE -> {}
            }
        }
    }
}

@Composable
fun RichMessageContent(
    rawText: String,
    isUser: Boolean,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val parts = remember(rawText) { splitMarkdownCodeBlocks(rawText) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { block ->
            if (block.isCode) {
                CodeSnippetCard(
                    language = block.language,
                    code = block.content,
                    context = context,
                    onToast = onToast
                )
            } else {
                Text(
                    text = formatInlineMarkdown(block.content),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

@Composable
private fun CodeSnippetCard(
    language: String,
    code: String,
    context: Context,
    onToast: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                RoundedCornerShape(10.dp)
            )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("NOVA Code", code))
                        onToast("Copied code to clipboard")
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy code",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    text = highlightSyntax(code),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

private data class MessageBlock(
    val isCode: Boolean,
    val language: String,
    val content: String
)

private fun splitMarkdownCodeBlocks(text: String): List<MessageBlock> {
    val regex = Regex("```([a-zA-Z0-9_-]*)\\n?([\\s\\S]*?)```")
    val result = mutableListOf<MessageBlock>()
    var lastIndex = 0
    for (match in regex.findAll(text)) {
        if (match.range.first > lastIndex) {
            val prose = text.substring(lastIndex, match.range.first).trim()
            if (prose.isNotEmpty()) {
                result.add(MessageBlock(false, "", prose))
            }
        }
        val lang = match.groupValues[1].trim()
        val code = match.groupValues[2].trimEnd()
        result.add(MessageBlock(true, lang, code))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        val remaining = text.substring(lastIndex).trim()
        if (remaining.isNotEmpty()) {
            result.add(MessageBlock(false, "", remaining))
        }
    }
    return if (result.isEmpty()) listOf(MessageBlock(false, "", text)) else result
}

private fun formatInlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    val boldRegex = Regex("\\*\\*(.*?)\\*\\*")
    var lastIdx = 0
    for (m in boldRegex.findAll(text)) {
        if (m.range.first > lastIdx) {
            append(text.substring(lastIdx, m.range.first))
        }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(m.groupValues[1])
        }
        lastIdx = m.range.last + 1
    }
    if (lastIdx < text.length) {
        append(text.substring(lastIdx))
    }
}

fun highlightUnifiedDiff(diffText: String): AnnotatedString = buildAnnotatedString {
    diffText.lines().forEach { line ->
        val color = when {
            line.startsWith("+") && !line.startsWith("+++") -> NovaSuccess
            line.startsWith("-") && !line.startsWith("---") -> NovaDanger
            line.startsWith("---") || line.startsWith("+++") -> NovaVioletLight
            else -> Color(0xFF9CA3AF)
        }
        withStyle(SpanStyle(color = color)) {
            appendLine(line)
        }
    }
}

fun highlightSyntax(code: String): AnnotatedString = buildAnnotatedString {
    val keywordRegex = Regex("\\b(fun|val|var|class|object|interface|return|if|else|when|for|while|function|const|let|import|export|async|await|DOCTYPE|html|head|body|div|button|script|style|pkg|install|ffmpeg|git)\\b")
    var lastIdx = 0
    for (match in keywordRegex.findAll(code)) {
        if (match.range.first > lastIdx) {
            append(code.substring(lastIdx, match.range.first))
        }
        withStyle(SpanStyle(color = NovaVioletLight, fontWeight = FontWeight.SemiBold)) {
            append(match.value)
        }
        lastIdx = match.range.last + 1
    }
    if (lastIdx < code.length) {
        append(code.substring(lastIdx))
    }
}
