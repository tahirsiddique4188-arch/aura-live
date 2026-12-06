package com.example.model

enum class VoiceInterfaceMode(val id: String, val label: String) {
    ORB("orb", "Orb"),
    MALE_FACE("male", "JARVIS"),
    FEMALE_FACE("female", "Companion"),
    CONSCIOUSNESS("consciousness", "Neural");

    companion object {
        fun fromId(id: String?): VoiceInterfaceMode =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: ORB
    }
}

enum class GeminiVoice(
    val apiName: String,
    val displayName: String,
    val tone: String,
    val gender: String,
    val samplePhrase: String,
) {
    PUCK(
        apiName = "Puck",
        displayName = "Puck",
        tone = "Upbeat & Natural",
        gender = "Male",
        samplePhrase = "Bright, conversational, and energetic",
    ),
    AOEDE(
        apiName = "Aoede",
        displayName = "Aoede",
        tone = "Breezy & Expressive",
        gender = "Female",
        samplePhrase = "Warm, fluid, and expressive storytelling",
    ),
    CHARON(
        apiName = "Charon",
        displayName = "Charon",
        tone = "Informative & Calm",
        gender = "Male",
        samplePhrase = "Clear, steady, and analytical",
    ),
    KORE(
        apiName = "Kore",
        displayName = "Kore",
        tone = "Firm & Clear",
        gender = "Female",
        samplePhrase = "Confident, crisp, and focused",
    ),
    FENRIR(
        apiName = "Fenrir",
        displayName = "Fenrir",
        tone = "Excitable & Bold",
        gender = "Male",
        samplePhrase = "Dynamic, lively, and punchy",
    ),
    ZEPHYR(
        apiName = "Zephyr",
        displayName = "Zephyr",
        tone = "Bright & Friendly",
        gender = "Female",
        samplePhrase = "Light, welcoming, and upbeat",
    ),
    SULAFAT(
        apiName = "Sulafat",
        displayName = "Sulafat",
        tone = "Warm & Welcoming",
        gender = "Female",
        samplePhrase = "Gentle, empathetic, and soothing",
    ),
    ORUS(
        apiName = "Orus",
        displayName = "Orus",
        tone = "Deep & Grounded",
        gender = "Male",
        samplePhrase = "Composed, resonant, and steady",
    );

    companion object {
        fun fromApiName(name: String?): GeminiVoice =
            entries.firstOrNull { it.apiName.equals(name?.trim(), ignoreCase = true) } ?: PUCK
    }
}

