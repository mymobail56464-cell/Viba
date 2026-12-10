package com.example.webrtc

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.data.model.CallQualityMode
import com.example.data.model.IceCandidateModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }

data class WebRtcStatsSnapshot(
    val qualityMode: CallQualityMode = CallQualityMode.HD,
    val connectionState: String = "NEW",
    val packetLossPct: Double = 0.0,
    val rttMs: Long = 0L,
    val suggestAudioOnly: Boolean = false
)

class WebRtcCallEngine(
    private val context: Context,
    private val onLocalOfferOrAnswer: (type: String, sdp: String) -> Unit,
    private val onLocalIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
    private val onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val eglBase: EglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private val appliedCandidateIds = mutableSetOf<String>()
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()

    private val _stats = MutableStateFlow(WebRtcStatsSnapshot())
    val stats: StateFlow<WebRtcStatsSnapshot> = _stats.asStateFlow()

    fun initialize(isVideoCall: Boolean, initialQuality: CallQualityMode) {
        if (factory == null) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
            factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
        }

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dc: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null) {
                    onLocalIceCandidate(candidate.sdpMid ?: "0", candidate.sdpMLineIndex, candidate.sdp)
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                if (newState != null) {
                    _stats.value = _stats.value.copy(connectionState = newState.name)
                    onConnectionStateChanged(newState)
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        track.addSink(renderer)
                    }
                }
            }
        })

        // Local Audio Track
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        audioSource = factory?.createAudioSource(audioConstraints)
        localAudioTrack = factory?.createAudioTrack("biva_audio_0", audioSource)
        localAudioTrack?.let { peerConnection?.addTrack(it, listOf("biva_stream")) }

        // Local Video Track if video call & not audio-only
        if (isVideoCall && initialQuality != CallQualityMode.AUDIO_ONLY) {
            setupLocalVideo(initialQuality)
        }
        applyQualityProfile(initialQuality)
        configureAudioRoute(if (isVideoCall) AudioRoute.SPEAKER else AudioRoute.EARPIECE)
    }

    private fun setupLocalVideo(quality: CallQualityMode) {
        val enumerator = Camera2Enumerator(appContext)
        val frontCamera = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return
        val capturer = enumerator.createCapturer(frontCamera, null) ?: return
        videoCapturer = capturer
        surfaceTextureHelper = SurfaceTextureHelper.create("BivaCaptureThread", eglBase.eglBaseContext)
        videoSource = factory?.createVideoSource(capturer.isScreencast)
        capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
        val (w, h, fps) = resolutionForQuality(quality)
        try {
            capturer.startCapture(w, h, fps)
        } catch (e: Exception) {
            Log.w("WebRTC", "Camera capture start failed: ${e.message}")
        }
        localVideoTrack = factory?.createVideoTrack("biva_video_0", videoSource)
        localVideoTrack?.let { track ->
            localRenderer?.let { track.addSink(it) }
            peerConnection?.addTrack(track, listOf("biva_stream"))
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        localRenderer = renderer
        try {
            renderer.init(eglBase.eglBaseContext, null)
            renderer.setMirror(true)
            renderer.setEnableHardwareScaler(true)
            localVideoTrack?.addSink(renderer)
        } catch (_: Exception) {
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        remoteRenderer = renderer
        try {
            renderer.init(eglBase.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
            remoteVideoTrack?.addSink(renderer)
        } catch (_: Exception) {
        }
    }

    fun createOffer(isVideoCall: Boolean) {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideoCall.toString()))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp != null) {
                    pc.setLocalDescription(simpleSdpObserver("setLocalOffer"), sdp)
                    onLocalOfferOrAnswer("offer", sdp.description)
                }
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {
                Log.w("WebRTC", "createOffer failure: $error")
            }
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    fun handleRemoteOfferAndCreateAnswer(offerSdp: String, isVideoCall: Boolean) {
        val pc = peerConnection ?: return
        val remote = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIceCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideoCall.toString()))
                }
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer != null) {
                            pc.setLocalDescription(simpleSdpObserver("setLocalAnswer"), answer)
                            onLocalOfferOrAnswer("answer", answer.description)
                        }
                    }
                    override fun onSetSuccess() {}
                    override fun onCreateFailure(error: String?) {}
                    override fun onSetFailure(error: String?) {}
                }, constraints)
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(error: String?) {
                Log.w("WebRTC", "setRemoteOffer failure: $error")
            }
        }, remote)
    }

    fun handleRemoteAnswer(answerSdp: String) {
        if (remoteDescriptionSet) return
        val pc = peerConnection ?: return
        val remote = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIceCandidates()
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(error: String?) {
                Log.w("WebRTC", "setRemoteAnswer failure: $error")
            }
        }, remote)
    }

    fun addRemoteIceCandidates(candidates: List<IceCandidateModel>, currentUserId: String) {
        for (item in candidates) {
            if (item.senderId == currentUserId || item.id in appliedCandidateIds) continue
            appliedCandidateIds.add(item.id)
            val ice = IceCandidate(item.sdpMid, item.sdpMLineIndex.toInt(), item.candidate)
            if (remoteDescriptionSet) {
                peerConnection?.addIceCandidate(ice)
            } else {
                pendingRemoteCandidates.add(ice)
            }
        }
    }

    private fun flushPendingIceCandidates() {
        val pc = peerConnection ?: return
        for (c in pendingRemoteCandidates) {
            pc.addIceCandidate(c)
        }
        pendingRemoteCandidates.clear()
    }

    fun restartIce() {
        peerConnection?.restartIce()
    }

    fun setMicMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(null)
    }

    fun isBluetoothAudioAvailable(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return audioManager.availableCommunicationDevices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        }
        @Suppress("DEPRECATION")
        return runCatching { BluetoothAdapter.getDefaultAdapter()?.isEnabled == true }.getOrDefault(false)
    }

    fun configureAudioRoute(route: AudioRoute) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            val target = when (route) {
                AudioRoute.BLUETOOTH -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                AudioRoute.SPEAKER -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                AudioRoute.EARPIECE -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            }
            if (target != null) {
                audioManager.setCommunicationDevice(target)
            }
        } else {
            @Suppress("DEPRECATION")
            when (route) {
                AudioRoute.BLUETOOTH -> {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                }
                AudioRoute.SPEAKER -> {
                    audioManager.isBluetoothScoOn = false
                    audioManager.stopBluetoothSco()
                    audioManager.isSpeakerphoneOn = true
                }
                AudioRoute.EARPIECE -> {
                    audioManager.isBluetoothScoOn = false
                    audioManager.stopBluetoothSco()
                    audioManager.isSpeakerphoneOn = false
                }
            }
        }
    }

    fun applyQualityProfile(mode: CallQualityMode) {
        val pc = peerConnection ?: return
        _stats.value = _stats.value.copy(
            qualityMode = mode,
            suggestAudioOnly = mode == CallQualityMode.AUDIO_ONLY
        )
        val (maxBitrateBps, scaleDownFactor) = when (mode) {
            CallQualityMode.HD -> 1_500_000 to 1.0
            CallQualityMode.BALANCED -> 650_000 to 1.5
            CallQualityMode.LOW_DATA -> 220_000 to 2.5
            CallQualityMode.AUDIO_ONLY -> 48_000 to 4.0
        }
        if (mode == CallQualityMode.AUDIO_ONLY) {
            localVideoTrack?.setEnabled(false)
        } else {
            localVideoTrack?.setEnabled(true)
            val (w, h, fps) = resolutionForQuality(mode)
            try {
                videoCapturer?.changeCaptureFormat(w, h, fps)
            } catch (_: Exception) {
            }
        }
        for (sender in pc.senders) {
            val kind = sender.track()?.kind()
            if (kind == "video") {
                val params = sender.parameters
                for (encoding in params.encodings) {
                    encoding.maxBitrateBps = maxBitrateBps
                    encoding.scaleResolutionDownBy = scaleDownFactor
                }
                sender.parameters = params
            } else if (kind == "audio") {
                val params = sender.parameters
                for (encoding in params.encodings) {
                    encoding.maxBitrateBps = if (mode == CallQualityMode.LOW_DATA || mode == CallQualityMode.AUDIO_ONLY) 24_000 else 48_000
                }
                sender.parameters = params
            }
        }
    }

    fun pollStats() {
        val pc = peerConnection ?: return
        pc.getStats { report ->
            var packetsLost = 0L
            var packetsReceived = 0L
            var rttSec = 0.0
            for (stat in report.statsMap.values) {
                if (stat.type == "inbound-rtp") {
                    packetsLost += (stat.members["packetsLost"] as? Number)?.toLong() ?: 0L
                    packetsReceived += (stat.members["packetsReceived"] as? Number)?.toLong() ?: 0L
                }
                if (stat.type == "candidate-pair" && stat.members["state"] == "succeeded") {
                    rttSec = (stat.members["currentRoundTripTime"] as? Number)?.toDouble() ?: rttSec
                }
            }
            val total = (packetsLost + packetsReceived).coerceAtLeast(1L)
            val lossPct = (packetsLost.toDouble() / total.toDouble()) * 100.0
            val rttMs = (rttSec * 1000.0).toLong()
            val suggestAudioOnly = lossPct > 12.0 || rttMs > 900L
            _stats.value = _stats.value.copy(
                packetLossPct = lossPct,
                rttMs = rttMs,
                suggestAudioOnly = suggestAudioOnly
            )
        }
    }

    private fun resolutionForQuality(mode: CallQualityMode): Triple<Int, Int, Int> = when (mode) {
        CallQualityMode.HD -> Triple(1280, 720, 30)
        CallQualityMode.BALANCED -> Triple(640, 480, 24)
        CallQualityMode.LOW_DATA -> Triple(320, 240, 15)
        CallQualityMode.AUDIO_ONLY -> Triple(160, 120, 10)
    }

    private fun simpleSdpObserver(label: String) = object : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w("WebRTC", "$label create error: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w("WebRTC", "$label set error: $error")
        }
    }

    fun dispose() {
        try {
            localRenderer?.release()
            remoteRenderer?.release()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.stopCapture()
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        try {
            surfaceTextureHelper?.dispose()
            videoSource?.dispose()
            audioSource?.dispose()
            peerConnection?.close()
            peerConnection?.dispose()
            eglBase.release()
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.clearCommunicationDevice()
            } catch (_: Exception) {
            }
        }
        audioManager.mode = AudioManager.MODE_NORMAL
        peerConnection = null
    }
}
