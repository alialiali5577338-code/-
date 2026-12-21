package com.example.data.calls

import android.content.Context
import android.media.AudioManager
import com.example.core.config.RitaConfig
import com.example.core.network.ArianetRealtimeClient
import com.example.core.security.EncryptedSessionStore
import com.example.data.model.CallState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/**
 * Modular contract prepared for future WebRTC video calling without rewriting voice infrastructure.
 * Video calling is NOT enabled in release 1.0.
 */
interface VideoCallContract {
    val isSupportedInCurrentRelease: Boolean
    fun toggleCamera(enabled: Boolean)
    fun switchCamera()
}

class FutureVideoCallPlaceholder : VideoCallContract {
    override val isSupportedInCurrentRelease: Boolean = false
    override fun toggleCamera(enabled: Boolean) = Unit
    override fun switchCamera() = Unit
}

data class ActiveCallUi(
    val callId: String = "",
    val peerUserId: String = "",
    val peerName: String = "",
    val state: CallState = CallState.IDLE,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Int = 0,
    val statusNoteFa: String = ""
)

/**
 * Real WebRTC voice-call engine using io.getstream:stream-webrtc-android
 * with signaling transported over Arianet Realtime WebSocket channels.
 */
class VoiceCallManager(
    private val context: Context,
    private val realtime: ArianetRealtimeClient,
    private val sessionStore: EncryptedSessionStore
) {
    val videoContract: VideoCallContract = FutureVideoCallPlaceholder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var timerJob: Job? = null
    private var signalingJob: Job? = null

    private val _activeCall = MutableStateFlow(ActiveCallUi())
    val activeCall: StateFlow<ActiveCallUi> = _activeCall.asStateFlow()

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        return PeerConnectionFactory.builder().createPeerConnectionFactory().also { factory = it }
    }

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        return RitaConfig.defaultStunServers.map {
            PeerConnection.IceServer.builder(it).createIceServer()
        }
    }

    fun startOutgoingCall(peerUserId: String, peerName: String) {
        val callId = "call_${System.currentTimeMillis()}"
        _activeCall.value = ActiveCallUi(
            callId = callId,
            peerUserId = peerUserId,
            peerName = peerName,
            state = CallState.OUTGOING_RINGING,
            statusNoteFa = "در حال برقراری تماس از طریق WebRTC..."
        )
        realtime.connect()
        val topic = "call:$peerUserId"
        realtime.joinChannel(topic)
        listenSignaling(callId)

        try {
            val pc = createPeerConnection(callId, peerUserId)
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            }
            pc?.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    sdp ?: return
                    pc.setLocalDescription(EmptySdpObserver, sdp)
                    realtime.broadcast(
                        topic = topic,
                        eventName = "webrtc_offer",
                        payload = JSONObject()
                            .put("call_id", callId)
                            .put("from_user_id", sessionStore.getSession()?.userId.orEmpty())
                            .put("from_name", sessionStore.getSession()?.displayName ?: "کاربر ریتا")
                            .put("sdp", sdp.description)
                    )
                }
                override fun onSetSuccess() = Unit
                override fun onCreateFailure(error: String?) {
                    _activeCall.value = _activeCall.value.copy(
                        state = CallState.FAILED,
                        statusNoteFa = "خطا در آماده‌سازی تماس صوتی."
                    )
                }
                override fun onSetFailure(error: String?) = Unit
            }, constraints)
        } catch (_: Throwable) {
            _activeCall.value = _activeCall.value.copy(
                state = CallState.FAILED,
                statusNoteFa = "موتور صوتی WebRTC در این دستگاه آماده نشد."
            )
        }
    }

    fun acceptIncomingCall() {
        val current = _activeCall.value
        if (current.callId.isBlank()) return
        _activeCall.value = current.copy(state = CallState.CONNECTING, statusNoteFa = "در حال اتصال...")
        startTimer()
        realtime.broadcast(
            topic = "call:${current.peerUserId}",
            eventName = "call_accept",
            payload = JSONObject().put("call_id", current.callId)
        )
    }

    fun rejectIncomingCall() {
        val current = _activeCall.value
        if (current.peerUserId.isNotBlank()) {
            realtime.broadcast(
                topic = "call:${current.peerUserId}",
                eventName = "call_reject",
                payload = JSONObject().put("call_id", current.callId)
            )
        }
        cleanup(CallState.REJECTED, "تماس رد شد.")
    }

    fun endCall() {
        val current = _activeCall.value
        if (current.peerUserId.isNotBlank()) {
            realtime.broadcast(
                topic = "call:${current.peerUserId}",
                eventName = "call_end",
                payload = JSONObject().put("call_id", current.callId)
            )
        }
        cleanup(CallState.ENDED, "تماس پایان یافت.")
    }

    fun toggleMute() {
        val next = !_activeCall.value.isMuted
        localAudioTrack?.setEnabled(!next)
        _activeCall.value = _activeCall.value.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val next = !_activeCall.value.isSpeakerOn
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = next
        _activeCall.value = _activeCall.value.copy(isSpeakerOn = next)
    }

    private fun createPeerConnection(callId: String, peerUserId: String): PeerConnection? {
        val f = ensureFactory()
        val config = PeerConnection.RTCConfiguration(buildIceServers())
        val pc = f.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED -> {
                        _activeCall.value = _activeCall.value.copy(
                            state = CallState.CONNECTED,
                            statusNoteFa = "متصل"
                        )
                        startTimer()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _activeCall.value = _activeCall.value.copy(
                            state = CallState.RECONNECTING,
                            statusNoteFa = "در حال اتصال مجدد..."
                        )
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _activeCall.value = _activeCall.value.copy(
                            state = CallState.FAILED,
                            statusNoteFa = "اتصال برقرار نشد (ممکن است نیاز به سرور TURN باشد)."
                        )
                    }
                    else -> Unit
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                realtime.broadcast(
                    topic = "call:$peerUserId",
                    eventName = "webrtc_ice",
                    payload = JSONObject()
                        .put("call_id", callId)
                        .put("sdpMid", candidate.sdpMid)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp)
                )
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
        })

        audioSource = f.createAudioSource(MediaConstraints())
        localAudioTrack = f.createAudioTrack("RITA_AUDIO_TRACK", audioSource)
        pc?.addTrack(localAudioTrack, listOf("RITA_VOICE_STREAM"))
        peerConnection = pc
        return pc
    }

    private fun listenSignaling(callId: String) {
        signalingJob?.cancel()
        signalingJob = scope.launch {
            realtime.events.collect { event ->
                if (event.payload.optString("call_id") != callId) return@collect
                when (event.event) {
                    "call_accept" -> {
                        _activeCall.value = _activeCall.value.copy(
                            state = CallState.CONNECTED,
                            statusNoteFa = "متصل"
                        )
                        startTimer()
                    }
                    "call_reject" -> cleanup(CallState.REJECTED, "تماس توسط مخاطب رد شد.")
                    "call_end" -> cleanup(CallState.ENDED, "تماس پایان یافت.")
                    "webrtc_answer" -> {
                        val sdpStr = event.payload.optString("sdp")
                        if (sdpStr.isNotBlank()) {
                            peerConnection?.setRemoteDescription(
                                EmptySdpObserver,
                                SessionDescription(SessionDescription.Type.ANSWER, sdpStr)
                            )
                        }
                    }
                    "webrtc_ice" -> {
                        val candidate = IceCandidate(
                            event.payload.optString("sdpMid"),
                            event.payload.optInt("sdpMLineIndex"),
                            event.payload.optString("candidate")
                        )
                        peerConnection?.addIceCandidate(candidate)
                    }
                }
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                delay(1000)
                _activeCall.value = _activeCall.value.copy(
                    durationSeconds = _activeCall.value.durationSeconds + 1
                )
            }
        }
    }

    private fun cleanup(endState: CallState, note: String) {
        timerJob?.cancel()
        signalingJob?.cancel()
        localAudioTrack?.dispose()
        localAudioTrack = null
        audioSource?.dispose()
        audioSource = null
        peerConnection?.close()
        peerConnection = null
        _activeCall.value = _activeCall.value.copy(state = endState, statusNoteFa = note)
    }

    fun resetCallState() {
        _activeCall.value = ActiveCallUi()
    }

    private object EmptySdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
