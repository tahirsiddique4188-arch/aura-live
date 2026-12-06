package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AssistantNote
import com.example.model.AssistantPersona
import com.example.model.AssistantSkill
import com.example.model.AssistantTask
import com.example.model.GeminiVoice
import com.example.model.MemoryItem
import com.example.model.VoiceInterfaceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.auraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_live_prefs")

data class UserPreferences(
    val selectedVoice: GeminiVoice = GeminiVoice.CHARON,
    val selectedPersona: AssistantPersona = AssistantPersona.JARVIS_COMMANDER,
    val interfaceMode: VoiceInterfaceMode = VoiceInterfaceMode.ORB,
    val isDarkTheme: Boolean = true,
    val memories: List<MemoryItem> = emptyList(),
    val skills: List<AssistantSkill> = defaultSkills(),
    val notes: List<AssistantNote> = emptyList(),
    val tasks: List<AssistantTask> = emptyList(),
)

fun defaultSkills(): List<AssistantSkill> = listOf(
    AssistantSkill(
        id = "skill_phone_control",
        name = "Hands-Free Phone Control",
        instruction = "When asked to open any app (Instagram, Facebook, YouTube, WhatsApp, Chrome, Settings, etc.), play a song/video on YouTube, call someone, send a WhatsApp message, set an alarm, or go home, execute the matching tool immediately and confirm concisely.",
        isEnabled = true,
    ),
    AssistantSkill(
        id = "skill_daily_briefing",
        name = "Daily & Evening Briefing",
        instruction = "When asked for a morning/evening briefing or today's update, check current time, summarize pending tasks and saved notes, and give a crisp encouraging plan.",
        isEnabled = true,
    ),
    AssistantSkill(
        id = "skill_smart_memory",
        name = "Auto Personal Memory",
        instruction = "Whenever the user shares their name, favorite things, dislikes, work, or important personal facts, automatically save them using save_memory so you remember them in future conversations.",
        isEnabled = true,
    ),
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val VOICE = stringPreferencesKey("selected_voice")
        val PERSONA = stringPreferencesKey("selected_persona")
        val INTERFACE_MODE = stringPreferencesKey("interface_mode")
        val DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val MEMORIES_JSON = stringPreferencesKey("memories_json")
        val SKILLS_JSON = stringPreferencesKey("skills_json")
        val NOTES_JSON = stringPreferencesKey("notes_json")
        val TASKS_JSON = stringPreferencesKey("tasks_json")
    }

    val preferences: Flow<UserPreferences> = context.auraDataStore.data.map { prefs ->
        UserPreferences(
            selectedVoice = GeminiVoice.fromApiName(prefs[Keys.VOICE]),
            selectedPersona = AssistantPersona.fromId(prefs[Keys.PERSONA]),
            interfaceMode = VoiceInterfaceMode.fromId(prefs[Keys.INTERFACE_MODE]),
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            memories = decodeMemories(prefs[Keys.MEMORIES_JSON]),
            skills = prefs[Keys.SKILLS_JSON]?.let(::decodeSkills) ?: defaultSkills(),
            notes = decodeNotes(prefs[Keys.NOTES_JSON]),
            tasks = decodeTasks(prefs[Keys.TASKS_JSON]),
        )
    }

    suspend fun setVoice(voice: GeminiVoice) {
        context.auraDataStore.edit { it[Keys.VOICE] = voice.apiName }
    }

    suspend fun setPersona(persona: AssistantPersona) {
        context.auraDataStore.edit { it[Keys.PERSONA] = persona.id }
    }

    suspend fun setInterfaceMode(mode: VoiceInterfaceMode) {
        context.auraDataStore.edit { it[Keys.INTERFACE_MODE] = mode.id }
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.auraDataStore.edit { it[Keys.DARK_THEME] = isDark }
    }

    suspend fun saveMemories(memories: List<MemoryItem>) {
        context.auraDataStore.edit { it[Keys.MEMORIES_JSON] = encodeMemories(memories) }
    }

    suspend fun saveSkills(skills: List<AssistantSkill>) {
        context.auraDataStore.edit { it[Keys.SKILLS_JSON] = encodeSkills(skills) }
    }

    suspend fun saveNotes(notes: List<AssistantNote>) {
        context.auraDataStore.edit { it[Keys.NOTES_JSON] = encodeNotes(notes) }
    }

    suspend fun saveTasks(tasks: List<AssistantTask>) {
        context.auraDataStore.edit { it[Keys.TASKS_JSON] = encodeTasks(tasks) }
    }

    private fun encodeMemories(list: List<MemoryItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("fact", item.fact)
                    .put("category", item.category)
                    .put("createdAtMillis", item.createdAtMillis)
            )
        }
        return arr.toString()
    }

    private fun decodeMemories(raw: String?): List<MemoryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MemoryItem(
                            id = o.optString("id"),
                            fact = o.optString("fact"),
                            category = o.optString("category", "Personal"),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSkills(list: List<AssistantSkill>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("instruction", item.instruction)
                    .put("isEnabled", item.isEnabled)
            )
        }
        return arr.toString()
    }

    private fun decodeSkills(raw: String): List<AssistantSkill> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AssistantSkill(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            instruction = o.optString("instruction"),
                            isEnabled = o.optBoolean("isEnabled", true),
                        )
                    )
                }
            }
        }.getOrDefault(defaultSkills())
    }

    private fun encodeNotes(list: List<AssistantNote>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("body", item.body)
                    .put("createdAtMillis", item.createdAtMillis)
                    .put("source", item.source)
            )
        }
        return arr.toString()
    }

    private fun decodeNotes(raw: String?): List<AssistantNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AssistantNote(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                            source = o.optString("source", "Aura Live"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeTasks(list: List<AssistantTask>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("dueHint", item.dueHint)
                    .put("isDone", item.isDone)
                    .put("createdAtMillis", item.createdAtMillis)
            )
        }
        return arr.toString()
    }

    private fun decodeTasks(raw: String?): List<AssistantTask> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AssistantTask(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            dueHint = o.optString("dueHint"),
                            isDone = o.optBoolean("isDone", false),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
