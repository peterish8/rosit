package com.peterish8.rosit.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositInfoButton
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.features.updates.ApkVerdict
import com.peterish8.rosit.features.updates.Upgrade
import com.peterish8.rosit.features.updates.UpgradeProblem
import com.peterish8.rosit.features.updates.apkVerdict
import com.peterish8.rosit.features.updates.canInstall
import com.peterish8.rosit.features.updates.download
import com.peterish8.rosit.features.updates.fetchUpgrade
import com.peterish8.rosit.features.updates.formatSize
import com.peterish8.rosit.features.updates.isNewer
import com.peterish8.rosit.features.updates.openInstallSettings
import com.peterish8.rosit.features.updates.openInstaller
import com.peterish8.rosit.features.updates.openReleasePage
import com.peterish8.rosit.features.updates.releasedAgo
import com.peterish8.rosit.features.updates.upgradeFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the "App updates" card is doing, one step at a time. */
sealed interface UpdateState {
    data object Resting : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Available(val upgrade: Upgrade) : UpdateState
    data class Downloading(val upgrade: Upgrade, val percent: Int) : UpdateState
    data class Ready(val upgrade: Upgrade) : UpdateState
    /** Android still has to allow installs from rosit. */
    data class Permit(val upgrade: Upgrade) : UpdateState
    data class Stopped(val problem: UpgradeProblem) : UpdateState
}

/**
 * Checks, downloads and installs a GitHub build only when the owner asks. Nothing is checked on
 * its own, and no update file is opened before its package, code and signer are checked.
 */
class AppUpdatesViewModel(application: Application) : AndroidViewModel(application) {
    var state by mutableStateOf<UpdateState>(UpdateState.Resting)
        private set
    private var file: File? = null
    private var job: Job? = null
    private val installedCode = BuildConfig.VERSION_CODE.toLong()

    fun check() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { fetchUpgrade() }
            state = outcome.fold(
                onSuccess = { upgrade ->
                    if (isNewer(upgrade, installedCode, BuildConfig.VERSION_NAME)) {
                        UpdateState.Available(upgrade)
                    } else {
                        UpdateState.UpToDate(upgrade.version ?: BuildConfig.VERSION_NAME)
                    }
                },
                onFailure = { stop -> UpdateState.Stopped(stop as? UpgradeProblem ?: UpgradeProblem.Unreadable) },
            )
        }
    }

    fun download() {
        val available = state as? UpdateState.Available ?: return
        val destination = upgradeFile(getApplication())
        job = viewModelScope.launch {
            state = UpdateState.Downloading(available.upgrade, 0)
            try {
                withContext(Dispatchers.IO) {
                    download(
                        upgrade = available.upgrade,
                        destination = destination,
                        onProgress = { percent ->
                            withContext(Dispatchers.Main.immediate) {
                                state = UpdateState.Downloading(available.upgrade, percent)
                            }
                        },
                    )
                }
                installWhenChecked(available.upgrade)
            } catch (cancelled: CancellationException) {
                destination.delete()
                state = UpdateState.Stopped(UpgradeProblem.Cancelled)
                throw cancelled
            } catch (failure: Exception) {
                state = UpdateState.Stopped(failure as? UpgradeProblem ?: UpgradeProblem.Unreadable)
            }
        }
    }

    fun cancel() {
        if (state is UpdateState.Downloading) {
            job?.cancel()
        } else if (state is UpdateState.Permit) {
            file?.delete()
            file = null
            state = UpdateState.Resting
        }
    }

    /** Android's own installer gets the file; the app returns to the card while it asks. */
    fun install() {
        val upgrade = when (val current = state) {
            is UpdateState.Ready -> current.upgrade
            is UpdateState.Permit -> current.upgrade
            else -> return
        }
        val downloaded = file ?: return
        if (!canInstall(getApplication())) {
            openInstallSettings(getApplication())
            state = UpdateState.Permit(upgrade)
        } else if (openInstaller(getApplication(), downloaded)) {
            state = UpdateState.Ready(upgrade)
        } else {
            state = UpdateState.Stopped(UpgradeProblem.InstallerUnavailable)
        }
    }

    /** Coming back from the install setting: carry on once Android allows installs. */
    fun resume() {
        val current = state as? UpdateState.Permit ?: return
        if (canInstall(getApplication())) state = UpdateState.Ready(current.upgrade)
    }

    fun openPage() {
        openReleasePage(getApplication())
    }

    private fun installWhenChecked(upgrade: Upgrade) {
        val context = getApplication<Application>()
        val downloaded = upgradeFile(context)
        when (val verdict = apkVerdict(context, downloaded, installedCode)) {
            is ApkVerdict.Ready -> {
                file = downloaded
                state = if (canInstall(context)) UpdateState.Ready(upgrade) else UpdateState.Permit(upgrade)
            }
            is ApkVerdict.Refused -> {
                downloaded.delete()
                file = null
                state = UpdateState.Stopped(verdict.problem)
            }
        }
    }
}

