package com.travellog.app.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import com.travellog.app.data.local.UserPreferences
import com.travellog.app.domain.DiaryDateMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class OneDriveItem(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val lastModifiedIso: String,
    val webUrl: String?
)

class OneDriveGraphClient(
    private val context: Context,
    private val prefs: UserPreferences,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var pendingCodeVerifier: String? = null
    @Volatile
    private var pendingClientId: String? = null

    companion object {
        const val REDIRECT_URI = "travellog://auth/onedrive"
        private const val AUTH_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
        private const val TOKEN_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        private const val GRAPH_BASE = "https://graph.microsoft.com/v1.0"
        private const val SCOPES = "Files.ReadWrite offline_access User.Read"
    }

    fun launchSignIn(activityContext: Context, clientId: String) {
        val cleanId = clientId.trim()
        require(cleanId.isNotBlank()) { "Microsoft Client ID is required." }

        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        pendingCodeVerifier = verifier
        pendingClientId = cleanId

        val authUri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", cleanId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_mode", "query")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()

        CustomTabsIntent.Builder().build().launchUrl(activityContext, authUri)
    }

    suspend fun handleAuthRedirect(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val error = uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                val desc = uri.getQueryParameter("error_description") ?: error
                throw IOException("OneDrive sign-in failed: $desc")
            }
            val code = uri.getQueryParameter("code")
                ?: throw IOException("Missing authorization code from Microsoft redirect")
            val verifier = pendingCodeVerifier
                ?: throw IOException("Sign-in session expired; please try signing in again")
            val clientId = pendingClientId ?: prefs.current().oneDriveClientId
            if (clientId.isBlank()) throw IOException("Missing Microsoft Client ID")

            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", SCOPES)
                .add("code", code)
                .add("redirect_uri", REDIRECT_URI)
                .add("grant_type", "authorization_code")
                .add("code_verifier", verifier)
                .build()

            val req = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
            val tokenJson = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Token exchange failed (${resp.code}): $body")
                json.parseToJsonElement(body).jsonObject
            }

            val accessToken = tokenJson["access_token"]?.jsonPrimitive?.content
                ?: throw IOException("Missing access_token")
            val refreshToken = tokenJson["refresh_token"]?.jsonPrimitive?.content.orEmpty()
            val expiresIn = tokenJson["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
            val expiryMs = System.currentTimeMillis() + (expiresIn - 120L) * 1000L

            val email = fetchUserEmail(accessToken)
            prefs.setOneDriveClientId(clientId)
            prefs.saveOneDriveTokens(accessToken, refreshToken, expiryMs, email)
            pendingCodeVerifier = null
            email
        }
    }

    private fun fetchUserEmail(accessToken: String): String {
        return try {
            val req = Request.Builder()
                .url("$GRAPH_BASE/me")
                .header("Authorization", "Bearer $accessToken")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "OneDrive Connected"
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                obj["mail"]?.jsonPrimitive?.content
                    ?: obj["userPrincipalName"]?.jsonPrimitive?.content
                    ?: obj["displayName"]?.jsonPrimitive?.content
                    ?: "OneDrive Connected"
            }
        } catch (_: Exception) {
            "OneDrive Connected"
        }
    }

    suspend fun ensureAccessToken(): String = withContext(Dispatchers.IO) {
        val settings = prefs.current()
        if (settings.oneDriveAccessToken.isNotBlank() &&
            System.currentTimeMillis() < settings.oneDriveTokenExpiryMs
        ) {
            return@withContext settings.oneDriveAccessToken
        }
        val refreshToken = settings.oneDriveRefreshToken
        val clientId = settings.oneDriveClientId
        if (refreshToken.isBlank() || clientId.isBlank()) {
            throw IOException("OneDrive is not signed in.")
        }

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", SCOPES)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val req = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
        val tokenJson = client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("OneDrive token refresh failed (${resp.code}). Please sign in again.")
            }
            json.parseToJsonElement(body).jsonObject
        }

        val accessToken = tokenJson["access_token"]?.jsonPrimitive?.content
            ?: throw IOException("Missing refreshed access_token")
        val newRefresh = tokenJson["refresh_token"]?.jsonPrimitive?.content ?: refreshToken
        val expiresIn = tokenJson["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        val expiryMs = System.currentTimeMillis() + (expiresIn - 120L) * 1000L
        prefs.saveOneDriveTokens(accessToken, newRefresh, expiryMs)
        accessToken
    }

    suspend fun listChildren(folderId: String? = null, foldersOnly: Boolean = false): List<OneDriveItem> =
        withContext(Dispatchers.IO) {
            val token = ensureAccessToken()
            val url = if (folderId.isNullOrBlank() || folderId == "root") {
                "$GRAPH_BASE/me/drive/root/children?\$top=200"
            } else {
                "$GRAPH_BASE/me/drive/items/$folderId/children?\$top=200"
            }
            val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
            val root = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("OneDrive list failed (${resp.code}): $body")
                json.parseToJsonElement(body).jsonObject
            }
            val values = root["value"]?.jsonArray ?: return@withContext emptyList()
            values.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val isFolder = obj.containsKey("folder")
                if (foldersOnly && !isFolder) return@mapNotNull null
                if (!foldersOnly && !isFolder && !DiaryDateMatcher.isSupportedDiaryFile(name)) {
                    return@mapNotNull null
                }
                OneDriveItem(
                    id = id,
                    name = name,
                    isFolder = isFolder,
                    sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    lastModifiedIso = obj["lastModifiedDateTime"]?.jsonPrimitive?.content.orEmpty(),
                    webUrl = obj["webUrl"]?.jsonPrimitive?.content
                )
            }.sortedWith(compareBy<OneDriveItem> { !it.isFolder }.thenBy { it.name.lowercase() })
        }

    /**
     * Resolves an item by its immutable OneDrive itemId. Even if the user renamed or moved
     * the file inside OneDrive, the itemId continues returning the current name and metadata.
     */
    suspend fun getItemById(itemId: String): OneDriveItem? = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val req = Request.Builder()
            .url("$GRAPH_BASE/me/drive/items/$itemId")
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return@withContext null
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("OneDrive lookup failed (${resp.code})")
            val obj = json.parseToJsonElement(body).jsonObject
            if (obj["deleted"]?.jsonObject?.get("state")?.jsonPrimitive?.booleanOrNull == true) {
                return@withContext null
            }
            OneDriveItem(
                id = obj["id"]?.jsonPrimitive?.content ?: itemId,
                name = obj["name"]?.jsonPrimitive?.content ?: "Diary",
                isFolder = obj.containsKey("folder"),
                sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                lastModifiedIso = obj["lastModifiedDateTime"]?.jsonPrimitive?.content.orEmpty(),
                webUrl = obj["webUrl"]?.jsonPrimitive?.content
            )
        }
    }

    suspend fun downloadTextContent(itemId: String): String = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val req = Request.Builder()
            .url("$GRAPH_BASE/me/drive/items/$itemId/content")
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Download failed (${resp.code})")
            resp.body?.string() ?: ""
        }
    }

    suspend fun downloadBinaryToCache(itemId: String, fileName: String): File = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val dir = File(context.cacheDir, "diaries").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(dir, safeName)
        val req = Request.Builder()
            .url("$GRAPH_BASE/me/drive/items/$itemId/content")
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Download failed (${resp.code})")
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            dest.writeBytes(bytes)
        }
        dest
    }

    suspend fun uploadTextContent(itemId: String, content: String) = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val req = Request.Builder()
            .url("$GRAPH_BASE/me/drive/items/$itemId/content")
            .header("Authorization", "Bearer $token")
            .put(content.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val msg = resp.body?.string().orEmpty()
                throw IOException("Upload failed (${resp.code}): $msg")
            }
        }
    }

    suspend fun createTextFileInFolder(folderId: String, fileName: String, content: String): OneDriveItem =
        withContext(Dispatchers.IO) {
            val token = ensureAccessToken()
            val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
            val url = if (folderId == "root") {
                "$GRAPH_BASE/me/drive/root:/$encodedName:/content"
            } else {
                "$GRAPH_BASE/me/drive/items/$folderId:/$encodedName:/content"
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .put(content.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Create file failed (${resp.code}): $body")
                val obj = json.parseToJsonElement(body).jsonObject
                OneDriveItem(
                    id = obj["id"]?.jsonPrimitive?.content ?: throw IOException("Missing new item id"),
                    name = obj["name"]?.jsonPrimitive?.content ?: fileName,
                    isFolder = false,
                    sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: content.length.toLong(),
                    lastModifiedIso = obj["lastModifiedDateTime"]?.jsonPrimitive?.content.orEmpty(),
                    webUrl = obj["webUrl"]?.jsonPrimitive?.content
                )
            }
        }
}
