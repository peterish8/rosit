package com.peterish8.rosit.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.MonthDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import com.peterish8.rosit.v2.MOST_PINS
import com.peterish8.rosit.v2.V2Store
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException

private const val DATA_ENTRY = "data.json"
private const val TOO_LARGE = "Backup is too large"

enum class RestoreMode { ADDITIVE, REPLACE_LIBRARY }

/**
 * Originals stay in Android app-private storage, protected by the OS sandbox. Portable exports add an
 * independent password-derived AES-GCM envelope. Biometric enrollment, lock state, and OS credential
 * keys are deliberately excluded; a recovery password works independently on another installation.
 */
class EncryptedBackup(private val context: Context, private val db: RositDatabase) {
    private val media = PrivateMediaStore(context)
    private val tables = listOf("settings", "buckets", "people", "tags", "memories", "assets", "memory_assets", "memory_buckets", "memory_people", "memory_tags", "drafts", "draft_assets", "save_receipts", "import_batches", "import_items", "books", "book_files", "book_notes", "journal_entries", "life_stories")
    /** Written since 2.1.0, thoughts since 2.2.1. An older backup simply has none. */
    private val added = setOf("books", "book_files", "book_notes", "journal_entries", "life_stories")
    private val deleteOrder = tables.asReversed()
    private val insertOrder = tables

    /** Gives back how many memories are in it, not counting the bin. */
    suspend fun export(destination: File, recoveryPassword: CharArray): Int = withContext(Dispatchers.IO) {
        var count = 0
        require(recoveryPassword.size >= MIN_PASSWORD_CHARS) { "Use at least $MIN_PASSWORD_CHARS characters for the recovery password" }
        val temp = File(context.cacheDir, "rosit-backup-${newId()}.zip")
        try {
            PrivateMediaStore.mediaWriteLock.withLock {
                val payload = db.withTransaction {
                    val sqlite = db.openHelper.readableDatabase
                    val snapshot = JSONObject()
                    tables.forEach { table -> snapshot.put(table, readTable(sqlite, table)) }
                    JSONObject().put("format", FORMAT_VERSION)
                        .put("tables", snapshot)
                        .put("resurfacingExclusions", readResurfacingExclusions(sqlite))
                        .put("chosenDays", JSONArray(snapshot.columnValues("drafts", "id").filter { V2Store.chosenDay(context, it) }))
                        .put("pins", JSONArray(snapshot.columnValues("memories", "id").let { kept -> V2Store.now(context).pins.filter { it in kept } }))
                }
                val snapshot = payload.getJSONObject("tables")
                snapshot.getJSONArray("memories").let { all -> count = (0 until all.length()).count { all.getJSONObject(it).isNull("trashedAt") } }
                val metadata = payload.toString().toByteArray(Charsets.UTF_8)
                var archiveBytes = metadata.size.toLong()
                require(archiveBytes <= MAX_RESTORE_BYTES) { TOO_LARGE }
                ZipOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { zip ->
                    fun addFile(path: String, file: File) {
                        archiveBytes += file.length()
                        require(archiveBytes <= MAX_RESTORE_BYTES) { TOO_LARGE }
                        zip.putNextEntry(ZipEntry(path))
                        FileInputStream(file).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    zip.putNextEntry(ZipEntry(DATA_ENTRY))
                    zip.write(metadata)
                    zip.closeEntry()
                    (snapshot.columnValues("assets", "relativePath") + snapshot.columnValues("book_files", "relativePath")).forEach { relative ->
                        val file = media.file(relative)
                        require(file.isFile) { "A library file is missing; repair media before creating a backup" }
                        addFile("media/$relative", file)
                    }
                    val stages = snapshot.columnValues("draft_assets", "stagingId") +
                        snapshot.columnValues("import_items", "stagingId")
                    stages.forEach { id ->
                        val file = media.stagedFile(id)
                        if (file.isFile) addFile("staging/$id.part", file)
                    }
                }
            }
            BackupArchive.encrypt(temp, destination, recoveryPassword); count
        } finally { temp.discard(); recoveryPassword.fill('\u0000') }
    }

    private fun JSONObject.columnValues(table: String, column: String): Set<String> {
        val rows = getJSONArray(table)
        return buildSet {
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                if (!row.isNull(column)) add(row.getString(column))
            }
        }
    }

    data class Contents(val memories: Int, val drafts: Int, val books: Int)

