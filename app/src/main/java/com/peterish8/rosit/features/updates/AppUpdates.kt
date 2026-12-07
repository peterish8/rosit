package com.peterish8.rosit.features.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.peterish8.rosit.BuildConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.roundToInt

/**
 * "App updates" in Settings. The app reads only the public rosit release on GitHub, and only
 * when the owner taps. A downloaded build is checked (size, checksum, package, version code and
 * signing certificate) before Android's installer is handed the file, so a failed check never
 * replaces what is on the phone.
 */

/** The newest published build, as its GitHub release describes it. */
const val RELEASE_API = "https://api.github.com/repos/peterish8/rosit/releases/latest"
const val RELEASE_PAGE = "https://github.com/peterish8/rosit/releases/latest"
const val UPGRADE_APK_NAME = "rosit.apk"
const val UPGRADE_CHECKSUM_NAME = "rosit.apk.sha256"
const val UPGRADE_FOLDER = "updates"

private const val TIMEOUT_MS = 15_000
private const val MAX_REDIRECTS = 3

/** The newest published build, with where to get it and what changed. */
data class Upgrade(
    /** The version in the release title ("1.1.0"), or null when it names none. */
    val version: String?,
    /** The version code in the release title ("(2)"), or null on older releases. */
    val versionCode: Long?,
    val apkUrl: String,
    val checksumUrl: String?,
    val sizeBytes: Long?,
    val publishedAt: Instant?,
    /** The release body, as written when the build was published. */
    val notes: String?,
)

/** Why a check or download stopped, in words the update card can show. */
sealed class UpgradeProblem(message: String) : Exception(message) {
    data object Offline : UpgradeProblem("GitHub isn’t reachable right now. Check your connection, then try again.")
    data object Busy : UpgradeProblem("GitHub is busy on this network. Try again in a little while.")
    data object NoRelease : UpgradeProblem("No newer build is published yet.")
    data object Unreadable : UpgradeProblem("The release couldn’t be read. Try again in a moment.")
    data object Storage : UpgradeProblem("There isn’t enough space for the update. Free some, then try again.")
    data object Checksum : UpgradeProblem("The download didn’t match its checksum, so it was deleted. Try again.")
    data object WrongFile : UpgradeProblem("That file isn’t a rosit build, so it wasn’t opened.")
    data object WrongSigner : UpgradeProblem("This release uses a different signing key. Export an encrypted backup before moving to a fresh installation.")
    data object InstallerUnavailable : UpgradeProblem("Android could not open the installer. Check your device settings and try again.")
    data object ChecksumUnavailable : UpgradeProblem("The release checksum couldn’t be verified. Try checking for the update again.")
    data object NotNewer : UpgradeProblem("This copy already has that build, so there is nothing to install.")
    data object Cancelled : UpgradeProblem("Download stopped. Nothing was installed.")
}

/**
 * Pure: the version inside a release name or tag ("rosit 1.1.0 (2)", "v1.1.0"), or null.
 */
fun versionOf(text: String?): String? =
    text?.let { Regex("""\d+(?:\.\d+)+""").find(it)?.value }

/** Pure: the version code after the version ("rosit 1.1.0 (2)"), or null. */
fun versionCodeOf(text: String?): Long? =
    text?.let { Regex("""\(\s*(\d+)\s*\)""").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

/** Pure: compares dotted versions, so "1.10.0" is above "1.9.0" and "1.1" is below "1.1.1". */
fun compareVersions(latest: String?, installed: String?): Int {
    if (latest == null) return 0
    val left = latest.split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val right = (installed ?: return 1).split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    for (index in 0 until maxOf(left.size, right.size)) {
        val a = left.getOrElse(index) { 0 }
        val b = right.getOrElse(index) { 0 }
        if (a != b) return a.compareTo(b)
    }
    return 0
}

/**
 * Pure: whether the release is a newer build than the one on this phone. The version code wins
 * when the release names one, because Android itself refuses an equal or lower code.
 */
fun isNewer(upgrade: Upgrade, installedCode: Long, installedVersion: String?): Boolean {
    val code = upgrade.versionCode
    if (code != null) return code > installedCode
    return compareVersions(upgrade.version, installedVersion) > 0
}

/** "6.0 MB", "512 KB", "900 B". */
fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L -> "${(bytes / 1024.0).roundToInt()} KB"
    else -> "$bytes B"
}

/** Pure: the first 64-hex word of a checksum file ("<hex>  rosit.apk"), lowercased. */
fun parseChecksum(text: String): String? =
    Regex("""\b[0-9a-fA-F]{64}\b""").find(text)?.value?.lowercase(Locale.US)

