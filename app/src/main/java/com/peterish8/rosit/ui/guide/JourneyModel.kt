package com.peterish8.rosit.ui.guide

import com.peterish8.rosit.ui.LibraryState

/** This records opening Android's chooser, never that a recipient received anything. */
enum class JourneyStep(val title: String, val hint: String, val action: String) {
    CreateBucket("Create a bucket", "Give a collection a name for moments that belong together.", "Create a bucket"),
    AddMemory("Add a memory", "Save a note or another memory in a bucket.", "Add a memory"),
    AddMedia("Add a photo or voice", "A photo or recording is optional. You can add one to a memory in a bucket.", "Add photo or voice"),
    MakePostcard("Make a postcard", "Turn a memory into a postcard and preview it.", "Make a postcard"),
    SharePostcard("Open share options", "Choose how you might share the postcard. rosit cannot confirm delivery.", "Open share options"),
}

data class JourneyFacts(
    val bucketExists: Boolean = false,
    val memoryInBucket: Boolean = false,
    val bucketMemoryHasMedia: Boolean = false,
    val postcardExists: Boolean = false,
) {
    companion object {
        /** Only memories in currently existing buckets count. */
        fun from(library: LibraryState, hasPostcard: Boolean): JourneyFacts {
            val bucketIds = library.buckets.map { it.id }.toSet()
            val filed = library.memories.filter { memory -> memory.buckets.any { it in bucketIds } }
            return JourneyFacts(
                bucketExists = bucketIds.isNotEmpty(),
                memoryInBucket = filed.isNotEmpty(),
                bucketMemoryHasMedia = filed.any { m -> m.assets.any { it.mimeType.startsWith("image/") || it.mimeType.startsWith("audio/") } },
                postcardExists = hasPostcard,
            )
        }
    }
}

private const val REMIND_DELAY_MS = 24L * 60 * 60 * 1000

data class JourneyPreferences(
    val enabled: Boolean = false,
    val remindAfter: Long = 0,
    val mediaSkipped: Boolean = false,
    val shareOptionsRequested: Boolean = false,
    val minimized: Boolean = false,
) {
    fun visible(now: Long) = enabled && now >= remindAfter
    fun remindLater(now: Long) = copy(remindAfter = now + REMIND_DELAY_MS)
    fun encode() = listOf(
        "2", if (enabled) "1" else "0", remindAfter.toString(),
        if (mediaSkipped) "1" else "0", if (shareOptionsRequested) "1" else "0", if (minimized) "1" else "0",
    ).joinToString("|")
    companion object {
        fun decode(value: String?): JourneyPreferences {
            val p = value?.split('|') ?: return JourneyPreferences()
            val legacy = p.size == 5 && p[0] == "1"
            if ((!legacy && (p.size != 6 || p[0] != "2")) || p[1] !in listOf("0", "1") ||
                p[3] !in listOf("0", "1") || p[4] !in listOf("0", "1") || (!legacy && p[5] !in listOf("0", "1"))
            ) return JourneyPreferences()
            val time = p[2].toLongOrNull()?.takeIf { it >= 0 } ?: return JourneyPreferences()
            return JourneyPreferences(p[1] == "1", time, p[3] == "1", p[4] == "1", if (legacy) false else p[5] == "1")
        }
    }
}

data class JourneyProgress(val facts: JourneyFacts, val preferences: JourneyPreferences) {
    fun complete(step: JourneyStep): Boolean = when (step) {
        JourneyStep.CreateBucket -> facts.bucketExists
        JourneyStep.AddMemory -> facts.memoryInBucket
        JourneyStep.AddMedia -> facts.bucketMemoryHasMedia || preferences.mediaSkipped
        JourneyStep.MakePostcard -> facts.postcardExists
        // This completes only the request to open sharing options, never delivery.
        JourneyStep.SharePostcard -> preferences.shareOptionsRequested
    }
    val next: JourneyStep? get() = JourneyStep.entries.firstOrNull { !complete(it) }
    val completedCount: Int get() = JourneyStep.entries.count(::complete)
}
