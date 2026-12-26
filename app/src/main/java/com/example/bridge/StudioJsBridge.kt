package com.example.bridge

import android.content.Context
import android.webkit.JavascriptInterface
import com.example.data.ExportNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Exposes native Android capabilities to the bundled AnimeForge studio WebView.
 */
class StudioJsBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onDeskChanged: (String) -> Unit,
    private val onKeepScreenOn: (Boolean) -> Unit,
    private val onPlaybackChanged: (Boolean, Boolean) -> Unit,
    private val onUnlocked: () -> Unit,
    private val onFileExported: (ExportNotification) -> Unit,
    private val onToast: (String) -> Unit
) {
    @JavascriptInterface
    fun onDeskChanged(desk: String) {
        scope.launch(Dispatchers.Main) { onDeskChanged.invoke(desk) }
    }

    @JavascriptInterface
    fun setKeepScreenOn(keep: Boolean) {
        scope.launch(Dispatchers.Main) { onKeepScreenOn.invoke(keep) }
    }

    @JavascriptInterface
    fun onPlaybackStateChanged(playing: Boolean, recording: Boolean) {
        scope.launch(Dispatchers.Main) { onPlaybackChanged.invoke(playing, recording) }
    }

    @JavascriptInterface
    fun onStudioUnlocked(ok: Boolean) {
        if (ok) scope.launch(Dispatchers.Main) { onUnlocked.invoke() }
    }

    @JavascriptInterface
    fun saveBase64File(fileName: String, mimeType: String, base64Data: String) {
        scope.launch(Dispatchers.IO) {
            val saved = FileExportHelper.saveAndPrepareShare(context, fileName, mimeType, base64Data)
            launch(Dispatchers.Main) {
                if (saved != null) {
                    onFileExported(saved)
                } else {
                    onToast("Could not save $fileName")
                }
            }
        }
    }

    @JavascriptInterface
    fun showToast(message: String) {
        scope.launch(Dispatchers.Main) { onToast(message) }
    }
}