/** Pure: release notes as plain lines for the card; headings lose their ###, items gain a bullet. */
fun notesLines(body: String?): List<String> {
    if (body.isNullOrBlank()) return emptyList()
    val link = Regex("""\[([^]]+)]\([^)]*\)""")
    return body.lineSequence()
        .map { it.trim().replace("**", "").replace(link, "$1") }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            when {
                line.startsWith("# ") -> null
                line.startsWith("## ") -> line.removePrefix("## ").ifBlank { null }
                line.startsWith("### ") -> line.removePrefix("### ").ifBlank { null }
                line.startsWith("- ") || line.startsWith("* ") -> "• " + line.drop(2)
                line.startsWith("<!--") || line.startsWith("|") -> null
                else -> line
            }
        }
        .toList()
}

/** Pure: "today", "yesterday", "3 days ago", or the date. */
fun releasedAgo(whenItWas: Instant, now: Instant = Instant.now()): String {
    val days = java.time.Duration.between(whenItWas, now).toDays()
    return when {
        days <= 0L -> "today"
        days == 1L -> "yesterday"
        days < 14L -> "$days days ago"
        else -> java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
            .withZone(java.time.ZoneId.systemDefault())
            .format(whenItWas)
    }
}

/** Pure: the release's newest build, or null when its JSON names no rosit APK. */
fun parseUpgrade(json: String?): Upgrade? {
    if (json.isNullOrBlank()) return null
    val release = try {
        JSONObject(json)
    } catch (_: Exception) {
        return null
    }
    val assets = release.optJSONArray("assets") ?: return null
    var apk: JSONObject? = null
    var checksum: JSONObject? = null
    for (index in 0 until assets.length()) {
        val asset = assets.optJSONObject(index) ?: continue
        when (asset.optString("name").lowercase(Locale.US)) {
            UPGRADE_APK_NAME -> apk = asset
            UPGRADE_CHECKSUM_NAME -> checksum = asset
        }
    }
    val apkUrl = apk?.optString("browser_download_url")?.takeIf { it.startsWith("https://") } ?: return null
    val tag = release.optString("tag_name")
    val name = release.optString("name")
    return Upgrade(
        version = versionOf(tag) ?: versionOf(name),
        versionCode = versionCodeOf(name) ?: versionCodeOf(tag),
        apkUrl = apkUrl,
        checksumUrl = checksum?.optString("browser_download_url")?.takeIf { it.startsWith("https://") },
        sizeBytes = apk?.optLong("size")?.takeIf { it > 0L },
        publishedAt = release.optString("published_at").let { text ->
            try {
                if (text.isBlank()) null else Instant.parse(text)
            } catch (_: DateTimeParseException) {
                null
            }
        },
        notes = release.optString("body").takeIf { it.isNotBlank() },
    )
}

/** One request that always ends: a connection, or null for a redirect that is not followed or a miss. */
private fun open(url: String): HttpURLConnection? {
    var target = url
    repeat(MAX_REDIRECTS + 1) {
        // Only GitHub over HTTPS is trusted; every hop is checked, not just the first.
        if (!target.startsWith("https://")) return null
        val connection = try {
            URL(target).openConnection() as HttpURLConnection
        } catch (_: Exception) {
            return null
        }
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "rosit/${BuildConfig.VERSION_NAME}")
        val code = try {
            connection.responseCode
        } catch (_: Exception) {
            connection.disconnect()
            return null
        }
        if (code in 300..399) {
            val next = connection.getHeaderField("Location") ?: return null
            connection.disconnect()
            target = next
            return@repeat
        }
        return connection
    }
    return null
}

/**
 * The newest published build. GitHub allows only a small number of unnamed checks an hour, so a
 * refusal there is reported as "busy" instead of blaming the connection.
 */
fun fetchUpgrade(): Result<Upgrade> {
    val connection = open(RELEASE_API) ?: return Result.failure(UpgradeProblem.Offline)
    return try {
        when (val code = connection.responseCode) {
            200 -> {
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                parseUpgrade(text)?.let { Result.success(it) } ?: Result.failure(UpgradeProblem.Unreadable)
            }
            403, 429 -> Result.failure(UpgradeProblem.Busy)
            404 -> Result.failure(UpgradeProblem.NoRelease)
            else -> Result.failure(UpgradeProblem.Unreadable)
        }
    } catch (_: Exception) {
        Result.failure(UpgradeProblem.Offline)
    } finally {
        connection.disconnect()
    }
}

/** The lowercase SHA-256 of a file, as the release's checksum asset writes it. */
fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
}

