package com.desk.bridge.ui.screens.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desk.bridge.data.api.DeskBridgeApi
import com.desk.bridge.data.model.DeviceMetricsResponse
import com.desk.bridge.data.model.DeviceResponse
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    displayName: String,
    api: DeskBridgeApi,
    onDevices: () -> Unit,
    onPair: () -> Unit,
    onSettings: () -> Unit,
    onRemote: (deviceId: String, deviceName: String) -> Unit,
    onSystemInfo: (deviceId: String, deviceName: String) -> Unit,
    onCall: (deviceId: String, deviceName: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<DeviceResponse>>(emptyList()) }
    var kbLightStatus by remember { mutableStateOf<String?>(null) }
    var metricsByDevice by remember { mutableStateOf<Map<String, DeviceMetricsResponse>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    val sortedDevices = remember(devices) {
        devices.sortedWith(
            compareByDescending<DeviceResponse> { it.status.equals("ONLINE", ignoreCase = true) }
                .thenByDescending { it.lastSeenAt ?: "" }
        )
    }

    LaunchedEffect(Unit) {
        while (true) {
            try {
                val list = api.listDevices()
                devices = list
                error = null
                val next = mutableMapOf<String, DeviceMetricsResponse>()
                for (device in list) {
                    runCatching { api.latestMetrics(device.id) }.getOrNull()?.let { next[device.id] = it }
                }
                metricsByDevice = next
            } catch (ex: Exception) {
                error = ex.message ?: "Unable to load devices"
            }
            kotlinx.coroutines.delay(4_000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DeskBridge") },
                actions = {
                    IconButton(onClick = onDevices) {
                        Icon(Icons.Outlined.Computer, contentDescription = "Devices")
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Hello, $displayName",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Your authorized computers appear below. Pair a new Windows PC to get started.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            item {
                Button(onClick = onPair, modifier = Modifier.fillMaxWidth()) {
                    Text("Pair Windows PC")
                }
            }
            error?.let {
                item { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            if (devices.isEmpty() && error == null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("No computers yet", fontWeight = FontWeight.SemiBold)
                            Text("Tap Pair Windows PC, generate a code, then enter that code in the Windows agent.")
                        }
                    }
                }
            }
            items(sortedDevices.size) { index ->
                val device = sortedDevices[index]
                val metrics = metricsByDevice[device.id]
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(device.name, fontWeight = FontWeight.SemiBold)
                        Text("Status: ${device.status}")
                        device.hostname?.let { Text("Host: $it") }
                        Text(
                            batteryLabel(metrics),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onRemote(device.id, device.name) }) {
                                Text("Remote")
                            }
                            OutlinedButton(onClick = { onCall(device.id, device.name) }) {
                                Text("Call")
                            }
                            OutlinedButton(onClick = { onSystemInfo(device.id, device.name) }) {
                                Text("System info")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    kbLightStatus = "Turning keyboard light on…"
                                    runCatching { api.keyboardBacklightOn(device.id) }
                                        .onSuccess { kbLightStatus = "Keyboard light command sent" }
                                        .onFailure { kbLightStatus = it.message ?: "Failed" }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Keyboard light ON")
                        }
                        kbLightStatus?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun batteryLabel(metrics: DeviceMetricsResponse?): String {
    val pct = metrics?.batteryPercent
    return when {
        pct != null && metrics?.batteryCharging == true -> "Battery ${pct.toInt()}% · charging"
        pct != null -> "Battery ${pct.toInt()}%"
        else -> "Battery —"
    }
}
