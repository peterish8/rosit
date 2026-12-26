package com.peterish8.rosit.v2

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
    SettingLink("How letters are written", "Letters and books", "online writing voice", "words"),
    SettingLink("Search by meaning", "Letters and books", "offline download models", "meaning"),
    SettingLink("Books", "Letters and books", "shelf reading"),
    SettingLink("Drafts", "Drafts and backup", "unfinished", "drafts"),
    SettingLink("Backup and restore", "Drafts and backup", "copy recover folder storage transfer", "backup"),
    SettingLink("Bin", "Drafts and backup", "trash deleted", "bin"),
)

internal fun matchingSettings(query: String): List<SettingLink> {
    val terms = query.trim().split(Regex("\\s+"))
    return links.filter { item ->
        val words = "${item.name} ${item.aliases} ${item.group}"
        terms.all { words.contains(it, ignoreCase = true) }
    }.sortedByDescending { it.name.contains(query.trim(), ignoreCase = true) }
}
