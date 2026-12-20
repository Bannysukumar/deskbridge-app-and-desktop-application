package com.desk.bridge.webrtc

import android.content.Context
import com.desk.bridge.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack

/**
 * Android WebRTC answerer for DeskBridge remote desktop sessions.
 */
class WebRtcViewer(
    context: Context,
    private val sessionId: String,
    accessToken: String,
    private val scope: CoroutineScope,
    private val onVideoTrack: (VideoTrack) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val signalClient = SignalClient(BuildConfig.API_BASE_URL, accessToken)
    private val eglBase = EglBase.create()
    private val factory: PeerConnectionFactory
    private var pc: PeerConnection? = null
    private var pollJob: Job? = null
    private var lastSeq = 0L
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .createInitializationOptions()
        )
        val encoder = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoder = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoder)
            .setVideoDecoderFactory(decoder)
            .createPeerConnectionFactory()
    }

    fun eglContext(): EglBase.Context = eglBase.eglBaseContext

    fun start(iceServers: List<PeerConnection.IceServer>) {
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                onStatus("ICE: ${state?.name}")
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                scope.launch {
                    signalClient.post(
                        sessionId,
                        SignalMessage(
                            type = "ice",
                            sessionId = sessionId,
                            candidate = mapOf(
                                "candidate" to candidate.sdp,
                                "sdpMid" to candidate.sdpMid,
                                "sdpMLineIndex" to candidate.sdpMLineIndex
                            )
                        )
                    )
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let(onVideoTrack)
            }
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: org.webrtc.RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    onVideoTrack(track)
                    onStatus("Video track received")
                }
            }
        })

        // Ensure we can receive video even before tracks arrive.
        pc?.addTransceiver(
            org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            org.webrtc.RtpTransceiver.RtpTransceiverInit(
                org.webrtc.RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
            )
        )

        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val envelopes = signalClient.poll(sessionId, lastSeq)
                    envelopes.forEach { envelope ->
                        lastSeq = maxOf(lastSeq, envelope.seq)
                        handleSignal(envelope)
                    }
                } catch (ex: Exception) {
                    onStatus("Signal poll: ${ex.message}")
                }
                delay(800)
            }
        }
        onStatus("Waiting for desktop offer…")
    }

    private fun handleSignal(envelope: SignalEnvelope) {
        val payload = envelope.payload
        val type = payload["type"]?.toString() ?: envelope.type
        when {
            type == "offer" || type.endsWith("offer") -> {
                val sdp = payload["sdp"]?.toString() ?: return
                val desc = SessionDescription(SessionDescription.Type.OFFER, sdp)
                pc?.setRemoteDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        remoteDescriptionSet = true
                        pendingRemoteIce.forEach { pc?.addIceCandidate(it) }
                        pendingRemoteIce.clear()
                        pc?.createAnswer(object : SdpObserver {
                            override fun onCreateSuccess(answer: SessionDescription?) {
                                if (answer == null) return
                                pc?.setLocalDescription(SimpleSdpObserver(), answer)
                                scope.launch {
                                    signalClient.post(
                                        sessionId,
                                        SignalMessage(
                                            type = "answer",
                                            sessionId = sessionId,
                                            sdp = answer.description
                                        )
                                    )
                                    onStatus("Answer sent — receiving video")
                                }
                            }
                            override fun onSetSuccess() = Unit
                            override fun onCreateFailure(error: String?) =
                                onStatus("Answer failed: $error")
                            override fun onSetFailure(error: String?) =
                                onStatus("Local SDP set failed: $error")
                        }, MediaConstraints())
                    }
                    override fun onCreateFailure(error: String?) = Unit
                    override fun onSetFailure(error: String?) =
                        onStatus("Remote SDP set failed: $error")
                }, desc)
            }
            type == "ice" || type.endsWith("ice") -> {
                val candidateMap = payload["candidate"] as? Map<*, *> ?: return
                val candidate = candidateMap["candidate"]?.toString() ?: return
                val mid = candidateMap["sdpMid"]?.toString()
                val index = when (val raw = candidateMap["sdpMLineIndex"]) {
                    is Number -> raw.toInt()
                    else -> raw?.toString()?.toIntOrNull() ?: 0
                }
                val ice = IceCandidate(mid, index, candidate)
                if (remoteDescriptionSet) {
                    pc?.addIceCandidate(ice)
                } else {
                    pendingRemoteIce += ice
                }
            }
            type == "hangup" || type.endsWith("hangup") -> stop()
        }
    }

    fun stop() {
        pollJob?.cancel()
        pc?.close()
        pc = null
        runCatching { factory.dispose() }
        runCatching { eglBase.release() }
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
