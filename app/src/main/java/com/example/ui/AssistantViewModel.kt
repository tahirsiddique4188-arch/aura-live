package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ActionResult
import com.example.ai.AndroidActionController
import com.example.ai.GeminiAssistantEngine
import com.example.ai.LiveToolCallbacks
import com.example.data.PreferencesRepository
import com.example.data.defaultSkills
import com.example.model.AppTab
import com.example.model.AssistantNote
import com.example.model.AssistantPersona
import com.example.model.AssistantSkill
import com.example.model.AssistantTask
import com.example.model.AssistantTimer
import com.example.model.BrainMessage
import com.example.model.GeminiVoice
import com.example.model.LiveSessionStatus
import com.example.model.MemoryItem
import com.example.model.Speaker
import com.example.model.TranscriptEntry
import com.example.model.VoiceInterfaceMode
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.Transcription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "AssistantViewModel"

data class AssistantUiState(
    val activeTab: AppTab = AppTab.LIVE,
    val interfaceMode: VoiceInterfaceMode = VoiceInterfaceMode.ORB,
    val isConsciousnessFullscreen: Boolean = false,
    val liveStatus: LiveSessionStatus = LiveSessionStatus.IDLE,
    val liveConnectionHint: String? = null,
    val activeLiveModelName: String? = null,
    val liveErrorMessage: String? = null,
    val isSpeakingWaveActive: Boolean = false,
    val selectedVoice: GeminiVoice = GeminiVoice.CHARON,
    val selectedPersona: AssistantPersona = AssistantPersona.JARVIS_COMMANDER,
    val isDarkTheme: Boolean = true,
    val transcripts: List<TranscriptEntry> = emptyList(),
    val liveDraftInput: String = "",
    val brainMessages: List<BrainMessage> = emptyList(),
    val brainDraftInput: String = "",
    val brainPendingImageUri: String? = null,
    val isBrainGenerating: Boolean = false,
    val brainErrorMessage: String? = null,
    val speakingMessageId: String? = null,
    val auditioningVoice: GeminiVoice? = null,
    val voicePreviewError: String? = null,
    val notes: List<AssistantNote> = emptyList(),
    val tasks: List<AssistantTask> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val skills: List<AssistantSkill> = defaultSkills(),
    val timers: List<AssistantTimer> = emptyList(),
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application.applicationContext)
    private val actionController = AndroidActionController(application.applicationContext)
    private val engine = GeminiAssistantEngine()

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var timerTickerJob: Job? = null
    private var speechJob: Job? = null
    private var brainJob: Job? = null
    private var liveConnectJob: Job? = null

    private var currentUserTranscriptId: String? = null
    private var currentAssistantTranscriptId: String? = null
    private val currentUserBuffer = StringBuilder()
    private val currentAssistantBuffer = StringBuilder()

    private fun appendSystemToolLog(badge: String, text: String) {
        _uiState.update { state ->
            state.copy(
                transcripts = state.transcripts + TranscriptEntry(
                    id = UUID.randomUUID().toString(),
                    speaker = Speaker.SYSTEM,
                    text = text,
                    toolBadge = badge,
                )
            )
        }
    }

    private val toolCallbacks = object : LiveToolCallbacks {
        override fun onSaveNote(title: String, body: String) {
            val note = AssistantNote(
                id = UUID.randomUUID().toString(),
                title = title,
                body = body,
                source = "Aura Live",
            )
            val updated = listOf(note) + _uiState.value.notes
            _uiState.update { it.copy(notes = updated) }
            viewModelScope.launch { prefsRepo.saveNotes(updated) }
            appendSystemToolLog("Note Saved", title)
        }

        override fun onAddTask(title: String, dueHint: String) {
            val task = AssistantTask(
                id = UUID.randomUUID().toString(),
                title = title,
                dueHint = dueHint,
            )
            val updated = listOf(task) + _uiState.value.tasks
            _uiState.update { it.copy(tasks = updated) }
            viewModelScope.launch { prefsRepo.saveTasks(updated) }
            appendSystemToolLog("Task Added", if (dueHint.isNotBlank()) "$title ($dueHint)" else title)
        }

        override fun onSaveMemory(fact: String, category: String) {
            val mem = MemoryItem(
                id = UUID.randomUUID().toString(),
                fact = fact,
                category = category,
            )
            val updated = listOf(mem) + _uiState.value.memories
            _uiState.update { it.copy(memories = updated) }
            viewModelScope.launch { prefsRepo.saveMemories(updated) }
            appendSystemToolLog("Neural Memory", fact)
        }

        override fun onStartTimer(label: String, seconds: Int) {
            val timer = AssistantTimer(
                id = UUID.randomUUID().toString(),
                label = label,
                totalSeconds = seconds,
                remainingSeconds = seconds,
                isRunning = true,
            )
            _uiState.update { state ->
                state.copy(timers = listOf(timer) + state.timers)
            }
            appendSystemToolLog("Live Timer", "$label (${formatSeconds(seconds)})")
            ensureTimerTickerRunning()
        }

        override fun onSwitchVoice(voice: GeminiVoice) {
            selectVoice(voice)
            appendSystemToolLog("Voice Switch", "${voice.displayName} (tap Reconnect to apply)")
        }

        override fun onSwitchInterfaceMode(mode: VoiceInterfaceMode) {
            selectInterfaceMode(mode)
            appendSystemToolLog("Interface Mode", "Switched to ${mode.label}")
        }

        override fun onOpenApp(appName: String): ActionResult {
            val res = actionController.openApp(appName)
            appendSystemToolLog("Phone Control", res.message)
            return res
        }

        override fun onPlayYouTube(query: String): ActionResult {
            val res = actionController.playYouTube(query)
            appendSystemToolLog("YouTube", res.message)
            return res
        }

        override fun onSendWhatsApp(phoneOrContact: String, message: String): ActionResult {
            val res = actionController.sendWhatsApp(phoneOrContact, message)
            appendSystemToolLog("WhatsApp", res.message)
            return res
        }

        override fun onMakePhoneCall(phoneNumber: String): ActionResult {
            val res = actionController.makePhoneCall(phoneNumber)
            appendSystemToolLog("Phone Call", res.message)
            return res
        }

        override fun onSetAlarm(hour: Int, minute: Int, label: String): ActionResult {
            val res = actionController.setAlarm(hour, minute, label)
            appendSystemToolLog("Alarm", res.message)
            return res
        }

        override fun onWebSearch(query: String): ActionResult {
            val res = actionController.webSearch(query)
            appendSystemToolLog("Web Search", res.message)
            return res
        }

        override fun onGoHome(): ActionResult {
            val res = actionController.goHome()
            appendSystemToolLog("System", res.message)
            return res
        }
    }

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        selectedVoice = prefs.selectedVoice,
                        selectedPersona = prefs.selectedPersona,
                        interfaceMode = prefs.interfaceMode,
                        isDarkTheme = prefs.isDarkTheme,
                        memories = prefs.memories,
                        skills = prefs.skills,
                        notes = prefs.notes,
                        tasks = prefs.tasks,
                    )
                }
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = getApplication<Application>()
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectInterfaceMode(mode: VoiceInterfaceMode) {
        if (mode == VoiceInterfaceMode.CONSCIOUSNESS) {
            _uiState.update {
                it.copy(
                    interfaceMode = mode,
                    isConsciousnessFullscreen = true,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    interfaceMode = mode,
                    isConsciousnessFullscreen = false,
                )
            }
        }
        viewModelScope.launch { prefsRepo.setInterfaceMode(mode) }
    }

    fun exitConsciousnessMode() {
        _uiState.update {
            it.copy(
                isConsciousnessFullscreen = false,
                interfaceMode = if (it.interfaceMode == VoiceInterfaceMode.CONSCIOUSNESS) {
                    VoiceInterfaceMode.ORB
                } else {
                    it.interfaceMode
                },
            )
        }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        viewModelScope.launch { prefsRepo.setDarkTheme(next) }
    }

    fun selectVoice(voice: GeminiVoice) {
        viewModelScope.launch { prefsRepo.setVoice(voice) }
        _uiState.update { it.copy(selectedVoice = voice, voicePreviewError = null) }
    }

    fun selectPersona(persona: AssistantPersona) {
        viewModelScope.launch {
            prefsRepo.setPersona(persona)
            prefsRepo.setVoice(persona.defaultVoice)
        }
        _uiState.update {
            it.copy(
                selectedPersona = persona,
                selectedVoice = persona.defaultVoice,
            )
        }
    }

    fun startLiveSession() {
        val currentStatus = _uiState.value.liveStatus
        if (currentStatus == LiveSessionStatus.CONNECTING || currentStatus == LiveSessionStatus.LISTENING) {
            return
        }
        launchLiveConnection()
    }

    fun reconnectLiveSession() {
        liveConnectJob?.cancel()
        launchLiveConnection()
    }

    private fun launchLiveConnection() {
        if (!isNetworkAvailable()) {
            _uiState.update {
                it.copy(
                    liveStatus = LiveSessionStatus.ERROR,
                    liveConnectionHint = null,
                    liveErrorMessage = "No internet connection detected. Turn on Wi-Fi or mobile data and retry.",
                )
            }
            return
        }

        liveConnectJob?.cancel()
        liveConnectJob = viewModelScope.launch {
            engine.stopSpeechPlayback()
            resetStreamingTranscriptBuffers()
            val snapshot = _uiState.value
            _uiState.update {
                it.copy(
                    liveStatus = LiveSessionStatus.CONNECTING,
                    liveConnectionHint = "Connecting to Gemini Live server…",
                    liveErrorMessage = null,
                    isSpeakingWaveActive = false,
                )
            }
            try {
                val modelUsed = engine.startLiveConversation(
                    voice = snapshot.selectedVoice,
                    persona = snapshot.selectedPersona,
                    memories = snapshot.memories,
                    skills = snapshot.skills,
                    tasks = snapshot.tasks,
                    notes = snapshot.notes,
                    toolCallbacks = toolCallbacks,
                    onTranscription = ::handleLiveTranscription,
                    onStatusUpdate = { hint ->
                        _uiState.update { it.copy(liveConnectionHint = hint) }
                    },
                )
                _uiState.update {
                    it.copy(
                        liveStatus = LiveSessionStatus.LISTENING,
                        liveConnectionHint = null,
                        activeLiveModelName = modelUsed,
                        liveErrorMessage = null,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Live connection timed out", e)
                _uiState.update {
                    it.copy(
                        liveStatus = LiveSessionStatus.ERROR,
                        liveConnectionHint = null,
                        liveErrorMessage = "Server took too long to respond. Tap the orb to retry.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Gemini Live session", e)
                _uiState.update {
                    it.copy(
                        liveStatus = LiveSessionStatus.ERROR,
                        liveConnectionHint = null,
                        liveErrorMessage = formatFriendlyLiveError(e),
                    )
                }
            }
        }
    }

    private fun formatFriendlyLiveError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower -> "App Check token refresh needed. Tap to reconnect."
            "quota" in lower || "429" in lower -> "Server is busy right now (rate limit). Wait a few seconds and retry."
            "timeout" in lower || "timed out" in lower -> "Connection timed out. Check your internet speed and retry."
            "unable to resolve host" in lower || "unknownhost" in lower -> "Cannot reach Google servers. Check your internet connection."
            raw.isNotBlank() -> raw
            else -> "Could not connect to Gemini Live server. Tap to retry."
        }
    }

    fun toggleMuteLiveSession() {
        val status = _uiState.value.liveStatus
        viewModelScope.launch {
            when (status) {
                LiveSessionStatus.LISTENING -> {
                    engine.pauseMicKeepSession()
                    _uiState.update {
                        it.copy(
                            liveStatus = LiveSessionStatus.MUTED,
                            isSpeakingWaveActive = false,
                        )
                    }
                }
                LiveSessionStatus.MUTED -> {
                    try {
                        val resumed = engine.resumeMicOnSession(toolCallbacks, ::handleLiveTranscription)
                        if (resumed) {
                            _uiState.update { it.copy(liveStatus = LiveSessionStatus.LISTENING) }
                        } else {
                            launchLiveConnection()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to resume microphone; reconnecting", e)
                        launchLiveConnection()
                    }
                }
                else -> Unit
            }
        }
    }

    fun stopLiveSession() {
        liveConnectJob?.cancel()
        liveConnectJob = null
        viewModelScope.launch {
            engine.stopLiveConversation()
            resetStreamingTranscriptBuffers()
            _uiState.update {
                it.copy(
                    liveStatus = LiveSessionStatus.IDLE,
                    liveConnectionHint = null,
                    activeLiveModelName = null,
                    liveErrorMessage = null,
                    isSpeakingWaveActive = false,
                )
            }
        }
    }

    fun updateLiveDraft(text: String) {
        _uiState.update { it.copy(liveDraftInput = text) }
    }

    fun sendLiveBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val sent = try {
                engine.sendLiveContext(
                    text = _uiState.value.liveDraftInput.trim(),
                    image = bitmap,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send camera frame", e)
                _uiState.update {
                    it.copy(liveErrorMessage = "Live connection dropped. Tap Reconnect to continue.")
                }
                false
            }
            if (sent) {
                val prompt = _uiState.value.liveDraftInput.trim()
                val label = if (prompt.isNotEmpty()) "$prompt [Camera Vision]" else "[Camera Vision Snapshot]"
                _uiState.update {
                    it.copy(
                        liveDraftInput = "",
                        transcripts = it.transcripts + TranscriptEntry(
                            id = UUID.randomUUID().toString(),
                            speaker = Speaker.USER,
                            text = label,
                        ),
                    )
                }
            }
        }
    }

    fun sendLiveTextOrImage(imageUri: Uri? = null) {
        val text = _uiState.value.liveDraftInput.trim()
        if (text.isEmpty() && imageUri == null) return

        viewModelScope.launch {
            val bitmap = imageUri?.let { decodeScaledBitmap(it) }
            val sent = try {
                engine.sendLiveContext(text, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inject live context", e)
                _uiState.update {
                    it.copy(liveErrorMessage = "Live connection dropped. Tap Reconnect to continue.")
                }
                false
            }

            if (sent) {
                val display = when {
                    text.isNotEmpty() && bitmap != null -> "$text [Photo attached]"
                    bitmap != null -> "[Photo shared with Gemini Live]"
                    else -> text
                }
                _uiState.update {
                    it.copy(
                        liveDraftInput = "",
                        transcripts = it.transcripts + TranscriptEntry(
                            id = UUID.randomUUID().toString(),
                            speaker = Speaker.USER,
                            text = display,
                        ),
                    )
                }
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun handleLiveTranscription(input: Transcription?, output: Transcription?) {
        val inputDelta = input?.text
        if (!inputDelta.isNullOrEmpty()) {
            finalizeAssistantTranscriptBuffer()
            currentUserBuffer.append(inputDelta)
            val entryId = currentUserTranscriptId ?: UUID.randomUUID().toString().also {
                currentUserTranscriptId = it
            }
            val currentText = currentUserBuffer.toString().trim()
            upsertTranscript(
                TranscriptEntry(
                    id = entryId,
                    speaker = Speaker.USER,
                    text = currentText,
                    isStreaming = true,
                )
            )
            _uiState.update { it.copy(isSpeakingWaveActive = true) }
        }

        val outputDelta = output?.text
        if (!outputDelta.isNullOrEmpty()) {
            finalizeUserTranscriptBuffer()
            currentAssistantBuffer.append(outputDelta)
            val entryId = currentAssistantTranscriptId ?: UUID.randomUUID().toString().also {
                currentAssistantTranscriptId = it
            }
            val currentText = currentAssistantBuffer.toString().trim()
            upsertTranscript(
                TranscriptEntry(
                    id = entryId,
                    speaker = Speaker.ASSISTANT,
                    text = currentText,
                    isStreaming = true,
                    modelBadge = _uiState.value.selectedVoice.displayName,
                )
            )
            _uiState.update { it.copy(isSpeakingWaveActive = true) }
        }
    }

    private fun upsertTranscript(entry: TranscriptEntry) {
        _uiState.update { state ->
            val index = state.transcripts.indexOfFirst { it.id == entry.id }
            val updated = if (index >= 0) {
                state.transcripts.toMutableList().apply { set(index, entry) }
            } else {
                state.transcripts + entry
            }
            state.copy(transcripts = updated)
        }
    }

    private fun finalizeUserTranscriptBuffer() {
        val id = currentUserTranscriptId ?: return
        currentUserTranscriptId = null
        currentUserBuffer.clear()
        _uiState.update { state ->
            state.copy(
                transcripts = state.transcripts.map {
                    if (it.id == id) it.copy(isStreaming = false) else it
                }
            )
        }
    }

    private fun finalizeAssistantTranscriptBuffer() {
        val id = currentAssistantTranscriptId ?: return
        currentAssistantTranscriptId = null
        currentAssistantBuffer.clear()
        _uiState.update { state ->
            state.copy(
                transcripts = state.transcripts.map {
                    if (it.id == id) it.copy(isStreaming = false) else it
                }
            )
        }
    }

    private fun resetStreamingTranscriptBuffers() {
        finalizeUserTranscriptBuffer()
        finalizeAssistantTranscriptBuffer()
    }

    fun clearTranscripts() {
        resetStreamingTranscriptBuffers()
        _uiState.update { it.copy(transcripts = emptyList()) }
    }

    // --- Brain Chat ---

    fun updateBrainDraft(text: String) {
        _uiState.update { it.copy(brainDraftInput = text) }
    }

    fun setBrainPendingImage(uri: Uri?) {
        _uiState.update { it.copy(brainPendingImageUri = uri?.toString()) }
    }

    fun sendBrainMessage(promptOverride: String? = null) {
        if (_uiState.value.isBrainGenerating) return
        if (!isNetworkAvailable()) {
            _uiState.update {
                it.copy(brainErrorMessage = "No internet connection. Please connect and try again.")
            }
            return
        }
        val text = (promptOverride ?: _uiState.value.brainDraftInput).trim()
        val imageUriString = if (promptOverride == null) _uiState.value.brainPendingImageUri else null
        if (text.isEmpty() && imageUriString == null) return

        val userMsg = BrainMessage(
            id = UUID.randomUUID().toString(),
            speaker = Speaker.USER,
            text = text.ifEmpty { "Analyze this photo" },
            imageUriString = imageUriString,
        )
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = BrainMessage(
            id = assistantMsgId,
            speaker = Speaker.ASSISTANT,
            text = "",
            isStreaming = true,
        )
        val snapshot = _uiState.value

        _uiState.update {
            it.copy(
                brainMessages = it.brainMessages + userMsg + assistantPlaceholder,
                brainDraftInput = if (promptOverride == null) "" else it.brainDraftInput,
                brainPendingImageUri = if (promptOverride == null) null else it.brainPendingImageUri,
                isBrainGenerating = true,
                brainErrorMessage = null,
            )
        }

        brainJob = viewModelScope.launch {
            try {
                val bitmap = imageUriString?.let { decodeScaledBitmap(Uri.parse(it)) }
                val fullReply = engine.streamBrainReply(
                    historyMessages = snapshot.brainMessages,
                    userText = text,
                    image = bitmap,
                    persona = snapshot.selectedPersona,
                    memories = snapshot.memories,
                    skills = snapshot.skills,
                    tasks = snapshot.tasks,
                    notes = snapshot.notes,
                ) { partial ->
                    _uiState.update { state ->
                        state.copy(
                            brainMessages = state.brainMessages.map { msg ->
                                if (msg.id == assistantMsgId) msg.copy(text = partial) else msg
                            }
                        )
                    }
                }

                if (fullReply.isBlank()) {
                    _uiState.update { state ->
                        state.copy(
                            brainMessages = state.brainMessages.filterNot { it.id == assistantMsgId },
                            isBrainGenerating = false,
                            brainErrorMessage = "Gemini Brain returned an empty response.",
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            brainMessages = state.brainMessages.map { msg ->
                                if (msg.id == assistantMsgId) {
                                    msg.copy(text = fullReply, isStreaming = false)
                                } else {
                                    msg
                                }
                            },
                            isBrainGenerating = false,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Brain timed out", e)
                _uiState.update { state ->
                    state.copy(
                        brainMessages = state.brainMessages.filterNot { it.id == assistantMsgId && it.text.isBlank() },
                        isBrainGenerating = false,
                        brainErrorMessage = "Gemini Brain timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Brain generation failed", e)
                _uiState.update { state ->
                    state.copy(
                        brainMessages = state.brainMessages.filterNot { it.id == assistantMsgId && it.text.isBlank() },
                        isBrainGenerating = false,
                        brainErrorMessage = e.localizedMessage ?: "Failed to reach Gemini Brain.",
                    )
                }
            }
        }
    }

    fun speakBrainMessage(message: BrainMessage) {
        if (_uiState.value.speakingMessageId == message.id) {
            stopSpeech()
            return
        }
        speechJob?.cancel()
        speechJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    speakingMessageId = message.id,
                    voicePreviewError = null,
                )
            }
            try {
                engine.speakWithGeminiVoice(
                    text = message.text,
                    voice = _uiState.value.selectedVoice,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to speak message with Gemini Voice", e)
                _uiState.update {
                    it.copy(
                        brainErrorMessage = e.localizedMessage ?: "Could not synthesize speech.",
                    )
                }
            } finally {
                _uiState.update { it.copy(speakingMessageId = null) }
            }
        }
    }

    fun previewGeminiVoice(voice: GeminiVoice) {
        selectVoice(voice)
        if (_uiState.value.auditioningVoice == voice) {
            stopSpeech()
            return
        }
        speechJob?.cancel()
        speechJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    auditioningVoice = voice,
                    voicePreviewError = null,
                )
            }
            try {
                engine.speakWithGeminiVoice(
                    text = "Hi! I'm ${voice.displayName}, your Aura Live assistant. Ready whenever you want to talk.",
                    voice = voice,
                    styleHint = voice.tone,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to preview voice ${voice.apiName}", e)
                _uiState.update {
                    it.copy(
                        voicePreviewError = e.localizedMessage ?: "Could not play voice preview.",
                    )
                }
            } finally {
                _uiState.update { it.copy(auditioningVoice = null) }
            }
        }
    }

    fun stopSpeech() {
        speechJob?.cancel()
        engine.stopSpeechPlayback()
        _uiState.update {
            it.copy(
                speakingMessageId = null,
                auditioningVoice = null,
            )
        }
    }

    fun clearBrainChat() {
        brainJob?.cancel()
        _uiState.update {
            it.copy(
                brainMessages = emptyList(),
                isBrainGenerating = false,
                brainErrorMessage = null,
            )
        }
    }

    // --- Neural Memory, Custom Skills, Tasks, Notes & Timers ---

    fun addManualMemory(fact: String, category: String) {
        if (fact.isBlank()) return
        val mem = MemoryItem(
            id = UUID.randomUUID().toString(),
            fact = fact.trim(),
            category = category.ifBlank { "Personal" },
        )
        val updated = listOf(mem) + _uiState.value.memories
        _uiState.update { it.copy(memories = updated) }
        viewModelScope.launch { prefsRepo.saveMemories(updated) }
    }

    fun deleteMemory(memoryId: String) {
        val updated = _uiState.value.memories.filterNot { it.id == memoryId }
        _uiState.update { it.copy(memories = updated) }
        viewModelScope.launch { prefsRepo.saveMemories(updated) }
    }

    fun addCustomSkill(name: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        val skill = AssistantSkill(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            instruction = instruction.trim(),
            isEnabled = true,
        )
        val updated = listOf(skill) + _uiState.value.skills
        _uiState.update { it.copy(skills = updated) }
        viewModelScope.launch { prefsRepo.saveSkills(updated) }
    }

    fun toggleSkill(skillId: String) {
        val updated = _uiState.value.skills.map {
            if (it.id == skillId) it.copy(isEnabled = !it.isEnabled) else it
        }
        _uiState.update { it.copy(skills = updated) }
        viewModelScope.launch { prefsRepo.saveSkills(updated) }
    }

    fun deleteSkill(skillId: String) {
        val updated = _uiState.value.skills.filterNot { it.id == skillId }
        _uiState.update { it.copy(skills = updated) }
        viewModelScope.launch { prefsRepo.saveSkills(updated) }
    }

    fun addManualTask(title: String, dueHint: String) {
        if (title.isBlank()) return
        val task = AssistantTask(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            dueHint = dueHint.trim(),
        )
        val updated = listOf(task) + _uiState.value.tasks
        _uiState.update { it.copy(tasks = updated) }
        viewModelScope.launch { prefsRepo.saveTasks(updated) }
    }

    fun toggleTaskDone(taskId: String) {
        val updated = _uiState.value.tasks.map {
            if (it.id == taskId) it.copy(isDone = !it.isDone) else it
        }
        _uiState.update { it.copy(tasks = updated) }
        viewModelScope.launch { prefsRepo.saveTasks(updated) }
    }

    fun deleteTask(taskId: String) {
        val updated = _uiState.value.tasks.filterNot { it.id == taskId }
        _uiState.update { it.copy(tasks = updated) }
        viewModelScope.launch { prefsRepo.saveTasks(updated) }
    }

    fun addManualNote(title: String, body: String) {
        if (title.isBlank() && body.isBlank()) return
        val note = AssistantNote(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Quick Note" },
            body = body.trim(),
            source = "Manual",
        )
        val updated = listOf(note) + _uiState.value.notes
        _uiState.update { it.copy(notes = updated) }
        viewModelScope.launch { prefsRepo.saveNotes(updated) }
    }

    fun deleteNote(noteId: String) {
        val updated = _uiState.value.notes.filterNot { it.id == noteId }
        _uiState.update { it.copy(notes = updated) }
        viewModelScope.launch { prefsRepo.saveNotes(updated) }
    }

    fun addManualTimer(label: String, seconds: Int) {
        val safeSeconds = seconds.coerceIn(5, 86_400)
        val timer = AssistantTimer(
            id = UUID.randomUUID().toString(),
            label = label.ifBlank { "Focus Timer" },
            totalSeconds = safeSeconds,
            remainingSeconds = safeSeconds,
            isRunning = true,
        )
        _uiState.update { it.copy(timers = listOf(timer) + it.timers) }
        ensureTimerTickerRunning()
    }

    fun toggleTimer(timerId: String) {
        _uiState.update { state ->
            state.copy(
                timers = state.timers.map { timer ->
                    if (timer.id == timerId) {
                        val shouldRun = !timer.isRunning && timer.remainingSeconds > 0
                        timer.copy(isRunning = shouldRun)
                    } else {
                        timer
                    }
                }
            )
        }
        ensureTimerTickerRunning()
    }

    fun removeTimer(timerId: String) {
        _uiState.update { state ->
            state.copy(timers = state.timers.filterNot { it.id == timerId })
        }
    }

    private fun ensureTimerTickerRunning() {
        if (timerTickerJob?.isActive == true) return
        timerTickerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                var anyRunning = false
                _uiState.update { state ->
                    val updated = state.timers.map { timer ->
                        if (timer.isRunning && timer.remainingSeconds > 0) {
                            val next = timer.remainingSeconds - 1
                            if (next > 0) anyRunning = true
                            timer.copy(
                                remainingSeconds = next,
                                isRunning = next > 0,
                            )
                        } else {
                            timer
                        }
                    }
                    state.copy(timers = updated)
                }
                if (!anyRunning) break
            }
        }
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun formatSeconds(total: Int): String {
        val mins = total / 60
        val secs = total % 60
        return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }

    override fun onCleared() {
        super.onCleared()
        liveConnectJob?.cancel()
        engine.stopSpeechPlayback()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            engine.stopLiveConversation()
        }
    }
}
