package com.peterish8.rosit.features.keepsakes

import android.content.Context
import androidx.room.withTransaction
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositDatabase
import com.peterish8.rosit.data.ResurfacingExclusionStore
import com.peterish8.rosit.data.SettingEntity
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * Phase 05 content lives as one JSON row in the existing Room settings table: no schema change,
 * durable across restarts, and carried by the encrypted backup with the rest of that table.
 */
class KeepsakeStore(private val db: RositDatabase, private val context: Context? = null) {
    constructor(context: Context) : this(RositData.database(context), context.applicationContext)

    /** Throws on unreadable data rather than treating it as empty and overwriting it. */
    suspend fun load(): KeepsakeData {
        val stored = db.settingsDao().get(KEY)?.let(KeepsakeCodec::decode) ?: KeepsakeData()
        val exclusionStore = context?.let(::ResurfacingExclusionStore)
        val currentExclusions = exclusionStore?.current()
        val allHiddenDays = stored.hiddenDays + currentExclusions?.days.orEmpty()
        if (currentExclusions != null && currentExclusions.days != allHiddenDays) {
            exclusionStore.update(currentExclusions.copy(days = allHiddenDays))
        }
        return stored.copy(hiddenDays = allHiddenDays)
    }

    suspend fun update(change: (KeepsakeData) -> KeepsakeData): KeepsakeData = lock.withLock {
        val next = db.withTransaction {
            val next = change(load())
            db.settingsDao().set(SettingEntity(KEY, KeepsakeCodec.encode(next)))
            next
        }
        context?.let { appContext ->
            val exclusions = ResurfacingExclusionStore(appContext)
            exclusions.update(exclusions.current().copy(days = next.hiddenDays))
        }
        next
    }

    companion object {
        const val KEY = "keepsakes_v1"
        private val lock = Mutex()
    }
}

/** The Phase 03 exclusion store plus the Phase 05 hidden days. */
fun exclusionsFor(context: Context, data: KeepsakeData): Exclusions {
    val shared = ContextPreferenceStore(context).current()
    return Exclusions(shared.excludedMemoryIds, shared.excludedPersonIds, data.hiddenDays + shared.excludedDays)
}

fun setMemoryHidden(context: Context, memoryId: String, hidden: Boolean) {
    val store = ContextPreferenceStore(context)
    store.update(store.current().let {
        it.copy(excludedMemoryIds = if (hidden) it.excludedMemoryIds + memoryId else it.excludedMemoryIds - memoryId)
    })
}

fun setPersonHidden(context: Context, personId: String, hidden: Boolean) {
    val store = ContextPreferenceStore(context)
    store.update(store.current().let {
        it.copy(excludedPersonIds = if (hidden) it.excludedPersonIds + personId else it.excludedPersonIds - personId)
    })
}

internal object KeepsakeCodec {
    fun encode(data: KeepsakeData): String = JSONObject()
        .put("quotes", array(data.quotes) {
            JSONObject().put("id", it.id).put("text", it.text).put("joke", it.insideJoke)
                .put("person", it.personId).put("at", it.createdAt)
        })
        .put("capsules", array(data.capsules) {
            JSONObject().put("id", it.id).put("title", it.title).put("message", it.message)
                .put("openOn", it.openOn.toString()).put("memory", it.memoryId).put("at", it.createdAt)
        })
        .put("postcards", array(data.postcards) {
            JSONObject().put("id", it.id).put("template", it.template.name).put("message", it.message)
                .put("memory", it.memoryId).put("at", it.updatedAt).put("stickers", encodeStickers(it.stickers))
                .put("photoAsset", it.photoAssetId)
        })
        .put("recaps", array(data.recaps) {
            JSONObject().put("month", it.month.toString()).put("selected", JSONArray(it.selectedIds)).put("template", it.template.name)
        })
        .put("birthdays", JSONObject().also { json -> data.birthdays.forEach { (id, day) -> json.put(id, day.toString()) } })
        .put("hiddenDays", JSONArray(data.hiddenDays.map { it.toString() }.sorted()))
        .toString()

    fun decode(raw: String): KeepsakeData {
        val root = JSONObject(raw)
        val birthdays = root.optJSONObject("birthdays") ?: JSONObject()
        val hidden = root.optJSONArray("hiddenDays") ?: JSONArray()
        return KeepsakeData(
            quotes = list(root, "quotes") {
                Quote(it.getString("id"), it.getString("text"), it.getBoolean("joke"), it.text("person"), it.getLong("at"))
            },
            capsules = list(root, "capsules") {
                TimeCapsule(it.getString("id"), it.getString("title"), it.getString("message"), LocalDate.parse(it.getString("openOn")), it.text("memory"), it.getLong("at"))
            },
            postcards = list(root, "postcards") {
                PostcardDraft(it.getString("id"), KeepsakeTemplate.valueOf(it.getString("template")), it.getString("message"), it.text("memory"), it.getLong("at"), decodeStickers(it.optJSONArray("stickers")), it.text("photoAsset"))
            },
            recaps = list(root, "recaps") {
                val selected = it.getJSONArray("selected")
                RecapDraft(YearMonth.parse(it.getString("month")), (0 until selected.length()).map(selected::getString), KeepsakeTemplate.valueOf(it.getString("template")))
            },
            birthdays = birthdays.keys().asSequence().associateWith { MonthDay.parse(birthdays.getString(it)) },
            hiddenDays = (0 until hidden.length()).map { MonthDay.parse(hidden.getString(it)) }.toSet(),
        )
    }

    private fun encodeStickers(stickers: List<StickerPlacement>) = array(stickers) {
        JSONObject().put("id", it.id).put("kind", it.kind.name).put("x", it.x.toDouble()).put("y", it.y.toDouble())
            .put("scale", it.scale.toDouble()).put("rotation", it.rotation.toDouble()).put("flip", it.flipped)
    }

    /** Absent in drafts from before decorating. A piece this version does not know is left out. */
    private fun decodeStickers(items: JSONArray?): List<StickerPlacement> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.getJSONObject(index)
            val kind = StickerKind.entries.firstOrNull { it.name == item.getString("kind") } ?: return@mapNotNull null
            StickerPlacement(
                item.getString("id"), kind, item.getDouble("x").toFloat(), item.getDouble("y").toFloat(),
                item.getDouble("scale").toFloat(), item.getDouble("rotation").toFloat(), item.getBoolean("flip"),
            )
        }
    }

    private fun <T> array(items: List<T>, encode: (T) -> JSONObject) = JSONArray().also { out -> items.forEach { out.put(encode(it)) } }
    private fun <T> list(root: JSONObject, key: String, decode: (JSONObject) -> T): List<T> {
        val items = root.optJSONArray(key) ?: return emptyList()
        return (0 until items.length()).map { decode(items.getJSONObject(it)) }
    }
    private fun JSONObject.text(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
}
