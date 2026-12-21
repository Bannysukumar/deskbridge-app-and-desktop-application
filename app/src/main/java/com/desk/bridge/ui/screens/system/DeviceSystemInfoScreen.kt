package com.desk.bridge.ui.screens.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.desk.bridge.data.model.DiskMetricsDto
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceSystemInfoScreen(
    deviceId: String,
    deviceName: String,
    api: DeskBridgeApi,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var metrics by remember { mutableStateOf<DeviceMetricsResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var kbStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(deviceId) {
        while (true) {
            try {
                metrics = api.latestMetrics(deviceId)
                error = null
            } catch (ex: Exception) {
                error = ex.message ?: "Unable to load system info"
            }
            delay(3_000)
        }
    }

    val m = metrics
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("System · $deviceName") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            SectionTitle("Battery")
            if (m?.batteryPercent != null) {
                val pct = m.batteryPercent!!.coerceIn(0.0, 100.0)
                Text(
                    buildString {
                        append("${pct.toInt()}%")
                        if (m.batteryCharging == true) append(" · charging")
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { (pct / 100.0).toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    "No battery reported (desktop power / AC).",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            SectionTitle("Network")
            val networkLabel = when {
                m?.networkType.equals("wifi", ignoreCase = true) && !m?.wifiSsid.isNullOrBlank() ->
                    "Wi‑Fi · ${m?.wifiSsid}"
                m?.networkType.equals("wifi", ignoreCase = true) -> "Wi‑Fi connected"
                m?.networkType.equals("ethernet", ignoreCase = true) -> "Ethernet"
                !m?.networkType.isNullOrBlank() -> m?.networkType!!.replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                }
                else -> "Unknown"
            }
            Text(networkLabel, fontWeight = FontWeight.SemiBold)
            if (!m?.wifiSsid.isNullOrBlank() && !m?.networkType.equals("wifi", ignoreCase = true)) {
                Text("SSID: ${m?.wifiSsid}")
            }

            SectionTitle("Storage")
            val disks = m?.disks.orEmpty()
            if (disks.isEmpty()) {
                Text(
                    if (m?.diskUsedPercent != null) {
                        "Primary disk about ${m.diskUsedPercent!!.toInt()}% used"
                    } else {
                        "Waiting for disk metrics from the PC agent…"
                    },
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            } else {
                disks.forEach { disk ->
                    DiskRow(disk)
                }
            }

            SectionTitle("Quick stats")
            Text("CPU ${fmtPct(m?.cpuPercent)} · RAM ${fmtPct(m?.ramUsedPercent)}")

            SectionTitle("Keyboard")
            OutlinedButton(
                onClick = {
                    scope.launch {
                        kbStatus = "Sending…"
                        runCatching { api.keyboardBacklightOn(deviceId) }
                            .onSuccess { kbStatus = "Keyboard light ON command sent" }
                            .onFailure { kbStatus = it.message ?: "Failed" }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Keyboard light ON")
            }
            kbStatus?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun DiskRow(disk: DiskMetricsDto) {
    val total = max(disk.totalBytes ?: 0L, 1L)
    val used = (disk.usedBytes ?: 0L).coerceIn(0L, total)
    val free = disk.freeBytes ?: (total - used)
    val progress = used.toFloat() / total.toFloat()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(disk.name ?: "Disk", fontWeight = FontWeight.SemiBold)
            Text("${(progress * 100).toInt()}% used")
        }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Text(
            "${formatBytes(used)} used · ${formatBytes(free)} free · ${formatBytes(total)} total",
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun fmtPct(value: Double?): String =
    if (value == null) "—" else "${value.toInt()}%"

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB", "PB")
    var value = bytes.toDouble()
    var idx = -1
    while (value >= 1024 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return String.format(Locale.US, "%.1f %s", value, units[idx.coerceAtLeast(0)])
}
