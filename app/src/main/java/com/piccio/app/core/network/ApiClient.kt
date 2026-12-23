package com.piccio.app.core.network

import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.data.model.AuthResponse
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.util.concurrent.TimeUnit

class PiccioApiException(
    val code: String,
    override val message: String,
    val statusCode: Int? = null,
) : IOException(message)

/**
 * Single shared OkHttp 5 client with:
 * - Automatic Bearer JWT injection
 * - Synchronized `401` token refresh & refresh-token rotation (`POST /auth/refresh`)
 * - Typed `{ "error": { "code": "...", "message": "..." } }` parsing
 */
class ApiClient(private val vault: KeystoreVault) {

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val onSessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    private val refreshLock = Any()

    private val rawClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        if (original.header(HEADER_SKIP_AUTH) != null) {
            return@Interceptor chain.proceed(
                original.newBuilder().removeHeader(HEADER_SKIP_AUTH).build(),
            )
        }
        val token = vault.accessToken
        val req = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        chain.proceed(req)
    }

    private val tokenAuthenticator = Authenticator { _: Route?, response: Response ->
        if (response.request.header(HEADER_RETRY_MARKER) != null) return@Authenticator null
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/login") ||
            path.endsWith("/auth/register") ||
            path.endsWith("/auth/refresh")
        ) {
            return@Authenticator null
        }

        val sentToken = response.request.header("Authorization")?.removePrefix("Bearer ")
        val freshToken = refreshAccessTokenLocked(staleToken = sentToken)
        if (freshToken == null) {
            _sessionExpired.tryEmit(Unit)
            return@Authenticator null
        }
        response.request.newBuilder()
            .header("Authorization", "Bearer $freshToken")
            .header(HEADER_RETRY_MARKER, "1")
            .build()
    }

    val httpClient: OkHttpClient = rawClient.newBuilder()
        .addInterceptor(authInterceptor)
        .authenticator(tokenAuthenticator)
        .pingInterval(AppConfig.WS_PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
        .build()

    fun refreshAccessTokenSync(staleToken: String? = null): AuthResponse? {
        synchronized(refreshLock) {
            val current = vault.accessToken
            if (!staleToken.isNullOrBlank() && !current.isNullOrBlank() && current != staleToken) {
                val user = vault.currentUser
                val devId = vault.deviceId
                val refresh = vault.refreshToken
                if (user != null && devId != null && refresh != null) {
                    return AuthResponse(user, devId, current, refresh)
                }
            }
            val refreshToken = vault.refreshToken ?: return null
            val bodyJson = """{"refresh_token":${PiccioJson.encodeToString(refreshToken)}}"""
            val req = Request.Builder()
                .url("${AppConfig.REST_BASE_URL}/auth/refresh")
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            return runCatching {
                rawClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        vault.clearAuthTokens()
                        return@runCatching null
                    }
                    val raw = resp.body.string()
                    val auth = PiccioJson.decodeFromString(AuthResponse.serializer(), raw)
                    vault.saveAuthSession(auth)
                    auth
                }
            }.getOrElse {
                null
            }
        }
    }

    private fun refreshAccessTokenLocked(staleToken: String?): String? =
        refreshAccessTokenSync(staleToken)?.accessToken

    suspend fun getString(path: String, skipAuth: Boolean = false): String =
        executeString(
            Request.Builder()
                .url("${AppConfig.REST_BASE_URL}$path")
                .get()
                .apply { if (skipAuth) header(HEADER_SKIP_AUTH, "1") }
                .build(),
        )

    suspend fun getBytes(path: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${AppConfig.REST_BASE_URL}$path")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw parseApiError(resp)
            resp.body.bytes()
        }
    }

    suspend fun postJson(path: String, jsonBody: String, skipAuth: Boolean = false): String =
        executeString(
            Request.Builder()
                .url("${AppConfig.REST_BASE_URL}$path")
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .apply { if (skipAuth) header(HEADER_SKIP_AUTH, "1") }
                .build(),
        )

    suspend fun putJson(path: String, jsonBody: String): String =
        executeString(
            Request.Builder()
                .url("${AppConfig.REST_BASE_URL}$path")
                .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build(),
        )

    suspend fun delete(path: String): String =
        executeString(
            Request.Builder()
                .url("${AppConfig.REST_BASE_URL}$path")
                .delete()
                .build(),
        )

    suspend fun postBinary(
        path: String,
        bytes: ByteArray,
        mediaType: okhttp3.MediaType = OCTET_STREAM,
    ): String =
        executeString(
            Request.Builder()
                .url("${AppConfig.REST_BASE_URL}$path")
                .post(bytes.toRequestBody(mediaType))
                .build(),
        )

    private suspend fun executeString(request: Request): String = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(request).execute().use { resp ->
                val text = resp.body.string()
                if (!resp.isSuccessful) throw parseApiError(resp, text)
                text
            }
        } catch (e: PiccioApiException) {
            throw e
        } catch (e: IOException) {
            throw PiccioApiException(
                code = "network_error",
                message = "Unable to reach Piccio server. Check your internet connection.",
            )
        }
    }

    private fun parseApiError(resp: Response, preReadBody: String? = null): PiccioApiException {
        val body = preReadBody ?: runCatching { resp.body.string() }.getOrDefault("")
        runCatching {
            val root = PiccioJson.parseToJsonElement(body) as? JsonObject
            val errObj = root?.get("error")?.jsonObject
            if (errObj != null) {
                return PiccioApiException(
                    code = errObj["code"]?.jsonPrimitive?.content ?: "http_${resp.code}",
                    message = errObj["message"]?.jsonPrimitive?.content ?: "Request failed",
                    statusCode = resp.code,
                )
            }
        }
        return PiccioApiException(
            code = "http_${resp.code}",
            message = "Server returned HTTP ${resp.code}",
            statusCode = resp.code,
        )
    }

    companion object {
        private const val HEADER_SKIP_AUTH = "X-Piccio-Skip-Auth"
        private const val HEADER_RETRY_MARKER = "X-Piccio-Retried"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val OCTET_STREAM = "application/octet-stream".toMediaType()
    }
}
