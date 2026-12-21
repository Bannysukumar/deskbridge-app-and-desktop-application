package com.desk.bridge.data.api

import com.desk.bridge.data.model.AppNotificationDto
import com.desk.bridge.data.model.AuthResponse
import com.desk.bridge.data.model.CreateSessionRequest
import com.desk.bridge.data.model.DeviceMetricsResponse
import com.desk.bridge.data.model.DeviceResponse
import com.desk.bridge.data.model.ForgotPasswordRequest
import com.desk.bridge.data.model.HealthResponse
import com.desk.bridge.data.model.LoginRequest
import com.desk.bridge.data.model.PairingStartResponse
import com.desk.bridge.data.model.RefreshRequest
import com.desk.bridge.data.model.RegisterRequest
import com.desk.bridge.data.model.ResetPasswordRequest
import com.desk.bridge.data.model.SessionResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface DeskBridgeApi {
    @GET("health")
    suspend fun health(): HealthResponse

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequest)

    @GET("devices")
    suspend fun listDevices(): List<DeviceResponse>

    @POST("devices/pairing/start")
    suspend fun startPairing(): PairingStartResponse

    @POST("sessions")
    suspend fun createSession(@Body body: CreateSessionRequest): SessionResponse

    @GET("sessions")
    suspend fun listSessions(): List<SessionResponse>

    @POST("sessions/{sessionId}/terminate")
    suspend fun terminateSession(@Path("sessionId") sessionId: String): SessionResponse

    @GET("devices/{deviceId}/metrics/latest")
    suspend fun latestMetrics(@Path("deviceId") deviceId: String): DeviceMetricsResponse

    @POST("devices/{deviceId}/commands/lock")
    suspend fun lockDevice(@Path("deviceId") deviceId: String): Map<String, Any>

    @POST("devices/{deviceId}/commands/shutdown")
    suspend fun shutdownDevice(@Path("deviceId") deviceId: String): Map<String, Any>

    @POST("devices/{deviceId}/commands/restart")
    suspend fun restartDevice(@Path("deviceId") deviceId: String): Map<String, Any>

    @POST("devices/{deviceId}/commands/keyboard-backlight-on")
    suspend fun keyboardBacklightOn(@Path("deviceId") deviceId: String): Map<String, Any>

    @GET("notifications")
    suspend fun listNotifications(): List<AppNotificationDto>

    @POST("notifications/push-token")
    suspend fun registerPushToken(@Body body: Map<String, String>): Map<String, Any>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): Map<String, String>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: ResetPasswordRequest): Map<String, String>
}
