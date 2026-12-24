package com.bindasb.cloudglass.data.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class OAuthTokenResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val accountEmail: String,
    val displayName: String
)

data class NextcloudLoginInit(
    val loginUrl: String,
    val pollEndpoint: String,
    val pollToken: String
)

data class NextcloudLoginCredentials(
    val server: String,
    val loginName: String,
    val appPassword: String
)

/**
 * Solid Explorer-style Interactive Browser Authentication Engine:
 * - OAuth 2.0 PKCE (Google Drive, Microsoft OneDrive, Dropbox) with automatic token refresh
 * - Nextcloud Login Flow v2 (zero Client ID, 1-tap browser approval)
 */
object CloudOAuthEngine {

    private val _callbackUri = MutableStateFlow<Uri?>(null)
    val callbackUri: StateFlow<Uri?> = _callbackUri

    @Volatile private var activeVerifier: String = ""
    @Volatile private var activeState: String = ""
    @Volatile private var activeProvider: CloudProviderType? = null
    @Volatile private var activeClientId: String = ""

    fun onOAuthRedirect(uri: Uri?) {
        if (uri == null) return
        val scheme = uri.scheme?.lowercase()
        if (scheme == "bindasfiles" || scheme == "com.bindasb.cloudglass") {
            _callbackUri.value = uri
        }
    }

    fun clearCallback() {
        _callbackUri.value = null
    }

    fun redirectUriFor(provider: CloudProviderType): String = when (provider) {
        CloudProviderType.GOOGLE_DRIVE -> "com.bindasb.cloudglass:/oauth2redirect"
        else -> "bindasfiles://oauth/callback"
    }

    fun developerConsoleUrlFor(provider: CloudProviderType): String = when (provider) {
        CloudProviderType.GOOGLE_DRIVE -> "https://console.cloud.google.com/apis/credentials"
        CloudProviderType.ONEDRIVE -> "https://portal.azure.com/#view/Microsoft_AAD_RegisteredApps/ApplicationsListBlade"
        CloudProviderType.DROPBOX -> "https://www.dropbox.com/developers/apps"
        else -> ""
    }

