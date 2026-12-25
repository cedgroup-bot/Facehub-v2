package com.facehub.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val FACEHUB_UPDATE_MANIFEST =
    "https://raw.githubusercontent.com/cedgroup-bot/Facehub-v2/main/update.json"

@Composable
fun AppUpdateChecker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var downloadUrl by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun checkForUpdate() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val manifest = withContext(Dispatchers.IO) {
                    val connection = (URL(FACEHUB_UPDATE_MANIFEST).openConnection() as HttpURLConnection)
                    connection.connectTimeout = 10000
                    connection.readTimeout = 10000
                    connection.requestMethod = "GET"
                    try {
                        if (connection.responseCode !in 200..299) kotlin.error("Update server returned HTTP ${connection.responseCode}")
                        JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    } finally { connection.disconnect() }
                }
                val latestCode = manifest.getInt("versionCode")
                val currentCode = context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
                if (latestCode > currentCode) {
                    downloadUrl = manifest.getString("apkUrl")
                    message = "Facehub ${manifest.optString("versionName", "new version")} is available. Install the update?"
                } else {
                    message = "Facehub is up to date."
                    downloadUrl = null
                }
            } catch (e: Exception) {
                error = e.message ?: "Could not check for updates."
            } finally { busy = false }
        }
    }

    fun downloadAndInstall(url: String) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    val connection = (URL(url).openConnection() as HttpURLConnection)
                    connection.connectTimeout = 15000
                    connection.readTimeout = 30000
                    connection.instanceFollowRedirects = true
                    try {
                        if (connection.responseCode !in 200..299) kotlin.error("APK download failed: HTTP ${connection.responseCode}")
                        val file = File(context.cacheDir, "facehub-update.apk")
                        connection.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                        file
                    } finally { connection.disconnect() }
                }
                val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settingsIntent)
                    error = "Allow installs from Facehub in Android settings, then tap Check for updates again."
                } else {
                    context.startActivity(installIntent)
                }
            } catch (e: Exception) {
                error = e.message ?: "Could not download or install the update."
            } finally { busy = false }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) message = null },
        title = { Text("Facehub updates") },
        text = {
            Text(error ?: message ?: "Check whether a newer Facehub version is available.")
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val url = downloadUrl
                    if (url != null) downloadAndInstall(url) else checkForUpdate()
                }
            ) { Text(if (busy) "Please wait..." else if (downloadUrl != null) "Download and install" else "Check now") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { message = null; error = null }) { Text("Close") }
        }
    )
}
