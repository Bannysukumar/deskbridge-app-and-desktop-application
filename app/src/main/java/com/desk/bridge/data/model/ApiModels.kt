package com.desk.bridge.data.model

data class RegisterRequest(
    val email: String,
    val password: String,
    val displayName: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class RefreshRequest(
    val refreshToken: String
)

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long = 0,
    val userId: String,
    val email: String,
    val displayName: String,
    val roles: List<String> = emptyList()
)

data class DeviceResponse(
    val id: String,
    val name: String,
    val hostname: String? = null,
    val osVersion: String? = null,
    val agentVersion: String? = null,
    val status: String = "OFFLINE",
    val unattendedAccessEnabled: Boolean = false,
    val wolMacAddress: String? = null,
    val lastSeenAt: String? = null,
    val createdAt: String? = null
)

data class PairingStartResponse(
    val pairingCode: String,
    val qrPayload: String,
    val expiresAt: String
)

data class HealthResponse(
    val status: String,
    val service: String? = null,
    val timestamp: String? = null
)

data class CreateSessionRequest(
    val deviceId: String,
    val requestScreen: Boolean = true,
    val requestInput: Boolean = true,
    val requestCamera: Boolean = false,
    val requestMicrophone: Boolean = false
)

data class SessionResponse(
    val id: String,
    val deviceId: String,
    val ownerId: String,
    val requesterUserId: String,
    val status: String,
    val screenAuthorized: Boolean = false,
    val inputAuthorized: Boolean = false,
    val cameraAuthorized: Boolean = false,
    val microphoneAuthorized: Boolean = false,
    val createdAt: String? = null
)

data class DiskMetricsDto(
    val name: String? = null,
    val totalBytes: Long? = null,
    val usedBytes: Long? = null,
    val freeBytes: Long? = null
)

data class DeviceMetricsResponse(
    val deviceId: String? = null,
    val cpuPercent: Double? = null,
    val ramUsedPercent: Double? = null,
    val diskUsedPercent: Double? = null,
    val networkSendMbps: Double? = null,
    val networkRecvMbps: Double? = null,
    val batteryPercent: Double? = null,
    val batteryCharging: Boolean? = null,
    val disks: List<DiskMetricsDto>? = null,
    val networkType: String? = null,
    val wifiSsid: String? = null,
    val status: String? = null
)

data class AppNotificationDto(
    val id: String,
    val title: String,
    val body: String,
    val category: String? = null,
    val read: Boolean = false,
    val createdAt: String? = null
)

data class ForgotPasswordRequest(
    val email: String
)

data class ResetPasswordRequest(
    val token: String,
    val newPassword: String
)