private fun readChecksum(url: String): String? {
    val connection = open(url) ?: return null
    return try {
        if (connection.responseCode != 200) null
        else connection.inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4097)
            var count = 0
            while (count < buffer.size) {
                val read = reader.read(buffer, count, buffer.size - count)
                if (read == -1) break
                count += read
            }
            if (count < buffer.size) parseChecksum(String(buffer, 0, count)) else null
        }
    } catch (_: java.io.IOException) {
        null
    } finally {
        connection.disconnect()
    }
}

/**
 * Downloads the release's APK to [destination], checking its size and checksum. A partial file is
 * deleted on cancel or failure, so the installer never sees half a build.
 */
suspend fun download(
    upgrade: Upgrade,
    destination: File,
    onProgress: suspend (Int) -> Unit,
) {
    val coroutine = currentCoroutineContext()
    destination.parentFile?.mkdirs()
    val connection = open(upgrade.apkUrl) ?: throw UpgradeProblem.Offline
    try {
        if (connection.responseCode !in 200..299) throw UpgradeProblem.Offline
        val total = connection.contentLengthLong.takeIf { it > 0L } ?: upgrade.sizeBytes ?: -1L
        var moved = 0L
        var shown = -1
        connection.inputStream.use { input ->
            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    coroutine.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    moved += read
                    if (total > 0L) {
                        val percent = ((moved * 100) / total).toInt().coerceIn(0, 100)
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent)
                        }
                    }
                }
                output.flush()
                output.fd.sync()
            }
        }
        if (total > 0L && destination.length() != total) throw UpgradeProblem.Unreadable
        val checksum = upgrade.checksumUrl?.let { readChecksum(it) } ?: throw UpgradeProblem.ChecksumUnavailable
        if (sha256(destination) != checksum) throw UpgradeProblem.Checksum
        coroutine.ensureActive()
    } catch (stop: Throwable) {
        destination.delete()
        throw stop
    } finally {
        connection.disconnect()
    }
}

/** Where the downloaded APK waits until it is installed. */
fun upgradeFile(context: Context): File = File(context.cacheDir, "$UPGRADE_FOLDER/$UPGRADE_APK_NAME")

/** Whether Android will let this copy of the app hand the installer a file. */
fun canInstall(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

/** Opens the one Android setting that lets this app install its own update. */
fun openInstallSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** What Android says about a downloaded APK before any installer is opened. */
sealed interface ApkVerdict {
    data object Ready : ApkVerdict
    data class Refused(val problem: UpgradeProblem) : ApkVerdict
}

/**
 * Whether [file] is this app's newer build, signed by the same key. A build that is not is never
 * opened: Android would refuse it anyway, and a wrong signature must not be trusted.
 */
@Suppress("DEPRECATION")
fun apkVerdict(context: Context, file: File, installedCode: Long): ApkVerdict {
    val manager = context.packageManager
    val flags = PackageManager.GET_SIGNATURES or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)
    val archive = try {
        manager.getPackageArchiveInfo(file.path, flags)
    } catch (_: Exception) {
        null
    } ?: return ApkVerdict.Refused(UpgradeProblem.WrongFile)
    if (archive.packageName != context.packageName) return ApkVerdict.Refused(UpgradeProblem.WrongFile)
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archive.longVersionCode else archive.versionCode.toLong()
    if (code <= installedCode) return ApkVerdict.Refused(UpgradeProblem.NotNewer)
    val archiveSigners = signers(archive) ?: return ApkVerdict.Refused(UpgradeProblem.WrongFile)
    val installed = try {
        manager.getPackageInfo(context.packageName, flags)
    } catch (_: Exception) {
        null
    } ?: return ApkVerdict.Refused(UpgradeProblem.Unreadable)
    val installedSigners = signers(installed) ?: return ApkVerdict.Refused(UpgradeProblem.Unreadable)
    if (archiveSigners.isEmpty() || archiveSigners != installedSigners) {
        return ApkVerdict.Refused(UpgradeProblem.WrongSigner)
    }
    return ApkVerdict.Ready
}

@Suppress("DEPRECATION")
private fun signers(info: android.content.pm.PackageInfo): Set<String>? {
    val certificates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners
    } else {
        info.signatures
    } ?: return null
    return certificates.map { certificate ->
        MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray())
            .joinToString("") { "%02x".format(Locale.US, it) }
    }.toSet()
}

/**
 * Hands the checked file to Android's installer. Returns false when installs are not allowed yet,
 * after opening the setting where the owner can allow them; the card then asks to come back.
 */
fun openInstaller(context: Context, file: File): Boolean {
    if (!canInstall(context)) {
        openInstallSettings(context)
        return false
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}

/** Opens the release page, where an update that cannot be installed here can be downloaded. */
fun openReleasePage(context: Context) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RELEASE_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Shares only the downloaded update file; the cache folder is not otherwise readable. */
class UpdateFileProvider : FileProvider()
