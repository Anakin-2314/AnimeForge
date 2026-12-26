package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.bridge.StudioJsBridge
import com.example.data.ExportNotification
import kotlinx.coroutines.flow.SharedFlow

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StudioWebView(
    modifier: Modifier = Modifier,
    jsCommands: SharedFlow<String>,
    onEngineReady: () -> Unit,
    onDeskChanged: (String) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onPlaybackChanged: (Boolean, Boolean) -> Unit,
    onUnlocked: () -> Unit,
    onFileExported: (ExportNotification) -> Unit,
    onToast: (String) -> Unit,
    onRequestMediaPermissions: (Array<String>, PermissionRequest) -> Unit,
    onWebViewRef: (WebView?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // Zero-permission SAF picker for .vrm, .glb, .png, .jpg, audio, and .animeforge.json files
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        pendingFileCallback = null
    }

    val bridgeJs = remember { readAssetText(context, "af_android_bridge.js") }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0C0A1D"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = true
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = false
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
            }

            addJavascriptInterface(
                StudioJsBridge(
                    context = context,
                    scope = scope,
                    onDeskChanged = onDeskChanged,
                    onKeepScreenOn = onKeepScreenOn,
                    onPlaybackChanged = onPlaybackChanged,
                    onUnlocked = onUnlocked,
                    onFileExported = onFileExported,
                    onToast = onToast
                ),
                "AndroidBridge"
            )

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (view != null && bridgeJs.isNotBlank()) {
                        view.evaluateJavascript(bridgeJs) {
                            onEngineReady()
                        }
                    } else {
                        onEngineReady()
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    return uri.scheme != "file" && uri.scheme != "blob" && uri.scheme != "data" && uri.scheme != "https"
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    onToast("3D renderer recovered — reloading scene")
                    view?.post { view.reload() }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = filePathCallback
                    return try {
                        filePickerLauncher.launch(arrayOf("*/*"))
                        true
                    } catch (e: Exception) {
                        pendingFileCallback = null
                        onToast("Unable to open file picker")
                        false
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    val needed = mutableListOf<String>()
                    request.resources.forEach { res ->
                        if (res == PermissionRequest.RESOURCE_AUDIO_CAPTURE) {
                            needed += android.Manifest.permission.RECORD_AUDIO
                        }
                        if (res == PermissionRequest.RESOURCE_VIDEO_CAPTURE) {
                            needed += android.Manifest.permission.CAMERA
                        }
                    }
                    if (needed.isNotEmpty()) {
                        onRequestMediaPermissions(needed.toTypedArray(), request)
                    } else {
                        request.grant(request.resources)
                    }
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    return true
                }
            }

            loadUrl("file:///android_asset/animeforge.html")
        }
    }

    LaunchedEffect(webView) {
        onWebViewRef(webView)
        jsCommands.collect { script ->
            webView.evaluateJavascript(script, null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onWebViewRef(null)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}

private fun readAssetText(context: Context, name: String): String {
    return try {
        context.assets.open(name).bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        ""
    }
}
