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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ChatBubbleOutline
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.LocalMolysPalette
import org.json.JSONArray

const val BROWSER_HOME_URL = "https://www.google.com"

val LocalOpenBrowser = staticCompositionLocalOf<((String) -> Unit)?> { null }

private enum class SearchEngine(val labelRes: Int, val homeUrl: String, val searchPrefix: String) {
    GOOGLE(R.string.browser_engine_google, "https://www.google.com", "https://www.google.com/search?q="),
    DUCKDUCKGO(R.string.browser_engine_ddg, "https://duckduckgo.com", "https://duckduckgo.com/?q="),
    BING(R.string.browser_engine_bing, "https://www.bing.com", "https://www.bing.com/search?q=")
}

private data class BrowserShortcut(val labelRes: Int, val url: String)

private val BROWSER_SHORTCUTS = listOf(
    BrowserShortcut(R.string.browser_shortcut_wikipedia, "https://en.m.wikipedia.org"),
    BrowserShortcut(R.string.browser_shortcut_news, "https://apnews.com"),
    BrowserShortcut(R.string.browser_shortcut_weather, "https://weather.com"),
    BrowserShortcut(R.string.browser_shortcut_github, "https://github.com"),
    BrowserShortcut(R.string.browser_shortcut_reddit, "https://www.reddit.com")
)


private const val BROWSER_BOOKMARKS_PREFS = "molysai_browser_bookmarks"
private const val BROWSER_BOOKMARKS_KEY = "urls"

private fun loadBrowserBookmarks(context: android.content.Context): List<String> {
    val raw = context.getSharedPreferences(BROWSER_BOOKMARKS_PREFS, android.content.Context.MODE_PRIVATE)
        .getString(BROWSER_BOOKMARKS_KEY, null) ?: return emptyList()
    return runCatching {
        val json = JSONArray(raw)
        (0 until json.length()).mapNotNull { json.optString(it).takeIf(String::isNotBlank) }
            .filter(::isSafeWebUrl).distinct().take(100)
    }.getOrDefault(emptyList())
}

private fun saveBrowserBookmarks(context: android.content.Context, urls: List<String>) {
    val json = JSONArray()
    urls.distinct().filter(::isSafeWebUrl).take(100).forEach { url -> json.put(url) }
    context.getSharedPreferences(BROWSER_BOOKMARKS_PREFS, android.content.Context.MODE_PRIVATE)
        .edit().putString(BROWSER_BOOKMARKS_KEY, json.toString()).apply()
}

private val DOMAIN_PATTERN = Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+([/?#].*)?$")

/**
 * Allows only public HTTPS web navigation inside the embedded WebView.
 * Blocks local/private/link-local addresses and non-HTTPS schemes.
 */
fun isSafeWebUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    return isSafeWebUri(uri)
}

private fun isSafeWebUri(uri: Uri): Boolean {
    if (uri.scheme?.lowercase() != "https") return false
    val host = uri.host?.lowercase()?.trim().orEmpty()
    if (host.isEmpty()) return false
    if (isBlockedLocalHost(host)) return false
    return true
}

private fun isBlockedLocalHost(host: String): Boolean {
    val clean = host.trim('[', ']')
    if (clean == "localhost" || clean.endsWith(".localhost") || clean.endsWith(".local")) return true
    if (clean == "::1" || clean == "0.0.0.0" || clean == "127.0.0.1") return true
    val parts = clean.split('.')
    if (parts.size == 4 && parts.all { p -> p.toIntOrNull() in 0..255 }) {
        val a = parts[0].toInt()
        val b = parts[1].toInt()
        if (a == 10 || a == 127 || a == 0) return true
        if (a == 169 && b == 254) return true
        if (a == 192 && b == 168) return true
        if (a == 172 && b in 16..31) return true
    }
    return false
}

private fun resolveBrowserInput(raw: String, engine: SearchEngine): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return engine.homeUrl

    val lower = trimmed.lowercase()
    if (lower.startsWith("https://")) {
        return if (isSafeWebUrl(trimmed)) trimmed else "${engine.searchPrefix}${Uri.encode(trimmed)}"
    }
    if (lower.startsWith("http://")) {
        val upgraded = "https://${trimmed.substring(7)}"
        return if (isSafeWebUrl(upgraded)) upgraded else "${engine.searchPrefix}${Uri.encode(trimmed)}"
    }
    // Block unsafe schemes explicitly rather than loading them
    if (lower.startsWith("javascript:") || lower.startsWith("file:") ||
        lower.startsWith("data:") || lower.startsWith("content:")
    ) {
        return engine.homeUrl
    }
    if (!trimmed.contains(' ') && DOMAIN_PATTERN.matches(trimmed)) {
        val candidate = "https://$trimmed"
        if (isSafeWebUrl(candidate)) return candidate
    }
    return "${engine.searchPrefix}${Uri.encode(trimmed)}"
}

