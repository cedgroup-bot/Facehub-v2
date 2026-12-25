package com.facehub.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private data class FacehubUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String,
    val mandatory: Boolean
)

@Composable
fun AppUpdateChecker() {
    val context = LocalContext.current
    var update by remember { mutableStateOf<FacehubUpdate?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloadId by remember { mutableStateOf<Long?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var checking by remember { mutableStateOf(false) }
    var checkRequested by remember { mutableStateOf(false) }
    val updatePrefs = remember { context.getSharedPreferences("facehub_updater", Context.MODE_PRIVATE) }

    // DownloadManager survives activity/process recreation; its ID must survive too.
    LaunchedEffect(Unit) {
        val savedId = updatePrefs.getLong("active_download_id", -1L)
        val savedHash = updatePrefs.getString("expected_sha256", null)
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "facehub-update.apk")
        if (savedId > 0L) {
            downloadId = savedId
            downloading = true
        } else if (savedHash != null && file.isFile && file.length() > 0L) {
            val actualHash = withContext(Dispatchers.IO) {
                runCatching { ApkChecksum.sha256(file) }.getOrNull()
            }
            if (actualHash != null && actualHash.equals(savedHash, ignoreCase = true)) {
                downloadedFile = file
            } else {
                file.delete()
                updatePrefs.edit().remove("expected_sha256").apply()
                error = "A previously downloaded update failed its integrity check and was deleted."
            }
        }
        checkRequested = true
    }

    LaunchedEffect(checkRequested) {
        if (!checkRequested) return@LaunchedEffect
        checking = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL("https://raw.githubusercontent.com/cedgroup-bot/Facehub-v2/main/update.json")
                    .openConnection() as HttpURLConnection
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.requestMethod = "GET"
                try {
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        throw java.io.IOException(
                            when (responseCode) {
                                404 -> "Update information was not found (HTTP 404)."
                                in 500..599 -> "Update service is temporarily unavailable (HTTP $responseCode)."
                                else -> "Update service returned HTTP $responseCode."
                            }
                        )
                    }
                    val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    val versionCode = json.getLong("versionCode")
                    val versionName = json.getString("versionName").trim()
                    val apkUrl = json.getString("apkUrl").trim()
                    val sha256 = json.getString("sha256").trim().lowercase()
                    val apkUri = Uri.parse(apkUrl)
                    if (!sha256.matches(Regex("^[a-f0-9]{64}$"))) {
                        throw java.io.IOException("The update package checksum is missing or invalid.")
                    }
                    if (versionCode <= 0L) throw java.io.IOException("The update version code is invalid.")
                    if (versionName.isBlank() || versionName.length > 40) {
                        throw java.io.IOException("The update version name is invalid.")
                    }
                    if (!isTrustedReleaseApkUrl(apkUrl)) {
                        throw java.io.IOException("The update link is not a trusted Facehub release URL.")
                    }
                    FacehubUpdate(
                        versionCode = versionCode,
                        versionName = versionName,
                        apkUrl = apkUri.toString(),
                        sha256 = sha256,
                        notes = json.optString("releaseNotes", "Performance and stability improvements.").take(1200),
                        mandatory = json.optBoolean("mandatory", false)
                    )
                } finally { connection.disconnect() }
            }
        }
        result.onSuccess { remote ->
            val current = PackageInfoCompat.getLongVersionCode(
                context.packageManager.getPackageInfo(context.packageName, 0)
            )
            if (remote.versionCode > current) update = remote
            else error = "You're using the latest version of Facehub."
        }.onFailure { error = FacehubErrors.message(it, "Could not check for updates. Please try again.") }
        checking = false
        checkRequested = false
    }

    LaunchedEffect(downloadId) {
        val id = downloadId ?: return@LaunchedEffect
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        downloading = true
        while (true) {
            val cursor = manager.query(DownloadManager.Query().setFilterById(id))
            val status = try {
                if (cursor != null && cursor.moveToFirst()) {
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_FAILED) {
                        val reasonIndex = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                        val reason = if (reasonIndex >= 0) cursor.getInt(reasonIndex) else DownloadManager.ERROR_UNKNOWN
                        error = when (reason) {
                            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough storage to download the Facehub update. Free up space and try again."
                            DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Android couldn't access the download location. Check your device storage."
                            DownloadManager.ERROR_HTTP_DATA_ERROR,
                            DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "The update server returned an invalid download. Try again later."
                            DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "The update download was redirected too many times. Try again later."
                            DownloadManager.ERROR_CANNOT_RESUME -> "The update download was interrupted. Start the download again."
                            else -> "The Facehub update download failed (download error $reason). Check your connection and storage, then retry."
                        }
                    }
                    status
                } else DownloadManager.STATUS_FAILED
            } finally { cursor?.close() }
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "facehub-update.apk")
                val expectedHash = update?.sha256 ?: updatePrefs.getString("expected_sha256", null)
                val actualHash = if (file.isFile && file.length() > 0L) {
                    withContext(Dispatchers.IO) { ApkChecksum.sha256(file) }
                } else null
                if (expectedHash == null || actualHash == null || !actualHash.equals(expectedHash, ignoreCase = true)) {
                    file.delete()
                    downloadedFile = null
                    error = "The downloaded update failed its integrity check. The file was deleted; please try again."
                    downloadId = null
                    updatePrefs.edit().remove("active_download_id").remove("expected_sha256").apply()
                } else {
                    downloadedFile = file
                    downloadId = null
                    updatePrefs.edit().remove("active_download_id").apply()
                }
                downloading = false
                break
            }
            if (status == DownloadManager.STATUS_FAILED) {
                if (error == null) error = "The update download failed. Please try again."
                downloading = false
                downloadId = null
                File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "facehub-update.apk").delete()
                updatePrefs.edit().remove("active_download_id").remove("expected_sha256").apply()
                break
            }
            delay(900)
        }
    }

    fun installDownloadedApk() {
        val file = downloadedFile ?: return
        val expectedHash = update?.sha256 ?: updatePrefs.getString("expected_sha256", null)
        val actualHash = runCatching { if (file.isFile && file.length() > 0L) ApkChecksum.sha256(file) else null }.getOrNull()
        if (expectedHash == null || actualHash == null || !actualHash.equals(expectedHash, ignoreCase = true)) {
            file.delete()
            downloadedFile = null
            error = "The update file failed its final integrity check and was deleted. Download it again."
            updatePrefs.edit().remove("expected_sha256").apply()
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            error = "Allow installs from Facehub, return here, then tap Install update."
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            error = FacehubErrors.message(e, "Android couldn't open the installer. Try downloading the update again.")
        }
    }

    OutlinedButton(
        enabled = !checking && !downloading,
        onClick = {
            if (checking || downloading) return@OutlinedButton
            error = null
            update = null
            downloadedFile = null
            downloadId = null
            checkRequested = true
        }
    ) { Text(if (checking) "Checking for updates…" else if (downloading) "Downloading update…" else "Check for updates") }
    error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant) }

    update?.let { available ->
        AlertDialog(
            onDismissRequest = { if (!available.mandatory && !downloading) update = null },
            title = { Text("Facehub update available") },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text("Version ${available.versionName} is ready.")
                    Text(available.notes)
                    if (downloading) Text("Downloading update…")
                    if (downloadedFile != null) Text("Download complete. Ready to install.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (downloadedFile != null) installDownloadedApk()
                    else if (!downloading && downloadId == null) {
                        try {
                            val request = DownloadManager.Request(Uri.parse(available.apkUrl))
                                .setTitle("Facehub update")
                                .setDescription("Downloading Facehub ${available.versionName}")
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "facehub-update.apk")
                            val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                            updatePrefs.edit().putLong("active_download_id", id)
                                .putString("expected_sha256", available.sha256).apply()
                            downloading = true
                            downloadId = id
                            error = null
                        } catch (e: Exception) {
                            downloading = false
                            downloadId = null
                            error = FacehubErrors.message(e, "Android couldn't start the update download. Check your connection and storage.")
                        }
                    }
                }) {
                    Text(if (downloadedFile != null) "Install update" else if (downloading) "Downloading…" else "Update now")
                }
            },
            dismissButton = {
                if (!available.mandatory) androidx.compose.material3.TextButton(onClick = { update = null }) {
                    Text("Later")
                }
            }
        )
    }
}


internal object ApkChecksum {
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }
}


internal fun isTrustedReleaseApkUrl(value: String): Boolean {
    val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
    val trustedPath = Regex(
        "^/cedgroup-bot/Facehub-v2/releases/download/v[0-9]+\\.[0-9]+\\.[0-9]+/facehub-release\\.apk$"
    )
    return uri.scheme == "https" &&
        uri.host == "github.com" &&
        uri.port in listOf(-1, 443) &&
        uri.userInfo == null &&
        uri.query == null &&
        uri.fragment == null &&
        trustedPath.matches(uri.rawPath.orEmpty())
}
