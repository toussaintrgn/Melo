package org.francestudent.melo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.francestudent.melo.R
import org.francestudent.melo.data.AppRelease
import org.francestudent.melo.data.UpdateState

/** Nothing is shown unless a new version was found. */
@Composable
fun UpdateDialog(state: UpdateState, onInstall: (AppRelease) -> Unit, onLater: () -> Unit) {
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Installing -> state.release
        is UpdateState.Failed -> state.release
        else -> return
    }
    val isBusy = state is UpdateState.Downloading || state is UpdateState.Installing
    AlertDialog(
        onDismissRequest = { if (!isBusy) onLater() },
        containerColor = Palette.elevated,
        title = { Text(stringResource(R.string.update_title, release.version)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when (state) {
                        is UpdateState.Downloading -> stringResource(R.string.update_downloading)
                        is UpdateState.Installing -> stringResource(R.string.update_installing)
                        is UpdateState.Failed -> stringResource(state.reason.message)
                        else -> stringResource(R.string.update_message)
                    },
                )
                if (state is UpdateState.Downloading) {
                    LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (!isBusy) {
                TextButton({ onInstall(release) }) {
                    Text(stringResource(if (state is UpdateState.Failed) R.string.retry else R.string.update_install))
                }
            }
        },
        dismissButton = {
            if (state !is UpdateState.Installing) {
                TextButton(onLater) {
                    Text(stringResource(if (isBusy) R.string.cancel else R.string.update_later))
                }
            }
        },
    )
}

private val UpdateState.Reason.message
get() = when (this) {
    UpdateState.Reason.Download -> R.string.update_download_failed
    UpdateState.Reason.Untrusted -> R.string.update_untrusted
    UpdateState.Reason.Install -> R.string.update_install_failed
}