private fun displayHostOf(url: String): String {
    val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
    return host.removePrefix("www.").removePrefix("m.").ifBlank { "Web" }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserDialog(
    initialUrl: String = BROWSER_HOME_URL,
    onAskAiAboutPage: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var searchEngine by remember { mutableStateOf(SearchEngine.GOOGLE) }
    val bookmarks = remember(context) { mutableStateListOf<String>().apply { addAll(loadBrowserBookmarks(context)) } }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val safeInitial = remember(initialUrl) { resolveBrowserInput(initialUrl, SearchEngine.GOOGLE) }
    var currentUrl by remember { mutableStateOf(safeInitial) }
    val currentPageBookmarked = currentUrl in bookmarks
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var addressFocused by remember { mutableStateOf(false) }
    var addressField by remember {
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

    val navigateTo: (String) -> Unit = { rawInput ->
        focusManager.clearFocus()
        keyboardController?.hide()
        val resolved = resolveBrowserInput(rawInput, searchEngine)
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
                        // Top browser navigation toolbar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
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
                                    .testTag("browser_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.browser_back),
                                    tint = palette.foreground
                                )
                            }
                            IconButton(
                                onClick = { webViewRef?.goForward() },
                                enabled = canGoForward,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = stringResource(R.string.browser_forward),
                                    tint = if (canGoForward) palette.foreground else palette.faint
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isLoading) {
                                        webViewRef?.stopLoading()
                                        isLoading = false
                                    } else {
                                        webViewRef?.reload()
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_reload_button")
                            ) {
                                Icon(
                                    imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                    contentDescription = stringResource(
                                        if (isLoading) R.string.stop else R.string.browser_reload
                                    ),
                                    tint = palette.foreground
                                )
                            }
                            IconButton(
                                onClick = {
                                    addressField = TextFieldValue("")
                                    navigateTo(searchEngine.homeUrl)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_home_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Home,
                                    contentDescription = stringResource(R.string.browser_home),
                                    tint = palette.foreground
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            if (onAskAiAboutPage != null) {
                                IconButton(
                                    onClick = {
                                        if (isSafeWebUrl(currentUrl)) {
                                            onAskAiAboutPage(currentUrl)
                                        }
                                    },
                                    enabled = isSafeWebUrl(currentUrl),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("browser_ask_ai_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = stringResource(R.string.browser_ask_ai),
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isSafeWebUrl(currentUrl)) {
                                        if (currentUrl in bookmarks) bookmarks.remove(currentUrl)
                                        else if (bookmarks.size < 100) bookmarks.add(0, currentUrl)
                                        saveBrowserBookmarks(context, bookmarks)
                                    }
                                },
                                enabled = isSafeWebUrl(currentUrl),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = if (currentPageBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                    contentDescription = if (currentPageBookmarked) "Remove bookmark" else "Save bookmark",
                                    tint = if (currentPageBookmarked) palette.accent else palette.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isSafeWebUrl(currentUrl)) {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, currentUrl)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, null))
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.share),
                                    tint = palette.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isSafeWebUrl(currentUrl)) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_external_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.browser_open_external),
                                    tint = palette.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browser_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = palette.foreground
                                )
                            }
                        }

                        // Address & Web Search input row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.composerSurface)
                                    .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isSafeWebUrl(currentUrl) && !addressFocused) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (addressField.text.isEmpty()) {
                                        Text(
                                            text = if (addressFocused) {
                                                stringResource(R.string.browser_search_placeholder)
                                            } else {
                                                displayHostOf(currentUrl)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (addressFocused) palette.faint else palette.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = addressField,
                                        onValueChange = { addressField = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.foreground),
                                        cursorBrush = SolidColor(palette.accent),
                                        keyboardOptions = KeyboardOptions(
                                            imeAction = ImeAction.Search,
                                            keyboardType = KeyboardType.Uri
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                if (addressField.text.isNotBlank()) {
                                                    navigateTo(addressField.text)
                                                }
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { focusState ->
                                                addressFocused = focusState.isFocused
                                                if (focusState.isFocused && addressField.text.isEmpty()) {
                                                    addressField = TextFieldValue(
                                                        text = currentUrl,
                                                        selection = TextRange(0, currentUrl.length)
                                                    )
                                                } else if (!focusState.isFocused && addressField.text == currentUrl) {
                                                    addressField = TextFieldValue("")
                                                }
                                            }
                                            .testTag("browser_search_input")
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (addressField.text.isNotBlank()) {
                                        navigateTo(addressField.text)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent)
                                    .testTag("browser_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.browser_search),
                                    tint = palette.accentForeground
                                )
                            }
                        }

                        // Search engine switcher + quick site shortcuts
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.card)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchEngine.entries.forEach { engine ->
                                val selected = engine == searchEngine
                                Surface(
                                    color = if (selected) palette.accent else palette.card2,
                                    contentColor = if (selected) palette.accentForeground else palette.foreground,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            searchEngine = engine
                                            val q = addressField.text.trim()
                                            if (q.isNotEmpty() && !q.startsWith("https://")) {
                                                navigateTo(q)
                                            } else {
                                                addressField = TextFieldValue("")
                                                navigateTo(engine.homeUrl)
                                            }
                                        }
                                        .testTag("browser_engine_${engine.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(engine.labelRes),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                            BROWSER_SHORTCUTS.forEach { shortcut ->
                                Surface(
                                    color = palette.card2,
                                    contentColor = palette.muted,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            addressField = TextFieldValue("")
                                            navigateTo(shortcut.url)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(shortcut.labelRes),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        if (bookmarks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.card)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Saved", color = palette.muted, style = MaterialTheme.typography.labelSmall)
                                bookmarks.forEach { savedUrl ->
                                    Surface(
                                        color = palette.card2,
                                        contentColor = palette.foreground,
                                        shape = RoundedCornerShape(9.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clickable { navigateTo(savedUrl) }
                                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = displayHostOf(savedUrl),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    bookmarks.remove(savedUrl)
                                                    saveBrowserBookmarks(context, bookmarks)
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("remove_bookmark_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Remove ${displayHostOf(savedUrl)} bookmark",
                                                    tint = palette.muted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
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

                    // Hardened WebView for general HTTPS web browsing & search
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
                                text = "The browser tab stopped unexpectedly.",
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
                                Text("Reload page")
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
                                        setBackgroundColor(android.graphics.Color.WHITE)
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            javaScriptCanOpenWindowsAutomatically = false
                                            loadWithOverviewMode = true
                                            useWideViewPort = true
                                            builtInZoomControls = true
                                            displayZoomControls = false
                                            allowFileAccess = false
                                            allowContentAccess = false
                                            @Suppress("DEPRECATION")
                                            allowFileAccessFromFileURLs = false
                                            @Suppress("DEPRECATION")
                                            allowUniversalAccessFromFileURLs = false
                                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            setSupportMultipleWindows(false)
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val uri = request?.url ?: return true
                                                return !isSafeWebUri(uri)
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                isLoading = true
                                                if (!url.isNullOrBlank() && isSafeWebUrl(url)) {
                                                    currentUrl = url
                                                    if (!addressFocused) addressField = TextFieldValue("")
                                                }
                                                canGoBack = view?.canGoBack() == true
                                                canGoForward = view?.canGoForward() == true
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                if (!url.isNullOrBlank() && isSafeWebUrl(url)) {
                                                    currentUrl = url
                                                    if (!addressFocused) addressField = TextFieldValue("")
                                                }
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

                // Fullscreen video overlay when a webpage enters fullscreen playback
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
