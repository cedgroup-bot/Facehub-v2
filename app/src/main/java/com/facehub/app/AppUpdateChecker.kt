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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class FacehubUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val apkSha256: String?,
    val notes: String,
    val mandatory: Boolean
)

@Composable
fun AppUpdateChecker() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var update by remember { mutableStateOf<FacehubUpdate?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloadId by remember { mutableStateOf<Long?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var checking by remember { mutableStateOf(false) }
    var checkRequested by remember { mutableStateOf(false) }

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
                    val manifestBytes = connection.inputStream.use { it.readBytes() }
                    val signatureConnection = URL("https://raw.githubusercontent.com/cedgroup-bot/Facehub-v2/main/update.json.sig")
                        .openConnection() as HttpURLConnection
                    signatureConnection.connectTimeout = 10000
                    signatureConnection.readTimeout = 10000
                    signatureConnection.requestMethod = "GET"
                    val signatureHex = try {
                        if (signatureConnection.responseCode !in 200..299) {
                            throw java.io.IOException("The update manifest signature is unavailable. Updates are blocked.")
                        }
                        signatureConnection.inputStream.bufferedReader(Charsets.US_ASCII).use { it.readText() }.trim()
                    } finally { signatureConnection.disconnect() }
                    if (!verifyManifestSignature(
                            manifestBytes,
                            signatureHex,
                            BuildConfig.FACEHUB_UPDATE_PUBLIC_KEY_HEX
                        )
                    ) {
                        throw java.io.IOException("The update manifest signature is invalid or the trusted verification key is not configured. Updates are blocked.")
                    }
                    val json = JSONObject(manifestBytes.toString(Charsets.UTF_8))
                    val versionCode = json.getLong("versionCode")
                    val versionName = json.getString("versionName").trim()
                    val apkUrl = json.getString("apkUrl").trim()
                    val apkSha256 = json.optString("sha256").trim().lowercase().takeIf { it.isNotEmpty() }
                    val apkUri = Uri.parse(apkUrl)
                    val apkPath = apkUri.path.orEmpty()
                    val validReleasePath = apkPath.startsWith("/cedgroup-bot/Facehub-v2/releases/") &&
                        apkPath.endsWith(".apk", ignoreCase = true)
                    if (versionCode <= 0L) throw java.io.IOException("The update version code is invalid.")
                    if (versionName.isBlank() || versionName.length > 40) {
                        throw java.io.IOException("The update version name is invalid.")
                    }
                    if (apkUri.scheme != "https" || apkUri.host != "github.com" ||
                        apkUri.userInfo != null || !validReleasePath
                    ) {
                        throw java.io.IOException("The update link is not a trusted Facehub release URL.")
                    }
                    FacehubUpdate(
                        versionCode = versionCode,
                        versionName = versionName,
                        apkUrl = apkUri.toString(),
                        apkSha256 = apkSha256,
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
            if (remote.versionCode > current) {
                if (remote.apkSha256 == null || !isValidSha256(remote.apkSha256)) {
                    error = "A newer version is listed, but its APK SHA-256 digest is missing or invalid. Installation is blocked until release metadata is fixed."
                } else {
                    update = remote
                }
            } else {
                error = "You're using the latest version of Facehub."
            }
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
                val actualSha256 = withContext(Dispatchers.IO) {
                    if (file.isFile && file.length() > 0L) sha256File(file) else null
                }
                if (actualSha256 == null || !actualSha256.equals(update?.apkSha256, ignoreCase = true)) {
                    file.delete()
                    downloadedFile = null
                    error = "The downloaded APK failed its SHA-256 integrity check. The file was deleted and will not be installed."
                } else {
                    downloadedFile = file
                }
                downloading = false
                downloadId = null
                break
            }
            if (status == DownloadManager.STATUS_FAILED) {
                if (error == null) error = "The update download failed. Please try again."
                downloading = false
                downloadId = null
                break
            }
            delay(900)
        }
    }

    suspend fun installDownloadedApk() {
        val file = downloadedFile ?: return
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            error = "The downloaded update is missing or empty. Download it again."
            downloadedFile = null
            return
        }
        val expectedSha256 = update?.apkSha256
        val installTimeSha256 = withContext(Dispatchers.IO) {
            if (file.isFile && file.length() > 0L) runCatching { sha256File(file) }.getOrNull() else null
        }
        if (expectedSha256 == null || installTimeSha256 == null ||
            !installTimeSha256.equals(expectedSha256, ignoreCase = true)
        ) {
            withContext(Dispatchers.IO) { file.delete() }
            downloadedFile = null
            error = "The APK changed after download verification. The file was deleted and installation was blocked."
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
        enabled = !checking,
        onClick = {
            error = null
            update = null
            downloadedFile = null
            downloadId = null
            checkRequested = true
        }
    ) { Text(if (checking) "Checking for updates…" else "Check for updates") }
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
                    if (downloadedFile != null) coroutineScope.launch { installDownloadedApk() }
                    else if (!downloading && downloadId == null) {
                        try {
                            val request = DownloadManager.Request(Uri.parse(available.apkUrl))
                                .setTitle("Facehub update")
                                .setDescription("Downloading Facehub ${available.versionName}")
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "facehub-update.apk")
                            downloadId = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                            error = null
                        } catch (e: Exception) {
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
