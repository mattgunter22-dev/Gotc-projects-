package com.example.data

import android.util.Log
import com.example.model.ActivityTimeSlot
import com.example.ui.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "WarLedgerTranslate"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class TranslatedDiscordPost(
    val title: String,
    val postMessage: String,
    val slots: List<ActivityTimeSlot>
)

class TranslationService {

    private val discordPostTranslationSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Translated activity check title (max 80 chars)"),
            "postMessage" to Schema.string(description = "Translated Discord post body preserving markdown and UTC times (max 1500 chars)"),
            "slotLabels" to Schema.array(
                items = Schema.string(),
                description = "Translated reaction slot labels in the exact same order and count as input"
            )
        )
    )

    private val textTranslationSchema = Schema.obj(
        properties = mapOf(
            "translatedText" to Schema.string(description = "Natural, accurate translation into the target language")
        )
    )

    private fun structuredConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPostModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(discordPostTranslationSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackPostModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(discordPostTranslationSchema, ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(textTranslationSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(textTranslationSchema, ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary translation model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary translation model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun translateDiscordPost(
        title: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        targetLanguage: AppLanguage,
        bilingual: Boolean
    ): Result<TranslatedDiscordPost> {
        return try {
            val safeTitle = title.trim().ifBlank { "Online Activity Check" }
            val safePost = postMessage.trim()
            val slotLines = slots.mapIndexed { idx, slot -> "${idx + 1}. ${slot.label}" }.joinToString("\n")
            val modeInstruction = if (bilingual) {
                "Format the postMessage bilingually: keep the original text first, followed by a divider '---', followed by the ${targetLanguage.englishName} (${targetLanguage.nativeName}) translation. Keep title concise (<= 80 chars) and slotLabels concise (<= 60 chars, e.g., 'Original / Translation' if short enough, otherwise pure ${targetLanguage.englishName})."
            } else {
                "Translate title, postMessage, and EVERY slotLabel cleanly into ${targetLanguage.englishName} (${targetLanguage.nativeName})."
            }

            val prompt = """
                You are translating a Game of Thrones: Conquest alliance Discord Activity Check post.
                Target language: ${targetLanguage.englishName} (${targetLanguage.nativeName}).
                $modeInstruction
                Rules:
                - Preserve all UTC times, numbers, alliance tags, emojis, and Discord markdown (**bold**, _italic_).
                - Return EXACTLY ${slots.size} items in slotLabels, in the exact same order.
                - Keep title <= 80 characters, each slotLabel <= 60 characters, and postMessage <= 1500 characters.

                Title: $safeTitle
                Post Body: ${safePost.ifBlank { "(empty — return empty string for postMessage)" }}
                Slot Labels:
                $slotLines
            """.trimIndent()

            val rawJson = runWithFallback(primaryPostModel, fallbackPostModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Translation returned an empty response."))
            }
            val json = JSONObject(rawJson)
            val translatedTitle = json.optString("title", safeTitle).trim().ifBlank { safeTitle }.take(80)
            val translatedPost = if (safePost.isBlank()) {
                ""
            } else {
                json.optString("postMessage", safePost).trim().take(DiscordActivityBotService.MAX_POST_LENGTH)
            }
            val labelsArr = json.optJSONArray("slotLabels")
            val translatedSlots = slots.mapIndexed { idx, slot ->
                val translatedLabel = labelsArr?.optString(idx)?.trim()?.takeIf { it.isNotBlank() } ?: slot.label
                slot.copy(label = translatedLabel.take(60))
            }
            Result.success(
                TranslatedDiscordPost(
                    title = translatedTitle,
                    postMessage = translatedPost,
                    slots = translatedSlots
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Discord post translation timed out", e)
            Result.failure(IllegalStateException("Translation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Discord post translation failed", e)
            Result.failure(e)
        }
    }

    suspend fun translateText(
        sourceText: String,
        targetLanguage: AppLanguage
    ): Result<String> {
        val clean = sourceText.trim()
        if (clean.isBlank()) return Result.success("")
        return try {
            val prompt = """
                Translate the following Game of Thrones: Conquest alliance note or message into ${targetLanguage.englishName} (${targetLanguage.nativeName}).
                Keep player names, alliance tags, UTC times, and numbers intact.

                Text:
                $clean
            """.trimIndent()

            val rawJson = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Translation returned an empty response."))
            }
            val translated = JSONObject(rawJson).optString("translatedText", "").trim()
            if (translated.isBlank()) {
                Result.failure(IllegalStateException("Could not translate text."))
            } else {
                Result.success(translated)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Text translation timed out", e)
            Result.failure(IllegalStateException("Translation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Text translation failed", e)
            Result.failure(e)
        }
    }
}
