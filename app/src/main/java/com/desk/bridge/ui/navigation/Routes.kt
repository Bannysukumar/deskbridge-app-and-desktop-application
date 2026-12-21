package com.desk.bridge.ui.navigation

object Routes {
    const val Splash = "splash"
    const val Onboarding = "onboarding"
    const val Login = "login"
    const val Register = "register"
    const val ForgotPassword = "forgot"
    const val Dashboard = "dashboard"
    const val Devices = "devices"
    const val PairDevice = "pair"
    const val Settings = "settings"
    const val Remote = "remote/{deviceId}/{deviceName}"
    const val SystemInfo = "system/{deviceId}/{deviceName}"
    const val Call = "call/{deviceId}/{deviceName}"

    fun remote(deviceId: String, deviceName: String): String =
        "remote/$deviceId/${java.net.URLEncoder.encode(deviceName, Charsets.UTF_8)}"

    fun systemInfo(deviceId: String, deviceName: String): String =
        "system/$deviceId/${java.net.URLEncoder.encode(deviceName, Charsets.UTF_8)}"

    fun call(deviceId: String, deviceName: String): String =
        "call/$deviceId/${java.net.URLEncoder.encode(deviceName, Charsets.UTF_8)}"
}
