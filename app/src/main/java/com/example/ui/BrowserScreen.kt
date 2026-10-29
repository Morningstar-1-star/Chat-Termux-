package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.NovaDanger

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    viewModel: NovaViewModel,
    onOpenWorkspaceDrawer: () -> Unit
) {
    val context = LocalContext.current
    val tabs by viewModel.browserTabs.collectAsState()
    val activeTabId by viewModel.activeBrowserTabId.collectAsState()
    val settings by viewModel.settingsState.collectAsState()

    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.firstOrNull()
    var urlInput by remember(activeTab?.id, activeTab?.url) {
        mutableStateOf(activeTab?.url.orEmpty())
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            viewModel.navigateTo(MainDestination.CHAT)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Navigation & URL Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenWorkspaceDrawer) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Open Workspace Drawer",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = { Text("Enter URL or search query...") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                viewModel.openUrlInBrowser(urlInput, switchScreen = false)
                                webViewRef?.loadUrl(
                                    if (urlInput.startsWith("http") || urlInput.startsWith("file://")) {
                                        urlInput
                                    } else {
                                        "https://$urlInput"
                                    }
                                )
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_url_input")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = { viewModel.navigateTo(MainDestination.CHAT) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Return to Chat"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Tabs Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isSelected = tab.id == activeTab?.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { viewModel.selectBrowserTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tab.title.take(18).ifBlank { "Tab" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close tab",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { viewModel.closeBrowserTab(tab.id) }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.createNewBrowserTab() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New Tab", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (activeTab?.isLoading == true) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Error Banner if page blocked or failed
        if (!activeTab?.lastError.isNullOrBlank()) {
            Surface(
                color = NovaDanger.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Page load notice: ${activeTab?.lastError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaDanger,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Actual Android WebView isolated from privileged shell tools
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (activeTab != null) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            this.settings.javaScriptEnabled = settings.browserEnableJs
                            this.settings.domStorageEnabled = true
                            this.settings.allowFileAccess = true
                            this.settings.setSupportMultipleWindows(false)

                            // Download handling via user-selected system destination
                            setDownloadListener { url, _, _, _, _ ->
                                runCatching {
                                    val downloadIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    ctx.startActivity(downloadIntent)
                                }.onFailure {
                                    viewModel.showToast("Could not initiate download for $url")
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    viewModel.updateActiveBrowserTabMetadata(
                                        tabId = activeTab.id,
                                        progress = newProgress,
                                        isLoading = newProgress < 100
                                    )
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) {
                                        viewModel.updateActiveBrowserTabMetadata(
                                            tabId = activeTab.id,
                                            title = title
                                        )
                                    }
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    // Keep ordinary HTTP/HTTPS/file URLs inside NOVA's built-in browser
                                    return if (reqUrl.startsWith("http://") ||
                                        reqUrl.startsWith("https://") ||
                                        reqUrl.startsWith("file://")
                                    ) {
                                        false
                                    } else {
                                        true
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    viewModel.updateActiveBrowserTabMetadata(
                                        tabId = activeTab.id,
                                        url = url,
                                        isLoading = true,
                                        lastError = null,
                                        canGoBack = view?.canGoBack() ?: false,
                                        canGoForward = view?.canGoForward() ?: false
                                    )
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    viewModel.updateActiveBrowserTabMetadata(
                                        tabId = activeTab.id,
                                        url = url,
                                        isLoading = false,
                                        progress = 100,
                                        canGoBack = view?.canGoBack() ?: false,
                                        canGoForward = view?.canGoForward() ?: false
                                    )
                                    // Extract visible text safely for AI summarization (never exposes credentials)
                                    view?.evaluateJavascript(
                                        "(function() { return document.body ? document.body.innerText.slice(0, 6000) : ''; })();"
                                    ) { rawJsString ->
                                        val cleaned = rawJsString
                                            ?.trim('"')
                                            ?.replace("\\n", "\n")
                                            ?.replace("\\\"", "\"")
                                            .orEmpty()
                                        viewModel.updateActiveBrowserTabMetadata(
                                            tabId = activeTab.id,
                                            pageTextContent = cleaned
                                        )
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        viewModel.updateActiveBrowserTabMetadata(
                                            tabId = activeTab.id,
                                            isLoading = false,
                                            lastError = error?.description?.toString()
                                                ?: "Website blocked access or could not be reached."
                                        )
                                    }
                                }
                            }

                            loadUrl(activeTab.url)
                            webViewRef = this
                        }
                    },
                    update = { webView ->
                        webViewRef = webView
                        webView.settings.javaScriptEnabled = settings.browserEnableJs
                        if (webView.url != activeTab.url && activeTab.url.isNotBlank()) {
                            webView.loadUrl(activeTab.url)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bottom Browser Controls & "Send Page to AI" Button
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = activeTab?.canGoBack == true
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = activeTab?.canGoForward == true
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload")
                    }
                    IconButton(
                        onClick = {
                            viewModel.openUrlInBrowser(settings.browserHomeUrl, switchScreen = false)
                            webViewRef?.loadUrl(settings.browserHomeUrl)
                        }
                    ) {
                        Icon(Icons.Default.Home, contentDescription = "Home")
                    }
                }

                Button(
                    onClick = {
                        viewModel.sendActivePageToAi(
                            "Summarize the currently open webpage in the browser and extract key points."
                        )
                    },
                    modifier = Modifier.testTag("summarize_page_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Send page to AI",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Summarize with AI")
                }
            }
        }
    }
}
