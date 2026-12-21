package com.desk.bridge.ui.screens.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.desk.bridge.BuildConfig
import com.desk.bridge.data.api.DeskBridgeApi
import com.desk.bridge.data.model.CreateSessionRequest
import com.desk.bridge.data.model.SessionResponse
import com.desk.bridge.webrtc.AudioClient
import com.desk.bridge.webrtc.SignalClient
import com.desk.bridge.webrtc.SignalMessage
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SAMPLE_RATE = 16000
private const val CHANNEL_CONFIG_IN = AudioFormat.CHANNEL_IN_MONO
private const val CHANNEL_CONFIG_OUT = AudioFormat.CHANNEL_OUT_MONO
private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
/** ~40ms mono s16le chunks. */
private const val CHUNK_BYTES = SAMPLE_RATE / 25 * 2
/** ~40ms prime only — avoid stacking listen delay. */
private const val PLAY_PRIME_BYTES = CHUNK_BYTES
/** Publish ~120ms per HTTP POST (3×40ms) — stops timeout/stutter from tiny posts. */
private const val UPLOAD_BATCH_CHUNKS = 3
/** Cap pending capture (~320ms) so backlog does not grow forever. */
private const val UPLOAD_QUEUE_MAX = 8
private const val TAG = "DeskBridgeCall"