    suspend fun preview(backup: File, recoveryPassword: CharArray): Contents =
        readArchive(backup, recoveryPassword, null)

    suspend fun restore(backup: File, recoveryPassword: CharArray, mode: RestoreMode) {
        readArchive(backup, recoveryPassword, mode)
    }

    private suspend fun readArchive(backup: File, recoveryPassword: CharArray, mode: RestoreMode?): Contents = withContext(Dispatchers.IO) {
        require(recoveryPassword.size >= MIN_PASSWORD_CHARS) { "Recovery password is too short" }
        val unpack = File(context.cacheDir, "rosit-restore-${newId()}").apply { mkdirs() }
        try {
            val archive = File(unpack, "archive.zip")
            BackupArchive.decrypt(backup, archive, recoveryPassword)
            val extracted = unpack(archive, unpack)
            val payload = readPayload(File(unpack, DATA_ENTRY))
            val stored = payload.getJSONObject("tables")
            validateFiles(stored, extracted)
            val memories = stored.getJSONArray("memories")
            val contents = Contents((0 until memories.length()).count { memories.getJSONObject(it).isNull("trashedAt") },
                stored.getJSONArray("drafts").length(), stored.getJSONArray("books").length())
            if (mode == null) return@withContext contents
            // Before anything is written: what comes back must not be thrown away the moment it is here.
            V2Store.renewBin(context)
            val importedExclusions = payload.optJSONObject("resurfacingExclusions")?.let(::decodeResurfacingExclusions)
            val legacyHiddenDays = readHiddenDays(stored)
            val stageIds = if (mode == RestoreMode.ADDITIVE) {
                (stored.columnValues("draft_assets", "stagingId") + stored.columnValues("import_items", "stagingId"))
                    .associateWith { newId() }
            } else emptyMap()
            val mediaRoot = File(unpack, "media")
            val stageRoot = File(unpack, "staging")
            val restoreContext = currentCoroutineContext()
            PrivateMediaStore.mediaWriteLock.withLock {
                // Observe an unambiguous Room commit before deciding which files can be discarded.
                withContext(NonCancellable) {
                    val createdFiles = mutableListOf<File>(); var moved = emptyMap<String, String>()
                    val exclusions = try {
                        putFiles(extracted.filter { it.toPath().startsWith(mediaRoot.toPath()) }, createdFiles, "A media file conflicts with current library data",
                            { media.file(it.relativeTo(mediaRoot).invariantSeparatorsPath) }) { source, target -> restoreContext.ensureActive(); if (!target.exists()) media.publishCopy(source, target) }
                        val stageId = { source: File -> source.name.removeSuffix(".part").let { stageIds[it] ?: it } }
                        putFiles(extracted.filter { it.toPath().startsWith(stageRoot.toPath()) }, createdFiles, "A staged file conflicts with current library data",
                            { media.stagedFile(stageId(it)) }) { source, target -> restoreContext.ensureActive(); if (!target.exists()) media.restoreStage(stageId(source), source) }
                        restoreContext.ensureActive()
                        val backupMemoryIds = stored.columnValues("memories", "id")
                        db.withTransaction {
                            val sqlite = db.openHelper.writableDatabase
                            if (mode == RestoreMode.REPLACE_LIBRARY) deleteOrder.forEach { sqlite.execSQL("DELETE FROM $it") }
                            val idMap = if (mode == RestoreMode.ADDITIVE) buildAdditiveIdMap(sqlite, stored) else emptyMap()
                            moved = idMap
                            val ownKeepsakes = keepsakesValue(sqlite)
                            insertRows(sqlite, stored, mode) { table, row -> remapRow(table, row, idMap, stageIds, backupMemoryIds) }
                            if (mode == RestoreMode.ADDITIVE) mergePostcards(sqlite, stored, ownKeepsakes, idMap)
                            sqlite.query("PRAGMA foreign_key_check").use {
                                check(!it.moveToFirst()) { "Backup contains inconsistent library relationships" }
                            }
                            restoredExclusions(sqlite, importedExclusions, idMap, mode, legacyHiddenDays)
                        }
                    } catch (e: Exception) {
                        createdFiles.forEach(File::discard)
                        throw e
                    }
                    ResurfacingExclusionStore(context).update(exclusions)
                    restoreChoices(payload, mode, moved)
                }
            }
            contents
        } catch (e: AEADBadTagException) {
            throw IllegalArgumentException("The recovery password is incorrect or the backup was damaged", e)
        } finally { recoveryPassword.fill('\u0000'); unpack.deleteRecursively() }
    }

