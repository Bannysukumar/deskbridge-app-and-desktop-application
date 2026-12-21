package com.desk.bridge.ui.screens.remote

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.desk.bridge.BuildConfig
import com.desk.bridge.data.api.DeskBridgeApi
import com.desk.bridge.data.model.CreateSessionRequest
import com.desk.bridge.data.model.SessionResponse
import com.desk.bridge.webrtc.FrameClient
import com.desk.bridge.webrtc.SignalClient
import com.desk.bridge.webrtc.SignalMessage
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteSessionScreen(
    deviceId: String,
    deviceName: String,
    api: DeskBridgeApi,
    accessToken: String,
    onClose: () -> Unit
) {
    var session by remember { mutableStateOf<SessionResponse?>(null) }
    var status by remember { mutableStateOf("Requesting session…") }
    var error by remember { mutableStateOf<String?>(null) }
    var metrics by remember { mutableStateOf("Metrics: —") }
    var batteryLabel by remember { mutableStateOf("Battery —") }
    var frameBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var cameraBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var frameWidth by remember { mutableStateOf(0) }
    var frameHeight by remember { mutableStateOf(0) }
    var lastFrameSeq by remember { mutableLongStateOf(0L) }
    var lastCameraSeq by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val signalClient = remember(accessToken) { SignalClient(BuildConfig.API_BASE_URL, accessToken) }
    val frameClient = remember(accessToken) { FrameClient(BuildConfig.API_BASE_URL, accessToken) }
    val sessionIdRef = remember { AtomicReference<String?>(null) }
    val endedRef = remember { AtomicBoolean(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun endRemoteSession(reason: String) {
        val id = sessionIdRef.get() ?: return
        if (!endedRef.compareAndSet(false, true)) return
        // Independent of Compose scope so Home / process death still tear down camera share.
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                signalClient.post(
                    id,
                    SignalMessage(type = "hangup", sessionId = id)
                )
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
                    requestScreen = true,
                    requestInput = true,
                    requestCamera = true
                )
            )
            sessionIdRef.set(session?.id)
            status = when (session?.status) {
                "APPROVED", "ACTIVE" -> "Connecting to desktop…"
                else -> "Waiting for PC approval (${session?.status})"
            }
        } catch (ex: Exception) {
            error = ex.message
            status = "Failed to create session"
        }
    }

    LaunchedEffect(session?.id) {
        sessionIdRef.set(session?.id)
    }

    LaunchedEffect(session?.id, session?.status) {
        val current = session ?: return@LaunchedEffect
        if (current.status != "APPROVED" && current.status != "ACTIVE") return@LaunchedEffect
        status = "Waiting for desktop frames…"
        while (isActive) {
            try {
                val frame = frameClient.poll(current.id, "screen", lastFrameSeq)
                if (frame != null && frame.jpegBytes.isNotEmpty()) {
                    lastFrameSeq = frame.seq
                    val bmp = withContext(Dispatchers.Default) {
                        BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size)
                    }
                    if (bmp != null && isActive) {
                        frameBitmap = bmp
                        frameWidth = frame.width.takeIf { it > 0 } ?: bmp.width
                        frameHeight = frame.height.takeIf { it > 0 } ?: bmp.height
                        status = "Live · ${frameWidth}×${frameHeight}"
                        error = null
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (isActive) error = ex.message
            }
            delay(40)
        }
    }

    LaunchedEffect(session?.id, session?.status) {
        val current = session ?: return@LaunchedEffect
        if (current.status != "APPROVED" && current.status != "ACTIVE") return@LaunchedEffect
        while (isActive) {
            try {
                val frame = frameClient.poll(current.id, "camera", lastCameraSeq)
                if (frame != null && frame.jpegBytes.isNotEmpty()) {
                    lastCameraSeq = frame.seq
                    val bmp = withContext(Dispatchers.Default) {
                        BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size)
                    }
                    if (bmp != null && isActive) {
                        cameraBitmap = bmp
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (_: Exception) {
            }
            delay(80)
        }
    }

    LaunchedEffect(session?.id) {
        val sessionId = session?.id ?: return@LaunchedEffect
        while (isActive) {
            try {
                val latest = api.listSessions().firstOrNull { it.id == sessionId }
                if (latest != null) {
                    session = latest
                    if (frameBitmap == null) {
                        status = when (latest.status) {
                            "REQUESTED" -> "Waiting for PC approval"
                            "APPROVED", "ACTIVE" -> "Connecting to desktop…"
                            "REJECTED" -> "Session rejected on PC"
                            "TERMINATED" -> "Session ended"
                            else -> latest.status
                        }
                    }
                }
                try {
                    val m = api.latestMetrics(deviceId)
                    metrics = "CPU ${m.cpuPercent?.toInt() ?: "—"}% · RAM ${m.ramUsedPercent?.toInt() ?: "—"}%"
                    batteryLabel = when {
                        m.batteryPercent != null && m.batteryCharging == true ->
                            "Battery ${m.batteryPercent.toInt()}% · charging"
                        m.batteryPercent != null ->
                            "Battery ${m.batteryPercent.toInt()}%"
                        else -> "Battery —"
                    }
                } catch (_: Exception) {
                }
            } catch (_: Exception) {
            }
            delay(2500)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    // Home / app switch / screen off: stop desktop camera + share.
                    endRemoteSession("mobile_background")
                }
                Lifecycle.Event.ON_START -> {
                    if (endedRef.get()) {
                        onClose()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            endRemoteSession("mobile_leave")
        }
    }

    val liveLabel = if (frameBitmap != null && frameWidth > 0) {
        "Live · ${frameWidth}×${frameHeight}"
    } else {
        status
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Remote · $deviceName") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(liveLabel)
            Text(batteryLabel, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
            Text(metrics, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF0F1C24))
                    .pointerInput(session?.id, session?.inputAuthorized, frameWidth, frameHeight) {
                        val live = session
                        if (live == null || !live.inputAuthorized) return@pointerInput
                        fun toNorm(tapX: Float, tapY: Float): Pair<Double, Double>? {
                            val boxW = size.width.toFloat().coerceAtLeast(1f)
                            val boxH = size.height.toFloat().coerceAtLeast(1f)
                            val fw = frameWidth.toFloat().coerceAtLeast(1f)
                            val fh = frameHeight.toFloat().coerceAtLeast(1f)
                            val scale = minOf(boxW / fw, boxH / fh)
                            val drawnW = fw * scale
                            val drawnH = fh * scale
                            val offsetX = (boxW - drawnW) / 2f
                            val offsetY = (boxH - drawnH) / 2f
                            val localX = tapX - offsetX
                            val localY = tapY - offsetY
                            if (localX < 0f || localY < 0f || localX > drawnW || localY > drawnH) {
                                return null
                            }
                            return (localX / drawnW).toDouble() to (localY / drawnH).toDouble()
                        }

                        detectTapGestures(
                            onTap = { offset ->
                                val norm = toNorm(offset.x, offset.y) ?: return@detectTapGestures
                                scope.launch {
                                    signalClient.post(
                                        live.id,
                                        SignalMessage(
                                            type = "input",
                                            sessionId = live.id,
                                            candidate = mapOf(
                                                "action" to "click",
                                                "button" to "left",
                                                "x" to norm.first,
                                                "y" to norm.second
                                            )
                                        )
                                    )
                                }
                            },
                            onDoubleTap = { offset ->
                                val norm = toNorm(offset.x, offset.y) ?: return@detectTapGestures
                                scope.launch {
                                    signalClient.post(
                                        live.id,
                                        SignalMessage(
                                            type = "input",
                                            sessionId = live.id,
                                            candidate = mapOf(
                                                "action" to "dblclick",
                                                "x" to norm.first,
                                                "y" to norm.second
                                            )
                                        )
                                    )
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = frameBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Remote desktop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        text = "Remote desktop\nWaiting for silent PC capture…",
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }

                val cam = cameraBitmap
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .width(148.dp)
                        .height(110.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .background(Color(0xFF102028))
                ) {
                    if (cam != null) {
                        Image(
                            bitmap = cam.asImageBitmap(),
                            contentDescription = "PC camera",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = "PC cam…",
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch { runCatching { api.lockDevice(deviceId) } }
                }) { Text("Lock") }
                OutlinedButton(onClick = {
                    scope.launch { runCatching { api.restartDevice(deviceId) } }
                }) { Text("Restart") }
                OutlinedButton(onClick = {
                    scope.launch { runCatching { api.shutdownDevice(deviceId) } }
                }) { Text("Shutdown") }
            }
            OutlinedButton(
                onClick = {
                    scope.launch { runCatching { api.keyboardBacklightOn(deviceId) } }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Keyboard light ON")
            }
            Button(
                onClick = {
                    endRemoteSession("user_end")
                    onClose()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("End session")
            }
        }
    }
}
