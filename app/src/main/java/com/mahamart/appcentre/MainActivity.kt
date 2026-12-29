package com.mahamart.appcentre

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private val catalogueUrl = "https://raw.githubusercontent.com/rajuuddanti/Mahamart-App-Centre/main/catalogue/apps.json"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFFF5F7FA.toInt())
        }
        val title = TextView(this).apply {
            text = "MAHAMART APP CENTRE"
            textSize = 23f
            setTextColor(0xFF14213D.toInt())
        }
        status = TextView(this).apply {
            text = "Loading available apps…"
            textSize = 14f
            setPadding(0, 12, 0, 16)
        }
        val refresh = Button(this).apply {
            text = "Refresh catalogue"
            setOnClickListener { loadCatalogue() }
        }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(title)
        root.addView(status)
        root.addView(refresh)
        root.addView(list)
        setContentView(root)
        loadCatalogue()
    }

    private fun loadCatalogue() {
        status.text = "Checking catalogue…"
        list.removeAllViews()
        executor.execute {
            try {
                val connection = (URL(catalogueUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val apps = JSONObject(body).getJSONArray("apps")
                runOnUiThread {
                    status.text = "${apps.length()} application(s) available"
                    for (i in 0 until apps.length()) addAppCard(apps.getJSONObject(i))
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not load apps. Check internet and tap Refresh. ${e.message ?: ""}" }
            }
        }
    }

    private fun addAppCard(app: JSONObject) {
        val name = app.optString("name", "Unnamed app")
        val description = app.optString("description", "")
        val version = app.optString("version", "")
        val url = app.optString("download_url", "")
        val sha256 = app.optString("sha256", "").lowercase()
        val fileName = app.optString("file_name", "download.apk").substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        val heading = TextView(this).apply {
            text = name
            textSize = 19f
            setTextColor(0xFF14213D.toInt())
        }
        val detail = TextView(this).apply {
            text = "$description\nVersion: $version"
            textSize = 14f
            setPadding(0, 8, 0, 10)
        }
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = android.view.View.GONE
        }
        val action = Button(this).apply { text = "Download & Install" }
        action.setOnClickListener {
            if (!url.startsWith("https://")) {
                Toast.makeText(this, "Invalid download URL", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            action.isEnabled = false
            action.text = "Downloading…"
            progress.visibility = android.view.View.VISIBLE
            executor.execute {
                try {
                    val file = File(getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), fileName)
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20000
                        readTimeout = 60000
                        instanceFollowRedirects = true
                    }
                    conn.connect()
                    if (conn.responseCode !in 200..299) throw Exception("Download failed: HTTP ${conn.responseCode}")
                    val total = conn.contentLength
                    val digest = MessageDigest.getInstance("SHA-256")
                    var received = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(file).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                digest.update(buffer, 0, count)
                                received += count
                                if (total > 0) {
                                    val pct = ((received * 100) / total).toInt()
                                    runOnUiThread { progress.progress = pct; action.text = "Downloading $pct%" }
                                }
                            }
                        }
                    }
                    conn.disconnect()
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (sha256.isNotBlank() && actualHash != sha256) {
                        file.delete()
                        throw Exception("SHA-256 verification failed. APK deleted.")
                    }
                    runOnUiThread {
                        action.isEnabled = true
                        action.text = "Install"
                        progress.progress = 100
                        action.setOnClickListener { installApk(file) }
                        status.text = "Download complete: $name"
                        Toast.makeText(this, "Download complete. Tap Install.", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        action.isEnabled = true
                        action.text = "Retry download"
                        progress.visibility = android.view.View.GONE
                        status.text = e.message ?: "Download failed"
                    }
                }
            }
        }
        card.addView(heading)
        card.addView(detail)
        card.addView(progress)
        card.addView(action)
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.bottomMargin = 16
        list.addView(card, params)
    }

    private fun installApk(file: File) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                val settings = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName"))
                startActivity(settings)
                Toast.makeText(this, "Allow installs for Mahamart App Centre, then return and tap Install.", Toast.LENGTH_LONG).show()
                return
            }
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to start installer: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
