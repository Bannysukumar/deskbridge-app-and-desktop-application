package com.desk.bridge.ui.screens.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.desk.bridge.data.model.DeviceResponse
import com.desk.bridge.data.model.PairingStartResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(api: DeskBridgeApi) {
    var devices by remember { mutableStateOf<List<DeviceResponse>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            try {
                devices = api.listDevices()
                error = null
            } catch (ex: Exception) {
                error = ex.message
            }
            delay(4_000)
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Devices") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (devices.isEmpty() && error == null) {
                Text("No paired computers yet.")
            }
            devices.forEach { device ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(device.name, fontWeight = FontWeight.SemiBold)
                        Text("Status: ${device.status}")
                        Text("OS: ${device.osVersion ?: "Unknown"}")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairDeviceScreen(
    api: DeskBridgeApi,
    onPaired: () -> Unit = {}
) {
    var pairing by remember { mutableStateOf<PairingStartResponse?>(null) }
    var pairedDevice by remember { mutableStateOf<DeviceResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val baselineCount = remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        runCatching { baselineCount.value = api.listDevices().size }
    }

    LaunchedEffect(pairing) {
        if (pairing == null) return@LaunchedEffect
        while (pairedDevice == null) {
            delay(2_500)
            val devices = runCatching { api.listDevices() }.getOrNull() ?: continue
            val baseline = baselineCount.value ?: 0
            if (devices.size > baseline) {
                pairedDevice = devices.maxByOrNull { it.lastSeenAt ?: it.createdAt.orEmpty() }
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Pair computer") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "1) Generate a code here\n2) Enter that same code in the Windows DeskBridge agent\n3) Come back to Home — your PC will appear for remote control",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            Button(
                enabled = !loading,
                onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        pairedDevice = null
                        try {
                            baselineCount.value = runCatching { api.listDevices().size }.getOrDefault(0)
                            pairing = api.startPairing()
                        } catch (ex: Exception) {
                            error = ex.message
                        } finally {
                            loading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading) CircularProgressIndicator() else Text("Generate pairing code")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            pairing?.let { result ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Enter this code on Windows", fontWeight = FontWeight.SemiBold)
                        Text(result.pairingCode, style = MaterialTheme.typography.headlineMedium)
                        Text("Waiting for the desktop agent to complete pairing…")
                        Text("Expires: ${result.expiresAt}")
                    }
                }
            }
            pairedDevice?.let { device ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Paired successfully", fontWeight = FontWeight.SemiBold)
                        Text("${device.name} · ${device.status}")
                        Button(onClick = onPaired, modifier = Modifier.fillMaxWidth()) {
                            Text("Go to Home / remote control")
                        }
                    }
                }
            }
            OutlinedButton(onClick = onPaired, modifier = Modifier.fillMaxWidth()) {
                Text("Back to Home")
            }
        }
    }
}
