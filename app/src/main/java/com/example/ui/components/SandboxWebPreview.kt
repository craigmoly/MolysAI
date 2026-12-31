package com.example.ui.components

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ai.MolysAiRepository
import com.example.ui.theme.LocalMolysPalette
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SandboxWebPreview(
    html: String,
    modifier: Modifier = Modifier,
    height: Dp = 360.dp,
    fillMax: Boolean = false
) {
    val palette = LocalMolysPalette.current
    val securedHtml = remember(html) { MolysAiRepository.injectSandboxCsp(html) }
    var rendererCrashed by remember(securedHtml) { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    val sizeModifier = if (fillMax) {
        modifier.fillMaxSize()
    } else {
        modifier
            .fillMaxWidth()
            .height(height)
    }

    Box(
        modifier = sizeModifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (rendererCrashed) palette.card else Color.White)
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
    ) {
        if (rendererCrashed) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Preview paused after a browser renderer restart.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted
                )
                Button(
                    onClick = {
                        webViewGeneration++
                        rendererCrashed = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.padding(top = 12.dp).height(48.dp)
                ) {
                    Text("Reload preview")
                }
            }
        } else {
            key(webViewGeneration) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                    if (scheme == "data" || scheme == "blob" || scheme == "about") {
                                        return super.shouldInterceptRequest(view, request)
                                    }
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        403,
                                        "Blocked",
                                        emptyMap(),
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean = true

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    view?.safeDestroy()
                                    rendererCrashed = true
                                    return true
                                }
                            }
                            loadDataWithBaseURL("about:blank", securedHtml, "text/html", "UTF-8", null)
                            tag = securedHtml
                        }
                    },
                    update = { webView ->
                        if (webView.tag != securedHtml) {
                            webView.tag = securedHtml
                            webView.loadDataWithBaseURL("about:blank", securedHtml, "text/html", "UTF-8", null)
                        }
                    },
                    onRelease = { webView ->
                        webView.safeDestroy()
                    }
                )
            }
        }
    }
}

internal fun WebView.safeDestroy() {
    runCatching { stopLoading() }
    runCatching { onPause() }
    runCatching { (parent as? ViewGroup)?.removeView(this) }
    runCatching { destroy() }
}
