package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val providerId: String,
    val modelId: String,
    val isPinned: Boolean = false
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val timestamp: Long,
    val attachmentsJson: String = "[]",
    val toolTimelineJson: String = "[]",
    val interactiveCardJson: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

@Entity(tableName = "task_history")
data class TaskHistoryEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val title: String,
    val status: String, // "QUEUED", "RUNNING", "AWAITING_APPROVAL", "COMPLETED", "FAILED", "CANCELLED"
    val stepsJson: String,
    val startedAt: Long,
    val completedAt: Long?,
    val summary: String,
    val errorText: String? = null
)

data class AttachmentItem(
    val name: String,
    val uriOrPath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewSnippet: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("uriOrPath", uriOrPath)
        put("mimeType", mimeType)
        put("sizeBytes", sizeBytes)
        put("previewSnippet", previewSnippet)
    }

    companion object {
        fun fromJson(obj: JSONObject): AttachmentItem = AttachmentItem(
            name = obj.optString("name"),
            uriOrPath = obj.optString("uriOrPath"),
            mimeType = obj.optString("mimeType", "text/plain"),
            sizeBytes = obj.optLong("sizeBytes", 0L),
            previewSnippet = obj.optString("previewSnippet", "")
        )

        fun listFromJson(json: String): List<AttachmentItem> {
            if (json.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun listToJson(list: List<AttachmentItem>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

enum class StepStatus {
    QUEUED,
    RUNNING,
    AWAITING_APPROVAL,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class AgentStep(
    val id: String,
    val label: String,
    val toolName: String,
    val status: StepStatus,
    val detail: String = "",
    val output: String = "",
    val durationMs: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("toolName", toolName)
        put("status", status.name)
        put("detail", detail)
        put("output", output)
        put("durationMs", durationMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): AgentStep = AgentStep(
            id = obj.optString("id"),
            label = obj.optString("label"),
            toolName = obj.optString("toolName"),
            status = runCatching { StepStatus.valueOf(obj.optString("status", "COMPLETED")) }
                .getOrDefault(StepStatus.COMPLETED),
            detail = obj.optString("detail"),
            output = obj.optString("output"),
            durationMs = obj.optLong("durationMs", 0L)
        )

        fun listFromJson(json: String): List<AgentStep> {
            if (json.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun listToJson(steps: List<AgentStep>): String {
            val arr = JSONArray()
            steps.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

/**
 * Interactive UI Card embedded in Assistant messages so the AI returns rich
 * interactive controls (Diff review, Command approval, File preview, Browser card, etc.)
 * rather than walls of text.
 */
enum class InteractiveCardType {
    NONE,
    COMMAND_APPROVAL,
    DIFF_REVIEW,
    FILE_PREVIEW,
    BROWSER_ACTION,
    TERMINAL_RESULT,
    STORAGE_REPORT
}

data class InteractiveCardPayload(
    val type: InteractiveCardType,
    val title: String,
    val subtitle: String = "",
    val targetPathOrUrl: String = "",
    val command: String = "",
    val originalContent: String = "",
    val proposedContent: String = "",
    val diffText: String = "",
    val status: String = "PENDING", // "PENDING", "APPROVED", "EXECUTED", "REJECTED", "FAILED"
    val executionOutput: String = "",
    val exitCode: Int? = null
) {
    fun toJsonString(): String = JSONObject().apply {
        put("type", type.name)
        put("title", title)
        put("subtitle", subtitle)
        put("targetPathOrUrl", targetPathOrUrl)
        put("command", command)
        put("originalContent", originalContent)
        put("proposedContent", proposedContent)
        put("diffText", diffText)
        put("status", status)
        put("executionOutput", executionOutput)
        if (exitCode != null) put("exitCode", exitCode)
    }.toString()

    companion object {
        fun fromJsonString(json: String): InteractiveCardPayload? {
            if (json.isBlank()) return null
            return try {
                val obj = JSONObject(json)
                val type = runCatching {
                    InteractiveCardType.valueOf(obj.optString("type", "NONE"))
                }.getOrDefault(InteractiveCardType.NONE)
                if (type == InteractiveCardType.NONE) return null
                InteractiveCardPayload(
                    type = type,
                    title = obj.optString("title"),
                    subtitle = obj.optString("subtitle"),
                    targetPathOrUrl = obj.optString("targetPathOrUrl"),
                    command = obj.optString("command"),
                    originalContent = obj.optString("originalContent"),
                    proposedContent = obj.optString("proposedContent"),
                    diffText = obj.optString("diffText"),
                    status = obj.optString("status", "PENDING"),
                    executionOutput = obj.optString("executionOutput"),
                    exitCode = if (obj.has("exitCode")) obj.optInt("exitCode") else null
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

enum class ProviderBackendType {
    FIREBASE_AI_LOGIC,
    OPENAI_COMPATIBLE
}

data class AiProviderProfile(
    val id: String,
    val displayName: String,
    val backendType: ProviderBackendType,
    val baseUrl: String,
    val modelId: String,
    val contextLimitTokens: Int,
    val supportsTools: Boolean = true,
    val supportsVision: Boolean = true,
    val isOnDevice: Boolean = false,
    val isBuiltIn: Boolean = false,
    val notes: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("backendType", backendType.name)
        put("baseUrl", baseUrl)
        put("modelId", modelId)
        put("contextLimitTokens", contextLimitTokens)
        put("supportsTools", supportsTools)
        put("supportsVision", supportsVision)
        put("isOnDevice", isOnDevice)
        put("isBuiltIn", isBuiltIn)
        put("notes", notes)
    }

    companion object {
        fun fromJson(obj: JSONObject): AiProviderProfile = AiProviderProfile(
            id = obj.optString("id"),
            displayName = obj.optString("displayName"),
            backendType = runCatching {
                ProviderBackendType.valueOf(obj.optString("backendType", "FIREBASE_AI_LOGIC"))
            }.getOrDefault(ProviderBackendType.FIREBASE_AI_LOGIC),
            baseUrl = obj.optString("baseUrl"),
            modelId = obj.optString("modelId", "gemini-3.8-flash"),
            contextLimitTokens = obj.optInt("contextLimitTokens", 1_048_576),
            supportsTools = obj.optBoolean("supportsTools", true),
            supportsVision = obj.optBoolean("supportsVision", true),
            isOnDevice = obj.optBoolean("isOnDevice", false),
            isBuiltIn = obj.optBoolean("isBuiltIn", false),
            notes = obj.optString("notes", "")
        )

        val defaultProfiles = listOf(
            AiProviderProfile(
                id = "firebase_gemini_flash",
                displayName = "Gemini 3.8 Flash (Firebase AI Logic)",
                backendType = ProviderBackendType.FIREBASE_AI_LOGIC,
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-3.8-flash",
                contextLimitTokens = 1_048_576,
                supportsTools = true,
                supportsVision = true,
                isOnDevice = false,
                isBuiltIn = true,
                notes = "Default versatile cloud model via Firebase App Check attestation. Billing not required."
            ),
            AiProviderProfile(
                id = "firebase_gemini_lite",
                displayName = "Gemini 3.5 Flash-Lite (Ultra Fast)",
                backendType = ProviderBackendType.FIREBASE_AI_LOGIC,
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-3.5-flash-lite",
                contextLimitTokens = 1_048_576,
                supportsTools = true,
                supportsVision = true,
                isOnDevice = false,
                isBuiltIn = true,
                notes = "Low-latency, lightweight cloud model via Firebase AI Logic. Billing not required."
            ),
            AiProviderProfile(
                id = "firebase_gemini_argon",
                displayName = "Gemini 4 Argon (Deep Reasoning)",
                backendType = ProviderBackendType.FIREBASE_AI_LOGIC,
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-4-argon",
                contextLimitTokens = 1_048_576,
                supportsTools = true,
                supportsVision = true,
                isOnDevice = false,
                isBuiltIn = true,
                notes = "Advanced coding & STEM reasoning model via Firebase AI Logic (Requires Blaze plan if quota applies)."
            ),
            AiProviderProfile(
                id = "custom_openai_compatible",
                displayName = "OpenAI-Compatible Endpoint (OpenRouter / Local / Custom)",
                backendType = ProviderBackendType.OPENAI_COMPATIBLE,
                baseUrl = "https://api.openai.com/v1",
                modelId = "gpt-4o-mini",
                contextLimitTokens = 128_000,
                supportsTools = true,
                supportsVision = false,
                isOnDevice = false,
                isBuiltIn = false,
                notes = "Supports any OpenAI-compatible /chat/completions endpoint. Requires API key in Keystore."
            )
        )
    }
}

data class BrowserTabState(
    val id: String,
    val title: String,
    val url: String,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val pageTextContent: String = "",
    val lastError: String? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false
)
