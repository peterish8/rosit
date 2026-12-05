package com.peterish8.rosit.design.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.BucketCard
import com.peterish8.rosit.design.MemoryCard
import com.peterish8.rosit.design.RositDestination
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositEnvelope
import com.peterish8.rosit.design.RositErrorState
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositHaptic
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositNavigationBar
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSuccessState
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositWordmark
import com.peterish8.rosit.design.contrastRatio
import com.peterish8.rosit.design.rememberRositHaptics
import com.peterish8.rosit.design.rememberSystemReducedMotion
import com.peterish8.rosit.design.withTamilFallback
import java.util.Locale

// Sample content lives only in the debug source set.
private const val LONG_TEXT =
    "The afternoon we got completely lost looking for the tiny bakery and found a better one"
private const val MIXED_TEXT = "அம்மாவின் filter coffee, a rainy Sunday morning · மழை நாள்"

@Composable
fun Playground() {
    val systemDark = isSystemInDarkTheme()
    val systemReduced = rememberSystemReducedMotion()
    var dark by rememberSaveable { mutableStateOf(systemDark) }
    var reduced by rememberSaveable { mutableStateOf(systemReduced) }
    var largeText by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current

    CompositionLocalProvider(
        LocalDensity provides Density(density.density, if (largeText) 2f else density.fontScale),
    ) {
        RositTheme(darkTheme = dark, reducedMotion = reduced) {
            PlaygroundContent {
                RositSelectionCard("Midnight Letters", dark, { dark = it })
                RositSelectionCard("Reduced motion", reduced, { reduced = it })
                RositSelectionCard("200% text", largeText, { largeText = it })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wrapping(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
        verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
    ) { content() }
}

private fun LazyListScope.section(title: String) {
    item {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = RositSpace.l).semantics { heading() },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlaygroundContent(toggles: @Composable () -> Unit) {
    var destination by rememberSaveable { mutableStateOf(RositDestination.Home) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var envelopeOpen by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(true) }
    var favorite by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberRositHaptics()
    val colors = RositTheme.colors

    Scaffold(
        containerColor = colors.canvas,
        contentColor = colors.ink,
        bottomBar = { RositNavigationBar(destination, { destination = it }) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { sheet = true },
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ) { Icon(painterResource(RositIcons.Add), contentDescription = "Add memory") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("playground"),
            contentPadding = PaddingValues(RositSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            item { RositWordmark() }
            item { Wrapping(toggles) }

            section("Keepsakes")
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    RositEnvelope(envelopeOpen, Modifier.widthIn(max = 320.dp).fillMaxWidth())
                    RositTextButton(
                        if (envelopeOpen) "Seal envelope" else "Open envelope",
                        { envelopeOpen = !envelopeOpen },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.m)) {
                        RositFlower(Modifier.size(32.dp))
                        RositFlower(Modifier.size(48.dp))
                        RositFlower(Modifier.size(72.dp))
                    }
                }
            }

            section("Type and language")
            item { Text("Some moments deserve to stay.", style = MaterialTheme.typography.displaySmall) }
            item { Text("Screen title", style = MaterialTheme.typography.headlineMedium) }
            item { Text(withTamilFallback(MIXED_TEXT), style = MaterialTheme.typography.bodyLarge) }
            item { Text(LONG_TEXT) }
            item { Text("a handwritten caption", style = RositTheme.type.handwritten) }

            section("Contrast on rendered tokens")
            item {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                    listOf(
                        Triple("Ink on canvas", colors.ink, colors.canvas),
                        Triple("Muted on canvas", colors.mutedInk, colors.canvas),
                        Triple("Muted on surface", colors.mutedInk, colors.surface),
                        Triple("Ink on soft surface", colors.onSoftSurface, colors.softSurface),
                        Triple("Action label", colors.onAccent, colors.accent),
                        Triple("Error on surface", colors.error, colors.surface),
                        Triple("Outline on canvas (3:1)", colors.outline, colors.canvas),
                    ).forEach { (label, fg, bg) ->
                        Text(
                            String.format(Locale.ROOT, "%s  %.2f:1", label, contrastRatio(fg, bg)),
                            color = fg,
                            modifier = Modifier.fillMaxWidth().background(bg).padding(RositSpace.xs),
                        )
                    }
                }
            }

            section("Buttons")
            item {
                Wrapping {
                    RositPrimaryButton("Save note", { haptics.perform(RositHaptic.Confirm) })
                    RositPrimaryButton("Disabled", {}, enabled = false)
                    RositPrimaryButton("Saving", {}, loading = true)
                    RositSecondaryButton(
                        "Choose bucket",
                        { haptics.perform(RositHaptic.Selection) },
                        icon = RositIcons.Buckets,
                    )
                    RositSecondaryButton("Disabled", {}, enabled = false)
                    RositTextButton("Skip for now", {})
                    RositIconButton(RositIcons.Search, "Search", {})
                    RositIconButton(RositIcons.Lock, "App lock", {}, enabled = false)
                }
            }

            section("Inputs")
            item { RositTextField(title, { title = it }, "Title (optional)", singleLine = true) }
            item { RositTextField("", {}, "Note", minLines = 3, supportingText = "Only the note is needed.") }
            item { RositTextField("Beach", {}, "Bucket name", errorText = "That name is already used.") }
            item { RositTextField("Locked", {}, "Disabled", enabled = false) }

            section("Selection")
            item { RositSelectionCard("Friends and family", selected, { selected = it }, Modifier.fillMaxWidth()) }
            item { RositSelectionCard("Single choice", !selected, { selected = false }, singleChoice = true) }
            item { RositSelectionCard("Unavailable", false, {}, enabled = false) }

            section("Memories")
            item {
                MemoryCard(
                    LONG_TEXT, "5 Dec", "Note", {},
                    excerpt = MIXED_TEXT,
                    favorite = favorite,
                    onFavoriteChange = { favorite = it },
                )
            }
            item { MemoryCard("Evening walk", "4 Dec", "Voice note", {}, leadingIcon = RositIcons.Microphone) }
            item {
                MemoryCard("Pressed leaves", "2 Dec", "Photo", {}, leading = {
                    Box(Modifier.fillMaxSize().background(colors.sage), contentAlignment = Alignment.Center) {
                        RositFlower(Modifier.size(40.dp))
                    }
                })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    BucketCard("Rainy days", 1, {}, Modifier.weight(1f))
                    BucketCard("நண்பர்கள் and long weekends", 24, {}, Modifier.weight(1f), colors.dustyBlue)
                }
            }

            section("States")
            item { RositLoadingState("Saving your photo") }
            item {
                RositEmptyState(
                    "Your scrapbook is ready",
                    "Keep a photo, a note or a voice.",
                    "Add memory",
                    { sheet = true },
                )
            }
            item { RositErrorState("This photo couldn’t be saved.", "Your note is still here.", {}) }
            item { RositSuccessState("Saved to your scrapbook", actionLabel = "Continue") }
            item {
                Text(
                    "Motion ms: press 120, selection 220, navigation 260, expand 350, Photo Tuck 560, envelope 700.",
                    color = colors.mutedInk,
                )
            }
        }
    }

    if (sheet) {
        RositSheet("Keep a little moment", { sheet = false }) {
            RositPrimaryButton("Add photo", { sheet = false }, Modifier.fillMaxWidth(), icon = RositIcons.Photo)
            RositSecondaryButton("Write a note", { sheet = false }, Modifier.fillMaxWidth(), icon = RositIcons.Notes)
            RositSecondaryButton(
                "Record audio",
                { sheet = false },
                Modifier.fillMaxWidth(),
                icon = RositIcons.Microphone,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun PlaygroundPreview() = Playground()
