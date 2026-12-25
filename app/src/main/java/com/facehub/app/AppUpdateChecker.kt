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

private data class FacehubUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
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
                    val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    FacehubUpdate(
                        versionCode = json.getLong("versionCode"),
                        versionName = json.getString("versionName"),
                        apkUrl = json.getString("apkUrl"),
                        notes = json.optString("releaseNotes", "Performance and stability improvements."),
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
        }.onFailure { error = it.message ?: "Could not check for updates. Please try again." }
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
                if (cursor != null && cursor.moveToFirst())
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                else DownloadManager.STATUS_FAILED
            } finally { cursor?.close() }
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                downloadedFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "facehub-update.apk")
                downloading = false
                break
            }
            if (status == DownloadManager.STATUS_FAILED) {
                error = "The update download failed. Please try again."
                downloading = false
                downloadId = null
                break
            }
            delay(900)
        }
    }

    fun installDownloadedApk() {
        val file = downloadedFile ?: return
        if (!file.exists()) {
            error = "The downloaded update could not be found. Download it again."
            downloadedFile = null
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
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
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
                    if (downloadedFile != null) installDownloadedApk()
                    else if (!downloading && downloadId == null) {
                        val request = DownloadManager.Request(Uri.parse(available.apkUrl))
                            .setTitle("Facehub update")
                            .setDescription("Downloading Facehub ${available.versionName}")
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "facehub-update.apk")
                        downloadId = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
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
