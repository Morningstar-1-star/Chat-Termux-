package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiProviderProfile
import com.example.data.ProviderBackendType
import com.example.security.KeystoreSecretStore
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ProviderTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val modelId: String,
    val message: String
)

class AiProviderClient(
    private val secretStore: KeystoreSecretStore
) {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    // Structured JSON Schema for Agent Tool Planning using Schema.obj(...)
    private val agentPlanSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "goalSummary" to Schema.string(description = "Concise 1-sentence summary of user goal"),
                "selectedTool" to Schema.enumeration(
                    values = listOf(
                        "inspect_and_fix_file",
                        "project_diagnostics",
                        "run_termux_command",
                        "ffmpeg_media_action",
                        "open_browser_url",
                        "summarize_active_webpage",
                        "inspect_storage",
                        "package_manager_query",
                        "direct_response"
                    ),
                    description = "Primary tool to invoke for this request"
                ),
                "targetFilePath" to Schema.string(description = "Relative workspace file path if applicable, or empty string"),
                "outputCopyPath" to Schema.string(description = "Path for saving a corrected copy if requested, or empty string"),
                "proposedFileContent" to Schema.string(description = "Full corrected file content when fixing or creating a file, or empty string"),
                "shellCommand" to Schema.string(description = "Shell or Termux command if applicable, or empty string"),
                "targetUrl" to Schema.string(description = "HTTP/HTTPS URL if opening a website, or empty string"),
                "explanationAndReport" to Schema.string(description = "Clear, helpful natural-language explanation of findings, actions taken, and verification status")
            ),
            optionalProperties = listOf(
                "targetFilePath",
                "outputCopyPath",
                "proposedFileContent",
                "shellCommand",
                "targetUrl"
            )
        )
    }

    private val defaultFlashModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private fun getFirebaseGenerativeModel(
        modelId: String,
        useStructuredAgentSchema: Boolean = false
    ): GenerativeModel {
        val safeModel = modelId.trim().ifBlank { "gemini-3.8-flash" }
        return if (useStructuredAgentSchema) {
            val config = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentPlanSchema
            }
            Firebase.ai.generativeModel(
                modelName = safeModel,
                generationConfig = config
            )
        } else {
            if (safeModel == "gemini-3.8-flash") {
                defaultFlashModel
            } else {
                Firebase.ai.generativeModel(modelName = safeModel)
            }
        }
    }

    /**
     * Tests connectivity and credentials for the given AI Provider Profile.
     */
    suspend fun testProviderConnection(profile: AiProviderProfile): ProviderTestResult =
        withContext(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            try {
                when (profile.backendType) {
                    ProviderBackendType.FIREBASE_AI_LOGIC -> {
                        val model = getFirebaseGenerativeModel(profile.modelId, useStructuredAgentSchema = false)
                        val response = withTimeout(45_000L) {
                            model.generateContent("Respond with the single word: CONNECTED")
                        }
                        val text = response.text?.trim().orEmpty()
                        val latency = System.currentTimeMillis() - startMs
                        if (text.isNotEmpty()) {
                            ProviderTestResult(
                                success = true,
                                latencyMs = latency,
                                modelId = profile.modelId,
                                message = "Firebase AI Logic (${profile.modelId}) verified in ${latency}ms: \"$text\""
                            )
                        } else {
                            ProviderTestResult(
                                success = false,
                                latencyMs = latency,
                                modelId = profile.modelId,
                                message = "Model returned an empty response."
                            )
                        }
                    }

                    ProviderBackendType.OPENAI_COMPATIBLE -> {
                        val apiKey = secretStore.getApiKey(profile.id)
                        if (apiKey.isBlank()) {
                            return@withContext ProviderTestResult(
                                success = false,
                                latencyMs = 0L,
                                modelId = profile.modelId,
                                message = "No API key stored in Android Keystore for '${profile.displayName}'. Enter an API key first."
                            )
                        }
                        val reply = callOpenAiCompatible(
                            baseUrl = profile.baseUrl,
                            apiKey = apiKey,
                            modelId = profile.modelId,
                            systemPrompt = "You are a connectivity check.",
                            userPrompt = "Reply with CONNECTED."
                        )
                        val latency = System.currentTimeMillis() - startMs
                        ProviderTestResult(
                            success = true,
                            latencyMs = latency,
                            modelId = profile.modelId,
                            message = "Endpoint verified in ${latency}ms: \"${reply.take(80)}\""
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Provider connection test timed out", e)
                ProviderTestResult(
                    success = false,
                    latencyMs = System.currentTimeMillis() - startMs,
                    modelId = profile.modelId,
                    message = "Connection timed out after 45 seconds."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Provider connection test failed", e)
                ProviderTestResult(
                    success = false,
                    latencyMs = System.currentTimeMillis() - startMs,
                    modelId = profile.modelId,
                    message = e.localizedMessage ?: "Provider connection test failed."
                )
            }
        }

    /**
     * Generates a structured JSON Agent Plan using Schema.obj on Firebase AI Logic
     * or JSON instructions on OpenAI-compatible endpoints.
     */
    suspend fun generateStructuredAgentPlan(
        profile: AiProviderProfile,
        fallbackProfile: AiProviderProfile?,
        contextPrompt: String,
        attachedBitmap: Bitmap? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val rawJson = executeStructuredCall(profile, contextPrompt, attachedBitmap)
            Result.success(JSONObject(rawJson))
        } catch (e: CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            Log.e(TAG, "Primary provider (${profile.id}) failed", primaryError)
            if (fallbackProfile != null && fallbackProfile.id != profile.id) {
                try {
                    val fallbackJson = executeStructuredCall(fallbackProfile, contextPrompt, attachedBitmap)
                    return@withContext Result.success(JSONObject(fallbackJson))
                } catch (e: CancellationException) {
                    throw e
                } catch (fallbackErr: Exception) {
                    Log.e(TAG, "Fallback provider (${fallbackProfile.id}) also failed", fallbackErr)
                }
            }
            Result.failure(primaryError)
        }
    }

    private suspend fun executeStructuredCall(
        profile: AiProviderProfile,
        prompt: String,
        bitmap: Bitmap?
    ): String {
        return when (profile.backendType) {
            ProviderBackendType.FIREBASE_AI_LOGIC -> {
                val model = getFirebaseGenerativeModel(
                    modelId = profile.modelId,
                    useStructuredAgentSchema = true
                )
                val response = withTimeout(60_000L) {
                    if (bitmap != null) {
                        model.generateContent(
                            content {
                                image(bitmap)
                                text(prompt)
                            }
                        )
                    } else {
                        model.generateContent(prompt)
                    }
                }
                response.text ?: throw IllegalStateException("Model returned empty structured output.")
            }

            ProviderBackendType.OPENAI_COMPATIBLE -> {
                val apiKey = secretStore.getApiKey(profile.id)
                if (apiKey.isBlank()) {
                    throw IllegalStateException("Missing API key for OpenAI-compatible provider '${profile.displayName}'. Configure it in AI Model Manager.")
                }
                val sys = """
                    Respond ONLY with a valid JSON object matching these exact keys:
                    {
                      "goalSummary": "string",
                      "selectedTool": "inspect_and_fix_file | project_diagnostics | run_termux_command | ffmpeg_media_action | open_browser_url | summarize_active_webpage | inspect_storage | package_manager_query | direct_response",
                      "targetFilePath": "string",
                      "outputCopyPath": "string",
                      "proposedFileContent": "string",
                      "shellCommand": "string",
                      "targetUrl": "string",
                      "explanationAndReport": "string"
                    }
                """.trimIndent()
                callOpenAiCompatible(
                    baseUrl = profile.baseUrl,
                    apiKey = apiKey,
                    modelId = profile.modelId,
                    systemPrompt = sys,
                    userPrompt = prompt
                )
            }
        }
    }

    /**
     * Streams natural language text from Firebase AI Logic to minimize Time-to-First-Token.
     */
    fun streamTextResponse(
        profile: AiProviderProfile,
        prompt: String
    ): Flow<String> = flow {
        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            val model = getFirebaseGenerativeModel(profile.modelId, useStructuredAgentSchema = false)
            model.generateContentStream(prompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    accumulated.append(part)
                    emit(accumulated.toString())
                }
            }
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) {
            cleanBase
        } else {
            "$cleanBase/chat/completions"
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
            )
            put("temperature", 0.2)
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${bodyStr.take(240)}")
            }
            val json = JSONObject(bodyStr)
            val choices = json.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val msg = choices.getJSONObject(0).optJSONObject("message")
                return msg?.optString("content").orEmpty()
            }
            throw IllegalStateException("Unexpected OpenAI-compatible response format.")
        }
    }

    companion object {
        private const val TAG = "AiProviderClient"
    }
}
