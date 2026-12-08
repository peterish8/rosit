package com.peterish8.rosit.ui.guide

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.peterish8.rosit.ui.Services
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val JOURNEY_KEY = "optional_journey_v1"

/** Store only guide preferences in Room settings, included in the existing encrypted backup. */
class JourneyController internal constructor(context: Context, private val scope: CoroutineScope) {
    private val services = Services(context)
    private val initialized = CompletableDeferred<Unit>()
    private val mutex = Mutex()
    var preferences by mutableStateOf(JourneyPreferences())
        private set
    var ready by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var now by mutableStateOf(System.currentTimeMillis())
        private set

    internal suspend fun load() {
        try {
            preferences = JourneyPreferences.decode(services.setting(JOURNEY_KEY))
            ready = true
            error = null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "The guide could not be opened. Try again." }
        finally { initialized.complete(Unit) }
    }

    private fun change(transform: (JourneyPreferences) -> JourneyPreferences) {
        scope.launch {
            initialized.await()
            mutex.withLock {
                if (!ready) { error = "The guide could not be opened. Try again later."; return@withLock }
                try {
                    val next = transform(preferences)
                    if (next == preferences) return@withLock
                    services.setSetting(JOURNEY_KEY, next.encode())
                    preferences = next
                    now = System.currentTimeMillis()
                    error = null
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = "That guide preference could not be saved. Try again." }
            }
        }
    }

    /** Retry an initial settings read that failed. */
    fun retryLoad() {
        scope.launch { initialized.await(); mutex.withLock { load() } }
    }

    /** Explicit opt-in; also reopens a guide hidden for later. */
    fun start() = change { it.copy(enabled = true, remindAfter = 0, minimized = false) }
    /** Hides the guide for 24 hours; no notification is scheduled. */
    fun remindMeLater() = change { it.remindLater(System.currentTimeMillis()) }
    fun minimize() = change { if (it.enabled) it.copy(minimized = true) else it }
    fun show() = change { if (it.enabled) it.copy(minimized = false, remindAfter = 0) else it }
    fun finish() = change { it.copy(enabled = false, remindAfter = 0, minimized = false) }
    fun skipOptionalMedia() = change { it.copy(mediaSkipped = true) }

    /** Persist the user's request before handing off to Android; this never means it was sent. */
    suspend fun recordShareOptionsRequested() = updateShareRequest(requested = true)

    /** Undo the guide milestone if Android cannot open the chooser. */
    suspend fun rollbackShareOptionsRequest() = updateShareRequest(requested = false)

    private suspend fun updateShareRequest(requested: Boolean) {
        initialized.await()
        mutex.withLock {
            if (!ready || !preferences.enabled || preferences.shareOptionsRequested == requested) return@withLock
            try {
                val next = preferences.copy(shareOptionsRequested = requested)
                services.setSetting(JOURNEY_KEY, next.encode())
                preferences = next
                now = System.currentTimeMillis()
                error = null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Guide progress could not be saved. You can still share; try again later." }
        }
    }
    val visible: Boolean get() = ready && preferences.visible(now)
    internal fun updateClock() { now = System.currentTimeMillis() }
}

@Composable
fun rememberJourneyController(): JourneyController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(context) { JourneyController(context, scope) }
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(controller.preferences.remindAfter, controller.preferences.enabled) {
        controller.updateClock()
        val wait = controller.preferences.remindAfter - System.currentTimeMillis()
        if (controller.preferences.enabled && wait > 0) {
            delay(wait)
            controller.updateClock()
        }
    }
    return controller
}
