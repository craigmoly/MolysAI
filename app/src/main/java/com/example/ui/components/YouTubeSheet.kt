package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.LocalMolysPalette

const val YOUTUBE_HOME_URL = "https://m.youtube.com"

val LocalOpenYouTube = staticCompositionLocalOf<((String) -> Unit)?> { null }

private val ALLOWED_WEBVIEW_HOSTS = setOf(
    "youtube.com",
    "m.youtube.com",
    "www.youtube.com",
    "music.youtube.com",
    "youtu.be",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "googlevideo.com",
    "accounts.google.com",
    "consent.youtube.com",
    "consent.google.com"
)

fun isYouTubeUrl(url: String): Boolean {
    val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
    return host == "youtu.be" ||
        host == "youtube.com" ||
        host.endsWith(".youtube.com") ||
        host == "youtube-nocookie.com" ||
        host.endsWith(".youtube-nocookie.com")
}

private fun isAllowedInWebView(uri: Uri): Boolean {
    if (uri.scheme?.lowercase() != "https") return false
    val host = uri.host?.lowercase().orEmpty()
    return ALLOWED_WEBVIEW_HOSTS.any { allowed -> host == allowed || host.endsWith(".$allowed") }
}

private fun resolveYouTubeInput(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return YOUTUBE_HOME_URL
    if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
        val candidate = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://${trimmed.substring(7)}"
        } else {
            trimmed
        }
        if (isYouTubeUrl(candidate)) return candidate
    }
    if (trimmed.contains("youtu.be/", ignoreCase = true) || trimmed.contains("youtube.com/", ignoreCase = true)) {
        val candidate = "https://$trimmed"
        if (isYouTubeUrl(candidate)) return candidate
    }
    return "https://m.youtube.com/results?search_query=${Uri.encode(trimmed)}"
}

private data class YouTubeCategory(val labelRes: Int, val url: String)

