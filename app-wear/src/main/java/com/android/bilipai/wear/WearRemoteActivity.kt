package com.android.bilipai.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

private const val WEAR_PATH_COMMAND = "/bilipai/wear/command"
private const val WEAR_PATH_STATE = "/bilipai/wear/state"

private data class WearUiState(
    val title: String? = null,
    val author: String = "",
    val playing: Boolean = false,
    val speed: Float = 1.0f,
    val canPrevious: Boolean = false,
    val canNext: Boolean = false,
    val locked: Boolean = false,
    val hasReceivedState: Boolean = false,
)

class WearRemoteActivity : ComponentActivity() {

    private var state by mutableStateOf(WearUiState())
    private var disconnected by mutableStateOf(false)
    private var requestId = 0L
    private var windowGeneration = 0L
    private var active = false
    private var listening = false
    private val timeout = Runnable { showDisconnected() }
    private val listener = MessageClient.OnMessageReceivedListener { event ->
        if (active && event.path == WEAR_PATH_STATE) {
            val next = parseWearState(event.data)
            if (next != null) {
                window.decorView.removeCallbacks(timeout)
                requestId++
                disconnected = false
                state = next
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearRemoteScreen(state, disconnected, ::sendCommandToPhone)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        active = true
        requestState()
    }

    override fun onPause() {
        active = false
        windowGeneration++
        requestId++
        window.decorView.removeCallbacks(timeout)
        Wearable.getMessageClient(this).removeListener(listener)
        listening = false
        state = WearUiState()
        super.onPause()
    }

    private fun showDisconnected() {
        requestId++
        window.decorView.removeCallbacks(timeout)
        state = WearUiState()
        disconnected = true
    }

    private fun requestState() {
        disconnected = false
        val id = ++requestId
        window.decorView.removeCallbacks(timeout)
        window.decorView.postDelayed(timeout, 8_000L)
        Wearable.getMessageClient(this).addListener(listener).addOnCompleteListener { result ->
            if (!active || id != requestId) return@addOnCompleteListener
            listening = result.isSuccessful
            if (listening) sendCommandToPhone("request_state") else showDisconnected()
        }
    }

    private fun sendCommandToPhone(command: String) {
        if (!active) return
        if (!listening) {
            requestState()
            return
        }
        disconnected = false
        val id = ++requestId
        window.decorView.removeCallbacks(timeout)
        // The phone allows six seconds for a cold playback service to respond.
        window.decorView.postDelayed(timeout, 8_000L)
        val generation = windowGeneration
        Wearable.getNodeClient(this).connectedNodes.addOnCompleteListener { task ->
            if (!active || generation != windowGeneration) return@addOnCompleteListener
            val nodes = if (task.isSuccessful) task.result else emptyList()
            if (nodes.isEmpty()) {
                if (id == requestId) showDisconnected()
                return@addOnCompleteListener
            }
            val client = Wearable.getMessageClient(this)
            var failures = 0
            nodes.forEach { node ->
                client.sendMessage(node.id, WEAR_PATH_COMMAND, command.toByteArray(Charsets.UTF_8))
                    .addOnFailureListener {
                        failures++
                        if (failures == nodes.size && active && id == requestId) showDisconnected()
                    }
            }
        }
    }
}

private fun parseWearState(data: ByteArray): WearUiState? = try {
    val obj = JSONObject(data.toString(Charsets.UTF_8))
    if (obj.optBoolean("locked", false)) {
        WearUiState(locked = true, hasReceivedState = true)
    } else {
        WearUiState(
            title = obj.optString("title", "").ifBlank { null },
            author = obj.optString("author", ""),
            playing = obj.optBoolean("playing", false),
            speed = obj.optDouble("speed", 1.0).toFloat(),
            canPrevious = obj.optBoolean("canPrevious", false),
            canNext = obj.optBoolean("canNext", false),
            hasReceivedState = true,
        )
    }
} catch (_: org.json.JSONException) {
    null
}

@Composable
private fun WearRemoteScreen(
    uiState: WearUiState,
    disconnected: Boolean,
    sendCommand: (String) -> Unit,
) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onRotaryScrollEvent { event ->
                scope.launch { scroll.scrollBy(event.verticalScrollPixels) }
                true
            }
            .focusRequester(focus)
            .focusable()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val displayTitle = uiState.title ?: when {
            disconnected -> stringResource(R.string.wear_disconnected)
            !uiState.hasReceivedState -> stringResource(R.string.wear_waiting_phone)
            uiState.locked -> stringResource(R.string.wear_phone_locked)
            else -> stringResource(R.string.wear_nothing_playing)
        }
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (uiState.author.isNotBlank()) {
            Text(
                text = uiState.author,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (disconnected || uiState.locked) {
            Button(onClick = { sendCommand("request_state") }) {
                Text(stringResource(R.string.wear_retry))
            }
        } else if (uiState.hasReceivedState) {
            Button(onClick = { sendCommand("toggle_play") }) {
                Text(stringResource(if (uiState.playing) R.string.wear_action_pause else R.string.wear_action_play))
            }
            val compact = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = { sendCommand("seek_backward_15s") },
                    modifier = Modifier.weight(1f), contentPadding = compact,
                ) { Text("-15s") }
                FilledTonalButton(
                    onClick = { sendCommand("seek_forward_15s") },
                    modifier = Modifier.weight(1f), contentPadding = compact,
                ) { Text("+15s") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = { sendCommand("previous_item") }, enabled = uiState.canPrevious,
                    modifier = Modifier.weight(1f), contentPadding = compact,
                ) { Text(stringResource(R.string.wear_action_previous)) }
                FilledTonalButton(
                    onClick = { sendCommand("next_item") }, enabled = uiState.canNext,
                    modifier = Modifier.weight(1f), contentPadding = compact,
                ) { Text(stringResource(R.string.wear_action_next)) }
            }
            FilledTonalButton(onClick = { sendCommand("cycle_speed") }) { Text("${uiState.speed}x") }
        }
    }
}