    /** Writes what the archive holds into [folder] and gives back its photos, clips and recordings. */
    private fun unpack(archive: File, folder: File): List<File> {
        val extracted = mutableListOf<File>()
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            var room = MAX_RESTORE_BYTES
            for (entry in generateSequence { zip.nextEntry }) {
                if (entry.isDirectory) continue
                val target = place(entry.name, folder)
                target.parentFile?.mkdirs()
                room -= copy(zip, target, room)
                if (entry.name != DATA_ENTRY) extracted += target
                zip.closeEntry()
            }
        }
        return extracted
    }

    private fun place(name: String, folder: File): File {
        require(!name.startsWith('/') && !name.contains("..") && '\\' !in name) { "Invalid backup path" }
        if (name != DATA_ENTRY && !name.startsWith("media/") && !name.startsWith("staging/")) error("Unexpected backup entry")
        return File(folder, name)
    }

    /** Counts while it writes, because the size an archive claims proves nothing. */
    private fun copy(from: java.io.InputStream, target: File, most: Long): Long = FileOutputStream(target).use { out ->
        val buffer = ByteArray(64 * 1024); var total = 0L
        while (true) {
            val n = from.read(buffer)
            if (n < 0) break
            total += n
            require(total <= most) { TOO_LARGE }
            out.write(buffer, 0, n)
        }
        total
    }

    private fun readPayload(data: File): JSONObject {
        require(data.isFile) { "Backup metadata is missing" }
        val payload = JSONObject(data.readText(Charsets.UTF_8))
        require(payload.optInt("format") == FORMAT_VERSION) { "Unsupported backup version" }
        val stored = payload.getJSONObject("tables")
        added.forEach { if (!stored.has(it)) stored.put(it, JSONArray()) }
        tables.forEach { require(stored.has(it)) { "Backup is missing required library data" } }
        return payload
    }

    /** Puts each file in its place and notes the new ones in [created]. One that is there already has to be the same file. */
    private suspend fun putFiles(files: List<File>, created: MutableList<File>, conflict: String, place: (File) -> File, put: suspend (File, File) -> Unit) {
        for (source in files) {
            val target = place(source); val there = target.exists()
            put(source, target)
            if (!there) created += target
            else require(PrivateMediaStore.sha256(target) == PrivateMediaStore.sha256(source)) { conflict }
        }
    }

    private fun insertRows(sqlite: SupportSQLiteDatabase, stored: JSONObject, mode: RestoreMode, remap: (String, JSONObject) -> Unit) {
        for (table in insertOrder) for (row in stored.getJSONArray(table).objects()) {
            if (mode == RestoreMode.ADDITIVE) remap(table, row)
            val result = sqlite.insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE, row.toContentValues())
            if (result == -1L && mode == RestoreMode.REPLACE_LIBRARY) error("Could not restore $table")
        }
    }

    /** Days and pins the owner chose. An additive restore keeps the pins of this phone when there are any. */
    private suspend fun restoreChoices(payload: JSONObject, mode: RestoreMode, moved: Map<String, String>) {
        strings(payload, "chosenDays").forEach { V2Store.chooseDay(context, moved[it] ?: it, true) }
        val pins = strings(payload, "pins").map { moved[it] ?: it }
        val kept = db.openHelper.readableDatabase.query("SELECT id FROM memories").use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        V2Store.update(context) { now ->
            val own = if (mode == RestoreMode.ADDITIVE) now.pins.filter { it in kept } else emptyList()
            now.copy(pins = own.ifEmpty { pins.filter { it in kept }.take(MOST_PINS) })
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

    private fun keepsakesValue(db: SupportSQLiteDatabase): String? =
        db.query("SELECT value FROM settings WHERE `key`='keepsakes_v1'").use { if (it.moveToFirst()) it.getString(0) else null }

    /**
     * Keepsakes are one settings row, which an additive restore would otherwise skip when the library
     * already has one. Postcard drafts (with their decorations) are added, never overwritten, and
     * follow their memory if it was given a new id.
     */
    private fun mergePostcards(db: SupportSQLiteDatabase, tables: JSONObject, own: String?, ids: Map<String, String>) {
        val rows = tables.getJSONArray("settings")
        val backup = (0 until rows.length()).map(rows::getJSONObject).firstOrNull { it.optString("key") == "keepsakes_v1" } ?: return
        val imported = runCatching { JSONObject(backup.getString("value")) }.getOrNull() ?: return
        val incoming = imported.optJSONArray("postcards") ?: return
        val merged = if (own == null) imported else runCatching { JSONObject(own) }.getOrNull() ?: return
        val postcards = if (own == null) JSONArray() else merged.optJSONArray("postcards") ?: JSONArray()
        val known = (0 until postcards.length()).map { postcards.getJSONObject(it).getString("id") }.toSet()
        for (i in 0 until incoming.length()) {
            val postcard = incoming.getJSONObject(i)
            if (postcard.getString("id") in known) continue
            if (!postcard.isNull("memory")) postcard.put("memory", ids[postcard.getString("memory")] ?: postcard.getString("memory"))
            postcards.put(postcard)
        }
        merged.put("postcards", postcards)
        db.execSQL("UPDATE settings SET value=? WHERE `key`='keepsakes_v1'", arrayOf(merged.toString()))
    }

    private fun readTable(db: SupportSQLiteDatabase, table: String): JSONArray {
        val out = JSONArray()
        db.query("SELECT * FROM $table").use { cursor -> while (cursor.moveToNext()) out.put(cursor.toJson()) }
        return out
    }

    private fun readResurfacingExclusions(db: SupportSQLiteDatabase): JSONObject {
        val current = ResurfacingExclusionStore(context).current()
        val hiddenDays = current.days.toMutableSet()
        db.query("SELECT value FROM settings WHERE `key`='keepsakes_v1'").use { cursor ->
            if (cursor.moveToFirst()) {
                runCatching {
                    val days = JSONObject(cursor.getString(0)).optJSONArray("hiddenDays") ?: JSONArray()
                    for (i in 0 until days.length()) runCatching { hiddenDays += MonthDay.parse(days.getString(i)) }
                }
            }
        }
        return JSONObject()
            .put("memoryIds", JSONArray(current.memoryIds.sorted()))
            .put("personIds", JSONArray(current.personIds.sorted()))
            .put("days", JSONArray(hiddenDays.map { it.toString() }.sorted()))
    }

    private fun decodeResurfacingExclusions(json: JSONObject) = ResurfacingExclusions(
        memoryIds = json.optJSONArray("memoryIds").asStringSet(),
        personIds = json.optJSONArray("personIds").asStringSet(),
        days = json.optJSONArray("days").asStringSet().mapNotNull { runCatching { MonthDay.parse(it) }.getOrNull() }.toSet(),
    )

    private fun readHiddenDays(tables: JSONObject): Set<MonthDay> {
        val rows = tables.optJSONArray("settings") ?: return emptySet()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("key") != "keepsakes_v1") continue
            val value = row.optString("value").takeIf { it.isNotBlank() } ?: return emptySet()
            return runCatching {
                val hidden = JSONObject(value).optJSONArray("hiddenDays") ?: JSONArray()
                (0 until hidden.length()).mapNotNull { index -> runCatching { MonthDay.parse(hidden.getString(index)) }.getOrNull() }.toSet()
            }.getOrDefault(emptySet())
        }
        return emptySet()
    }

    private fun JSONArray?.asStringSet(): Set<String> {
        if (this == null) return emptySet()
        return (0 until length()).mapNotNull { index -> optString(index).takeIf { it.isNotBlank() && it != "null" } }.toSet()
    }

    private fun restoredExclusions(
        sqlite: SupportSQLiteDatabase,
        imported: ResurfacingExclusions?,
        idMap: Map<String, String>,
        mode: RestoreMode,
        legacyHiddenDays: Set<MonthDay>,
    ): ResurfacingExclusions {
        val store = ResurfacingExclusionStore(context)
        val current = store.current()
        val mapped = imported?.let { exclusions ->
            ResurfacingExclusions(
                memoryIds = exclusions.memoryIds.map { idMap[it] ?: it }.toSet(),
                personIds = exclusions.personIds.map { idMap[it] ?: it }.toSet(),
                days = exclusions.days,
            )
        }
        val combined = when {
            mode == RestoreMode.ADDITIVE && mapped != null -> current.union(mapped)
            mapped != null -> mapped
            else -> current.copy(days = current.days + legacyHiddenDays)
        }
        val validMemories = sqlite.query("SELECT id FROM memories").use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        val validPeople = sqlite.query("SELECT id FROM people").use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        return combined.copy(memoryIds = combined.memoryIds intersect validMemories, personIds = combined.personIds intersect validPeople)
    }
    private fun Cursor.toJson(): JSONObject = JSONObject().also { row ->
        for (i in 0 until columnCount) when (getType(i)) {
            Cursor.FIELD_TYPE_NULL -> row.put(getColumnName(i), JSONObject.NULL)
            Cursor.FIELD_TYPE_INTEGER -> row.put(getColumnName(i), getLong(i))
            Cursor.FIELD_TYPE_FLOAT -> row.put(getColumnName(i), getDouble(i))
            Cursor.FIELD_TYPE_BLOB -> row.put(getColumnName(i), JSONObject().put(BLOB_MARKER, Base64.getEncoder().encodeToString(getBlob(i))))
            else -> row.put(getColumnName(i), getString(i))
        }
    }
    private fun JSONObject.toContentValues(): ContentValues = ContentValues().also { values ->
        keys().forEach { key -> when (val v = get(key)) {
            JSONObject.NULL -> values.putNull(key)
            is Boolean -> values.put(key, if (v) 1 else 0)
            is Int -> values.put(key, v)
            is Long -> values.put(key, v)
            is Double -> values.put(key, v)
            is String -> values.put(key, v)
            is JSONObject -> if (v.has(BLOB_MARKER)) values.put(key, Base64.getDecoder().decode(v.getString(BLOB_MARKER))) else error("Unsupported backup object")
            else -> error("Unsupported backup value")
        } }
    }

    private fun validateFiles(tables: JSONObject, extracted: List<File>) {
        val files = extracted.associateBy { it.invariantSeparatorsPath.substringAfter("/media/") }
        for (asset in listOf("assets", "book_files").flatMap { table -> tables.getJSONArray(table).let { rows -> List(rows.length()) { rows.getJSONObject(it) } } }) {
            val path = asset.getString("relativePath")
            val source = files[path] ?: error("Backup is missing media for asset $path")
            require(source.length() == asset.getLong("byteCount") && PrivateMediaStore.sha256(source) == asset.getString("sha256")) { "Backup media failed integrity validation" }
        }
    }

    /** What each imported row will be called here, so that nothing already on this phone is taken for it. */
    private fun buildAdditiveIdMap(sqlite: SupportSQLiteDatabase, tables: JSONObject): Map<String, String> {
        val ids = mutableMapOf<String, String>()
        for (table in listOf("buckets", "people", "tags")) ids += sameOrFree(sqlite, tables, table, "name")
        ids += sameOrFree(sqlite, tables, "assets", "sha256")
        ids += ownOrRenamed(sqlite, tables, "memories", "clientSaveId")
        for (row in tables.getJSONArray("books").objects()) {
            val old = row.getString("id")
            val existing = sqlite.query("SELECT title,said,felt FROM books WHERE id=?", arrayOf(old)).use { c -> if (c.moveToFirst()) List(3) { c.getString(it) } else null }
            ids[old] = if (existing == null || existing == listOf("title", "said", "felt").map(row::getString)) old else newId()
        }
        ids += ownOrRenamed(sqlite, tables, "drafts", "clientSaveId")
        for (row in tables.getJSONArray("import_batches").objects()) {
            val id = row.getString("id")
            ids[id] = if (taken(sqlite, "import_batches", id)) newId() else id
        }
        ids += ownOrRenamed(sqlite, tables, "life_stories", "updated")
        return ids
    }

    private fun taken(sqlite: SupportSQLiteDatabase, table: String, id: String): Boolean =
        sqlite.query("SELECT 1 FROM $table WHERE id=?", arrayOf(id)).use { it.moveToFirst() }

    /** A row with the same [unique] value is the same thing under this phone's id. Otherwise it keeps its id, if that is free. */
    private fun sameOrFree(sqlite: SupportSQLiteDatabase, tables: JSONObject, table: String, unique: String): Map<String, String> =
        tables.getJSONArray(table).objects().associate { row ->
            val old = row.getString("id")
            val found = sqlite.query("SELECT id FROM $table WHERE $unique=? COLLATE NOCASE", arrayOf(row.getString(unique))).use { c -> if (c.moveToFirst()) c.getString(0) else null }
            old to (found ?: if (taken(sqlite, table, old)) newId() else old)
        }

    /** A row that is here with another [revision] is a different one. The new id is made from both, so a second restore finds it again. */
    private fun ownOrRenamed(sqlite: SupportSQLiteDatabase, tables: JSONObject, table: String, revision: String): Map<String, String> =
        tables.getJSONArray(table).objects().associate { row ->
            val old = row.getString("id"); val mark = row.getString(revision)
            val conflict = sqlite.query("SELECT $revision FROM $table WHERE id=?", arrayOf(old)).use { it.moveToFirst() && it.getString(0) != mark }
            old to if (conflict) java.util.UUID.nameUUIDFromBytes("rosit-backup:$table:$old:$mark".toByteArray(Charsets.UTF_8)).toString() else old
        }

    private fun remapRow(
        table: String,
        row: JSONObject,
        ids: Map<String, String>,
        stageIds: Map<String, String>,
        backupMemoryIds: Set<String>,
    ) {
        fun remap(column: String) { if (!row.isNull(column)) row.put(column, ids[row.getString(column)] ?: row.getString(column)) }
        fun remapStagingId() {
            if (!row.isNull("stagingId")) {
                val id = row.getString("stagingId")
                row.put("stagingId", stageIds[id] ?: id)
            }
        }
        val previousDraftId = if (table == "drafts") row.getString("id") else null
        when (table) {
            "buckets", "people", "tags", "assets", "memories", "drafts", "import_batches", "books", "journal_entries", "life_stories" -> remap("id")
        }
        when (table) {
            "life_stories" -> remapStory(row, ids)
            "buckets" -> remap("coverAssetId")
            "memory_assets" -> { remap("memoryId"); remap("assetId") }
            "memory_buckets" -> { remap("memoryId"); remap("bucketId") }
            "memory_people" -> { remap("memoryId"); remap("personId") }
            "memory_tags" -> { remap("memoryId"); remap("tagId") }
            "drafts" -> remapDraft(row, ids, previousDraftId, backupMemoryIds)
            "draft_assets" -> { remap("draftId"); remapStagingId() }
            "save_receipts" -> remap("memoryId")
            "book_files", "book_notes" -> remap("bookId")
            "import_items" -> { remap("batchId"); remapStagingId() }
        }
    }

    private fun remapStory(row: JSONObject, ids: Map<String, String>) {
        val refs = JSONArray(row.getString("refs"))
        for (i in 0 until refs.length()) {
            val ref = refs.getString(i)
            val kind = ref.substringBefore(':')
            if (kind == "memory" || kind == "collection") ids[ref.substringAfter(':')]?.let { refs.put(i, "$kind:$it") }
        }
        row.put("refs", refs.toString())
    }

    private fun remapDraft(row: JSONObject, ids: Map<String, String>, previousId: String?, backupMemoryIds: Set<String>) {
        // Additional-recording drafts point at memories. Additive restore may have assigned
        // the imported memory a fresh id, so carry the relationship with it.
        // A target omitted from the backup has no relationship to restore. Keeping its old
        // identifier could silently point at an unrelated memory already on this phone.
        if (!row.isNull("recordingTargetId")) {
            val oldTarget = row.getString("recordingTargetId")
            row.put("recordingTargetId", ids[oldTarget].takeIf { oldTarget in backupMemoryIds })
        }
        if (previousId != row.getString("id")) row.put("clientSaveId",
            java.util.UUID.nameUUIDFromBytes("rosit-backup:draft-save:${row.getString("id")}".toByteArray(Charsets.UTF_8)).toString())
        for (column in listOf("bucketIdsCsv", "peopleIdsCsv", "tagIdsCsv")) {
            row.put(column, row.optString(column).split(',').filter(String::isNotBlank).joinToString(",") { ids[it] ?: it })
        }
    }

    /** Written since 2.0.2; an older backup simply has none. */
    private fun strings(from: JSONObject, name: String): List<String> = from.optJSONArray(name)?.let { all -> List(all.length()) { all.getString(it) } }.orEmpty()

    companion object {
        const val MIN_PASSWORD_CHARS = 10
        private const val FORMAT_VERSION = 1
        // Clips of up to 100 MB each live in the library, so the ceiling is well above a few of them.
        private const val MAX_RESTORE_BYTES = 8L * 1024 * 1024 * 1024
        private const val BLOB_MARKER = "__rosit_blob__"
    }
}
