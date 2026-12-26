package com.example.bridge

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.ExportNotification
import java.io.File

private const val TAG = "FileExportHelper"

object FileExportHelper {

    /**
     * Saves a base64-encoded file exported from AnimeForge WebView into MediaStore
     * (Movies/AnimeForge for video, Downloads/AnimeForge for everything else) on API 29+,
     * or app-specific external storage on older Android versions.
     * Also keeps a shareable copy in cacheDir/exports for the Android Share Sheet.
     */
    fun saveAndPrepareShare(
        context: Context,
        rawName: String,
        mimeType: String,
        base64Data: String
    ): ExportNotification? {
        return try {
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "animeforge_export.bin" }
            val resolvedMime = mimeType.ifBlank { guessMimeType(safeName) }
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)

            val shareDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val shareFile = File(shareDir, safeName)
            shareFile.writeBytes(bytes)
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )

            val isVideo = resolvedMime.startsWith("video/")
            val locationLabel: String

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relDir = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/AnimeForge"
                } else {
                    "${Environment.DIRECTORY_DOWNLOADS}/AnimeForge"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                }
                locationLabel = relDir
            } else {
                val baseDir = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS
                ) ?: context.filesDir
                val outFile = File(baseDir, safeName)
                outFile.writeBytes(bytes)
                locationLabel = outFile.parentFile?.name ?: "App Storage"
            }

            ExportNotification(
                fileName = safeName,
                location = locationLabel,
                uriString = shareUri.toString(),
                mimeType = resolvedMime
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving exported file", e)
            null
        }
    }

    fun launchShareSheet(context: Context, notification: ExportNotification) {
        try {
            val uri = Uri.parse(notification.uriString)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = notification.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "AnimeForge — ${notification.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${notification.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e(TAG, "Share sheet failed", e)
        }
    }

    fun readTextSnippet(context: Context, uri: Uri, maxChars: Int = 64_000): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading external uri", e)
            null
        }
    }

    private fun guessMimeType(name: String): String = when {
        name.endsWith(".webm", true) -> "video/webm"
        name.endsWith(".mp4", true) -> "video/mp4"
        name.endsWith(".png", true) -> "image/png"
        name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> "image/jpeg"
        name.endsWith(".srt", true) || name.endsWith(".vtt", true) -> "text/plain"
        name.endsWith(".json", true) -> "application/json"
        name.endsWith(".vrm", true) || name.endsWith(".glb", true) -> "application/octet-stream"
        else -> "application/octet-stream"
    }
}
