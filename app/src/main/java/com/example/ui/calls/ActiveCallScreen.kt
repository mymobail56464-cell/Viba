package com.example.ui.calls

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.CallQualityMode
import com.example.data.model.IceCandidateModel
import com.example.localization.BivaLocalization
import com.example.ui.theme.BivaCyan
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.BivaViolet
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.BivaMainViewModel
import com.example.webrtc.AudioRoute
import com.example.webrtc.WebRtcCallEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

@Composable
fun ActiveCallScreen(
    callId: String,
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    lowDataMode: Boolean,
    onCallEnded: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)

    val callSession by remember(callId) {
        viewModel.callRepository.observeCallSession(callId)
    }.collectAsStateWithLifecycle(initialValue = null)

    val remoteCandidates by remember(callId) {
        viewModel.callRepository.observeIceCandidates(callId, viewModel.currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList<IceCandidateModel>())

    val networkHealth by viewModel.networkHealth.collectAsStateWithLifecycle()

    var permissionsGranted by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    var cameraOn by remember { mutableStateOf(true) }
    var audioRoute by remember { mutableStateOf(AudioRoute.SPEAKER) }
    var durationSec by remember { mutableLongStateOf(0L) }
    var engineInitialized by remember { mutableStateOf(false) }
    var offerDispatched by remember { mutableStateOf(false) }
    var answerDispatched by remember { mutableStateOf(false) }

    val session = callSession
    val isVideoCall = session?.callType == "video"
    val latestParticipants by rememberUpdatedState(session?.participantUids.orEmpty())

    val engine = remember(callId) {
        WebRtcCallEngine(
            context = context,
            onLocalOfferOrAnswer = { type, sdp ->
                scope.launch {
                    if (type == "offer") {
                        viewModel.callRepository.updateCallSdpAndStatus(callId, offerSdp = sdp)
                    } else {
                        viewModel.callRepository.updateCallSdpAndStatus(
                            callId = callId,
                            status = "connected",
                            answerSdp = sdp
                        )
                    }
                }
            },
            onLocalIceCandidate = { sdpMid, index, candidate ->
                val participants = latestParticipants
                if (participants.size >= 2) {
                    scope.launch {
                        viewModel.callRepository.addIceCandidate(callId, participants, sdpMid, index, candidate)
                    }
                }
            },
            onConnectionStateChanged = { state ->
                if (state == PeerConnection.PeerConnectionState.CONNECTED) {
                    scope.launch {
                        viewModel.callRepository.updateCallSdpAndStatus(callId, status = "connected")
                    }
                } else if (state == PeerConnection.PeerConnectionState.FAILED ||
                    state == PeerConnection.PeerConnectionState.DISCONNECTED
                ) {
                    // Attempt automatic ICE restart on temporary network loss
                    scope.launch {
                        delay(1500)
                        viewModel.callRepository.updateCallSdpAndStatus(
                            callId = callId,
                            qualityMode = CallQualityMode.LOW_DATA
                        )
                    }
                }
            }
        )
    }

    val stats by engine.stats.collectAsStateWithLifecycle()

    DisposableEffect(engine) {
        onDispose {
            engine.dispose()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioOk = results[Manifest.permission.RECORD_AUDIO] == true
        permissionsGranted = audioOk
        if (!audioOk) {
            viewModel.emitMessage("Microphone permission is required for calling")
        }
    }

    LaunchedEffect(session?.id, session?.callType) {
        val currentSession = session ?: return@LaunchedEffect
        val videoNeeded = currentSession.callType == "video"
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCamera = !videoNeeded || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio && hasCamera) {
            permissionsGranted = true
        } else {
            val needed = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (videoNeeded) add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }.toTypedArray()
            permissionLauncher.launch(needed)
        }
    }

    // Initialize WebRTC PeerConnection once permissions + call session exist
    LaunchedEffect(permissionsGranted, session?.id) {
        val s = session ?: return@LaunchedEffect
        if (permissionsGranted && !engineInitialized) {
            engineInitialized = true
            val initialQuality = if (lowDataMode) CallQualityMode.LOW_DATA else networkHealth.recommendedQuality
            engine.initialize(isVideoCall = s.callType == "video", initialQuality = initialQuality)
            cameraOn = s.callType == "video" && initialQuality != CallQualityMode.AUDIO_ONLY
            audioRoute = if (s.callType == "video") AudioRoute.SPEAKER else AudioRoute.EARPIECE
            if (s.callerId == viewModel.currentUserId && !offerDispatched) {
                offerDispatched = true
                engine.createOffer(s.callType == "video")
            }
        }
    }

    // Handle remote offer / answer & ICE candidates
    LaunchedEffect(engineInitialized, session?.offerSdp, session?.answerSdp) {
        val s = session ?: return@LaunchedEffect
        if (!engineInitialized) return@LaunchedEffect
        if (s.callerId != viewModel.currentUserId && s.offerSdp.isNotBlank() && !answerDispatched) {
            answerDispatched = true
            engine.handleRemoteOfferAndCreateAnswer(s.offerSdp, s.callType == "video")
        } else if (s.callerId == viewModel.currentUserId && s.answerSdp.isNotBlank()) {
            engine.handleRemoteAnswer(s.answerSdp)
        }
    }

    LaunchedEffect(engineInitialized, remoteCandidates) {
        if (engineInitialized && remoteCandidates.isNotEmpty()) {
            engine.addRemoteIceCandidates(remoteCandidates, viewModel.currentUserId)
        }
    }

    // Adaptive quality & stats polling loop
    LaunchedEffect(engineInitialized, networkHealth.recommendedQuality, lowDataMode) {
        if (!engineInitialized) return@LaunchedEffect
        val targetQuality = if (lowDataMode && networkHealth.recommendedQuality == CallQualityMode.HD) {
            CallQualityMode.LOW_DATA
        } else {
            networkHealth.recommendedQuality
        }
        engine.applyQualityProfile(targetQuality)
    }

    LaunchedEffect(session?.status) {
        if (session?.status == "connected") {
            while (true) {
                delay(1000)
                durationSec += 1
                if (durationSec % 5L == 0L) {
                    engine.pollStats()
                }
            }
        } else if (session?.status == "ended" || session?.status == "rejected") {
            onCallEnded()
        }
    }

    val endCallAction: () -> Unit = {
        scope.launch {
            val nextStatus = if (session?.status == "connected") "ended" else "missed"
            viewModel.callRepository.updateCallSdpAndStatus(
                callId = callId,
                status = nextStatus,
                durationSec = durationSec
            )
            onCallEnded()
        }
    }

    BackHandler(onBack = endCallAction)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0F24), BivaDeepBlue, Color(0xFF0C122B))
                )
            )
            .systemBarsPadding()
    ) {
        // Remote Video Renderer
        if (isVideoCall && engineInitialized && stats.qualityMode != CallQualityMode.AUDIO_ONLY) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { engine.attachRemoteRenderer(it) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Call Info & Network Quality Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = if (stats.suggestAudioOnly) Color.Yellow else BivaCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${stats.qualityMode.name} · ${stats.connectionState} · ${stats.rttMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                if (isVideoCall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    IconButton(
                        onClick = {
                            val act = context as? Activity
                            if (act != null) {
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(9, 16))
                                    .build()
                                act.enterPictureInPictureMode(params)
                            }
                        }
                    ) {
                        Icon(
                            Icons.Filled.PictureInPictureAlt,
                            contentDescription = "Picture in Picture",
                            tint = Color.White
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = if ((session?.participantUids?.size ?: 0) > 2) {
                    "Group ${session?.callType ?: "voice"} call (${session?.participantUids?.size})"
                } else {
                    session?.callerName ?: "Biva Call"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(Modifier.height(4.dp))

            val mm = (durationSec / 60).toString().padStart(2, '0')
            val ss = (durationSec % 60).toString().padStart(2, '0')
            Text(
                text = if (session?.status == "connected") "$mm:$ss" else strings.connectingCall,
                style = MaterialTheme.typography.titleMedium,
                color = if (session?.status == "connected") OnlineGreen else Color.White.copy(alpha = 0.78f)
            )

            if (stats.suggestAudioOnly && isVideoCall && stats.qualityMode != CallQualityMode.AUDIO_ONLY) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        cameraOn = false
                        engine.applyQualityProfile(CallQualityMode.AUDIO_ONLY)
                        scope.launch {
                            viewModel.callRepository.updateCallSdpAndStatus(callId, qualityMode = CallQualityMode.AUDIO_ONLY)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BivaViolet)
                ) {
                    Text(strings.audioOnlyFallback, color = Color.White)
                }
            }
        }

        // Local Camera PiP Thumbnail
        if (isVideoCall && cameraOn && engineInitialized && stats.qualityMode != CallQualityMode.AUDIO_ONLY) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { engine.attachLocalRenderer(it) }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .size(width = 112.dp, height = 156.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        }

        // Bottom Controls Bar
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute
                    CallControlCircle(
                        icon = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (micMuted) "Unmute" else "Mute",
                        active = micMuted,
                        onClick = {
                            micMuted = !micMuted
                            engine.setMicMuted(micMuted)
                        }
                    )

                    // Audio Route (Speaker / Earpiece / Bluetooth)
                    CallControlCircle(
                        icon = if (audioRoute == AudioRoute.BLUETOOTH) Icons.Filled.BluetoothAudio else Icons.Filled.VolumeUp,
                        label = audioRoute.name.lowercase().replaceFirstChar { it.uppercase() },
                        active = audioRoute != AudioRoute.EARPIECE,
                        onClick = {
                            audioRoute = when {
                                audioRoute == AudioRoute.EARPIECE -> AudioRoute.SPEAKER
                                audioRoute == AudioRoute.SPEAKER && engine.isBluetoothAudioAvailable() -> AudioRoute.BLUETOOTH
                                else -> AudioRoute.EARPIECE
                            }
                            engine.configureAudioRoute(audioRoute)
                        }
                    )

                    if (isVideoCall) {
                        CallControlCircle(
                            icon = if (cameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            label = if (cameraOn) "Cam On" else "Cam Off",
                            active = !cameraOn,
                            onClick = {
                                cameraOn = !cameraOn
                                engine.setCameraEnabled(cameraOn)
                            }
                        )
                        CallControlCircle(
                            icon = Icons.Filled.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = { engine.switchCamera() }
                        )
                    } else {
                        CallControlCircle(
                            icon = Icons.Filled.Refresh,
                            label = "Reconnect",
                            active = false,
                            onClick = { engine.restartIce() }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = endCallAction,
                        colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(width = 160.dp, height = 56.dp)
                            .testTag("end_call_button")
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End Call", tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("End Call", color = Color.White)
                    }
                }
                if (isVideoCall) {
                    TextButton(onClick = { engine.restartIce() }) {
                        Text("Reconnect ICE", color = BivaCyan, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (active) BivaViolet else Color.White.copy(alpha = 0.16f))
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
