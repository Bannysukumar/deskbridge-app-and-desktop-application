package com.desk.bridge.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desk.bridge.BuildConfig
import com.desk.bridge.data.auth.TokenStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    email: String,
    tokenStore: TokenStore,
    onLoggedOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Account", style = MaterialTheme.typography.titleMedium)
            Text(email)
            Text("API: ${BuildConfig.API_BASE_URL}", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Text(
                "Security: sessions require authorization. Webcam/microphone always need separate consent on the PC.",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            Button(
                onClick = {
                    scope.launch {
                        tokenStore.clearSession()
                        onLoggedOut()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Log out")
            }
        }
    }
}
