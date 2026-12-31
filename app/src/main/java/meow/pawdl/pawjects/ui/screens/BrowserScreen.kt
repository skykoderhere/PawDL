package meow.pawdl.pawjects.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.browser.AdBlocker
import meow.pawdl.pawjects.browser.DetectedMediaItem
import meow.pawdl.pawjects.browser.MediaDetector
import meow.pawdl.pawjects.browser.MediaDetectorBridge
import meow.pawdl.pawjects.data.preferences.BrowserSearchEngine
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.ui.components.DetectedMediaSheet
import meow.pawdl.pawjects.ui.components.ExpressiveTonalButton
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.util.UrlUtils
import java.net.URLEncoder

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    adBlocker: AdBlocker,
    settings: PawDLSettings,
    pendingUrl: String?,
    onConsumePendingUrl: () -> Unit,
    onDirectDownload: (
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        headers: Map<String, String>
    ) -> Unit,
    onDownloadDetectedMedia: (DetectedMediaItem) -> Unit,
    onDownloadDetectedBatch: (List<DetectedMediaItem>) -> Unit,
    onSendPageToHome: (String) -> Unit,
    onToggleSiteAllowlist: (host: String, allowlisted: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val detector = remember { MediaDetector() }
    val detectedItems by detector.items.collectAsStateWithLifecycle()
    val blockedCount by adBlocker.blockedCountOnPage.collectAsStateWithLifecycle()

    var addressInput by remember { mutableStateOf("") }
    var activeUrl by remember { mutableStateOf("") }
    var pageProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember(settings.desktopSiteDefault) { mutableStateOf(settings.desktopSiteDefault) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val detectorScript = remember(context) {
        runCatching {
            context.assets.open("browser/media_detector.js").bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }

    val currentHost = remember(activeUrl) {
        UrlUtils.extractHost(activeUrl).orEmpty()
    }
    val isSiteAllowlisted = remember(currentHost, settings.adBlockAllowlist) {
        currentHost.isNotEmpty() && settings.adBlockAllowlist.any {
            currentHost == it || currentHost.endsWith(".$it")
        }
    }

    LaunchedEffect(settings.adBlockEnabled, settings.adBlockAllowlist, settings.mediaDetectorEnabled) {
        adBlocker.setEnabled(settings.adBlockEnabled)
        adBlocker.setAllowlist(settings.adBlockAllowlist)
        detector.setEnabled(settings.mediaDetectorEnabled)
    }

    fun navigateTo(raw: String) {
        val target = resolveBrowserInput(raw, settings.browserSearchEngine)
        if (target.isBlank()) return
        focusManager.clearFocus()
        addressInput = target
        activeUrl = target
        adBlocker.onTopLevelNavigation(target)
        detector.clearForNavigation(target)
        webViewRef?.loadUrl(target)
    }

    LaunchedEffect(pendingUrl) {
        val incoming = pendingUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        navigateTo(incoming)
        onConsumePendingUrl()
    }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    val bridge = remember(detector) {
        MediaDetectorBridge(
            detector = detector,
            cookieHeaderProvider = { url ->
                runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            },
            userAgentProvider = {
                webViewRef?.settings?.userAgentString.orEmpty()
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface(MediaDetectorBridge.BRIDGE_NAME)
                destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact browser address toolbar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(
                            imageVector = PawDLIcons.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    TextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("browser_url_field"),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        placeholder = {
                            Text(
                                text = "Search or enter URL",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            if (activeUrl.isNotBlank()) {
                                IconButton(
                                    onClick = { webViewRef?.reload() },
                                    modifier = Modifier.testTag("browser_reload_button")
                                ) {
                                    Icon(
                                        imageVector = PawDLIcons.Refresh,
                                        contentDescription = "Reload",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { navigateTo(addressInput) }
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(16.dp)
                    )

                    // Ad-block shield pill (tap to allowlist/block current site)
                    IconButton(
                        onClick = {
                            if (currentHost.isNotEmpty()) {
                                onToggleSiteAllowlist(currentHost, !isSiteAllowlisted)
                                webViewRef?.reload()
                            }
                        },
                        modifier = Modifier.testTag("browser_shield_button")
                    ) {
                        val shieldTint = when {
                            !settings.adBlockEnabled || isSiteAllowlisted -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> StatusSuccess
                        }
                        if (blockedCount > 0 && settings.adBlockEnabled && !isSiteAllowlisted) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = StatusSuccess,
                                        contentColor = Color.Black
                                    ) {
                                        Text(
                                            text = if (blockedCount > 99) "99+" else blockedCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = PawDLIcons.Shield,
                                    contentDescription = "Ad block ($blockedCount blocked)",
                                    tint = shieldTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = PawDLIcons.Shield,
                                contentDescription = if (isSiteAllowlisted) "Ad block paused for site" else "Ad block active",
                                tint = shieldTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            desktopMode = !desktopMode
                            webViewRef?.let { view ->
                                applyUserAgentMode(view, desktopMode)
                                if (activeUrl.isNotBlank()) view.reload()
                            }
                        },
                        modifier = Modifier.testTag("browser_desktop_toggle")
                    ) {
                        Icon(
                            imageVector = PawDLIcons.DesktopWindows,
                            contentDescription = if (desktopMode) "Switch to mobile site" else "Request desktop site",
                            tint = if (desktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        this.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            allowFileAccess = false
                            allowContentAccess = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportZoom(true)
                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = false
                        }
                        applyUserAgentMode(this, desktopMode)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                        addJavascriptInterface(bridge, MediaDetectorBridge.BRIDGE_NAME)

                        setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                            if (url.isNullOrBlank()) return@setDownloadListener
                            val headers = buildMap {
                                if (!userAgent.isNullOrBlank()) put("User-Agent", userAgent)
                                if (activeUrl.isNotBlank()) put("Referer", activeUrl)
                                runCatching { CookieManager.getInstance().getCookie(url) }
                                    .getOrNull()
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { put("Cookie", it) }
                            }
                            onDirectDownload(url, contentDisposition, mimeType, contentLength, headers)
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                // Block popup windows when enabled; otherwise route safely inside same tab.
                                if (settings.blockPopups || !isUserGesture) return false
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                transport.webView = view
                                resultMsg.sendToTarget()
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                adBlocker.maybeCreateBlockedResponse(reqUrl)?.let { return it }
                                if (settings.mediaDetectorEnabled && !request.isForMainFrame) {
                                    detector.sniffRequest(
                                        requestUrl = reqUrl,
                                        requestHeaders = request.requestHeaders,
                                        pageUrl = activeUrl
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase()
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    activeUrl = url
                                    addressInput = url
                                    adBlocker.onTopLevelNavigation(url)
                                    detector.clearForNavigation(url)
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                if (view != null) {
                                    if (settings.adBlockEnabled && !adBlocker.isCurrentSiteAllowlisted()) {
                                        val css = adBlocker.cosmeticHideCss()
                                        if (css.isNotBlank()) {
                                            val js = """
                                                (function(){
                                                  if(document.getElementById('__pawdl_adcss'))return;
                                                  var s=document.createElement('style');
                                                  s.id='__pawdl_adcss';
                                                  s.textContent="${css.replace("\"", "\\\"")}";
                                                  (document.head||document.documentElement).appendChild(s);
                                                })();
                                            """.trimIndent()
                                            view.evaluateJavascript(js, null)
                                        }
                                    }
                                    if (settings.mediaDetectorEnabled && detectorScript.isNotBlank()) {
                                        view.evaluateJavascript(detectorScript, null)
                                    }
                                }
                            }
                        }

                        webViewRef = this
                        if (activeUrl.isNotBlank()) {
                            loadUrl(activeUrl)
                        }
                    }
                }
            )

            // Clean AMOLED start overlay before first navigation
            if (activeUrl.isBlank()) {
                BrowserStartPage(
                    searchEngine = settings.browserSearchEngine,
                    onQuickNavigate = ::navigateTo
                )
            }

            // Floating detected-media badge button
            androidx.compose.animation.AnimatedVisibility(
                visible = activeUrl.isNotBlank() && settings.mediaDetectorEnabled,
                enter = scaleIn(PawDLMotion.spatialFast()) + fadeIn(PawDLMotion.effectsDefault()),
                exit = scaleOut(PawDLMotion.spatialFast()) + fadeOut(PawDLMotion.effectsFast()),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Surface(
                    onClick = { showMediaSheet = true },
                    shape = CircleShape,
                    color = if (detectedItems.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (detectedItems.isNotEmpty()) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("browser_media_sheet_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = PawDLIcons.Download,
                            contentDescription = "Detected media",
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (detectedItems.isNotEmpty()) {
                                "${detectedItems.size} media"
                            } else {
                                "Media"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }
        }
    }

    if (showMediaSheet) {
        DetectedMediaSheet(
            items = detectedItems,
            pageUrl = activeUrl,
            expertMode = settings.expertMode,
            onDownloadItem = onDownloadDetectedMedia,
            onDownloadBatch = onDownloadDetectedBatch,
            onSendPageToDownloader = onSendPageToHome,
            onDismiss = { showMediaSheet = false }
        )
    }
}

@Composable
private fun BrowserStartPage(
    searchEngine: BrowserSearchEngine,
    onQuickNavigate: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                painter = painterResource(R.drawable.pawdl_logo_mark),
                contentDescription = "PawDL logo",
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "PawBrowser",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
            )
            Text(
                text = "Built-in ad blocker and live media detector. Searches use ${searchEngine.label}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Quick links",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickSiteChip("YouTube", "https://m.youtube.com", onQuickNavigate, Modifier.weight(1f))
                        QuickSiteChip("Reddit", "https://www.reddit.com", onQuickNavigate, Modifier.weight(1f))
                        QuickSiteChip("Archive", "https://archive.org", onQuickNavigate, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSiteChip(
    label: String,
    url: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    ExpressiveTonalButton(
        onClick = { onNavigate(url) },
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

private fun applyUserAgentMode(webView: WebView, desktop: Boolean) {
    val defaultUa = webView.settings.userAgentString.orEmpty()
    if (desktop) {
        webView.settings.userAgentString = DESKTOP_UA
    } else if (defaultUa == DESKTOP_UA) {
        webView.settings.userAgentString = WebSettings.getDefaultUserAgent(webView.context)
    }
}

private fun resolveBrowserInput(raw: String, searchEngine: BrowserSearchEngine): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        return trimmed
    }
    val looksLikeDomain = !trimmed.contains(' ') && trimmed.contains('.') && Uri.parse("https://$trimmed").host != null
    return if (looksLikeDomain) {
        "https://$trimmed"
    } else {
        val encoded = runCatching { URLEncoder.encode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        searchEngine.searchUrlTemplate.format(encoded)
    }
}

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
