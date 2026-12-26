package com.worknai.aibus

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.worknai.aibus.domain.CheckoutNavigation
import com.worknai.aibus.domain.PaymentReturn
import com.worknai.aibus.domain.PaymentReturnPayload
import com.worknai.aibus.ui.AiTheme

class PaymentCheckoutActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_CHECKOUT_URL = "com.worknai.aibus.extra.CHECKOUT_URL"
        private const val EXTRA_EXPECTED_ORDER_ID = "com.worknai.aibus.extra.EXPECTED_ORDER_ID"
        private const val EXTRA_THEME_MODE = "com.worknai.aibus.extra.THEME_MODE"

        fun createIntent(
            context: Context,
            checkoutUrl: String,
            orderId: String,
            themeMode: String = "System",
        ): Intent =
            Intent(context, PaymentCheckoutActivity::class.java)
                .putExtra(EXTRA_CHECKOUT_URL, checkoutUrl)
                .putExtra(EXTRA_EXPECTED_ORDER_ID, orderId)
                .putExtra(EXTRA_THEME_MODE, themeMode)
    }

    private var webView: WebView? = null
    private var expectedOrderId: String? = null
    private var checkoutUrl: String = ""
    private var completed = false

    private var loadingProgress by mutableIntStateOf(10)
    private var isLoading by mutableStateOf(true)
    private var loadError by mutableStateOf<String?>(null)
    private var notice by mutableStateOf<String?>(null)
    private var confirmLeave by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val rawOrder = intent.getStringExtra(EXTRA_EXPECTED_ORDER_ID)
        val rawUrl = intent.getStringExtra(EXTRA_CHECKOUT_URL)
        val themeMode = intent.getStringExtra(EXTRA_THEME_MODE) ?: "System"

        val validOrder = PaymentReturn.sanitizeOrderId(rawOrder)
        if (validOrder == null || !PaymentReturn.isAllowedCheckoutUrl(rawUrl)) {
            finishAborted(validOrder, null)
            return
        }
        expectedOrderId = validOrder
        checkoutUrl = requireNotNull(rawUrl)

        setContent {
            AiTheme(themeMode) {
                BackHandler { handleBackRequest() }

                Scaffold(
                    topBar = {
                        Surface(shadowElevation = 2.dp) {
                            Column {
                                TopAppBar(
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Outlined.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Column {
                                                Text(
                                                    "Secure checkout",
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "Cashfree payment gateway",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    },
                                    navigationIcon = {
                                        IconButton(onClick = { confirmLeave = true }) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Close checkout",
                                            )
                                        }
                                    },
                                    actions = {
                                        TextButton(
                                            onClick = {
                                                finishWithReturn(
                                                    PaymentReturnPayload(
                                                        orderId = expectedOrderId,
                                                        bookingId = null,
                                                        interrupted = false,
                                                    )
                                                )
                                            }
                                        ) {
                                            Text("Verify status", fontWeight = FontWeight.SemiBold)
                                        }
                                    },
                                )
                                if (isLoading && loadingProgress < 100) {
                                    LinearProgressIndicator(
                                        progress = { loadingProgress / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(Modifier.fillMaxSize().padding(innerPadding)) {
                        AndroidView(
                            factory = { ctx ->
                                createConfiguredWebView(ctx).also { view ->
                                    webView = view
                                    if (savedInstanceState != null) {
                                        val restored = view.restoreState(savedInstanceState)
                                        if (restored == null) view.loadUrl(checkoutUrl)
                                    } else {
                                        view.loadUrl(checkoutUrl)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )

                        notice?.let { msg ->
                            Surface(
                                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                                color = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                shape = MaterialTheme.shapes.medium,
                                shadowElevation = 6.dp,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(msg, Modifier.weight(1f, fill = false), fontSize = 13.sp)
                                    TextButton(onClick = { notice = null }) {
                                        Text("Dismiss", color = MaterialTheme.colorScheme.inversePrimary)
                                    }
                                }
                            }
                        }

                        loadError?.let { err ->
                            Surface(
                                Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        "Couldn't load checkout page",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        err,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            loadError = null
                                            isLoading = true
                                            webView?.loadUrl(checkoutUrl)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Retry checkout")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            finishWithReturn(
                                                PaymentReturnPayload(
                                                    orderId = expectedOrderId,
                                                    bookingId = null,
                                                    interrupted = false,
                                                )
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Check booking status")
                                    }
                                }
                            }
                        }
                    }

                    if (confirmLeave) {
                        AlertDialog(
                            onDismissRequest = { confirmLeave = false },
                            title = { Text("Leave payment checkout?") },
                            text = {
                                Text(
                                    "If you already completed payment in your bank or UPI app, AiBus will check the latest status automatically."
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        confirmLeave = false
                                        finishAborted(expectedOrderId, "payment_aborted")
                                    }
                                ) {
                                    Text("Leave checkout")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmLeave = false }) {
                                    Text("Continue paying")
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView?.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.loadUrl("about:blank")
            view.clearHistory()
            view.removeAllViews()
            view.destroy()
        }
        webView = null
        CookieManager.getInstance().removeSessionCookies(null)
        super.onDestroy()
    }

    private fun handleBackRequest() {
        val current = webView
        if (current != null && current.canGoBack() && loadError == null) {
            current.goBack()
        } else {
            confirmLeave = true
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(context: Context): WebView =
        WebView(context).apply {
            layoutParams =
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = true
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            val web = this
            addJavascriptInterface(CashfreeWebBridge(context, web), "Android")
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(web, true)
            }
            webChromeClient =
                object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        loadingProgress = newProgress.coerceIn(0, 100)
                        if (newProgress >= 100) isLoading = false
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean {
                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                        val child = WebView(context)
                        child.webViewClient =
                            object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    popup: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url?.toString()
                                    val handled = handleCheckoutNavigation(url, view)
                                    if (!handled && url != null) view?.loadUrl(url)
                                    child.destroy()
                                    return true
                                }
                            }
                        transport.webView = child
                        resultMsg.sendToTarget()
                        return true
                    }
                }
            webViewClient =
                object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean = handleCheckoutNavigation(request?.url?.toString(), view)

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        val nav = PaymentReturn.classifyNavigation(url)
                        if (nav is CheckoutNavigation.ReturnToApp) {
                            view?.stopLoading()
                            finishWithReturn(nav.payload)
                            return
                        }
                        if (nav == CheckoutNavigation.Block) {
                            view?.stopLoading()
                            return
                        }
                        isLoading = true
                        loadError = null
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        isLoading = false
                        loadingProgress = 100
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            isLoading = false
                            loadError =
                                error?.description?.toString()?.takeIf { it.isNotBlank() }
                                    ?: "Please check your internet connection and retry."
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?,
                    ) {
                        // Fail closed on certificate errors. Never call handler.proceed().
                        handler?.cancel()
                        isLoading = false
                        loadError =
                            "Secure connection could not be verified. Check your date/network settings."
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        finishWithReturn(
                            PaymentReturnPayload(
                                orderId = expectedOrderId,
                                bookingId = null,
                                interrupted = false,
                            )
                        )
                        return true
                    }
                }
        }

    private fun handleCheckoutNavigation(rawUrl: String?, view: WebView?): Boolean {
        return when (val nav = PaymentReturn.classifyNavigation(rawUrl)) {
            is CheckoutNavigation.ReturnToApp -> {
                view?.stopLoading()
                finishWithReturn(nav.payload)
                true
            }
            is CheckoutNavigation.ExternalPaymentApp -> {
                launchExternalPaymentApp(nav.uri, view)
                true
            }
            CheckoutNavigation.AllowInWebView -> false
            CheckoutNavigation.Block -> {
                notice = "Blocked an unsafe checkout redirect."
                true
            }
        }
    }

    private fun launchExternalPaymentApp(uriString: String, view: WebView?) {
        if (uriString.startsWith("intent://", ignoreCase = true)) {
            val parsed =
                runCatching { Intent.parseUri(uriString, Intent.URI_INTENT_SCHEME) }.getOrNull()
            val innerScheme = parsed?.scheme?.lowercase()
            if (parsed == null || innerScheme !in PaymentReturn.UPI_SCHEMES) {
                notice = "Unsupported external payment link."
                return
            }
            val fallback =
                parsed.getStringExtra("browser_fallback_url")?.takeIf { url ->
                    PaymentReturn.classifyNavigation(url) == CheckoutNavigation.AllowInWebView
                }
            val safeIntent =
                Intent(Intent.ACTION_VIEW, parsed.data).apply {
                    parsed.`package`?.let { setPackage(it) }
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            try {
                startActivity(safeIntent)
            } catch (_: ActivityNotFoundException) {
                if (fallback != null) {
                    view?.loadUrl(fallback)
                } else {
                    notice = "Requested payment app is not installed on this device."
                }
            }
            return
        }

        val viewIntent =
            Intent(Intent.ACTION_VIEW, uriString.toUri()).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        try {
            startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            notice = "No UPI payment app found on this device."
        }
    }

    private fun finishWithReturn(payload: PaymentReturnPayload) {
        if (completed || isFinishing) return
        completed = true
        val resolvedOrder = payload.orderId ?: expectedOrderId
        val result =
            Intent().apply {
                putExtra(PaymentReturn.EXTRA_ORDER_ID, resolvedOrder)
                putExtra(PaymentReturn.EXTRA_INTERRUPTED, payload.interrupted)
                payload.errorCode?.let { putExtra(PaymentReturn.EXTRA_ERROR_CODE, it) }
            }
        setResult(RESULT_OK, result)
        finish()
    }

    private fun finishAborted(orderId: String?, errorCode: String?) {
        if (completed || isFinishing) return
        completed = true
        val result =
            Intent().apply {
                orderId?.let { putExtra(PaymentReturn.EXTRA_ORDER_ID, it) }
                putExtra(PaymentReturn.EXTRA_INTERRUPTED, true)
                errorCode?.let { putExtra(PaymentReturn.EXTRA_ERROR_CODE, it) }
            }
        setResult(RESULT_CANCELED, result)
        finish()
    }

    private inner class CashfreeWebBridge(
        private val ctx: Context,
        private val web: WebView,
    ) {
        @JavascriptInterface
        fun getAppList(): String = com.worknai.aibus.payment.CashfreeCheckoutEngine.buildAppListJson(ctx)

        @JavascriptInterface
        fun isAppInstalled(packageName: String?): Boolean {
            if (packageName.isNullOrBlank()) return false
            return runCatching {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(packageName, 0)
                true
            }.getOrDefault(false)
        }

        @JavascriptInterface
        fun openApp(upiAppId: String?, intentUrl: String?) {
            val url = intentUrl?.trim() ?: return
            if (!url.contains("://")) return
            val scheme = url.substringBefore("://").lowercase()
            if (scheme !in PaymentReturn.UPI_SCHEMES && !url.startsWith("intent://", ignoreCase = true)) {
                return
            }
            web.post {
                if (upiAppId.isNullOrBlank() || scheme !in PaymentReturn.UPI_SCHEMES) {
                    launchExternalPaymentApp(url, web)
                } else {
                    val direct =
                        Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                            setPackage(upiAppId)
                            addCategory(Intent.CATEGORY_BROWSABLE)
                        }
                    try {
                        startActivity(direct)
                    } catch (_: ActivityNotFoundException) {
                        launchExternalPaymentApp(url, web)
                    }
                }
            }
        }
    }
}
