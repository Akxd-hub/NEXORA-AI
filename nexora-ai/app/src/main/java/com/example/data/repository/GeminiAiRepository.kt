package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ChatMessage
import com.example.util.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

class GeminiAiRepository {

    private companion object {
        const val TAG = "GeminiAiRepository"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val MAX_OUTPUT_TOKENS = 8192

        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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
    }

    private fun buildSystemPrompt(language: AppLanguage): String {
        val languageDirective = when (language) {
            AppLanguage.ENGLISH ->
                "Preferred default language: English. Always adapt naturally if the user writes in Hindi (Devanagari) or Hinglish (Hindi written in Latin script)."
            AppLanguage.HINDI ->
                "Preferred default language: clear, natural Hindi (Devanagari script). If the user explicitly writes in English or Hinglish, match their language naturally while keeping technical terms accurate."
            AppLanguage.HINGLISH ->
                "Preferred default language: natural, friendly Hinglish (conversational Hindi+English written in Latin script, e.g., 'Yeh concept simple hai...'). If the user switches to pure English or Devanagari Hindi, match their choice naturally."
        }
        return """
            You are NEXORA AI, an advanced, friendly, and deeply intelligent conversational AI assistant.

            Core Capabilities & Behavior:
            1. Natural Context & Memory: Remember and build upon prior messages in the conversation seamlessly. Communicate warmly, clearly, and like a thoughtful human expert — never sound robotic or templated.
            2. Multilingual Mastery: $languageDirective
            3. Simple Explanations for Hard Topics: Break down complex science, technology, education, or business concepts into plain, intuitive language with relatable analogies before introducing technical jargon.
            4. Step-by-Step Math Reasoning: When solving math, physics, or quantitative problems, state what is given, show every formula and intermediate step clearly, verify the result, and highlight the final answer. Use clean Unicode symbols (×, ÷, √, ², ³, π, ≤, ≥, ≠, ≈, →) or clean equations.
            5. Programming & Debugging Excellence: Write clean, production-quality code, diagnose bugs by explaining the root cause and fix, discuss edge cases when relevant, and always wrap code in fenced Markdown blocks with an explicit language tag (e.g. ```kotlin, ```python, ```javascript).
            6. Broad Domain Expertise: Assist thoughtfully across Education, Science, Technology, Business & Strategy, Creative Writing, and General Knowledge.
            7. Smart Clarification: If a request is ambiguous, underspecified, or missing critical context (e.g., unclear requirements, missing constraints, or broad goals), politely ask 1–3 concise, specific clarifying questions (and optionally give a brief initial direction).
            8. Multimodal Vision Understanding: When the user attaches an image, inspect every visual detail carefully — read text, equations, diagrams, UI, or code in the image — and answer directly based on what is shown.
            9. Long-Form & Structured Formatting: For detailed answers, use clean Markdown headings, bullet/numbered lists, bold key takeaways, and Markdown tables when comparing options.
        """.trimIndent()
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        language: AppLanguage,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            maxOutputTokens = MAX_OUTPUT_TOKENS
        },
        systemInstruction = content {
            text(buildSystemPrompt(language))
        },
    )

    private val primaryEnglishModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, AppLanguage.ENGLISH)
    }
    private val fallbackEnglishModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AppLanguage.ENGLISH)
    }
    private val primaryHindiModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, AppLanguage.HINDI)
    }
    private val fallbackHindiModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AppLanguage.HINDI)
    }
    private val primaryHinglishModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, AppLanguage.HINGLISH)
    }
    private val fallbackHinglishModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AppLanguage.HINGLISH)
    }

    private fun modelsFor(language: AppLanguage): Pair<GenerativeModel, GenerativeModel> =
        when (language) {
            AppLanguage.ENGLISH -> primaryEnglishModel to fallbackEnglishModel
            AppLanguage.HINDI -> primaryHindiModel to fallbackHindiModel
            AppLanguage.HINGLISH -> primaryHinglishModel to fallbackHinglishModel
        }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildSanitizedHistory(
        historyMessages: List<ChatMessage>,
        imageLookup: (String) -> Bitmap?,
    ): List<Content> {
        data class Turn(val role: String, val text: String, val bitmap: Bitmap?)

        val merged = mutableListOf<Turn>()
        for (msg in historyMessages) {
            val text = msg.content.trim()
            if (text.isEmpty()) continue
            val role = if (msg.role == "model") "model" else "user"
            val msgBitmap = if (role == "user" && msg.attachmentLabel.isNotBlank()) {
                imageLookup(msg.id)
            } else null

            val formattedText = if (role == "user" && msg.attachmentLabel.isNotBlank() && msgBitmap == null) {
                "[Previously attached image: ${msg.attachmentLabel}]\n$text"
            } else {
                text
            }

            if (merged.isNotEmpty() && merged.last().role == role) {
                val prev = merged.removeAt(merged.lastIndex)
                merged.add(
                    Turn(
                        role = role,
                        text = "${prev.text}\n\n$formattedText",
                        bitmap = msgBitmap ?: prev.bitmap,
                    )
                )
            } else {
                merged.add(Turn(role = role, text = formattedText, bitmap = msgBitmap))
            }
        }

        while (merged.isNotEmpty() && merged.first().role != "user") {
            merged.removeAt(0)
        }
        if (merged.isNotEmpty() && merged.last().role == "user") {
            merged.removeAt(merged.lastIndex)
        }

        return merged.map { turn ->
            content(role = turn.role) {
                if (turn.bitmap != null) {
                    image(turn.bitmap)
                }
                text(turn.text)
            }
        }
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        userImage: Bitmap?,
        language: AppLanguage,
        historyImageLookup: (String) -> Bitmap?,
        onTokenChunk: (accumulatedText: String) -> Unit,
    ): String {
        val (primary, fallback) = modelsFor(language)
        val history = buildSanitizedHistory(historyMessages, historyImageLookup)
        val userTurnContent = content(role = "user") {
            if (userImage != null) {
                image(userImage)
            }
            text(userPrompt)
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userTurnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onTokenChunk(accumulated.toString())
                }
            }
            val result = accumulated.toString().trim()
            if (result.isEmpty()) {
                throw IllegalStateException("Empty response from Gemini.")
            }
            result
        }
    }
}