private val YOUTUBE_CATEGORIES = listOf(
    YouTubeCategory(R.string.youtube_cat_home, YOUTUBE_HOME_URL),
    YouTubeCategory(R.string.youtube_cat_music, "https://m.youtube.com/results?search_query=music"),
    YouTubeCategory(R.string.youtube_cat_live, "https://m.youtube.com/results?search_query=live+streams"),
    YouTubeCategory(R.string.youtube_cat_news, "https://m.youtube.com/results?search_query=news"),
    YouTubeCategory(R.string.youtube_cat_gaming, "https://m.youtube.com/results?search_query=gaming"),
    YouTubeCategory(R.string.youtube_cat_tech, "https://m.youtube.com/results?search_query=technology")
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeDialog(
    initialUrl: String = YOUTUBE_HOME_URL,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(resolveYouTubeInput(initialUrl)) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var searchField by remember {
        mutableStateOf(TextFieldValue(text = "", selection = TextRange.Zero))
    }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    val exitFullscreenVideo: () -> Unit = {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        customVideoView = null
    }

    val navigateTo: (String) -> Unit = { rawUrl ->
        focusManager.clearFocus()
        keyboardController?.hide()
        val resolved = resolveYouTubeInput(rawUrl)
        currentUrl = resolved
        webViewRef?.loadUrl(resolved)
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreenVideo()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler {
            when {
                customVideoView != null -> exitFullscreenVideo()
                webViewRef?.canGoBack() == true -> webViewRef?.goBack()
                else -> onDismiss()
            }
        }

        Surface(
            color = palette.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    if (customVideoView == null) {
                        // Top navigation bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (webViewRef?.canGoBack() == true) {
                                        webViewRef?.goBack()
                                    } else {
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("youtube_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.youtube_back),
                                    tint = palette.foreground
                                )
                            }
                            IconButton(
                                onClick = { webViewRef?.goForward() },
                                enabled = canGoForward,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("youtube_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = stringResource(R.string.youtube_forward),
                                    tint = if (canGoForward) palette.foreground else palette.faint
                                )
                            }
                            IconButton(
                                onClick = { navigateTo(YOUTUBE_HOME_URL) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("youtube_home_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Home,
                                    contentDescription = stringResource(R.string.youtube_cat_home),
                                    tint = palette.foreground
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.youtube_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.foreground,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("youtube_external_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.youtube_open_external),
                                    tint = palette.muted
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("youtube_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = palette.foreground
                                )
                            }
                        }

                        // Search bar & URL input
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.composerSurface)
                                    .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchField.text.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.youtube_search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.faint
                                    )
                                }
                                BasicTextField(
                                    value = searchField,
                                    onValueChange = { searchField = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.foreground),
                                    cursorBrush = SolidColor(palette.accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (searchField.text.isNotBlank()) {
                                                navigateTo(searchField.text)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("youtube_search_input")
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (searchField.text.isNotBlank()) {
                                        navigateTo(searchField.text)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent)
                                    .testTag("youtube_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.youtube_search),
                                    tint = palette.accentForeground
                                )
                            }
                        }

                        // Quick browse category chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YOUTUBE_CATEGORIES.forEach { category ->
                                Surface(
                                    color = palette.card2,
                                    contentColor = palette.foreground,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            searchField = TextFieldValue("")
                                            navigateTo(category.url)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(category.labelRes),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoading) {
                            LinearProgressIndicator(
                                progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                                color = palette.accent,
                                trackColor = palette.line,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                            )
                        } else {
                            HorizontalDivider(color = palette.line)
                        }
                    }

                    // Official YouTube mobile web player inside hardware-accelerated WebView
                    if (rendererCrashed) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(palette.background)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "The video player stopped unexpectedly.",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.foreground
                            )
                            Spacer(Modifier.height(12.dp))
                            androidx.compose.material3.Button(
                                onClick = {
                                    webViewGeneration++
                                    rendererCrashed = false
                                    isLoading = true
                                },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = palette.accentForeground
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reload YouTube")
                            }
                        }
                    } else {
                        androidx.compose.runtime.key(webViewGeneration) {
                            AndroidView(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        setBackgroundColor(android.graphics.Color.BLACK)
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            mediaPlaybackRequiresUserGesture = false
                                            loadWithOverviewMode = true
                                            useWideViewPort = true
                                            allowFileAccess = false
                                            allowContentAccess = false
                                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            setSupportMultipleWindows(false)
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val uri = request?.url ?: return false
                                                if (isAllowedInWebView(uri)) return false
                                                runCatching {
                                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                }
                                                return true
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                isLoading = true
                                                if (!url.isNullOrBlank()) currentUrl = url
                                                canGoBack = view?.canGoBack() == true
                                                canGoForward = view?.canGoForward() == true
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                if (!url.isNullOrBlank()) currentUrl = url
                                                canGoBack = view?.canGoBack() == true
                                                canGoForward = view?.canGoForward() == true
                                            }

                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: RenderProcessGoneDetail?
                                            ): Boolean {
                                                exitFullscreenVideo()
                                                webViewRef = null
                                                isLoading = false
                                                view?.safeDestroy()
                                                rendererCrashed = true
                                                return true
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                loadProgress = newProgress
                                                isLoading = newProgress < 100
                                            }

                                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                                if (view == null) return
                                                if (customVideoView != null) {
                                                    callback?.onCustomViewHidden()
                                                    return
                                                }
                                                customVideoView = view
                                                customViewCallback = callback
                                            }

                                            override fun onHideCustomView() {
                                                customViewCallback = null
                                                customVideoView = null
                                            }
                                        }
                                        webViewRef = this
                                        loadUrl(currentUrl)
                                    }
                                },
                                onRelease = { view ->
                                    if (webViewRef === view) webViewRef = null
                                    view.safeDestroy()
                                }
                            )
                        }
                    }
                }

                // Fullscreen video container overlay when user taps YouTube fullscreen
                customVideoView?.let { videoView ->
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                setBackgroundColor(android.graphics.Color.BLACK)
                                (videoView.parent as? ViewGroup)?.removeView(videoView)
                                addView(
                                    videoView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    )
                }
            }
        }
    }
}
