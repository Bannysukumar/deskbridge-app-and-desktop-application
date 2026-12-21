package com.desk.bridge.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desk.bridge.data.api.DeskBridgeApi
import com.desk.bridge.data.auth.TokenStore
import com.desk.bridge.ui.screens.auth.ForgotPasswordScreen
import com.desk.bridge.ui.screens.auth.LoginScreen
import com.desk.bridge.ui.screens.auth.RegisterScreen
import com.desk.bridge.ui.screens.dashboard.DashboardScreen
import com.desk.bridge.ui.screens.devices.DevicesScreen
import com.desk.bridge.ui.screens.devices.PairDeviceScreen
import com.desk.bridge.ui.screens.onboarding.OnboardingScreen
import com.desk.bridge.ui.screens.call.CallScreen
import com.desk.bridge.ui.screens.remote.RemoteSessionScreen
import com.desk.bridge.ui.screens.settings.SettingsScreen
import com.desk.bridge.ui.screens.splash.SplashScreen
import com.desk.bridge.ui.screens.system.DeviceSystemInfoScreen
import java.net.URLDecoder
import kotlinx.coroutines.launch

@Composable
fun DeskBridgeNavHost(
    api: DeskBridgeApi,
    tokenStore: TokenStore
) {
    val navController = rememberNavController()
    val token by tokenStore.accessToken.collectAsState(initial = null)
    val onboardingDone by tokenStore.onboardingDone.collectAsState(initial = false)
    val displayName by tokenStore.displayName.collectAsState(initial = "User")
    val email by tokenStore.email.collectAsState(initial = "")
    val scope = rememberCoroutineScope()

    NavHost(navController = navController, startDestination = Routes.Splash) {
        composable(Routes.Splash) {
            SplashScreen {
                when {
                    !onboardingDone -> navController.navigate(Routes.Onboarding) {
                        popUpTo(Routes.Splash) { inclusive = true }
                    }
                    token.isNullOrBlank() -> navController.navigate(Routes.Login) {
                        popUpTo(Routes.Splash) { inclusive = true }
                    }
                    else -> navController.navigate(Routes.Dashboard) {
                        popUpTo(Routes.Splash) { inclusive = true }
                    }
                }
            }
        }
        composable(Routes.Onboarding) {
            OnboardingScreen {
                scope.launch {
                    tokenStore.setOnboardingDone()
                    navController.navigate(Routes.Login) {
                        popUpTo(Routes.Onboarding) { inclusive = true }
                    }
                }
            }
        }
        composable(Routes.Login) {
            LoginScreen(
                api = api,
                tokenStore = tokenStore,
                onLoggedIn = {
                    navController.navigate(Routes.Dashboard) {
                        popUpTo(Routes.Login) { inclusive = true }
                    }
                },
                onRegister = { navController.navigate(Routes.Register) },
                onForgot = { navController.navigate(Routes.ForgotPassword) }
            )
        }
        composable(Routes.Register) {
            RegisterScreen(
                api = api,
                tokenStore = tokenStore,
                onRegistered = {
                    navController.navigate(Routes.Dashboard) {
                        popUpTo(Routes.Login) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.ForgotPassword) {
            ForgotPasswordScreen(
                api = api,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.Dashboard) {
            DashboardScreen(
                displayName = displayName ?: "User",
                api = api,
                onDevices = { navController.navigate(Routes.Devices) },
                onPair = { navController.navigate(Routes.PairDevice) },
                onSettings = { navController.navigate(Routes.Settings) },
                onRemote = { id, name -> navController.navigate(Routes.remote(id, name)) },
                onSystemInfo = { id, name -> navController.navigate(Routes.systemInfo(id, name)) },
                onCall = { id, name -> navController.navigate(Routes.call(id, name)) }
            )
        }
        composable(
            route = Routes.Remote,
            arguments = listOf(
                navArgument("deviceId") { type = NavType.StringType },
                navArgument("deviceName") { type = NavType.StringType }
            )
        ) { entry ->
            val deviceId = entry.arguments?.getString("deviceId").orEmpty()
            val deviceName = URLDecoder.decode(
                entry.arguments?.getString("deviceName").orEmpty(),
                Charsets.UTF_8
            )
            RemoteSessionScreen(
                deviceId = deviceId,
                deviceName = deviceName,
                api = api,
                accessToken = token.orEmpty(),
                onClose = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.SystemInfo,
            arguments = listOf(
                navArgument("deviceId") { type = NavType.StringType },
                navArgument("deviceName") { type = NavType.StringType }
            )
        ) { entry ->
            val deviceId = entry.arguments?.getString("deviceId").orEmpty()
            val deviceName = URLDecoder.decode(
                entry.arguments?.getString("deviceName").orEmpty(),
                Charsets.UTF_8
            )
            DeviceSystemInfoScreen(
                deviceId = deviceId,
                deviceName = deviceName,
                api = api,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.Call,
            arguments = listOf(
                navArgument("deviceId") { type = NavType.StringType },
                navArgument("deviceName") { type = NavType.StringType }
            )
        ) { entry ->
            val deviceId = entry.arguments?.getString("deviceId").orEmpty()
            val deviceName = URLDecoder.decode(
                entry.arguments?.getString("deviceName").orEmpty(),
                Charsets.UTF_8
            )
            CallScreen(
                deviceId = deviceId,
                deviceName = deviceName,
                api = api,
                accessToken = token.orEmpty(),
                onClose = { navController.popBackStack() }
            )
        }
        composable(Routes.Devices) {
            DevicesScreen(api = api)
        }
        composable(Routes.PairDevice) {
            PairDeviceScreen(
                api = api,
                onPaired = {
                    navController.navigate(Routes.Dashboard) {
                        popUpTo(Routes.Dashboard) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.Settings) {
            SettingsScreen(
                email = email.orEmpty(),
                tokenStore = tokenStore,
                onLoggedOut = {
                    navController.navigate(Routes.Login) {
                        popUpTo(Routes.Dashboard) { inclusive = true }
                    }
                }
            )
        }
    }
}