/**
 * The card under Library. It says plainly that GitHub is the only place rosit looks, and only when
 * the owner taps; the version row always names the copy on this phone.
 */
@Composable
fun AppUpdatesContent(viewModel: AppUpdatesViewModel = viewModel()) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.resume()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(Modifier.fillMaxWidth()) {
        RositSupportText("This device · rosit ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        RositSupportText(
            "Checks the official GitHub release only when you tap.",
            modifier = Modifier.padding(top = RositSpace.xs),
        )
        when (val state = viewModel.state) {
            is UpdateState.Resting -> RositPrimaryButton(
                "Check for updates",
                viewModel::check,
                modifier = Modifier.padding(top = RositSpace.s),
                icon = RositIcons.Download,
            )
            is UpdateState.Checking -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                RositSupportText("Checking for a newer build…")
            }
            is UpdateState.UpToDate -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                Text("You’re up to date · rosit ${state.version}")
                RositTextButton("Check again", viewModel::check, Modifier.padding(top = RositSpace.xs))
            }
            is UpdateState.Available -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                val upgrade = state.upgrade
                Text(upgradeTitle(upgrade), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                RositSupportText(upgradeSubtitle(upgrade))
                Row(
                    Modifier.fillMaxWidth().padding(top = RositSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RositSupportText(
                        "Test builds need a verified encrypted backup before switching.",
                        modifier = Modifier.weight(1f),
                    )
                    RositInfoButton(InfoTopic.AppUpdates)
                }
                RositTextButton("Release notes", viewModel::openPage)
                RositPrimaryButton(
                    "Download update",
                    viewModel::download,
                    modifier = Modifier.padding(top = RositSpace.s),
                    icon = RositIcons.Download,
                )
            }
            is UpdateState.Downloading -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                Text("Downloading update… ${state.percent}%")
                LinearProgressIndicator(
                    progress = { state.percent / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = RositSpace.xs).height(6.dp),
                )
                RositTextButton("Cancel", viewModel::cancel, Modifier.padding(top = RositSpace.xs))
            }
            is UpdateState.Ready -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                RositSupportText("Ready to install. Android updates rosit in place.")
                RositPrimaryButton(
                    "Install update",
                    viewModel::install,
                    modifier = Modifier.padding(top = RositSpace.s),
                    icon = RositIcons.Download,
                )
            }
            is UpdateState.Permit -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                RositSupportText("Allow rosit updates in Android settings to continue.")
                RositPrimaryButton(
                    "Open Android settings",
                    viewModel::install,
                    modifier = Modifier.padding(top = RositSpace.s),
                    icon = RositIcons.Settings,
                )
                RositTextButton("Not now", viewModel::cancel, Modifier.padding(top = RositSpace.xs))
            }
            is UpdateState.Stopped -> Column(Modifier.fillMaxWidth().padding(top = RositSpace.s)) {
                RositSupportText(state.problem.message ?: "The update stopped.")
                RositTextButton("Try again", viewModel::check, Modifier.padding(top = RositSpace.xs))
                if (state.problem == UpgradeProblem.WrongSigner) {
                    RositTextButton("Open the release page", viewModel::openPage)
                }
            }
        }
    }
}

private fun upgradeTitle(upgrade: Upgrade): String {
    val version = upgrade.version ?: "A newer build"
    val code = upgrade.versionCode?.let { " · $it" } ?: ""
    return "rosit $version$code is here"
}

private fun upgradeSubtitle(upgrade: Upgrade): String {
    val size = upgrade.sizeBytes?.let(::formatSize)
    val released = upgrade.publishedAt?.let(::releasedAgo)
    return listOfNotNull(size, released).joinToString(" · ").ifBlank { "On the release page" }
}
