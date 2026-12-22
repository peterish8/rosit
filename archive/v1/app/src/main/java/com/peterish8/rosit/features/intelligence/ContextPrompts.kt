package com.peterish8.rosit.features.intelligence

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint

/** UI agent may provide this as RositSlots.homePrompt(memories). */
@Composable
fun ContextualHomePrompt(memories: List<MemoryRecord>, store: ContextPreferenceStore, onSelectMemory: (String) -> Unit) {
    var prompt by remember(memories) { mutableStateOf(ContextEngine.rank(memories, store.current()).firstOrNull()) }
    prompt?.let { suggestion ->
        // A small tinted card with an equal-width pair, so it never pushes the library off screen.
        Column(
            Modifier.fillMaxWidth()
                .background(RositTint.Home.container, RositShape.memoryCard)
                .padding(RositSpace.m),
            verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            Text(suggestion.question, style = MaterialTheme.typography.titleSmall, color = RositTheme.colors.ink)
            Text(suggestion.provenance, style = MaterialTheme.typography.bodySmall, color = RositTheme.colors.ink)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                RositSecondaryButton("Add a story", { onSelectMemory(suggestion.memoryId) }, Modifier.weight(1f))
                RositTextButton(
                    "Not now",
                    { store.dismiss(suggestion.key); prompt = ContextEngine.rank(memories, store.current()).firstOrNull() },
                    Modifier.weight(1f),
                )
            }
        }
    }
}

/** Save is called only with user-confirmed editable text; dismiss never touches the photo. */
@Composable
fun StoryBehindPhoto(initialStory: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(initialStory) { mutableStateOf(initialStory) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Story behind the photo", style = MaterialTheme.typography.titleMedium)
        androidx.compose.material3.OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("A few words (optional)") })
        RositSecondaryButton("Save story", { onSave(text.trim()) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        RositTextButton("Maybe later", onDismiss)
    }
}

/** Settings content for review, opt-out, explicit topic preferences, and a reversible reset. */
@Composable
fun WhatRositKnows(memories: List<MemoryRecord>, store: ContextPreferenceStore) {
    var prefs by remember { mutableStateOf(store.current()) }
    var topics by remember(prefs.preferredTopics) { mutableStateOf(prefs.preferredTopics.joinToString(", ")) }
    val suggestions = ContextEngine.rank(memories, prefs)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("What rosit knows", style = MaterialTheme.typography.titleMedium)
        RositSupportText(
            if (prefs.enabled) "Uses local memories and your topics; nothing is uploaded." else "Suggestions are off.",
        )
        RositSecondaryButton(if (prefs.enabled) "Turn suggestions off" else "Turn suggestions on", {
            prefs = prefs.copy(enabled = !prefs.enabled); store.update(prefs)
        }, Modifier.fillMaxWidth())
        androidx.compose.material3.OutlinedTextField(topics, { topics = it }, Modifier.fillMaxWidth(), label = { Text("Topics you want to remember (comma separated)") })
        RositSecondaryButton("Save topics", {
            prefs = prefs.copy(preferredTopics = topics.split(',').map(String::trim).filter(String::isNotEmpty).toSet()); store.update(prefs)
        }, Modifier.fillMaxWidth())
        suggestions.forEach { item ->
            Text(item.question)
            Text("${item.provenance} · ${item.score}", style = MaterialTheme.typography.bodySmall, color = RositTheme.colors.mutedInk)
            RositTextButton("Hide this memory", { prefs = prefs.copy(excludedMemoryIds = prefs.excludedMemoryIds + item.memoryId); store.update(prefs) })
        }
        memories.filter { it.id in prefs.excludedMemoryIds }.forEach { memory ->
            RositSelectionCard("Include ${memory.title?.takeIf(String::isNotBlank) ?: "memory from ${java.text.DateFormat.getDateInstance().format(java.util.Date(memory.eventDate))}"} again", false, {
                prefs = prefs.copy(excludedMemoryIds = prefs.excludedMemoryIds - memory.id); store.update(prefs)
            }, Modifier.fillMaxWidth())
        }
        memories.flatMap { it.people }.distinctBy { it.id }.forEach { person ->
            RositSelectionCard("Use ${person.name} in suggestions", person.id !in prefs.excludedPersonIds, { include ->
                prefs = prefs.copy(excludedPersonIds = if (include) prefs.excludedPersonIds - person.id else prefs.excludedPersonIds + person.id)
                store.update(prefs)
            }, Modifier.fillMaxWidth())
        }
        RositTextButton("Reset suggestion preferences", { store.reset(); prefs = store.current(); topics = "" })
    }
}
