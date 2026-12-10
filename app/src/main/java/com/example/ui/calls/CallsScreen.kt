package com.example.ui.calls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import com.example.ui.components.BivaStateContent
import com.example.ui.theme.BivaViolet
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    onOpenCallSession: (callId: String) -> Unit,
    onStartNewCall: (participantUids: List<String>, isVideo: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)
    val callsState by viewModel.callHistory.collectAsStateWithLifecycle()
    val creatorsState by viewModel.creators.collectAsStateWithLifecycle()
    var showNewCallDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.callsTab) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCallDialog = true },
                containerColor = BivaViolet,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_call_fab")
            ) {
                Icon(Icons.Filled.AddIcCall, contentDescription = "Start Voice or Video Call")
            }
        }
    ) { innerPadding ->
        BivaStateContent(state = callsState) { calls ->
            val incoming = calls.filter { it.status == "ringing" && it.callerId != viewModel.currentUserId }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (incoming.isNotEmpty()) {
                    items(incoming, key = { "inc_${it.id}" }) { call ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "${strings.incomingCall} (${call.callType.uppercase()})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BivaViolet
                                )
                                Text(
                                    text = "${call.callerName} (@${call.callerBivaId})",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onOpenCallSession(call.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.acceptCall, color = Color.White)
                                    }
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                viewModel.callRepository.updateCallSdpAndStatus(call.id, status = "rejected")
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.declineCall, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                if (calls.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Call, contentDescription = null, tint = BivaViolet, modifier = Modifier.size(44.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("No call history yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Start an encrypted 1:1 or group voice/video call with adaptive Low-Data support.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(calls, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == viewModel.currentUserId
                        val isMissed = call.status == "missed" || call.status == "rejected"
                        val icon = when {
                            isMissed -> Icons.Filled.CallMissed
                            isOutgoing -> Icons.Filled.CallMade
                            else -> Icons.Filled.CallReceived
                        }
                        val others = call.participantUids.filter { it != viewModel.currentUserId }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (call.status == "ringing" || call.status == "connected") {
                                        onOpenCallSession(call.id)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = call.status,
                                    tint = if (isMissed) CallDeclineRed else OnlineGreen
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (call.participantUids.size > 2) {
                                            "Group ${call.callType} call (${call.participantUids.size})"
                                        } else {
                                            "${call.callerName} (@${call.callerBivaId})"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${call.status} · ${call.durationSec}s · ${call.qualityMode} · ${
                                            InternationalSupport.formatTimestamp(call.createdAt, language)
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (others.isNotEmpty()) {
                                    IconButton(onClick = { onStartNewCall(others, false) }) {
                                        Icon(Icons.Filled.Call, contentDescription = strings.voiceCall)
                                    }
                                    IconButton(onClick = { onStartNewCall(others, true) }) {
                                        Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCallDialog) {
        val availableUsers = ((creatorsState as? UiState.Success)?.data ?: emptyList<PublicProfile>())
            .filter { it.userId != viewModel.currentUserId }
        val selected = remember { mutableStateListOf<String>() }

        AlertDialog(
            onDismissRequest = { showNewCallDialog = false },
            title = { Text("Start Voice or Video Call") },
            text = {
                if (availableUsers.isEmpty()) {
                    Text("No contacts available yet.")
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(availableUsers, key = { it.userId }) { user ->
                            val checked = user.userId in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selected.remove(user.userId)
                                        else selected.add(user.userId)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (checked) selected.remove(user.userId)
                                        else selected.add(user.userId)
                                    }
                                )
                                Text("${user.displayName} (@${user.bivaId})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            val list = selected.toList()
                            showNewCallDialog = false
                            onStartNewCall(list, false)
                        }
                    ) {
                        Text(strings.voiceCall)
                    }
                    Button(
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            val list = selected.toList()
                            showNewCallDialog = false
                            onStartNewCall(list, true)
                        }
                    ) {
                        Text(strings.videoCall)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCallDialog = false }) { Text("Cancel") }
            }
        )
    }
}
