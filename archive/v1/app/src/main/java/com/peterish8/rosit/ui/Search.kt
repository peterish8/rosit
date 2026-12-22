package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

@Composable
fun SearchScreen(state: LibraryState, viewModel: LibraryViewModel, onBack: () -> Unit, onMemory: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    val selection = LocalSelection.current
    // Keyed on the library snapshot too, so edits and removals refresh visible results.
    var retry by rememberSaveable { mutableStateOf(0) }
    val results by produceState<SearchResult>(SearchResult.Loading, query, favorites, state.memories, retry) {
        value = if (query.isBlank()) {
            if (favorites) SearchResult.Found(state.memories.filter { it.favorite }) else SearchResult.Prompt
        } else {
            value = SearchResult.Loading
            delay(200)
            try {
                SearchResult.Found(viewModel.search(query).filter { !favorites || it.favorite })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SearchResult.Failed
            }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item {
            if (selection?.active == true) {
                SelectionTopBar(selection)
            } else {
                RositHeader("Search", RositTint.Utility, RositIcons.Search, onBack = onBack, info = InfoTopic.Search)
                RositTextField(query, { query = it }, "Words, people or tags", Modifier.fillMaxWidth(), singleLine = true)
                RositSelectionCard("Favourites only", favorites, { favorites = it })
            }
        }
        val found = (results as? SearchResult.Found)?.memories
        item {
            Text(
                when {
                    results is SearchResult.Loading -> "Searching..."
                    results is SearchResult.Failed -> "Search could not be completed. Try again."
                    found == null -> "Search your titles, notes, stories, transcripts, people and tags."
                    found.isEmpty() && query.isBlank() -> "No favourites yet. Tap a heart to keep one close."
                    found.isEmpty() -> "Nothing found. Try another word."
                    else -> "${found.size} found"
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (results is SearchResult.Failed) {
            item { RositTextButton("Retry search", { retry++ }) }
        }
        items(found.orEmpty(), key = { it.id }) { memory ->
            MemoryItem(memory, { onMemory(memory.id) }, { viewModel.setFavorite(memory.id, it) }, selectable = true)
        }
    }
}

private sealed interface SearchResult {
    data object Prompt : SearchResult
    data object Loading : SearchResult
    data object Failed : SearchResult
    data class Found(val memories: List<MemoryRecord>) : SearchResult
}