private fun boostPcm16LeInPlace(pcm: ByteArray, gain: Float) {
    var i = 0
    while (i + 1 < pcm.size) {
        val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xff)).toShort()
        val boosted = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        pcm[i] = (boosted and 0xff).toByte()
        pcm[i + 1] = ((boosted shr 8) and 0xff).toByte()
        i += 2
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(
    deviceId: String,
    deviceName: String,
    api: DeskBridgeApi,
    accessToken: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<SessionResponse?>(null) }
    var status by remember { mutableStateOf("Starting call…") }
    var error by remember { mutableStateOf<String?>(null) }
    var muted by remember { mutableStateOf(true) } // listen-only by default
    var hearingPc by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var lastPcSeq by remember { mutableLongStateOf(0L) }
    val audioClient = remember(accessToken) { AudioClient(BuildConfig.API_BASE_URL, accessToken) }
    val signalClient = remember(accessToken) { SignalClient(BuildConfig.API_BASE_URL, accessToken) }
    val sessionIdRef = remember { AtomicReference<String?>(null) }
    val endedRef = remember { AtomicBoolean(false) }
    val mutedRef = remember { AtomicBoolean(true) }
    val micPermRef = remember { AtomicBoolean(hasMicPermission) }
    val captureRunning = remember { AtomicBoolean(false) }
    micPermRef.set(hasMicPermission)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (!granted) {
            muted = true
            mutedRef.set(true)
            error = "Microphone permission denied — listen-only mode"
        }
    }

    fun endCall(reason: String) {
        val id = sessionIdRef.get() ?: return
        if (!endedRef.compareAndSet(false, true)) return
        captureRunning.set(false)
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                signalClient.post(id, SignalMessage(type = "hangup", sessionId = id))
            }
            runCatching { api.terminateSession(id) }
        }
    }

    LaunchedEffect(deviceId) {
        endedRef.set(false)
        try {
            session = api.createSession(
                CreateSessionRequest(
                    deviceId = deviceId,
                    requestScreen = false,
                    requestInput = false,
                    requestCamera = false,
                    requestMicrophone = true
                )
            )
            sessionIdRef.set(session?.id)
            status = when (session?.status) {
                "APPROVED", "ACTIVE" -> "Connecting audio…"
                else -> "Waiting for PC approval (${session?.status})"
            }
        } catch (ex: Exception) {
            error = ex.message
            status = "Failed to start call"
        }
    }

    // Duplex Call audio: keep one long-lived scope so mute/unmute does not tear down the pipeline.
    LaunchedEffect(session?.id) {
        val current = session ?: return@LaunchedEffect
        if (current.status != "APPROVED" && current.status != "ACTIVE") return@LaunchedEffect

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val previousMode = audioManager.mode
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = true
        }
        status = "Listening to PC…"

        val pendingPublish = ConcurrentLinkedQueue<ByteArray>()
        captureRunning.set(true)

        val playJob = launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG_OUT, AUDIO_FORMAT)
                .coerceAtLeast(CHUNK_BYTES * 4)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AUDIO_FORMAT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(CHANNEL_CONFIG_OUT)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            val prime = ByteArray(PLAY_PRIME_BYTES)
            track.write(prime, 0, prime.size)
            track.play()
            try {
                while (isActive && captureRunning.get()) {
                    var gotAudio = false
                    val chunk = audioClient.poll(current.id, "pc-mic", lastPcSeq, maxChunks = 6)
                    if (chunk != null && chunk.pcm.isNotEmpty()) {
                        lastPcSeq = chunk.seq
                        gotAudio = true
                        var offset = 0
                        while (offset < chunk.pcm.size) {
                            val written = track.write(chunk.pcm, offset, chunk.pcm.size - offset)
                            if (written <= 0) break
                            offset += written
                        }
                        hearingPc = true
                        if (status.startsWith("Connecting") || status.startsWith("Listening")) {
                            status = if (mutedRef.get()) "Listening (muted)" else "In call"
                        }
                    }
                    if (!gotAudio) delay(20) else delay(2)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }

        val uploadJob = launch(Dispatchers.IO) {
            var published = 0
            while (isActive && captureRunning.get()) {
                if (mutedRef.get()) {
                    delay(40)
                    continue
                }
                val batch = ArrayList<ByteArray>(UPLOAD_BATCH_CHUNKS)
                // Wait up to ~100ms to fill a 3-chunk batch (~120ms speech) before POST.
                val waitUntil = System.nanoTime() + 100_000_000L
                while (batch.size < UPLOAD_BATCH_CHUNKS && System.nanoTime() < waitUntil) {
                    val next = pendingPublish.poll()
                    if (next == null) {
                        delay(5)
                        continue
                    }
                    batch.add(next)
                }
                if (batch.isEmpty()) {
                    delay(10)
                    continue
                }
                while (pendingPublish.size > UPLOAD_QUEUE_MAX) pendingPublish.poll()
                val total = batch.sumOf { it.size }
                val merged = ByteArray(total)
                var o = 0
                for (part in batch) {
                    System.arraycopy(part, 0, merged, o, part.size)
                    o += part.size
                }
                audioClient.publish(current.id, "phone-mic", merged, SAMPLE_RATE)
                published++
                if (published % 15 == 1) {
                    Log.i(TAG, "phone-mic published batchBytes=${merged.size} n=$published")
                }
            }
        }

        val captureJob = launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG_IN, AUDIO_FORMAT)
                .coerceAtLeast(CHUNK_BYTES * 6)
            var recorder: AudioRecord? = null
            val buffer = ByteArray(CHUNK_BYTES)
            try {
                while (isActive && captureRunning.get()) {
                    if (mutedRef.get() || !micPermRef.get()) {
                        runCatching { recorder?.stop() }
                        runCatching { recorder?.release() }
                        recorder = null
                        delay(40)
                        continue
                    }
                    if (recorder == null || recorder?.state != AudioRecord.STATE_INITIALIZED) {
                        runCatching { recorder?.release() }
                        recorder = try {
                            AudioRecord(
                                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                                SAMPLE_RATE,
                                CHANNEL_CONFIG_IN,
                                AUDIO_FORMAT,
                                minBuf
                            )
                        } catch (ex: SecurityException) {
                            error = ex.message
                            delay(500)
                            continue
                        }
                        if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                            runCatching { recorder?.release() }
                            recorder = null
                            error = "Microphone unavailable"
                            delay(500)
                            continue
                        }
                        recorder?.startRecording()
                        Log.i(TAG, "AudioRecord started for phone-mic")
                        status = "In call"
                    }
                    val active = recorder ?: continue
                    val read = active.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val payload = buffer.copyOf(read)
                        boostPcm16LeInPlace(payload, 1.45f)
                        pendingPublish.offer(payload)
                        while (pendingPublish.size > UPLOAD_QUEUE_MAX) pendingPublish.poll()
                    } else if (read < 0) {
                        Log.w(TAG, "AudioRecord read error=$read — recreating")
                        runCatching { active.stop() }
                        runCatching { active.release() }
                        recorder = null
                        delay(30)
                    } else {
                        delay(5)
                    }
                }
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }

        try {
            while (isActive) delay(500)
        } finally {
            captureRunning.set(false)
            playJob.cancel()
            uploadJob.cancel()
            captureJob.cancel()
            runCatching {
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = previousMode
            }
        }
    }

    // Keep mutedRef in sync without restarting the audio pipeline.
    LaunchedEffect(muted) {
        mutedRef.set(muted)
        if (muted) {
            status = "Listening (muted)"
        } else if (session != null) {
            status = "In call"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            captureRunning.set(false)
            endCall("mobile_leave")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Call · $deviceName") },
                navigationIcon = {
                    TextButton(onClick = {
                        endCall("user_end")
                        onClose()
                    }) { Text("Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(status, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (hearingPc) "Hearing PC surroundings" else "Waiting for PC microphone…",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            Text(
                if (muted) "Your mic is muted — listen only."
                else "Your mic is live — speaking to the PC.",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (muted) {
                    Button(
                        onClick = {
                            if (!hasMicPermission) {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                muted = false
                                mutedRef.set(false)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Unmute & talk") }
                } else {
                    OutlinedButton(
                        onClick = {
                            muted = true
                            mutedRef.set(true)
                            status = "Listening (muted)"
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Mute") }
                }
            }

            Button(
                onClick = {
                    endCall("user_end")
                    onClose()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("End call") }
        }
    }
}
