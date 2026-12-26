package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.v2.NIGHT_INK
import com.peterish8.rosit.v2.Entry
import com.peterish8.rosit.v2.V2Store
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

/** Only [SharedDoor] opens this. Opt-in cloud content remains separate from the personal, on-device buckets. */
@Composable
fun SharedBucketsScreen(onBack: () -> Unit, onShut: () -> Unit, onChat: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val account = remember { SharedAccount(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val configured = BuildConfig.SHARED_CONVEX_URL.isNotBlank() && BuildConfig.SHARED_WORKER_URL.isNotBlank()
    var signedIn by remember { mutableStateOf(account.currentUser != null) }
    var sessionRevision by remember { mutableStateOf(0) }
    val activeUid = if (signedIn) account.currentUser?.uid else null
    val service = remember(configured, activeUid) {
        if (configured && activeUid != null) SharedService(SharedBackend(BuildConfig.SHARED_CONVEX_URL, BuildConfig.SHARED_WORKER_URL) {
            account.idToken(activeUid)
        }) else null
    }
    val queue = remember { SharedUploadQueue(context.applicationContext) }
    val cache = remember { SharedCache(RositData.database(context).sharedCacheDao()) }
    val workManager = remember { WorkManager.getInstance(context.applicationContext) }
    val work by remember { workManager.getWorkInfosByTagFlow(SharedUploadQueue.TAG) }.collectAsState(initial = emptyList())
    var accountDialog by remember { mutableStateOf(false) }
    var bucketId by rememberSaveable { mutableStateOf<String?>(null) }
    var bucketName by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("") }
    var buckets by remember { mutableStateOf(emptyList<SharedBucket>()) }
    var contributions by remember { mutableStateOf(emptyList<SharedContribution>()) }
    var members by remember { mutableStateOf(emptyList<SharedMember>()) }
    var membersNext by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<SharedMember?>(null) }
    var discarding by remember { mutableStateOf<String?>(null) }
    var pendingOperations by remember { mutableStateOf(emptySet<String>()) }
    var next by remember { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var value by rememberSaveable { mutableStateOf("") }
    var operationId by rememberSaveable { mutableStateOf("") }
    var inviteToken by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offlineCopy by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<SharedContribution?>(null) }
    var initialLoading by remember(signedIn, bucketId) { mutableStateOf(signedIn && service != null) }

    fun toList() { bucketId = null; contributions = emptyList(); members = emptyList(); next = null; offlineCopy = false }
    fun openBucket(bucket: SharedBucket) { toList(); error = null; bucketName = bucket.name; role = bucket.role; bucketId = bucket.id }

    fun openDialog(name: String) { value = ""; operationId = UUID.randomUUID().toString().replace("-", ""); dialog = name }
    suspend fun saveSnapshot(action: suspend () -> Unit) {
        try { action() } catch (e: CancellationException) { throw e } catch (_: Exception) { error = "The latest changes are visible, but couldn’t be saved for offline use." }
    }
    suspend fun refresh(cursor: String? = null) {
        val api = checkNotNull(service)
        val uid = checkNotNull(account.currentUser?.uid)
        val selected = bucketId
        fun requireCurrentSelection() {
            if (bucketId != selected || account.currentUser?.uid != uid) throw CancellationException("Shared selection changed")
        }
        try {
            if (selected == null) {
                val page = api.buckets(cursor)
                requireCurrentSelection()
                buckets = if (cursor == null) page.items else buckets + page.items
                next = page.nextCursor
                saveSnapshot { cache.saveBuckets(uid, SharedPage(buckets, next)) }
            } else {
                val page = api.contributions(selected, cursor)
                requireCurrentSelection()
                contributions = if (cursor == null) page.items else contributions + page.items
                next = page.nextCursor
                saveSnapshot { cache.saveContributions(uid, selected, SharedPage(contributions, next)) }
            }
            requireCurrentSelection()
            offlineCopy = false
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            requireCurrentSelection()
            if (e is SharedRequestException && e.reason == "password") { onShut(); throw e }
            if (e is SharedRequestException && e.reason == "access") {
                if (selected == null) { cache.removeBuckets(uid); buckets = emptyList() }
                else { ChatSync(context, uid).forget(selected); cache.removeBucket(uid, selected); contributions = emptyList() }
                next = null
                members = emptyList()
                membersNext = null
                offlineCopy = false
                throw e
            }
            if (e is SharedRequestException && e.reason == "authentication") error = sharedErrorMessage("authentication")
            if (cursor != null) throw e
            if (selected == null) {
                val items = cache.buckets(uid)?.items ?: throw e
                requireCurrentSelection()
                buckets = items
            } else {
                val items = cache.contributions(uid, selected)?.items ?: throw e
                requireCurrentSelection()
                contributions = items
            }
            next = null
            offlineCopy = true
        }
    }
    fun perform(action: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true; error = null
            try { action() } catch (e: CancellationException) { throw e } catch (e: SharedRequestException) { error = sharedErrorMessage(e.reason) }
            catch (e: IllegalArgumentException) { error = sharedErrorMessage("invalid") }
            catch (e: java.io.IOException) { error = sharedErrorMessage("network") }
            catch (_: Exception) { error = sharedErrorMessage("service") }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && bucketId != null) perform {
            val type = context.contentResolver.getType(uri) ?: error("Unknown file type")
            queue.enqueue(checkNotNull(bucketId), type, uri)
        }
    }
    LaunchedEffect(signedIn, bucketId, sessionRevision) {
        if (signedIn && service != null) {
            try {
                refresh()
                if (!offlineCopy) bucketId?.let { val page = service.members(it); members = page.items; membersNext = page.nextCursor }
            } catch (e: CancellationException) { throw e } catch (e: SharedRequestException) { error = sharedErrorMessage(e.reason) }
            catch (_: Exception) { error = "Couldn’t load shared buckets. Check your connection and try again." }
            finally { initialLoading = false }
        }
    }
    LaunchedEffect(signedIn) {
        if (signedIn) try { queue.recoverPending() } catch (e: CancellationException) { throw e } catch (_: Exception) { error = "Some pending uploads could not be restored. Try reopening shared buckets." }
    }
    LaunchedEffect(work, signedIn) { pendingOperations = if (signedIn) queue.pendingOperations() else emptySet() }
    LaunchedEffect(work.count { it.state == WorkInfo.State.SUCCEEDED }, bucketId) {
        if (signedIn && service != null && bucketId != null && work.any { it.state == WorkInfo.State.SUCCEEDED && "bucket:$bucketId" in it.tags }) {
            try { refresh() } catch (e: CancellationException) { throw e } catch (_: Exception) { error = "Upload finished, but the list couldn’t refresh." }
        }
    }

    fun showMembers() = perform { val page = checkNotNull(service).members(checkNotNull(bucketId)); members = page.items; membersNext = page.nextCursor; dialog = "members" }
    fun invite() = perform { val token = SharedService.newInviteToken(); checkNotNull(service).createInvite(checkNotNull(bucketId), token); inviteToken = token; dialog = "invite" }
    // A bucket opens on its conversation. Its notes and files are one step aside, and Back returns from them.
    var chat by remember(bucketId, activeUid) { mutableStateOf(bucketId != null) }
    BackHandler(enabled = dialog == null && viewing == null) { if (bucketId == null) onBack() else chat = true }
    androidx.compose.runtime.DisposableEffect(chat) {
        onChat(chat)
        onDispose { onChat(false) }
    }
    // Unsent words live only for this signed-in visit, separately for each conversation.
    val drafts = remember(activeUid) { mutableMapOf<String, androidx.compose.runtime.MutableState<String>>() }
    val thread = bucketId
    if (chat && thread != null && activeUid != null) {
        LiveChat(activeUid, thread, bucketName, { toList() }, onShut,
            draftState = drafts.getOrPut(thread) { mutableStateOf("") }, notice = error, clearNotice = { error = null },
            actions = listOfNotNull(
                ("Invite someone" to { invite() }).takeIf { role == "owner" },
                "Members" to { showMembers() },
                "Notes and files" to { chat = false },
                ("Leave bucket" to { dialog = "leave" }).takeIf { role != "owner" },
            ),
            invite = if (role == "owner" && members.size == 1) ({ invite() }) else null)
    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
        item {
            RositHeader(if (bucketId == null) "Shared buckets" else bucketName, RositTint.Buckets, RositIcons.Buckets, onBack = { if (bucketId == null) onBack() else chat = true }) {
                if (signedIn && configured) {
                    if (thread != null) RositIconButton(com.peterish8.rosit.v2.Icon.Chat, "Chat", { chat = true }, enabled = !busy)
                    androidx.compose.foundation.layout.Box {
                        RositIconButton(RositIcons.More, "Shared bucket options", { menu = true }, enabled = !busy)
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (bucketId != null) {
                                DropdownMenuItem(text = { Text("Members") }, onClick = { menu = false; showMembers() })
                                if (role == "owner") DropdownMenuItem(text = { Text("Invite someone") }, onClick = { menu = false; invite() })
                                else DropdownMenuItem(text = { Text("Leave bucket") }, onClick = { menu = false; dialog = "leave" })
                            }
                            DropdownMenuItem(text = { Text("Shared account") }, onClick = { menu = false; accountDialog = true })
                        }
                    }
                }
            }
        }
        error?.let { message -> item { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        if (!configured) item { Text("Shared buckets are not configured for this build.") }
        else if (!signedIn) {
            item { Text("Share only the memories you choose. Members can see anything added to a shared bucket; your personal library stays on this device.") }
            item { RositPrimaryButton("Continue with Google", { perform {
                val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }
                account.signIn(activity)
                if (account.currentUser == null) throw SharedRequestException("google_session")
                signedIn = true
                sessionRevision++
            } }, Modifier.fillMaxWidth(), loading = busy) }
        } else {
            if (error == sharedErrorMessage("authentication")) item {
                RositTextButton("Sign in again", { perform {
                    val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }
                    account.signIn(activity, expectedUid = checkNotNull(account.currentUser).uid)
                    sessionRevision++
                } }, enabled = !busy)
            }
            if (initialLoading) item { Text("Loading shared content...") }
            if (offlineCopy) item { Text("Showing up to 30 saved items. Membership and shared content may have changed since this offline copy was saved.") }
            if (bucketId == null) {
                // Off until wanted. The switch lives in here, so nothing outside speaks of it.
                item {
                    val prefs by V2Store.watch(context).collectAsState()
                    Entry("Button beside the bar", switch = prefs.beside, ink = NIGHT_INK) { V2Store.update(context) { it.copy(beside = !it.beside) } }
                    if (prefs.beside) Text("On Home, swipe the bar at the bottom to the right.")
                }
                if (buckets.isEmpty() && !busy && !initialLoading && error == null) item { Text("Nothing here yet. Make a bucket and invite someone, or join with the invitation they sent you.") }
                items(buckets, key = { it.id }) { bucket -> RositSecondaryButton(bucket.name, { openBucket(bucket) }, Modifier.fillMaxWidth()) }
                item { RositPrimaryButton("New shared bucket", { openDialog("create") }, Modifier.fillMaxWidth(), enabled = !busy && !offlineCopy) }
                item { RositTextButton("Join with a code", { openDialog("join") }, enabled = !busy && !offlineCopy) }
                item { Text("Shared online with the people you invite. Personal buckets stay on this device.") }
            } else {
                item { Text("Members can see the memories you add here.") }
                item { RositPrimaryButton("Add a note", { openDialog("note") }, Modifier.fillMaxWidth(), enabled = !busy) }
                if (offlineCopy) item { Text("New notes and selected files will wait on this device until they can upload.") }
                item { RositSecondaryButton("Add photo or voice file", { picker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/mpeg", "audio/ogg", "audio/webm")) }, Modifier.fillMaxWidth(), enabled = !busy) }
                val pending = work.filter { "bucket:$bucketId" in it.tags }
                    .groupBy { item -> item.tags.firstOrNull { it.startsWith("operation:") } ?: item.id.toString() }
                    .values.map { attempts ->
                        attempts.firstOrNull { it.state == WorkInfo.State.SUCCEEDED }
                            ?: attempts.firstOrNull { !it.state.isFinished }
                            ?: attempts.first()
                    }.filter { item ->
                        val operation = item.tags.firstOrNull { it.startsWith("operation:") }?.removePrefix("operation:")
                        item.state != WorkInfo.State.SUCCEEDED && item.state != WorkInfo.State.CANCELLED && operation in pendingOperations
                    }
                items(pending, key = { it.id }) { item ->
                    Column {
                        Text(when {
                            item.state == WorkInfo.State.RUNNING && "kind:note" in item.tags -> "Saving note…"
                            item.state == WorkInfo.State.RUNNING -> "Uploading…"
                            item.state != WorkInfo.State.FAILED && "kind:note" in item.tags -> "Note waiting to sync"
                            item.state != WorkInfo.State.FAILED -> "Waiting to upload"
                            item.outputData.getString("reason") == "account_changed" -> "Sign in with the account that selected this file."
                            else -> sharedErrorMessage(item.outputData.getString("reason") ?: "service") + " Your selected file is still on this device."
                        })
                        val operation = item.tags.firstOrNull { it.startsWith("operation:") }?.removePrefix("operation:")
                        if (item.state == WorkInfo.State.FAILED && operation != null) RositTextButton(when (item.outputData.getString("reason")) { "expired" -> "Start upload again"; "authentication" -> "Sign in and retry"; else -> "Retry upload" }, { perform {
                            if (item.outputData.getString("reason") == "authentication") {
                                val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }

                                account.signIn(activity, expectedUid = checkNotNull(activeUid))
                            }
                            if (item.outputData.getString("reason") == "expired") queue.restartExpired(operation) else queue.retry(operation)
                            pendingOperations = queue.pendingOperations()
                        } }, enabled = !busy)
                        if (item.state == WorkInfo.State.FAILED && operation != null) RositTextButton("Remove local pending copy", { discarding = operation; dialog = "discard" }, enabled = !busy)
                    }
                }
                if (contributions.isEmpty() && !busy && !initialLoading && error == null) item { Text("No shared memories yet.") }
                items(contributions, key = { it.id }) { memory ->
                    Column(Modifier.fillMaxWidth().padding(vertical = RositSpace.s)) {
                        Text(members.firstOrNull { it.subject == memory.author }?.name ?: "Member")
                        if (memory.mediaId != null) RositSecondaryButton(if (memory.kind == "photo") "Open shared photo" else "Play shared voice recording", { viewing = memory }, Modifier.fillMaxWidth())
                        else Text(memory.text.orEmpty())
                    }
                }
            }
            if (next != null) item { RositTextButton("Load more", { perform { refresh(next) } }) }
            item { RositTextButton("Refresh", { perform { refresh() } }, enabled = !busy) }
        }
    }
    if (accountDialog) SharedAccountDialog { accountDialog = false; signedIn = account.currentUser != null; sessionRevision++; if (!signedIn) { onShut(); bucketId = null; buckets = emptyList(); contributions = emptyList(); members = emptyList(); offlineCopy = false } }
    if (dialog in setOf("create", "join", "note")) {
        val current = dialog
        AlertDialog(onDismissRequest = { if (!busy) dialog = null }, title = { Text(when (current) { "create" -> "New shared bucket"; "join" -> "Join a shared bucket"; else -> "Add a note" }) }, text = {
            Column {
                if (current == "note") Text("This note will be uploaded and visible to all members.")
                error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (current == "join") Text("Paste the invitation you were sent. The whole message is fine.")
                RositTextField(value, { value = it }, when (current) { "create" -> "Bucket name"; "join" -> "Invitation"; else -> "Note" }, minLines = if (current == "create") 1 else 3)
                if (current == "join") {
                    val clipboard = LocalClipboardManager.current
                    RositTextButton("Paste", { clipboard.getText()?.let { value = it.text } }, enabled = !busy)
                    if (value.isNotBlank() && invitationIn(value) == null) Text("There is no invitation code in this.")
                }
            }
        }, confirmButton = { RositTextButton(if (current == "join") "Join" else "Save", { perform {
            val api = checkNotNull(service)
            val made = when (current) {
                "create" -> api.createBucket(value, operationId)
                "join" -> api.acceptInvite(checkNotNull(invitationIn(value)))
                else -> { queue.enqueueNote(checkNotNull(bucketId), value, operationId); null }
            }
            dialog = null; value = ""
            if (made == null) pendingOperations = queue.pendingOperations()
            else {
                // Straight into what was just made or joined.
                refresh()
                while (buckets.none { it.id == made } && next != null) refresh(next)
                buckets.firstOrNull { it.id == made }?.let(::openBucket)
            }
        } }, enabled = (if (current == "join") invitationIn(value) != null else value.isNotBlank()) && !busy) }, dismissButton = { RositTextButton("Cancel", { dialog = null }, enabled = !busy) })
    }
    if (dialog == "invite") AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Invite someone") }, text = { Text("Send this to one person. It works once, for seven days, and whoever uses it can see this bucket. Tell them the password yourself.") }, confirmButton = { RositTextButton("Send invitation", {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invitationMessage(inviteToken))
        context.startActivity(Intent.createChooser(send, "Share invitation"))
    }) }, dismissButton = { RositTextButton("Close", { dialog = null; inviteToken = "" }) })
    if (dialog == "leave") AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Leave this bucket?") }, text = { Text("You’ll lose access to its shared memories. What you shared in the chat stays for the others, so stop sharing it first if you want it gone.") }, confirmButton = { RositTextButton("Leave", { perform { checkNotNull(service).leave(checkNotNull(bucketId)); ChatSync(context, checkNotNull(activeUid)).forget(checkNotNull(bucketId)); dialog = null; bucketId = null } }, enabled = !busy) }, dismissButton = { RositTextButton("Cancel", { dialog = null }) })
    if (dialog == "members") AlertDialog(onDismissRequest = { if (!busy) dialog = null }, title = { Text("Members") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            members.forEach { member ->
                Text("${member.name} · ${member.role}")
                if (role == "owner" && member.role != "owner") RositTextButton("Remove ${member.name}", { removing = member; dialog = "remove" }, enabled = !busy)
            }
            membersNext?.let { cursor -> RositTextButton("Load more", { perform { val page = checkNotNull(service).members(checkNotNull(bucketId), cursor); members = members + page.items; membersNext = page.nextCursor } }, enabled = !busy) }
        }
    }, confirmButton = { RositTextButton("Close", { dialog = null }, enabled = !busy) })
    if (dialog == "remove" && removing != null) AlertDialog(onDismissRequest = { if (!busy) dialog = "members" }, title = { Text("Remove ${removing?.name}?") }, text = { Text("They will lose access to this bucket. Copies they already saved cannot be recalled.") }, confirmButton = { RositTextButton("Remove", { perform {
        checkNotNull(service).removeMember(checkNotNull(bucketId), checkNotNull(removing).subject)
        val page = checkNotNull(service).members(checkNotNull(bucketId)); members = page.items; membersNext = page.nextCursor; removing = null; dialog = "members"
    } }, enabled = !busy) }, dismissButton = { RositTextButton("Cancel", { removing = null; dialog = "members" }, enabled = !busy) })
    if (dialog == "discard" && discarding != null) AlertDialog(onDismissRequest = { if (!busy) dialog = null }, title = { Text("Remove pending copy?") }, text = { Text("This removes the local pending file. It does not remove anything that may already have reached shared storage.") }, confirmButton = { RositTextButton("Remove local copy", { perform {
        queue.discardFailed(checkNotNull(discarding)); pendingOperations = queue.pendingOperations(); discarding = null; dialog = null
    } }, enabled = !busy) }, dismissButton = { RositTextButton("Cancel", { discarding = null; dialog = null }, enabled = !busy) })
    viewing?.let { item -> SharedMediaDialog(checkNotNull(service), item) { viewing = null } }
}
