package org.francestudent.melo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.ListenBrainzException
import org.francestudent.melo.data.ListenBrainzState
import org.francestudent.melo.data.ListenBrainzStore
import java.io.IOException
import java.net.SocketTimeoutException

/** Connection to ListenBrainz with the token of the user's account. Port of the iOS `ListenBrainzView`. */
@Composable
fun ListenBrainzScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val store = remember { ListenBrainzStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var token by rememberSaveable { mutableStateOf("") }
    var isConnecting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val connect = {
        isConnecting = true
        errorMessage = null
        scope.launch {
            try {
                val accepted = withContext(Dispatchers.IO) { store.connect(token) }
                if (accepted) {
                    token = ""
                } else {
                    errorMessage = resources.getString(R.string.listenbrainz_invalid_token)
                }
            } catch (error: IOException) {
                errorMessage = listenBrainzError(context, error)
            } finally {
                isConnecting = false
            }
        }
        Unit
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.listenbrainz_title))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBarSpace.current + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isConnected) {
                item(key = "account") {
                    AccountSection(
                        state = state,
                        onSend = { store.send() },
                        onDisconnect = {
                            errorMessage = null
                            store.disconnect()
                        },
                    )
                }
            } else {
                item(key = "login") {
                    LoginSection(
                        token = token,
                        onTokenChange = { token = it.trim() },
                        isConnecting = isConnecting,
                        error = errorMessage ?: if (state.isTokenRefused) stringResource(R.string.listenbrainz_invalid_token) else null,
                        onConnect = connect,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountSection(state: ListenBrainzState, onSend: () -> Unit, onDisconnect: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().panel().padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.listenbrainz_account),
                    Modifier.weight(1f),
                    color = Palette.textSecondary,
                    style = Type.body(16.sp),
                )
                Text(
                    state.userName?.ifEmpty { "—" } ?: "—",
                    style = Type.body(weight = FontWeight.SemiBold),
                )
            }
            if (state.pendingCount > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.listenbrainz_pending),
                        Modifier.weight(1f),
                        color = Palette.textSecondary,
                        style = Type.body(16.sp),
                    )
                    Text("${state.pendingCount}", style = Type.body(weight = FontWeight.SemiBold))
                }
                MeloButton(R.string.listenbrainz_send_now, Modifier.fillMaxWidth(), R.drawable.ic_update, primary = false) {
                    onSend()
                }
            }
            MeloButton(R.string.listenbrainz_disconnect, Modifier.fillMaxWidth(), R.drawable.ic_close, primary = false) {
                onDisconnect()
            }
        }
        Text(stringResource(R.string.listenbrainz_footer), color = Palette.textSecondary, style = Type.caption)
    }
}

@Composable
private fun LoginSection(
    token: String,
    onTokenChange: (String) -> Unit,
    isConnecting: Boolean,
    error: String?,
    onConnect: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().panel().padding(16.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = token,
                onValueChange = onTokenChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.listenbrainz_token)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Palette.accent,
                    focusedLabelColor = Palette.accent,
                    cursorColor = Palette.accent,
                    focusedTextColor = Palette.text,
                    unfocusedTextColor = Palette.text,
                    unfocusedBorderColor = Palette.outline,
                    unfocusedLabelColor = Palette.textSecondary,
                ),
            )
            Text(
                stringResource(R.string.listenbrainz_get_token),
                Modifier.pressable { openListenBrainzSettings(context) }.padding(vertical = 4.dp),
                Palette.accent,
                style = Type.label(15.sp, FontWeight.SemiBold),
            )
        }
        Text(stringResource(R.string.listenbrainz_login_footer), color = Palette.textSecondary, style = Type.caption)
        MeloButton(
            R.string.listenbrainz_connect,
            Modifier.fillMaxWidth(),
            R.drawable.ic_check,
            enabled = !isConnecting && token.isNotEmpty(),
            onClick = onConnect,
        )
        if (isConnecting) {
            CircularProgressIndicator(
                Modifier.size(20.dp).align(Alignment.CenterHorizontally),
                color = Palette.accent,
                strokeWidth = 2.dp,
            )
        }
        error?.let {
            Text(it, color = Color(0xFFFF9F0A), style = Type.body(14.sp))
        }
    }
}

private fun openListenBrainzSettings(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://listenbrainz.org/settings/")))
    } catch (_: ActivityNotFoundException) {
    }
}

private fun listenBrainzError(context: Context, error: IOException): String = when (error) {
    is ListenBrainzException -> when (error.status) {
        401 -> context.getString(R.string.listenbrainz_invalid_token)
        else -> context.getString(R.string.listenbrainz_error_http, error.status)
    }
    is SocketTimeoutException -> context.getString(R.string.listenbrainz_error_timeout)
    is DecodingException -> context.getString(R.string.listenbrainz_error_decoding)
    else -> context.getString(R.string.listenbrainz_error_connection)
}
