package com.peterish8.rosit.ui

import android.app.Application
import android.content.Context
import com.peterish8.rosit.data.EncryptedBackup
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.data.SettingEntity
import com.peterish8.rosit.data.ShareImportCoordinator

/** One place where the UI reaches the storage layer. Cheap to construct; all state lives below it. */
class Services(context: Context) {
    val app: Context = context.applicationContext
    val db = RositData.database(app)
    val repo = RositData.repository(app)
    val preferences = RositPreferenceStore(app)
    val media = PrivateMediaStore(app)
    val share = ShareImportCoordinator(app, db, repo)
    val backup = EncryptedBackup(app, db)

    suspend fun setting(key: String): String? = db.settingsDao().get(key)
    suspend fun setSetting(key: String, value: String) = db.settingsDao().set(SettingEntity(key, value))
}

val Application.services: Services get() = Services(this)

/** Keys kept in the Room settings table, so they travel with the encrypted backup. */
object SettingKeys {
    const val NAME = "preferred_name"
    const val INTERESTS = "interests"
    const val THEME = "theme"
    const val HOLD_HINT = "hint_hold_to_sort_dismissed"
    const val WELCOME_AT = "activation_welcome_at"
    const val FIRST_SAVE_MS = "activation_first_save_ms"
}
