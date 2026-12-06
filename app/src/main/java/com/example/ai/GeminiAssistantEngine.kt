package com.example.ai

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.model.AssistantNote
import com.example.model.AssistantPersona
import com.example.model.AssistantSkill
import com.example.model.AssistantTask
import com.example.model.BrainMessage
import com.example.model.GeminiVoice
import com.example.model.MemoryItem
import com.example.model.Speaker
import com.example.model.VoiceInterfaceMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Transcription
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "GeminiAssistantEngine"
private const val LIVE_PRIMARY_TIMEOUT_MS = 15_000L
private const val LIVE_FALLBACK_TIMEOUT_MS = 20_000L
private const val BRAIN_PRIMARY_TIMEOUT_MS = 22_000L
private const val BRAIN_FALLBACK_TIMEOUT_MS = 32_000L
private const val AUDIO_RELEASE_SETTLE_MS = 250L

private const val PRIMARY_LIVE_MODEL = "gemini-3.1-flash-live-preview"
private const val FALLBACK_LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"

private const val PRIMARY_BRAIN_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_BRAIN_MODEL = "gemini-3.5-flash-lite"

private const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
private const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:408|429|500|502|503|504)\\b")
private val HARD_AUTH_HTTP_STATUS_REGEX = Regex("\\b(?:401|403)\\b")
private val TRANSIENT_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "not found",
    "timeout",
    "timed out",
    "connection reset",
    "broken pipe",
    "socket",
    "websocket",
    "handshake",
    "eof",
    "closed",
    "internal",
    "network",
    "try again",
)

interface LiveToolCallbacks {
    fun onSaveNote(title: String, body: String)
    fun onAddTask(title: String, dueHint: String)
    fun onSaveMemory(fact: String, category: String)
    fun onStartTimer(label: String, seconds: Int)
    fun onSwitchVoice(voice: GeminiVoice)
    fun onSwitchInterfaceMode(mode: VoiceInterfaceMode)
    fun onOpenApp(appName: String): ActionResult
    fun onPlayYouTube(query: String): ActionResult
    fun onSendWhatsApp(phoneOrContact: String, message: String): ActionResult
    fun onMakePhoneCall(phoneNumber: String): ActionResult
    fun onSetAlarm(hour: Int, minute: Int, label: String): ActionResult
    fun onWebSearch(query: String): ActionResult
    fun onGoHome(): ActionResult
}

@OptIn(PublicPreviewAPI::class)
class GeminiAssistantEngine {

    private val sessionMutex = Mutex()

    @Volatile
    private var activeLiveSession: LiveSession? = null

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    private fun buildContextPrompt(
        basePrompt: String,
        memories: List<MemoryItem>,
        skills: List<AssistantSkill>,
        tasks: List<AssistantTask>,
        notes: List<AssistantNote>,
    ): String {
        val sb = StringBuilder(basePrompt)
        if (memories.isNotEmpty()) {
            sb.append("\n\nUSER MEMORIES (remember these naturally when speaking):\n")
            memories.take(20).forEach { m ->
                sb.append("- [").append(m.category).append("] ").append(m.fact).append('\n')
            }
        }
        val activeSkills = skills.filter { it.isEnabled }
        if (activeSkills.isNotEmpty()) {
            sb.append("\nACTIVE CUSTOM SKILLS:\n")
            activeSkills.forEach { s ->
                sb.append("- ").append(s.name).append(": ").append(s.instruction).append('\n')
            }
        }
        val pendingTasks = tasks.filter { !it.isDone }
        if (pendingTasks.isNotEmpty()) {
            sb.append("\nPENDING TASKS:\n")
            pendingTasks.take(10).forEach { t ->
                val due = if (t.dueHint.isNotBlank()) " (${t.dueHint})" else ""
                sb.append("- ").append(t.title).append(due).append('\n')
            }
        }
        if (notes.isNotEmpty()) {
            sb.append("\nRECENT NOTES:\n")
            notes.take(6).forEach { n ->
                sb.append("- ").append(n.title).append(": ").append(n.body.take(120)).append('\n')
            }
        }
        return sb.toString()
    }

