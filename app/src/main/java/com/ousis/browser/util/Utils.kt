package com.ousis.browser.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import com.ousis.browser.OusisApp
import com.ousis.browser.model.DownloadRecord
import java.io.File
import java.io.FileOutputStream

object Utils {
    fun resolveUrlOrSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
        return OusisApp.prefs.searchEngine.queryUrl + Uri.encode(trimmed)
    }

    fun startDownload(context: Context, url: String, userAgent: String? = null, contentDisposition: String? = null, mimeType: String? = null) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(context, "Unsupported download link", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val guessedMime = mimeType ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(url)) ?: "*/*"
            val fileName = URLUtil.guessFileName(url, contentDisposition, guessedMime)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Downloading via Ousis")
                setMimeType(guessedMime)
                userAgent?.let { addRequestHeader("User-Agent", it) }
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = dm.enqueue(request)
            OusisApp.prefs.addDownload(DownloadRecord(id, fileName, url, guessedMime))
            Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun captureLongScreenshot(context: Context, webView: WebView): File? {
        return try {
            val width = webView.width.coerceAtLeast(1)
            val contentHeight = (webView.contentHeight * webView.scale).toInt().coerceAtLeast(webView.height)
            val safeHeight = contentHeight.coerceAtMost(8000)
            val bitmap = Bitmap.createBitmap(width, safeHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Ousis")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "ousis_shot_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
            bitmap.recycle()
            file
        } catch (e: Exception) {
            null
        }
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share via"))
    }
}
