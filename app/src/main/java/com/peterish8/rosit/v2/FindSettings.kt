package com.peterish8.rosit.v2

private const val IN_LETTERS = "Letters and books"
private const val IN_DRAFTS = "Drafts and backup"

/** Search only public destinations. Open the same controls that Settings already uses. */
internal data class SettingLink(val name: String, val group: String, val aliases: String, val route: String? = null)

private val links = listOf(
    SettingLink("Faster screens", "Screen and touch", "speed animation motion"),
    SettingLink("Small touches", "Screen and touch", "vibration haptic feedback"),
    SettingLink("Nightly call time", "Nightly call", "schedule reminder alarm", "nightly"),
    SettingLink("Photo and name on the call", "Nightly call", "caller picture moon"),
    SettingLink("Open Rosit with", "Privacy", "lock pin phone fingerprint", "opening"),
    SettingLink("Allow screenshots", "Privacy", "screen capture"),
    SettingLink("Quick Camera tile", "Privacy", "shortcut picture"),
    SettingLink("Hearing you", IN_LETTERS, "voice speech words language english tamil hindi telugu kannada malayalam marathi urdu bengali gujarati punjabi spanish portuguese italian french german transcribe offline download microphone", "hearing"),
    SettingLink("How letters are written", IN_LETTERS, "online writing voice", "words"),
    SettingLink("Search by meaning", IN_LETTERS, "offline download models", "meaning"),
    SettingLink("Books", IN_LETTERS, "shelf reading"),
    SettingLink("Drafts", IN_DRAFTS, "unfinished", "drafts"),
    SettingLink("Backup and restore", IN_DRAFTS, "copy recover folder storage transfer", "backup"),
    SettingLink("Bin", IN_DRAFTS, "trash deleted", "bin"),
)

internal fun matchingSettings(query: String): List<SettingLink> {
    val terms = query.trim().split(Regex("\\s+"))
    return links.filter { item ->
        val words = "${item.name} ${item.aliases} ${item.group}"
        terms.all { words.contains(it, ignoreCase = true) }
    }.sortedByDescending { it.name.contains(query.trim(), ignoreCase = true) }
}
