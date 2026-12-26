package com.ousis.browser.util

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.ousis.browser.OusisApp
import com.ousis.browser.model.DownloadRecord
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object Utils {
    fun resolveUrlOrSearch(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return ""
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        if (!t.contains(" ") && t.contains(".")) return "https://$t"
        return OusisApp.prefs.searchEngine.queryUrl + Uri.encode(t)
    }

    fun copyToClipboard(context: Context, text: String, label: String = "Copied") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        OusisApp.prefs.addClipboardEntry(text, label)
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun isOnMobileData(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return ""
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun startDownload(context: Context, url: String, ua: String? = null, disp: String? = null, mime: String? = null) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(context, "Unsupported link", Toast.LENGTH_SHORT).show()
            return
        }
        val doDownload = {
            try {
                val guessedMime = mime ?: MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(url)) ?: "*/*"
                val fileName = URLUtil.guessFileName(url, disp, guessedMime)
                val req = DownloadManager.Request(Uri.parse(url)).apply {
                    setTitle(fileName)
                    setDescription("Downloading via Ousis")
                    setMimeType(guessedMime)
                    ua?.let { addRequestHeader("User-Agent", it) }
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val id = dm.enqueue(req)
                OusisApp.prefs.addDownload(DownloadRecord(id, fileName, url, guessedMime))
                Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        if (OusisApp.prefs.warnMobileDownload && isOnMobileData(context)) {
            runCatching {
                AlertDialog.Builder(context)
                    .setTitle("Download over mobile data?")
                    .setMessage("You're on cellular data. Continue downloading this file?")
                    .setPositiveButton("Download") { _, _ -> doDownload() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }.onFailure { doDownload() }
        } else {
            doDownload()
        }
    }

    fun captureLongScreenshot(context: Context, webView: WebView): File? {
        return try {
            val w = webView.width.coerceAtLeast(1)
            val h = ((webView.contentHeight * webView.scale).toInt()).coerceIn(webView.height.coerceAtLeast(1), 8000)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            webView.draw(Canvas(bmp))
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Ousis")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "ousis_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bmp.recycle()
            file
        } catch (_: Exception) { null }
    }

    fun printWebPage(context: Context, webView: WebView, title: String) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = webView.createPrintDocumentAdapter(title.ifBlank { "OusisPage" })
        pm.print("Ousis - ${title.take(24)}", adapter, PrintAttributes.Builder().build())
    }

    fun shareText(context: Context, text: String) {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }, "Share via"))
    }

    fun hostOf(url: String): String = runCatching { Uri.parse(url).host?.lowercase() ?: "" }.getOrDefault("")
}