    fun launchBrowserOAuth(context: Context, provider: CloudProviderType, clientId: String): Result<Unit> = runCatching {
        val cleanClientId = clientId.trim()
        require(cleanClientId.isNotEmpty()) { "Please enter your ${provider.displayName} OAuth Client ID first." }

        val verifier = generateRandomUrlSafe(48)
        val challenge = sha256Base64Url(verifier)
        val state = generateRandomUrlSafe(18)

        activeVerifier = verifier
        activeState = state
        activeProvider = provider
        activeClientId = cleanClientId
        _callbackUri.value = null

        val redirect = redirectUriFor(provider)
        val authUrl = when (provider) {
            CloudProviderType.GOOGLE_DRIVE -> buildUrl(
                "https://accounts.google.com/o/oauth2/v2/auth",
                mapOf(
                    "client_id" to cleanClientId,
                    "redirect_uri" to redirect,
                    "response_type" to "code",
                    "scope" to "https://www.googleapis.com/auth/drive email profile",
                    "access_type" to "offline",
                    "prompt" to "consent",
                    "code_challenge" to challenge,
                    "code_challenge_method" to "S256",
                    "state" to state
                )
            )
            CloudProviderType.ONEDRIVE -> buildUrl(
                "https://login.microsoftonline.com/common/oauth2/v2.0/authorize",
                mapOf(
                    "client_id" to cleanClientId,
                    "redirect_uri" to redirect,
                    "response_type" to "code",
                    "scope" to "Files.ReadWrite.All User.Read offline_access",
                    "code_challenge" to challenge,
                    "code_challenge_method" to "S256",
                    "state" to state
                )
            )
            CloudProviderType.DROPBOX -> buildUrl(
                "https://www.dropbox.com/oauth2/authorize",
                mapOf(
                    "client_id" to cleanClientId,
                    "redirect_uri" to redirect,
                    "response_type" to "code",
                    "token_access_type" to "offline",
                    "code_challenge" to challenge,
                    "code_challenge_method" to "S256",
                    "state" to state
                )
            )
            else -> error("OAuth browser login is not applicable for ${provider.displayName}")
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun handleOAuthCallback(uri: Uri): Result<Pair<CloudProviderType, OAuthTokenResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val err = uri.getQueryParameter("error")
                if (!err.isNullOrBlank()) {
                    val desc = uri.getQueryParameter("error_description") ?: err
                    error("Sign-in canceled or denied: $desc")
                }
                val code = uri.getQueryParameter("code")
                    ?: error("Authorization code missing in redirect callback.")
                val returnedState = uri.getQueryParameter("state")
                if (activeState.isNotEmpty() && returnedState != activeState) {
                    error("OAuth state mismatch. Please try signing in again.")
                }
                val provider = activeProvider ?: error("No active OAuth sign-in session.")
                val clientId = activeClientId
                val redirect = redirectUriFor(provider)

                val tokenEndpoint = tokenEndpointFor(provider)
                val form = mutableMapOf(
                    "client_id" to clientId,
                    "code" to code,
                    "code_verifier" to activeVerifier,
                    "grant_type" to "authorization_code",
                    "redirect_uri" to redirect
                )
                val json = postForm(tokenEndpoint, form)
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) error("No access token returned by ${provider.displayName}")
                val refreshToken = json.optString("refresh_token", "")
                val expiresInSec = json.optLong("expires_in", 3600L)
                val expiresAt = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L

                val (email, name) = fetchUserIdentity(provider, accessToken)
                provider to OAuthTokenResult(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtMs = expiresAt,
                    accountEmail = email,
                    displayName = name.ifBlank { provider.displayName }
                )
            }
        }

    suspend fun refreshTokenIfNeeded(context: Context?, account: CloudAccount): CloudAccount =
        withContext(Dispatchers.IO) {
            if (!account.provider.usesOAuthLogin) return@withContext account
            if (account.refreshToken.isBlank() || account.clientId.isBlank()) return@withContext account
            if (account.expiresAtMs > System.currentTimeMillis() + 30_000L) return@withContext account

            val refreshed = runCatching {
                val json = postForm(
                    tokenEndpointFor(account.provider),
                    mapOf(
                        "client_id" to account.clientId,
                        "refresh_token" to account.refreshToken,
                        "grant_type" to "refresh_token"
                    )
                )
                val newAccess = json.optString("access_token")
                if (newAccess.isBlank()) return@runCatching account
                val newRefresh = json.optString("refresh_token").ifBlank { account.refreshToken }
                val expiresInSec = json.optLong("expires_in", 3600L)
                val newExpiry = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L
                account.copy(
                    passwordOrToken = newAccess,
                    refreshToken = newRefresh,
                    expiresAtMs = newExpiry
                )
            }.getOrDefault(account)

            if (refreshed.passwordOrToken != account.passwordOrToken && context != null) {
                runCatching { CloudConnectionStore.save(context, refreshed) }
            }
            refreshed
        }

    // -------------------------------------------------------------------------
    // Nextcloud Login Flow v2 (Zero Client ID, Native Browser Approval)
    // -------------------------------------------------------------------------

    suspend fun startNextcloudLoginV2(serverUrl: String): Result<NextcloudLoginInit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = serverUrl.trim().trimEnd('/')
                require(cleanBase.startsWith("http://") || cleanBase.startsWith("https://")) {
                    "Server URL must start with https:// or http://"
                }
                val conn = (URL("$cleanBase/index.php/login/v2").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("User-Agent", "Bindas Files Android")
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    doOutput = true
                }
                try {
                    conn.outputStream.use { it.write(ByteArray(0)) }
                    val code = conn.responseCode
                    if (code !in 200..299) error("Nextcloud Login v2 unavailable (HTTP $code)")
                    val text = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(text)
                    val loginUrl = json.getString("login")
                    val poll = json.getJSONObject("poll")
                    NextcloudLoginInit(
                        loginUrl = loginUrl,
                        pollEndpoint = poll.getString("endpoint"),
                        pollToken = poll.getString("token")
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun pollNextcloudLoginV2(pollEndpoint: String, pollToken: String): NextcloudLoginCredentials? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = "token=${URLEncoder.encode(pollToken, "UTF-8")}"
                val conn = (URL(pollEndpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    setRequestProperty("User-Agent", "Bindas Files Android")
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    doOutput = true
                }
                try {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode == 200) {
                        val json = JSONObject(conn.inputStream.bufferedReader().readText())
                        NextcloudLoginCredentials(
                            server = json.getString("server").trimEnd('/'),
                            loginName = json.getString("loginName"),
                            appPassword = json.getString("appPassword")
                        )
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun tokenEndpointFor(provider: CloudProviderType): String = when (provider) {
        CloudProviderType.GOOGLE_DRIVE -> "https://oauth2.googleapis.com/token"
        CloudProviderType.ONEDRIVE -> "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        CloudProviderType.DROPBOX -> "https://api.dropboxapi.com/oauth2/token"
        else -> error("No token endpoint for ${provider.displayName}")
    }

    private fun fetchUserIdentity(provider: CloudProviderType, accessToken: String): Pair<String, String> = runCatching {
        when (provider) {
            CloudProviderType.GOOGLE_DRIVE -> {
                val j = getJson("https://www.googleapis.com/oauth2/v2/userinfo", accessToken)
                j.optString("email", "") to j.optString("name", "Google Drive")
            }
            CloudProviderType.ONEDRIVE -> {
                val j = getJson("https://graph.microsoft.com/v1.0/me", accessToken)
                val mail = j.optString("mail").ifBlank { j.optString("userPrincipalName", "") }
                mail to j.optString("displayName", "OneDrive")
            }
            CloudProviderType.DROPBOX -> {
                val conn = (URL("https://api.dropboxapi.com/2/users/get_current_account").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val j = JSONObject(conn.inputStream.bufferedReader().readText())
                        val email = j.optString("email", "")
                        val name = j.optJSONObject("name")?.optString("display_name", "Dropbox") ?: "Dropbox"
                        email to name
                    } else "" to "Dropbox"
                } finally {
                    conn.disconnect()
                }
            }
            else -> "" to provider.displayName
        }
    }.getOrDefault("" to provider.displayName)

    private fun getJson(url: String, token: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        return try {
            if (conn.responseCode in 200..299) JSONObject(conn.inputStream.bufferedReader().readText())
            else JSONObject()
        } finally {
            conn.disconnect()
        }
    }

    private fun postForm(url: String, params: Map<String, String>): JSONObject {
        val body = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("OAuth token error (HTTP $code): ${text.take(180)}")
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun buildUrl(base: String, params: Map<String, String>): String {
        val q = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$base?$q"
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
