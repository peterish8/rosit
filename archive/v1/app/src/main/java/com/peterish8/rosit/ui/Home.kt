package com.peterish8.rosit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.BucketCard
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSticker
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.features.keepsakes.KeepsakeRecaps

val bucketColorNames = listOf("Rosewater", "Sage", "Buttercream", "Lavender", "Dusty blue")

@Composable
fun bucketColor(index: Int) = with(RositTheme.colors) {
    listOf(rosewater, sage, buttercream, lavender, dustyBlue)[index.mod(5)]
}

/** A coloured folder tile. Long press offers Edit, Pin and Delete where [onLongClick] is given. */
@Composable
fun BucketTile(
    bucket: BucketEntity,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val cover = rememberAssetFile(bucket.coverAssetId)
    BucketCard(
        title = bucket.name,
        count = count,
        onClick = onClick,
        modifier = modifier,
        folderColor = bucketColor(bucket.color),
        onLongClick = onLongClick,
        cover = cover?.let { f -> { AsyncImage(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } },
    )
}

@Composable
fun HomeScreen(
    state: LibraryState,
    onCapture: () -> Unit,
    onMemory: (String) -> Unit,
    onBucket: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onImports: () -> Unit,
    onBucketMenu: (String) -> Unit,
    onDismissHint: () -> Unit,
    guide: (@Composable () -> Unit)? = null,
) {
    val prompt = LocalRositSlots.current.homePrompt
    val context = LocalContext.current
    val featured = state.memories.firstOrNull()
    // Monthly recaps are prepared once there is something to recap.
    LaunchedEffect(featured != null) { if (featured != null) KeepsakeRecaps.schedule(context) }
    val columns = if (LocalDensity.current.fontScale >= 1.3f || LocalConfiguration.current.screenWidthDp <= 360) 1 else 2
    val selection = LocalSelection.current
    val greeting = if (state.name.isBlank()) "Hello again." else "Hello, ${state.name}."
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = RositSpace.l),
        verticalArrangement = Arrangement.spacedBy(RositSpace.l),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                if (selection?.active == true) {
                    SelectionTopBar(selection)
                } else {
                    RositHeader(
                        "rosit",
                        RositTint.Home,
                        RositIcons.Flower,
                        info = InfoTopic.Home,
                        titleColor = RositTheme.colors.accent,
                        preferSingleRow = true,
                    ) {
                        RositIconButton(RositIcons.Search, "Search", onSearch)
                        RositIconButton(RositIcons.Settings, "Settings", onSettings)
                    }
                    WrittenGreeting(greeting)
                }
            }
        }
        if (guide != null) item { guide() }
        if (state.pendingImports > 0) {
            item {
                RositSecondaryButton("${state.pendingImports} shared item(s) need attention", onImports, Modifier.fillMaxWidth())
            }
        }
        if (featured == null) {
            if (!state.loading) item { EmptyHome(onCapture) }
            return@LazyColumn
        }
        item { FeaturedMemory(featured, { onMemory(featured.id) }, { onFavorite(featured.id, it) }) }
        if (!state.holdHintDismissed && state.memories.isNotEmpty()) {
            item { HoldHint(onDismissHint) }
        }
        if (prompt != null) item { prompt(state.memories) }
        if (state.buckets.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    SectionTitle("Buckets")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
                        contentPadding = PaddingValues(end = RositSpace.xs),
                    ) {
                        items(state.buckets.take(8), key = { it.id }) { bucket ->
                            BucketTile(
                                bucket,
                                state.memoriesIn(bucket.id).size,
                                { onBucket(bucket.id) },
                                Modifier.width(140.dp),
                                onLongClick = { onBucketMenu(bucket.id) },
                            )
                        }
                    }
                }
            }
        }
        val recent = state.memories.drop(1).take(10)
        if (recent.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    SectionTitle("Recent")
                    recent.chunked(columns).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
                        ) {
                            row.forEach { memory ->
                                ScrapbookCard(
                                    memory,
                                    { onMemory(memory.id) },
                                    { onFavorite(memory.id, it) },
                                    Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** Reveal the handwritten greeting once, while keeping its full text available to accessibility. */
@Composable
private fun WrittenGreeting(greeting: String) {
    val reduced = LocalReducedMotion.current
    val reveal = remember(greeting) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(greeting, reduced) {
        if (reduced) reveal.snapTo(1f)
        else { reveal.snapTo(0f); reveal.animateTo(1f, tween(1200, easing = LinearEasing)) }
    }
    Text(withTamilFallback(greeting), style = RositTheme.type.handwritten,
        modifier = Modifier.drawWithContent { clipRect(right = size.width * reveal.value) { this@drawWithContent.drawContent() } })
}

/** Shown once until dismissed, then the preference keeps it away for good. */
@Composable
private fun HoldHint(onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(RositTheme.colors.softSurface, RositShape.memoryCard).padding(horizontal = RositSpace.xs, vertical = RositSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositSticker(RositIcons.Bucket, RositTint.Utility, size = 30)
        Text(
            withTamilFallback("Hold a memory to sort it into buckets"),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = RositTheme.colors.mutedInk,
        )
        RositIconButton(RositIcons.Close, "Dismiss hint", onDismiss)
    }
}

/** One illustration, one line, one button. */
@Composable
private fun EmptyHome(onCapture: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = RositSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.l),
    ) {
        Box(
            Modifier.size(160.dp).background(RositTint.Home.container, RositShape.bucketCard),
            contentAlignment = Alignment.Center,
        ) { RositFlower(Modifier.size(96.dp)) }
        Text("Your scrapbook is ready", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        RositPrimaryButton("Add memory", onCapture, icon = RositIcons.Add)
    }
}

/** Words to write on the paper of a card without a photo. */
private fun MemoryRecord.paperText(): String? = body?.takeIf { it.isNotBlank() }

@Composable
private fun FavoriteHeart(favorite: Boolean, onFavorite: (Boolean) -> Unit) {
    RositIconButton(
        if (favorite) RositIcons.HeartFill else RositIcons.Heart,
        if (favorite) "Remove from favourites" else "Add to favourites",
        { onFavorite(!favorite) },
    )
}

@Composable
private fun CardCaption(memory: MemoryRecord, onFavorite: (Boolean) -> Unit, titleLines: Int, onPaper: Boolean) {
    // Words already written on the paper are not repeated as a made-up title.
    val title = if (onPaper) memory.title?.takeIf { it.isNotBlank() } else memory.displayTitle
    val colors = RositTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
            if (title != null) {
                Text(
                    withTamilFallback(title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(memory.eventDate.displayDate(), style = RositTheme.type.metadata, color = colors.mutedInk)
        }
        FavoriteHeart(memory.favorite, onFavorite)
    }
}

private val MemoryRecord.tint: RositTint
    get() = when (kind) {
        MemoryKind.Photo -> RositTint.Home
        MemoryKind.Note -> RositTint.Diary
        MemoryKind.Voice -> RositTint.Keepsakes
    }

/** The large first memory: an instant-photo frame for photos, a paper card for text and voice. */
@Composable
private fun FeaturedMemory(memory: MemoryRecord, onOpen: () -> Unit, onFavorite: (Boolean) -> Unit) {
    val colors = RositTheme.colors
    val photo = rememberAssetFile(memory.assets.firstOrNull { it.mimeType.startsWith("image/") }?.id)
    val selection = LocalSelection.current
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .memoryCardClick(memory, RositShape.photo, selectable = true, onOpen = onOpen)
                .shadow(3.dp, RositShape.photo)
                .background(colors.paper)
                .border(BorderStroke(1.dp, colors.divider), RositShape.photo)
                .semantics(mergeDescendants = true) {}
                .padding(RositSpace.s),
            verticalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            if (photo != null) {
                AsyncImage(
                    photo,
                    null,
                    Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Column(
                    Modifier.fillMaxWidth().background(memory.tint.container, RositShape.photo).padding(RositSpace.l),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(RositSpace.s),
                ) {
                    Icon(painterResource(memory.kind.icon), contentDescription = null, Modifier.size(40.dp), tint = memory.tint.content)
                    memory.paperText()?.let {
                        Text(
                            withTamilFallback(it),
                            style = MaterialTheme.typography.bodyLarge,
                            color = memory.tint.content,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            CardCaption(memory, onFavorite, titleLines = 2, onPaper = photo == null && memory.paperText() != null)
        }
        if (selection?.active == true) {
            SelectionMark(selection.contains(memory.id), Modifier.align(Alignment.TopEnd).padding(RositSpace.s))
        }
    }
}

/** Half-width scrapbook card for the Recent grid. */
@Composable
private fun ScrapbookCard(
    memory: MemoryRecord,
    onOpen: () -> Unit,
    onFavorite: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RositTheme.colors
    val photo = rememberAssetFile(memory.assets.firstOrNull { it.mimeType.startsWith("image/") }?.id)
    val selection = LocalSelection.current
    Box(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .memoryCardClick(memory, RositShape.memoryCard, selectable = true, onOpen = onOpen)
                .background(colors.surface)
                .border(BorderStroke(1.dp, colors.divider), RositShape.memoryCard)
                .semantics(mergeDescendants = true) {}
                .padding(RositSpace.xs),
            verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RositShape.photo).background(memory.tint.container),
                contentAlignment = Alignment.Center,
            ) {
                val words = memory.paperText()
                when {
                    photo != null -> AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    words != null -> Text(
                        withTamilFallback(words),
                        Modifier.padding(RositSpace.s),
                        color = memory.tint.content,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    else -> Icon(
                        painterResource(memory.kind.icon),
                        contentDescription = null,
                        Modifier.size(40.dp),
                        tint = memory.tint.content,
                    )
                }
            }
            CardCaption(memory, onFavorite, titleLines = 1, onPaper = photo == null && memory.paperText() != null)
        }
        if (selection?.active == true) {
            SelectionMark(selection.contains(memory.id), Modifier.align(Alignment.TopEnd))
        }
    }
}
