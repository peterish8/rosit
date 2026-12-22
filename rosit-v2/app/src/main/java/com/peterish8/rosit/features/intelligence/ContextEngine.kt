package com.peterish8.rosit.features.intelligence

import android.content.Context
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.ResurfacingExclusionStore
import com.peterish8.rosit.data.ResurfacingExclusions
import java.text.Normalizer
import java.time.Instant
import java.time.MonthDay
import java.time.ZoneId
import java.util.Locale

/** A deliberately small, explainable local ranking model. It never infers relationships. */
data class ContextPreferences(
    val enabled: Boolean = true,
    val dismissedPromptKeys: Set<String> = emptySet(),
    val excludedMemoryIds: Set<String> = emptySet(),
    val excludedPersonIds: Set<String> = emptySet(),
    val excludedDays: Set<MonthDay> = emptySet(),
    val preferredTopics: Set<String> = emptySet(),
)

data class ContextSuggestion(val key: String, val question: String, val memoryId: String, val score: Int, val provenance: String)

object ContextEngine {
    fun rank(memories: List<MemoryRecord>, preferences: ContextPreferences, zone: ZoneId = ZoneId.systemDefault()): List<ContextSuggestion> {
        if (!preferences.enabled) return emptyList()
        return memories.asSequence()
            .filter {
                it.trashedAt == null && it.id !in preferences.excludedMemoryIds &&
                    MonthDay.from(Instant.ofEpochMilli(it.eventDate).atZone(zone).toLocalDate()) !in preferences.excludedDays
            }
            .mapNotNull { memory ->
                val people = memory.people.filter { it.id !in preferences.excludedPersonIds }
                val searchable = normalize(listOfNotNull(memory.title, memory.body, memory.story).joinToString(" "))
                val matchedTopic = preferences.preferredTopics.map(::normalize).firstOrNull { it.isNotBlank() && searchable.contains(it) }
                val question = when {
                    memory.assets.any { it.mimeType.startsWith("image/") } && memory.story.isNullOrBlank() -> "What would you like to remember about this photo?"
                    people.isNotEmpty() && memory.story.isNullOrBlank() -> "What made this moment with ${people.first().name} special?"
                    memory.body.isNullOrBlank() && memory.story.isNullOrBlank() && !memory.title.isNullOrBlank() -> "What happened around ‘${memory.title}’?"
                    else -> null
                } ?: return@mapNotNull null
                val key = "${memory.id}:${if (people.isNotEmpty()) people.first().id else "memory"}"
                if (key in preferences.dismissedPromptKeys) return@mapNotNull null
                val score = (if (matchedTopic != null) 30 else 0) + (if (memory.favorite) 10 else 0) + (if (memory.assets.any { it.mimeType.startsWith("image/") }) 5 else 0)
                ContextSuggestion(key, question, memory.id, score, buildString {
                    append(if (matchedTopic != null) "Matches a topic you chose" else "Based on this saved memory")
                    if (people.isNotEmpty()) append(" and a person you saved")
                })
            }.sortedWith(compareByDescending<ContextSuggestion> { it.score }.thenBy { it.key })
            .toList()
    }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
}

/** Persisted separately from memory content; all exclusion and dismiss controls are explicit. */
class ContextPreferenceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(ResurfacingExclusionStore.PREFERENCES, Context.MODE_PRIVATE)
    private val exclusions = ResurfacingExclusionStore(context)
    @Synchronized fun current(): ContextPreferences {
        val hidden = exclusions.current()
        return ContextPreferences(
            enabled = prefs.getBoolean("enabled", true),
            dismissedPromptKeys = prefs.getStringSet("dismissed", emptySet()).orEmpty().toSet(),
            excludedMemoryIds = hidden.memoryIds,
            excludedPersonIds = hidden.personIds,
            excludedDays = hidden.days,
            preferredTopics = prefs.getStringSet("topics", emptySet()).orEmpty().toSet(),
        )
    }
    @Synchronized fun update(value: ContextPreferences) {
        exclusions.update(ResurfacingExclusions(value.excludedMemoryIds, value.excludedPersonIds, value.excludedDays))
        prefs.edit().putBoolean("enabled", value.enabled).putStringSet("dismissed", value.dismissedPromptKeys)
            .putStringSet("topics", value.preferredTopics).apply()
    }
    fun dismiss(key: String) = update(current().let { it.copy(dismissedPromptKeys = it.dismissedPromptKeys + key) })
    fun reset() = update(ContextPreferences())
}
