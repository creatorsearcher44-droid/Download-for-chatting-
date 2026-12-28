package com.example.data

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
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
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import kotlin.coroutines.resume

/**
 * Manages a single one-to-one WebRTC voice or video call using free public Google STUN servers.
 *
 * NOTE: Free STUN works on most Wi-Fi and mobile networks, but symmetric NATs / strict corporate
 * firewalls require a TURN relay server (e.g. metered/self-hosted coturn) — no secret TURN
 * credentials are ever hardcoded in this app.
 */
class WebRtcCallManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile private var eglBaseInstance: EglBase? = null
    val eglBase: EglBase
        get() = eglBaseInstance ?: synchronized(this) {
            eglBaseInstance ?: EglBase.create().also { eglBaseInstance = it }
        }
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow: StateFlow<VideoTrack?> = _localVideoTrackFlow.asStateFlow()

    private val _remoteVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrackFlow: StateFlow<VideoTrack?> = _remoteVideoTrackFlow.asStateFlow()

    private val _connectionState = MutableStateFlow("Connecting…")
    val connectionState: StateFlow<String> = _connectionState.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(true)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private var isFrontCamera = true
    private val iceLock = Any()
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioConfigured = false

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        synchronized(this) {
            factory?.let { return it }
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
            val built = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = built
            return built
        }
    }

    /** Configures peer connection with free Google STUN servers and voice (plus optional video) tracks. */
    fun preparePeerConnection(
        enableVideo: Boolean,
        onIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
        onConnected: () -> Unit,
        onFailed: (String) -> Unit,
    ): Result<Unit> = runCatching {
        releasePeerOnly()
        synchronized(iceLock) {
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }

        val pcf = ensureFactory()
        configureAudioForCall(speakerDefault = enableVideo)

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcf.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null) {
                        onIceCandidate(candidate.sdpMid.orEmpty(), candidate.sdpMLineIndex, candidate.sdp)
                    }
                }

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    Log.d(TAG, "ICE state -> $state")
                    when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> {
                            _connectionState.value = "Connected"
                            onConnected()
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            _connectionState.value = "Reconnecting…"
                        }
                        PeerConnection.IceConnectionState.FAILED -> {
                            _connectionState.value = "Connection failed"
                            onFailed("Network connection failed. A TURN server may be required on restricted networks.")
                        }
                        else -> Unit
                    }
                }

                override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        _remoteVideoTrackFlow.value = track
                    }
                }

                override fun onAddStream(stream: MediaStream?) {
                    stream?.videoTracks?.firstOrNull()?.let { _remoteVideoTrackFlow.value = it }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onDataChannel(p0: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
            },
        ) ?: error("Could not create WebRTC PeerConnection.")

        peerConnection = pc

        // 1. Voice track (always attached for both voice and video calls)
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val aSource = pcf.createAudioSource(audioConstraints)
        val aTrack = pcf.createAudioTrack("huzaif_audio", aSource).apply { setEnabled(true) }
        audioSource = aSource
        localAudioTrack = aTrack
        _isMuted.value = false
        pc.addTrack(aTrack, listOf("huzaif_stream"))

        // 2. Video track (only for video calls — never touches camera on voice calls!)
        if (enableVideo) {
            attachVideoTrack(pcf, pc)
        } else {
            _isCameraEnabled.value = false
            _localVideoTrackFlow.value = null
        }
    }.onFailure {
        Log.e(TAG, "preparePeerConnection failed", it)
    }

    private fun attachVideoTrack(pcf: PeerConnectionFactory, pc: PeerConnection) {
        try {
            val enumerator = if (Camera2Enumerator.isSupported(appContext)) {
                Camera2Enumerator(appContext)
            } else {
                Camera1Enumerator(true)
            }
            val names = enumerator.deviceNames
            val frontName = names.firstOrNull { enumerator.isFrontFacing(it) }
            val chosenName = frontName ?: names.firstOrNull() ?: return
            isFrontCamera = enumerator.isFrontFacing(chosenName)

            val capturer = enumerator.createCapturer(chosenName, null) ?: return
            val textureHelper = SurfaceTextureHelper.create("HuzaifCamThread", eglBase.eglBaseContext)
            val vSource = pcf.createVideoSource(capturer.isScreencast)
            capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
            capturer.startCapture(640, 480, 24)

            val vTrack = pcf.createVideoTrack("huzaif_video", vSource).apply { setEnabled(true) }
            videoCapturer = capturer
            surfaceTextureHelper = textureHelper
            videoSource = vSource
            localVideoTrack = vTrack
            _isCameraEnabled.value = true
            _localVideoTrackFlow.value = vTrack
            pc.addTrack(vTrack, listOf("huzaif_stream"))
        } catch (e: Exception) {
            Log.e(TAG, "Failed attaching camera video track", e)
            _isCameraEnabled.value = false
        }
    }

    suspend fun createOfferSdp(enableVideo: Boolean): Result<String> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("Peer connection not ready."))
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (enableVideo) "true" else "false"))
        }
        val descResult = suspendCancellableCoroutine<Result<SessionDescription>> { cont ->
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc == null) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Empty SDP offer.")))
                        return
                    }
                    if (cont.isActive) cont.resume(Result.success(desc))
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(err ?: "Offer creation failed.")))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }
        val desc = descResult.getOrElse { return Result.failure(it) }
        val localRes = setLocalDescriptionSuspend(pc, desc)
        return if (localRes.isSuccess) Result.success(desc.description) else Result.failure(localRes.exceptionOrNull()!!)
    }

    suspend fun applyRemoteOfferAndCreateAnswer(offerSdp: String, enableVideo: Boolean): Result<String> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("Peer connection not ready."))
        val remoteOk = setRemoteDescriptionSuspend(pc, SessionDescription(SessionDescription.Type.OFFER, offerSdp))
        if (remoteOk.isFailure) return Result.failure(remoteOk.exceptionOrNull()!!)
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (enableVideo) "true" else "false"))
        }
        val descResult = suspendCancellableCoroutine<Result<SessionDescription>> { cont ->
            pc.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc == null) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Empty SDP answer.")))
                        return
                    }
                    if (cont.isActive) cont.resume(Result.success(desc))
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(err ?: "Answer creation failed.")))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }
        val desc = descResult.getOrElse { return Result.failure(it) }
        val localRes = setLocalDescriptionSuspend(pc, desc)
        return if (localRes.isSuccess) Result.success(desc.description) else Result.failure(localRes.exceptionOrNull()!!)
    }

    suspend fun applyRemoteAnswer(answerSdp: String): Result<Unit> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("Peer connection not ready."))
        if (synchronized(iceLock) { remoteDescriptionSet }) return Result.success(Unit)
        return setRemoteDescriptionSuspend(pc, SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
    }

    private suspend fun setLocalDescriptionSuspend(pc: PeerConnection, desc: SessionDescription): Result<Unit> =
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(err ?: "Failed setting local description.")))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, desc)
        }

    private suspend fun setRemoteDescriptionSuspend(pc: PeerConnection, desc: SessionDescription): Result<Unit> =
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    val queued = synchronized(iceLock) {
                        remoteDescriptionSet = true
                        pendingRemoteCandidates.toList().also { pendingRemoteCandidates.clear() }
                    }
                    queued.forEach { pc.addIceCandidate(it) }
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(err ?: "Failed setting remote description.")))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, desc)
        }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        val pc = peerConnection
        val addNow = synchronized(iceLock) {
            if (pc != null && remoteDescriptionSet) {
                true
            } else {
                pendingRemoteCandidates.add(ice)
                false
            }
        }
        if (addNow) {
            pc?.addIceCandidate(ice)
        }
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        localAudioTrack?.setEnabled(!next)
        return next
    }

    fun toggleSpeaker(): Boolean {
        val next = !_isSpeakerOn.value
        setSpeakerEnabled(next)
        return next
    }

    fun toggleCamera(): Boolean {
        val next = !_isCameraEnabled.value
        _isCameraEnabled.value = next
        localVideoTrack?.setEnabled(next)
        return next
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(null)
        isFrontCamera = !isFrontCamera
    }

    private fun configureAudioForCall(speakerDefault: Boolean) {
        val am = audioManager ?: return
        try {
            if (!audioConfigured) {
                previousAudioMode = am.mode
                audioConfigured = true
            }
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeakerEnabled(speakerDefault)
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing setup failed", e)
        }
    }

    private fun setSpeakerEnabled(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) am.setCommunicationDevice(speaker)
                } else {
                    val earpiece = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                    if (earpiece != null) am.setCommunicationDevice(earpiece)
                    else am.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = enabled
            }
        } catch (e: Exception) {
            Log.w(TAG, "setSpeakerEnabled($enabled) failed", e)
        }
    }

    private fun restoreAudio() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
            if (audioConfigured) {
                am.mode = previousAudioMode
                audioConfigured = false
            }
        } catch (_: Exception) {
        }
    }

    private fun simpleSdpObserver(label: String) = object : SdpObserver {
        override fun onSetSuccess() { Log.d(TAG, "$label succeeded") }
        override fun onSetFailure(err: String?) { Log.w(TAG, "$label failed: $err") }
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onCreateFailure(p0: String?) {}
    }

    fun releasePeerOnly() {
        try { videoCapturer?.stopCapture() } catch (_: Exception) {}
        try { videoCapturer?.dispose() } catch (_: Exception) {}
        videoCapturer = null
        try { surfaceTextureHelper?.dispose() } catch (_: Exception) {}
        surfaceTextureHelper = null
        try { videoSource?.dispose() } catch (_: Exception) {}
        videoSource = null
        localVideoTrack = null
        _localVideoTrackFlow.value = null
        _remoteVideoTrackFlow.value = null

        try { audioSource?.dispose() } catch (_: Exception) {}
        audioSource = null
        localAudioTrack = null

        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        peerConnection = null
        synchronized(iceLock) {
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }
        _connectionState.value = "Connecting…"
        restoreAudio()
    }

    fun releaseAll() {
        releasePeerOnly()
        try { factory?.dispose() } catch (_: Exception) {}
        factory = null
        try { eglBaseInstance?.release() } catch (_: Exception) {}
        eglBaseInstance = null
    }

    private companion object {
        const val TAG = "WebRtcCallManager"
    }
}