    private fun createBrainModel(
        modelName: String,
        level: ThinkingLevel,
        systemText: String,
    ): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemText) },
        )

    @OptIn(PublicPreviewAPI::class)
    private fun createLiveModel(
        modelName: String,
        voice: GeminiVoice,
        persona: AssistantPersona,
        memories: List<MemoryItem>,
        skills: List<AssistantSkill>,
        tasks: List<AssistantTask>,
        notes: List<AssistantNote>,
    ): LiveGenerativeModel {
        val declarations = listOf(
            FunctionDeclaration(
                name = "open_app",
                description = "Open any installed Android app on the user's phone (e.g. Instagram, Facebook, YouTube, WhatsApp, Chrome, Settings, Spotify, Camera, Telegram, Maps).",
                parameters = mapOf(
                    "app_name" to Schema.string("Name of the app to open"),
                ),
            ),
            FunctionDeclaration(
                name = "play_youtube",
                description = "Open YouTube and search/play a specific song, video, or topic.",
                parameters = mapOf(
                    "query" to Schema.string("Video or song title to play on YouTube"),
                ),
            ),
            FunctionDeclaration(
                name = "send_whatsapp",
                description = "Open WhatsApp with a pre-filled message for a phone number or contact.",
                parameters = mapOf(
                    "recipient" to Schema.string("Phone number with country code or contact name"),
                    "message" to Schema.string("Message text to send on WhatsApp"),
                ),
            ),
            FunctionDeclaration(
                name = "make_phone_call",
                description = "Open the Android phone dialer with a phone number ready to call.",
                parameters = mapOf(
                    "phone_number" to Schema.string("Phone number to dial"),
                ),
            ),
            FunctionDeclaration(
                name = "set_alarm",
                description = "Set a real Android alarm on the phone.",
                parameters = mapOf(
                    "hour" to Schema.integer("Hour in 24-hour format (0 to 23)"),
                    "minute" to Schema.integer("Minute (0 to 59)"),
                    "label" to Schema.string("Alarm label or reminder text"),
                ),
            ),
            FunctionDeclaration(
                name = "web_search",
                description = "Search Google in the phone's browser for live info, news, or answers.",
                parameters = mapOf(
                    "query" to Schema.string("Search query"),
                ),
            ),
            FunctionDeclaration(
                name = "go_home",
                description = "Navigate the Android phone straight to the home screen.",
                parameters = emptyMap(),
            ),
            FunctionDeclaration(
                name = "save_memory",
                description = "Save a long-term personal memory about the user (name, preferences, work, likes, dislikes, goals).",
                parameters = mapOf(
                    "fact" to Schema.string("Clear concise fact to remember about the user"),
                    "category" to Schema.string("Short category like Personal, Preference, Work, Health, or Goal"),
                ),
            ),
            FunctionDeclaration(
                name = "add_task",
                description = "Add a to-do task or reminder to the user's Neural Workspace.",
                parameters = mapOf(
                    "title" to Schema.string("Task description"),
                    "due_hint" to Schema.string("Optional due time or day, e.g. Today 6 PM or Tomorrow"),
                ),
            ),
            FunctionDeclaration(
                name = "save_note",
                description = "Save a note or script into the user's Neural Workspace.",
                parameters = mapOf(
                    "title" to Schema.string("Short title for the note"),
                    "body" to Schema.string("Main content or details of the note"),
                ),
            ),
            FunctionDeclaration(
                name = "start_timer",
                description = "Start a countdown timer for the user.",
                parameters = mapOf(
                    "label" to Schema.string("Short label for the timer"),
                    "seconds" to Schema.integer("Total duration in seconds"),
                ),
            ),
            FunctionDeclaration(
                name = "get_current_time",
                description = "Get the current local date and time on the user's device.",
                parameters = emptyMap(),
            ),
            FunctionDeclaration(
                name = "switch_voice",
                description = "Switch the assistant voice to Puck, Aoede, Charon, Kore, Fenrir, Zephyr, Sulafat, or Orus.",
                parameters = mapOf(
                    "voice_name" to Schema.string("Target Gemini voice name"),
                ),
            ),
            FunctionDeclaration(
                name = "switch_interface_mode",
                description = "Switch visual interface mode between orb, male, female, or consciousness.",
                parameters = mapOf(
                    "mode" to Schema.string("One of: orb, male, female, consciousness"),
                ),
            ),
        )

        val fullSystemPrompt = buildContextPrompt(
            basePrompt = persona.systemPrompt,
            memories = memories,
            skills = skills,
            tasks = tasks,
            notes = notes,
        )

        return Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = modelName,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(voice.apiName))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            tools = listOf(Tool.functionDeclarations(declarations)),
            systemInstruction = content { text(fullSystemPrompt) },
        )
    }

    private fun isHardAuthFailure(e: Exception): Boolean {
        val message = buildErrorText(e)
        return HARD_AUTH_HTTP_STATUS_REGEX.containsMatchIn(message) &&
            ("api key" in message || "permission" in message || "unauthorized" in message)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) {
            return true
        }
        val message = buildErrorText(e)
        if (isHardAuthFailure(e)) {
            return false
        }
        if (e is ServerException) {
            return true
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_ERROR_PHRASES.any { phrase -> phrase in message }
    }

    private fun buildErrorText(e: Throwable): String {
        val sb = StringBuilder()
        var cur: Throwable? = e
        var depth = 0
        while (cur != null && depth < 4) {
            sb.append(' ').append(cur.javaClass.simpleName).append(' ').append(cur.message.orEmpty())
            cur = cur.cause
            depth++
        }
        return sb.toString().lowercase()
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(BRAIN_PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        delay(450L)
        return withTimeout(BRAIN_FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private data class LiveAttempt(
        val modelName: String,
        val timeoutMs: Long,
        val statusLabel: String,
        val delayBeforeMs: Long,
    )

    @OptIn(PublicPreviewAPI::class)
    @SuppressLint("MissingPermission")
    suspend fun startLiveConversation(
        voice: GeminiVoice,
        persona: AssistantPersona,
        memories: List<MemoryItem>,
        skills: List<AssistantSkill>,
        tasks: List<AssistantTask>,
        notes: List<AssistantNote>,
        toolCallbacks: LiveToolCallbacks,
        onTranscription: (input: Transcription?, output: Transcription?) -> Unit,
        onStatusUpdate: (String) -> Unit = {},
    ): String = sessionMutex.withLock {
        closeSessionInternal()
        stopSpeechPlayback()
        delay(AUDIO_RELEASE_SETTLE_MS)

        val functionHandler: (FunctionCallPart) -> FunctionResponsePart = { functionCall ->
            handleToolCall(functionCall, toolCallbacks)
        }

        val attempts = listOf(
            LiveAttempt(
                modelName = PRIMARY_LIVE_MODEL,
                timeoutMs = LIVE_PRIMARY_TIMEOUT_MS,
                statusLabel = "Connecting to Gemini Live server…",
                delayBeforeMs = 0L,
            ),
            LiveAttempt(
                modelName = FALLBACK_LIVE_MODEL,
                timeoutMs = LIVE_FALLBACK_TIMEOUT_MS,
                statusLabel = "Primary busy — switching to backup live server…",
                delayBeforeMs = 650L,
            ),
            LiveAttempt(
                modelName = FALLBACK_LIVE_MODEL,
                timeoutMs = LIVE_FALLBACK_TIMEOUT_MS,
                statusLabel = "Retrying live voice link…",
                delayBeforeMs = 1_100L,
            ),
        )

        var lastError: Exception? = null
        for ((index, attempt) in attempts.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (attempt.delayBeforeMs > 0L) {
                delay(attempt.delayBeforeMs)
            }
            onStatusUpdate(attempt.statusLabel)

            var pendingSession: LiveSession? = null
            try {
                val session = withTimeout(attempt.timeoutMs) {
                    createLiveModel(
                        modelName = attempt.modelName,
                        voice = voice,
                        persona = persona,
                        memories = memories,
                        skills = skills,
                        tasks = tasks,
                        notes = notes,
                    ).connect()
                }
                pendingSession = session
                session.startAudioConversation(functionHandler, onTranscription)
                activeLiveSession = session
                Log.i(TAG, "Gemini Live connected using ${attempt.modelName} (attempt ${index + 1})")
                return@withLock attempt.modelName
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Live attempt ${index + 1} (${attempt.modelName}) timed out", e)
                safeCloseQuietly(pendingSession)
            } catch (e: CancellationException) {
                safeCloseQuietly(pendingSession)
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Live attempt ${index + 1} (${attempt.modelName}) failed: ${e.message}", e)
                safeCloseQuietly(pendingSession)
                if (isHardAuthFailure(e)) {
                    throw e
                }
            }
        }

        throw lastError ?: IllegalStateException("Could not establish Gemini Live connection.")
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun safeCloseQuietly(session: LiveSession?) {
        if (session == null) return
        runCatching { session.stopAudioConversation() }
        runCatching { session.close() }
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun closeSessionInternal() {
        val session = activeLiveSession ?: return
        activeLiveSession = null
        safeCloseQuietly(session)
    }

    @OptIn(PublicPreviewAPI::class)
    private fun handleToolCall(
        functionCall: FunctionCallPart,
        callbacks: LiveToolCallbacks,
    ): FunctionResponsePart {
        fun jsonResponse(success: Boolean, message: String): FunctionResponsePart =
            FunctionResponsePart(
                functionCall.name,
                JsonObject(
                    mapOf(
                        "success" to JsonPrimitive(success),
                        "message" to JsonPrimitive(message),
                    )
                ),
            )

        return when (functionCall.name) {
            "open_app" -> {
                val appName = functionCall.args["app_name"]?.jsonPrimitive?.content.orEmpty()
                val res = callbacks.onOpenApp(appName)
                jsonResponse(res.success, res.message)
            }

            "play_youtube" -> {
                val query = functionCall.args["query"]?.jsonPrimitive?.content.orEmpty()
                val res = callbacks.onPlayYouTube(query)
                jsonResponse(res.success, res.message)
            }

            "send_whatsapp" -> {
                val recipient = functionCall.args["recipient"]?.jsonPrimitive?.content.orEmpty()
                val message = functionCall.args["message"]?.jsonPrimitive?.content.orEmpty()
                val res = callbacks.onSendWhatsApp(recipient, message)
                jsonResponse(res.success, res.message)
            }

            "make_phone_call" -> {
                val phone = functionCall.args["phone_number"]?.jsonPrimitive?.content.orEmpty()
                val res = callbacks.onMakePhoneCall(phone)
                jsonResponse(res.success, res.message)
            }

            "set_alarm" -> {
                val hour = functionCall.args["hour"]?.jsonPrimitive?.intOrNull ?: 7
                val minute = functionCall.args["minute"]?.jsonPrimitive?.intOrNull ?: 0
                val label = functionCall.args["label"]?.jsonPrimitive?.content ?: "Aura Alarm"
                val res = callbacks.onSetAlarm(hour, minute, label)
                jsonResponse(res.success, res.message)
            }

            "web_search" -> {
                val query = functionCall.args["query"]?.jsonPrimitive?.content.orEmpty()
                val res = callbacks.onWebSearch(query)
                jsonResponse(res.success, res.message)
            }

            "go_home" -> {
                val res = callbacks.onGoHome()
                jsonResponse(res.success, res.message)
            }

            "save_memory" -> {
                val fact = functionCall.args["fact"]?.jsonPrimitive?.content.orEmpty()
                val category = functionCall.args["category"]?.jsonPrimitive?.content ?: "Personal"
                if (fact.isNotBlank()) {
                    callbacks.onSaveMemory(fact, category)
                    jsonResponse(true, "Saved to long-term Neural Memory: $fact")
                } else {
                    jsonResponse(false, "Memory fact was empty.")
                }
            }

            "add_task" -> {
                val title = functionCall.args["title"]?.jsonPrimitive?.content.orEmpty()
                val due = functionCall.args["due_hint"]?.jsonPrimitive?.content.orEmpty()
                if (title.isNotBlank()) {
                    callbacks.onAddTask(title, due)
                    jsonResponse(true, "Added task '$title' to Neural Workspace.")
                } else {
                    jsonResponse(false, "Task title was empty.")
                }
            }

            "save_note" -> {
                val title = functionCall.args["title"]?.jsonPrimitive?.content ?: "Voice Note"
                val body = functionCall.args["body"]?.jsonPrimitive?.content ?: ""
                callbacks.onSaveNote(title, body)
                jsonResponse(true, "Saved note titled '$title' to Workspace.")
            }

            "start_timer" -> {
                val label = functionCall.args["label"]?.jsonPrimitive?.content ?: "Timer"
                val seconds = (functionCall.args["seconds"]?.jsonPrimitive?.intOrNull ?: 60)
                    .coerceIn(5, 86_400)
                callbacks.onStartTimer(label, seconds)
                jsonResponse(true, "Started $seconds second timer labeled '$label'.")
            }

            "get_current_time" -> {
                val formatted = SimpleDateFormat("EEEE, MMM d, yyyy 'at' h:mm a", Locale.getDefault())
                    .format(Date())
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(mapOf("current_time" to JsonPrimitive(formatted))),
                )
            }

            "switch_voice" -> {
                val requested = functionCall.args["voice_name"]?.jsonPrimitive?.content
                val target = GeminiVoice.fromApiName(requested)
                callbacks.onSwitchVoice(target)
                jsonResponse(true, "Voice preference updated to ${target.displayName}.")
            }

            "switch_interface_mode" -> {
                val requested = functionCall.args["mode"]?.jsonPrimitive?.content
                val mode = VoiceInterfaceMode.fromId(requested)
                callbacks.onSwitchInterfaceMode(mode)
                jsonResponse(true, "Switched interface mode to ${mode.label}.")
            }

            else -> jsonResponse(false, "Unknown function: ${functionCall.name}")
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun pauseMicKeepSession() = sessionMutex.withLock {
        runCatching { activeLiveSession?.stopAudioConversation() }
            .onFailure { Log.w(TAG, "Error pausing audio conversation", it) }
    }

    @OptIn(PublicPreviewAPI::class)
    @SuppressLint("MissingPermission")
    suspend fun resumeMicOnSession(
        toolCallbacks: LiveToolCallbacks,
        onTranscription: (input: Transcription?, output: Transcription?) -> Unit,
    ): Boolean = sessionMutex.withLock {
        val session = activeLiveSession ?: return@withLock false
        return@withLock try {
            session.startAudioConversation(
                { functionCall -> handleToolCall(functionCall, toolCallbacks) },
                onTranscription,
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Existing live session expired while muted; resetting for clean reconnect", e)
            closeSessionInternal()
            false
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun sendLiveContext(text: String, image: Bitmap? = null): Boolean {
        val session = activeLiveSession ?: return false
        val prompt = content("user") {
            if (image != null) {
                image(image)
            }
            if (text.isNotBlank()) {
                text(text)
            } else if (image != null) {
                text("Look closely at this camera photo and tell me what you see naturally.")
            }
        }
        session.send(content = prompt, turnComplete = true)
        return true
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun stopLiveConversation() = sessionMutex.withLock {
        closeSessionInternal()
    }

    suspend fun streamBrainReply(
        historyMessages: List<BrainMessage>,
        userText: String,
        image: Bitmap?,
        persona: AssistantPersona,
        memories: List<MemoryItem>,
        skills: List<AssistantSkill>,
        tasks: List<AssistantTask>,
        notes: List<AssistantNote>,
        onChunk: (String) -> Unit,
    ): String {
        val historyContent: List<Content> = historyMessages
            .filter { !it.isStreaming && it.text.isNotBlank() }
            .takeLast(16)
            .map { msg ->
                val role = if (msg.speaker == Speaker.USER) "user" else "model"
                content(role) { text(msg.text) }
            }

        val userTurn = content("user") {
            if (image != null) {
                image(image)
            }
            if (userText.isNotBlank()) {
                text(userText)
            } else if (image != null) {
                text("Analyze this image and explain key details clearly.")
            }
        }

        val systemText = buildContextPrompt(
            basePrompt = persona.systemPrompt,
            memories = memories,
            skills = skills,
            tasks = tasks,
            notes = notes,
        )

        val primary = createBrainModel(PRIMARY_BRAIN_MODEL, ThinkingLevel.LOW, systemText)
        val fallback = createBrainModel(FALLBACK_BRAIN_MODEL, ThinkingLevel.MINIMAL, systemText)

        return runWithFallback(primary = primary, fallback = fallback) { model ->
            val chat = model.startChat(history = historyContent)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userTurn).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun speakWithGeminiVoice(
        text: String,
        voice: GeminiVoice,
        styleHint: String = "warm, natural, conversational",
    ) {
        stopSpeechPlayback()
        val trimmed = text.trim().take(1200)
        if (trimmed.isEmpty()) return

        val ttsPrompt = content {
            text(text = trimmed)
        }

        val primaryTts = createTtsModel(PRIMARY_TTS_MODEL, voice)
        val fallbackTts = createTtsModel(FALLBACK_TTS_MODEL, voice)

        val response = runWithFallback(primary = primaryTts, fallback = fallbackTts) { model ->
            model.generateContent(ttsPrompt)
        }

        val audioBytes = response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
            ?.inlineData
            ?: throw IllegalStateException("No audio returned by Gemini Voice ($styleHint).")

        playWavOrPcmBytes(audioBytes)
    }

    private fun createTtsModel(modelName: String, voice: GeminiVoice): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(voice.apiName))
            },
        )

    private suspend fun playWavOrPcmBytes(rawBytes: ByteArray) = withContext(Dispatchers.IO) {
        if (rawBytes.size <= 44) return@withContext
        val isWav = rawBytes.size > 44 &&
            rawBytes[0] == 'R'.code.toByte() &&
            rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte()
        val pcmOffset = if (isWav) 44 else 0
        val pcmLength = rawBytes.size - pcmOffset
        if (pcmLength <= 0) return@withContext

        val sampleRate = 24_000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBuf)
            .build()

        activeAudioTrack = track
        try {
            track.play()
            var offset = pcmOffset
            val chunkSize = 4096
            while (offset < rawBytes.size) {
                currentCoroutineContext().ensureActive()
                val toWrite = minOf(chunkSize, rawBytes.size - offset)
                val written = track.write(rawBytes, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            track.stop()
        } finally {
            runCatching { track.release() }
            if (activeAudioTrack === track) {
                activeAudioTrack = null
            }
        }
    }

    fun stopSpeechPlayback() {
        val track = activeAudioTrack ?: return
        activeAudioTrack = null
        runCatching {
            track.pause()
            track.flush()
            track.stop()
        }
        runCatching { track.release() }
    }
}
