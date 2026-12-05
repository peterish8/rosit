package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.MemoryCard
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSpace

@Composable
fun NotesScreen(
    state: LibraryState,
    onWrite: () -> Unit,
    onDraft: (draftId: String) -> Unit,
    onMemory: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
) {
    val notes = state.memories.filter { !it.body.isNullOrBlank() || it.kind == MemoryKind.Note }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item { ScreenHeader("Notes") }
        if (notes.isNotEmpty() || state.drafts.isNotEmpty()) {
            item { RositPrimaryButton("Write a note", onWrite, Modifier.fillMaxWidth()) }
        }
        if (state.drafts.isNotEmpty()) {
            item { SectionTitle("Unfinished drafts") }
            items(state.drafts, key = { "draft-" + it.draft.id }) { recovered ->
                val draft = recovered.draft
                MemoryCard(
                    title = draft.title ?: draft.body?.lineSequence()?.firstOrNull()?.take(60) ?: "Untitled draft",
                    metadata = draft.eventDate.displayDate(),
                    typeLabel = if (draft.id.startsWith(EDIT_DRAFT_PREFIX)) "Unsaved edit" else "Draft",
                    onClick = { onDraft(draft.id) },
                )
            }
        }
        if (notes.isEmpty() && state.drafts.isEmpty() && !state.loading) {
            item { RositEmptyState("A quiet page", "Write a few words to keep.", "Write a note", onWrite) }
        } else if (notes.isNotEmpty()) {
            item { SectionTitle("Saved") }
            items(notes, key = { it.id }) { memory ->
                MemoryItem(memory, { onMemory(memory.id) }, { onFavorite(memory.id, it) })
            }
        }
    }
}
