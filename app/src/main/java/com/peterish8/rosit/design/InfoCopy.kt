package com.peterish8.rosit.design

import androidx.annotation.DrawableRes

/* All info-card copy. Every line must describe something that works today; update it with features. */

enum class InfoTopic {
    Home, Buckets, BucketDetail, Diary, Keepsakes, Postcards, Capsules, LifeLately, Stories, Quotes, Settings, MemoryDetail,
    Search, Trash, Backup, Imports, FirstMemory, SharedBuckets, AppUpdates,
}

data class InfoRow(@DrawableRes val icon: Int, val text: String)

data class InfoContent(val title: String, val sentence: String, val tint: RositTint, val rows: List<InfoRow>)

private fun content(title: String, tint: RositTint, sentence: String, vararg rows: Pair<Int, String>) =
    InfoContent(title, sentence, tint, rows.map { InfoRow(it.first, it.second) })

fun infoContent(topic: InfoTopic): InfoContent = when (topic) {
    InfoTopic.Home -> content(
        "Home", RositTint.Home, "Your little things, waiting where you left them.",
        RositIcons.Add to "The round + button keeps a photo, note or voice.",
        RositIcons.Search to "Search finds words, people and tags.",
        RositIcons.Heart to "Tap a heart to keep a favourite close.",
        RositIcons.Bucket to "Hold a memory to sort it into buckets.",
        RositIcons.Settings to "The gear opens Settings.",
    )
    InfoTopic.Buckets -> content(
        "Buckets", RositTint.Buckets, "Cosy folders for memories that belong together.",
        RositIcons.BucketAdd to "New bucket makes one, with its own colour.",
        RositIcons.Bucket to "Tap a bucket to look inside.",
        RositIcons.Check to "A memory can live in more than one bucket.",
        RositIcons.Pin to "Hold a bucket to edit, pin or delete it.",
    )
    InfoTopic.BucketDetail -> content(
        "This bucket", RositTint.Buckets, "Everything you tucked in here.",
        RositIcons.Add to "Add memory saves straight into this bucket.",
        RositIcons.BucketRemove to "Hold a memory to take it out of this bucket.",
        RositIcons.More to "The three dots edit, pin, pick a cover or delete.",
        RositIcons.Trash to "Deleting a bucket keeps its memories.",
    )
    InfoTopic.Diary -> content(
        "Diary", RositTint.Diary, "Your days, one after another.",
        RositIcons.Calendar to "Switch between a list and a calendar.",
        RositIcons.Photos to "Chips show photos, notes, voice or favourites.",
        RositIcons.Edit to "Write a note starts a fresh page.",
        RositIcons.Notes to "Unfinished drafts wait at the top.",
        RositIcons.Bucket to "Hold a memory to sort it into buckets.",
    )
    InfoTopic.Keepsakes -> content(
        "Keepsakes", RositTint.Keepsakes, "Make something sweet, or revisit an old day.",
        RositIcons.Surprise to "Surprise me brings back a random memory.",
        RositIcons.Postcard to "Postcards and Life Lately make pictures to share.",
        RositIcons.Capsule to "Time capsules stay sealed until their date.",
        RositIcons.Hide to "Hidden from resurfacing keeps things out of recaps.",
    )
    InfoTopic.Postcards -> content(
        "Postcards", RositTint.Keepsakes, "A tiny card made from your own moments.",
        RositIcons.Edit to "Write a message and pick a photo.",
        RositIcons.Palette to "Choose a style you like.",
        RositIcons.Show to "The preview is exactly what gets shared.",
    )
    InfoTopic.Capsules -> content(
        "Time capsules", RositTint.Keepsakes, "A note for a later you.",
        RositIcons.Edit to "Give it a title, a note or a recent memory.",
        RositIcons.Capsule to "It stays sealed until the date you pick.",
        RositIcons.Trash to "Deleting a capsule keeps your memories.",
    )
    InfoTopic.LifeLately -> content(
        "Life Lately", RositTint.Keepsakes, "A little scrapbook page for a month gone by.",
        RositIcons.Calendar to "A recap appears after a month with enough memories.",
        RositIcons.Check to "Pick which memories go on the page.",
        RositIcons.Share to "Preview it, then share if you like.",
    )
    InfoTopic.Stories -> content(
        "Friendship stories", RositTint.Keepsakes, "The moments you share with one person.",
        RositIcons.Friends to "Tag a person or save something they said.",
        RositIcons.Birthday to "Add their birthday if you like.",
        RositIcons.LifeLately to "Make a scrapbook page from your story.",
    )
    InfoTopic.Quotes -> content(
        "Things They Said", RositTint.Keepsakes, "Funny lines and inside jokes, kept safe.",
        RositIcons.Quote to "Save a quote or an inside joke.",
        RositIcons.Friends to "Say who said it, if you like.",
        RositIcons.Trash to "Delete asks you first.",
    )
    InfoTopic.Settings -> content(
        "Settings", RositTint.Utility, "Make rosit feel like yours.",
        RositIcons.Lock to "App lock uses your device screen lock.",
        RositIcons.Palette to "Pick a theme or reduce motion.",
        RositIcons.Trash to "Trash holds what you removed.",
        RositIcons.Export to "Back up or restore your library.",
        RositIcons.Reminder to "Reminders, hidden things and suggestions live here too.",
        RositIcons.Download to "App updates look at GitHub only when you tap, and nothing else leaves the phone.",
    )
    InfoTopic.MemoryDetail -> content(
        "This memory", RositTint.Home, "One little moment, up close.",
        RositIcons.Photos to "Swipe between photos. Tap one to see it full screen.",
        RositIcons.More to "The three dots hold every action.",
        RositIcons.Buckets to "Put in bucket chooses where it lives.",
        RositIcons.Trash to "Move to trash asks you first.",
    )
    InfoTopic.Search -> content(
        "Search", RositTint.Utility, "Find a little thing again.",
        RositIcons.Search to "Looks in titles, notes, stories, transcripts, people and tags.",
        RositIcons.Heart to "Favourites only narrows it down.",
        RositIcons.Bucket to "Hold a result to sort it into buckets.",
    )
    InfoTopic.Trash -> content(
        "Trash", RositTint.Utility, "Removed memories wait here.",
        RositIcons.Restore to "Restore puts one back where it was.",
        RositIcons.Trash to "Delete permanently asks first and can’t be undone.",
    )
    InfoTopic.Backup -> content(
        "Backup and restore", RositTint.Utility, "A locked copy of your library that you keep.",
        RositIcons.Export to "Create backup saves an encrypted file where you choose.",
        RositIcons.Lock to "Only your recovery password opens it. It can’t be reset.",
        RositIcons.Restore to "Restore can add to this library or replace it.",
    )
    InfoTopic.Imports -> content(
        "Shared items", RositTint.Utility, "Things you shared into rosit from other apps.",
        RositIcons.Check to "Saved copies are already in your scrapbook.",
        RositIcons.Warning to "Anything that failed can be chosen again.",
        RositIcons.Bucket to "Tap a bucket to file what was saved.",
    )
    InfoTopic.FirstMemory -> content(
        "Your first memory", RositTint.Home, "One little thing is enough to begin.",
        RositIcons.Photo to "Choose a photo from your gallery.",
        RositIcons.Notes to "Write a few words instead.",
        RositIcons.Microphone to "Record a voice memory if you prefer.",
    )
    InfoTopic.SharedBuckets -> content(
        "Shared buckets", RositTint.Buckets, "Sign in with Google for shared buckets.",
        RositIcons.Bucket to "Shared items sync with invited members.",
        RositIcons.Lock to "Personal memories stay here.",
    )
    InfoTopic.AppUpdates -> content(
        "App updates", RositTint.Utility, "rosit checks the official GitHub release only when you tap.",
        RositIcons.Warning to "For v1.1–v1.3 test builds, verify an encrypted backup before switching.",
        RositIcons.Lock to "Keep the installed app. Android updates it in place.",
    )
}
