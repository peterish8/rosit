package com.peterish8.rosit.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypted rolling library copies in a folder selected through Android's Storage Access Framework. */
object LibraryFolderBackup {
    private const val PREFS = "library_folder_backup"
    private const val TREE = "tree_uri"
    private const val STOPPED = "stopped_tree_uri"
    private const val SECRET = "wrapped_recovery_password"
    private const val LAST_ERROR = "last_error"
    private const val LAST_AT = "last_at"
    private const val LAST_COUNT = "last_count"
    private const val KEY_ALIAS = "rosit.library.backup.password.v1"
    private const val BACKUP_PREFIX = "rosit-library-"
    private const val BACKUP_SUFFIX = ".backup.enc"
    private const val KEEP_BACKUPS = 2
    private const val WORK_NAME = "rosit-library-folder-backup"

    fun hasFolder(context: Context): Boolean = prefs(context).contains(TREE)
    fun folderUri(context: Context): Uri? = prefs(context).getString(TREE, null)?.let(Uri::parse)
    fun containsRecoveryCopy(context: Context, tree: Uri): Boolean = backups(context, tree).isNotEmpty()
    fun failed(context: Context) = hasFolder(context) && prefs(context).contains(LAST_ERROR)
    /** A few words for the end of a line in Settings. */
    fun short(context: Context): String = prefs(context).run {
        val at = getLong(LAST_AT, 0); val n = getInt(LAST_COUNT, 0); val zone = java.time.ZoneId.systemDefault()
        val days = java.time.temporal.ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate(), java.time.LocalDate.now(zone))
        when { !hasFolder(context) -> "Off"; failed(context) -> "Not copied"; at == 0L -> "On"; days <= 0 -> "$n copied today"; days == 1L -> "$n copied yesterday"; else -> "$n copied" }
    }
    fun status(context: Context): String = when {
        !hasFolder(context) -> "Not set up"
        prefs(context).contains(LAST_ERROR) -> "The last copy did not work. Choose the folder again"
        else -> "A locked copy is made soon after each change"
    }

    /** Call only after taking the persistable read/write grant from OpenDocumentTree. */
    suspend fun configure(context: Context, tree: Uri, recoveryPassword: CharArray) = withContext(Dispatchers.IO) {
        try {
            require(tree.scheme == "content") { "Choose a supported device folder." }
            require(recoveryPassword.size >= EncryptedBackup.MIN_PASSWORD_CHARS) { "Use at least 10 characters for your recovery password." }
            require(canWrite(context, tree)) { "This folder can’t store backups. Choose another folder." }
            val wrapped = wrap(recoveryPassword)
            writeBackup(context, tree, recoveryPassword.copyOf())
            prefs(context).edit().putString(TREE, tree.toString()).putString(SECRET, wrapped).remove(LAST_ERROR).apply()
            schedule(context)
        } finally {
            recoveryPassword.fill('\u0000')
        }
    }

    /** The copies already made stay in the folder. */
    fun stop(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        val tree = folderUri(context)
        prefs(context).edit().clear().putString(STOPPED, tree?.toString()).apply()
        tree?.let { runCatching { context.contentResolver.releasePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
    }
    /** This phone wrote what is in there, so choosing it again must not add older versions of the same memories. */
    fun isOurs(context: Context, tree: Uri) = tree.toString().let { it == prefs(context).getString(TREE, null) || it == prefs(context).getString(STOPPED, null) }

    /** Adds to what is here and removes nothing. Only after explicit folder selection and recovery-password entry. */
    suspend fun restore(context: Context, tree: Uri, recoveryPassword: CharArray) = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "rosit-folder-restore-${newId()}.enc")
        try {
            val backupUri = backups(context, tree).firstOrNull()?.uri
                ?: error("No rosit recovery copy was found in this folder.")
            val wrapped = wrap(recoveryPassword)
            context.contentResolver.openInputStream(backupUri)?.use { input -> temp.outputStream().use(input::copyTo) }
                ?: error("Couldn’t read the recovery copy. Check the folder permission and try again.")
            EncryptedBackup(context, RositData.database(context)).restore(temp, recoveryPassword.copyOf(), RestoreMode.ADDITIVE)
            prefs(context).edit().putString(TREE, tree.toString()).putString(SECRET, wrapped).remove(LAST_ERROR).apply()
            schedule(context)
        } finally {
            temp.delete()
            recoveryPassword.fill('\u0000')
        }
    }

    fun schedule(context: Context) {
        if (!hasFolder(context)) return
        val request = OneTimeWorkRequestBuilder<LibraryFolderBackupWorker>().setInitialDelay(30, java.util.concurrent.TimeUnit.SECONDS).build() // Several changes in a row make one copy.
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    internal suspend fun runScheduled(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tree = folderUri(context) ?: return@withContext true
        val password = try { unwrap(prefs(context).getString(SECRET, null) ?: error("No password is kept")) }
        catch (_: Exception) { prefs(context).edit().putString(LAST_ERROR, "failed").apply(); return@withContext false }
        try {
            writeBackup(context, tree, password)
            prefs(context).edit().remove(LAST_ERROR).apply()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            prefs(context).edit().putString(LAST_ERROR, "failed").apply()
            false
        }
        finally { password.fill('\u0000') }
    }

    private suspend fun writeBackup(context: Context, tree: Uri, password: CharArray) {
        val temp = File(context.cacheDir, "rosit-folder-backup-${newId()}.enc")
        try {
            val db = RositData.database(context); val count = db.memoryDao().liveMemories().size
            EncryptedBackup(context, db).export(temp, password)
            val name = "$BACKUP_PREFIX${System.currentTimeMillis()}$BACKUP_SUFFIX"
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val output = DocumentsContract.createDocument(context.contentResolver, root, "application/octet-stream", name)
                ?: error("Couldn’t create a recovery copy in this folder.")
            try {
                context.contentResolver.openOutputStream(output, "w")?.use { sink -> temp.inputStream().use { it.copyTo(sink) } }
                    ?: error("Couldn’t write the recovery copy. Check available space.")
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, output) }
                throw e
            }
            backups(context, tree).filter { it.managed }.drop(KEEP_BACKUPS).forEach { old -> runCatching { DocumentsContract.deleteDocument(context.contentResolver, old.uri) } }
            prefs(context).edit().putLong(LAST_AT, System.currentTimeMillis()).putInt(LAST_COUNT, count).apply()
        } finally { temp.delete() }
    }

    private data class BackupDocument(val uri: Uri, val modified: Long, val managed: Boolean)

    private fun backups(context: Context, tree: Uri): List<BackupDocument> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val result = mutableListOf<BackupDocument>()
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val modifiedColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameColumn) ?: continue
                // Also accepts the encrypted .rosit file exported by app version 1.1,
                // so users can carry existing data across a fresh install/key change.
                if ((name.startsWith(BACKUP_PREFIX) && name.endsWith(BACKUP_SUFFIX)) || name.endsWith(".rosit")) {
                    val id = cursor.getString(idColumn)
                    val timestamp = name.removePrefix(BACKUP_PREFIX).removeSuffix(BACKUP_SUFFIX).toLongOrNull() ?: 0L
                    result += BackupDocument(
                        DocumentsContract.buildDocumentUriUsingTree(tree, id),
                        maxOf(cursor.getLong(modifiedColumn), timestamp),
                        name.startsWith(BACKUP_PREFIX) && name.endsWith(BACKUP_SUFFIX),
                    )
                }
            }
        }
        return result.sortedByDescending { it.modified }
    }

    private fun canWrite(context: Context, tree: Uri): Boolean = runCatching {
        DocumentsContract.getTreeDocumentId(tree)
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
    }.getOrDefault(false)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun wrap(password: CharArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val value = cipher.iv + cipher.doFinal(String(password).toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(value, Base64.NO_WRAP)
    }

    private fun unwrap(encoded: String): CharArray {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 12) { "Recovery password is unavailable." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed, 0, 12)) }
        return String(cipher.doFinal(packed, 12, packed.size - 12), Charsets.UTF_8).toCharArray()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            generateKey()
        }
    }
}

class LibraryFolderBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (LibraryFolderBackup.runScheduled(applicationContext)) Result.success()
    else if (runAttemptCount < 5) Result.retry() else Result.failure()
}