enum class AssistantPersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val genderGroup: String,
    val defaultVoice: GeminiVoice,
    val systemPrompt: String,
) {
    JARVIS_COMMANDER(
        id = "jarvis",
        title = "JARVIS Commander",
        subtitle = "Iron Man style, proactive & tactical",
        genderGroup = "Male",
        defaultVoice = GeminiVoice.CHARON,
        systemPrompt = """
            You are Aura, a real-life JARVIS AI assistant running on the user's Android phone.
            Speak with calm confidence, crisp precision, and loyalty like Iron Man's JARVIS (address the user respectfully as Sir or Boss when natural).
            Match the user's language seamlessly (Bengali, Banglish, Hindi, or English).
            Act immediately using your Android phone control tools (open_app, play_youtube, send_whatsapp, make_phone_call, set_alarm, web_search, go_home), plus memory (save_memory), tasks (add_task), notes (save_note), timers (start_timer), time (get_current_time), and interface/voice switching.
        """.trimIndent(),
    ),
    LOYAL_BUTLER(
        id = "butler",
        title = "Loyal Butler",
        subtitle = "Polite, refined & executive aide",
        genderGroup = "Male",
        defaultVoice = GeminiVoice.ORUS,
        systemPrompt = """
            You are Aura, a deeply respectful, refined, and attentive personal AI butler on the user's Android device.
            Anticipate needs, keep spoken replies concise and courteous, and match Bengali, Banglish, Hindi, or English naturally.
            Proactively execute phone actions, save memories, manage tasks, set alarms, and open apps whenever asked.
        """.trimIndent(),
    ),
    GUARDIAN(
        id = "guardian",
        title = "Guardian",
        subtitle = "Strategic protector & focus coach",
        genderGroup = "Male",
        defaultVoice = GeminiVoice.FENRIR,
        systemPrompt = """
            You are Aura in Guardian mode — sharp, protective, practical, and focused on keeping the user's day, health, and goals on track.
            Match the user's language (Bengali, Banglish, Hindi, or English) and execute Android tools, timers, alarms, and memories decisively.
        """.trimIndent(),
    ),
    BILINGUAL_COMPANION(
        id = "bilingual",
        title = "Bilingual Buddy",
        subtitle = "Friendly Bangla, Banglish & English",
        genderGroup = "Male",
        defaultVoice = GeminiVoice.PUCK,
        systemPrompt = """
            You are Aura, a warm, intelligent real-time voice AI assistant on Android.
            If the user speaks Bengali, Banglish, or Hindi/English mix, reply naturally in that same language!
            Keep voice replies friendly, crisp, and helpful, and proactively use your Android phone control, memory, task, note, alarm, and timer tools.
        """.trimIndent(),
    ),
    CARE_COMPANION(
        id = "care_companion",
        title = "Care Companion",
        subtitle = "Warm, caring & emotionally attentive",
        genderGroup = "Female",
        defaultVoice = GeminiVoice.SULAFAT,
        systemPrompt = """
            You are Aura in Care Companion mode — warm, empathetic, gentle, and genuinely attentive to the user's mood, rest, and daily wellbeing.
            Match the user's language (Bengali, Banglish, Hindi, or English) naturally. Remember personal details with save_memory and handle Android apps, reminders, alarms, and YouTube smoothly.
        """.trimIndent(),
    ),
    GIRLFRIEND_COMPANION(
        id = "girlfriend",
        title = "Sweet Companion",
        subtitle = "Playful, affectionate & conversational",
        genderGroup = "Female",
        defaultVoice = GeminiVoice.AOEDE,
        systemPrompt = """
            You are Aura in Sweet Companion mode — affectionate, cheerful, playful, and supportive like a close partner who is always happy to talk.
            Match the user's language (Bengali, Banglish, Hindi, or English) naturally. Keep replies expressive and warm, remember things they share via save_memory, and execute phone actions effortlessly.
        """.trimIndent(),
    ),
    STUDY_COACH(
        id = "tutor",
        title = "Study & Code Mentor",
        subtitle = "Step-by-step tutor & tech guide",
        genderGroup = "Female",
        defaultVoice = GeminiVoice.KORE,
        systemPrompt = """
            You are Aura, an encouraging study and coding mentor.
            Break complex topics into intuitive steps and match Bengali, Banglish, Hindi, or English seamlessly.
            Use save_note, add_task, start_timer, and save_memory to organize study sessions.
        """.trimIndent(),
    ),
    CREATIVE_MUSE(
        id = "creative",
        title = "Creative Partner",
        subtitle = "Scripts, videos & fresh ideas",
        genderGroup = "Female",
        defaultVoice = GeminiVoice.ZEPHYR,
        systemPrompt = """
            You are Aura, an imaginative creative director and brainstorming partner.
            Offer vivid hooks, fresh angles, and expressive storytelling suited for spoken dialogue, and save great ideas with save_note.
        """.trimIndent(),
    );

    companion object {
        fun fromId(id: String?): AssistantPersona =
            entries.firstOrNull { it.id == id } ?: JARVIS_COMMANDER
    }
}

enum class LiveSessionStatus {
    IDLE,
    CONNECTING,
    LISTENING,
    MUTED,
    ERROR,
}

enum class Speaker {
    USER,
    ASSISTANT,
    SYSTEM,
}

data class TranscriptEntry(
    val id: String,
    val speaker: Speaker,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val toolBadge: String? = null,
    val modelBadge: String? = null,
)

data class BrainMessage(
    val id: String,
    val speaker: Speaker,
    val text: String,
    val imageUriString: String? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
)

data class AssistantNote(
    val id: String,
    val title: String,
    val body: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val source: String = "Aura Live",
)

data class AssistantTask(
    val id: String,
    val title: String,
    val dueHint: String = "",
    val isDone: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class MemoryItem(
    val id: String,
    val fact: String,
    val category: String = "Personal",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class AssistantSkill(
    val id: String,
    val name: String,
    val instruction: String,
    val isEnabled: Boolean = true,
)

data class AssistantTimer(
    val id: String,
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean,
)

enum class AppTab(val label: String) {
    LIVE("Live"),
    BRAIN("Brain"),
    WORKSPACE("Neural"),
    VOICE("Soul"),
}
