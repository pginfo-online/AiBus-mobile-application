package com.worknai.aibus.domain

import com.worknai.aibus.BuildConfig
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class PaymentReturnPayload(
    val orderId: String?,
    val bookingId: String?,
    val interrupted: Boolean,
    val errorCode: String? = null,
)

sealed interface CheckoutNavigation {
    data class ReturnToApp(val payload: PaymentReturnPayload) : CheckoutNavigation

    data class ExternalPaymentApp(val uri: String) : CheckoutNavigation

    data object AllowInWebView : CheckoutNavigation

    data object Block : CheckoutNavigation
}

object PaymentReturn {
    const val EXTRA_ORDER_ID = "com.worknai.aibus.extra.PAYMENT_ORDER_ID"
    const val EXTRA_INTERRUPTED = "com.worknai.aibus.extra.PAYMENT_INTERRUPTED"
    const val EXTRA_ERROR_CODE = "com.worknai.aibus.extra.PAYMENT_ERROR_CODE"
    const val EXTRA_FROM_REDIRECT = "com.worknai.aibus.extra.PAYMENT_FROM_REDIRECT"

    val ORDER_ID_REGEX = Regex("[A-Za-z0-9_-]{3,45}")
    private val BOOKING_ID_REGEX = Regex("[A-Za-z0-9_-]{6,64}")

    private val RETURN_HOSTS = setOf("aibus.in", "www.aibus.in", "aibus.shop", "www.aibus.shop")
    private val RETURN_PATHS =
        setOf(
            "/payment/complete",
            "/payment-result",
            "/payments/redirect",
            "/api/v1/payments/redirect",
        )
    val UPI_SCHEMES = setOf("upi", "tez", "phonepe", "paytmmp", "bhim", "credpay", "gpay", "paytm")

    fun isValidOrderId(value: String?): Boolean =
        value != null && ORDER_ID_REGEX.matches(value.trim())

    fun sanitizeOrderId(value: String?): String? =
        value?.trim()?.takeIf { ORDER_ID_REGEX.matches(it) }

    fun isAllowedCheckoutUrl(
        rawUrl: String?,
        apiBaseUrl: String = BuildConfig.API,
        sandbox: Boolean = BuildConfig.CASHFREE_ENV == "sandbox",
        allowLoopbackDebug: Boolean = BuildConfig.DEBUG,
    ): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        val path = uri.path.orEmpty()

        val apiUri = runCatching { URI(apiBaseUrl) }.getOrNull()
        val apiHost = apiUri?.host?.lowercase(Locale.ROOT)
        val expectedPathPrefix =
            (apiUri?.path?.trimEnd('/') ?: "/api/v1") + "/payments/checkout/"

        if (!path.startsWith(expectedPathPrefix)) return false
        val tail = path.removePrefix(expectedPathPrefix).trim('/')
        if (!isValidOrderId(tail)) return false

        val isLoopback = host == "127.0.0.1" || host == "localhost"
        if (isLoopback) {
            return (sandbox || allowLoopbackDebug) && (scheme == "http" || scheme == "https")
        }
        return scheme == "https" && apiHost != null && host == apiHost
    }

    fun classifyNavigation(
        rawUrl: String?,
        apiBaseUrl: String = BuildConfig.API,
        sandbox: Boolean = BuildConfig.CASHFREE_ENV == "sandbox",
        allowLoopbackDebug: Boolean = BuildConfig.DEBUG,
    ): CheckoutNavigation {
        if (rawUrl.isNullOrBlank()) return CheckoutNavigation.Block
        val trimmed = rawUrl.trim()
        val returnMatch = parseReturnUri(trimmed, apiBaseUrl, sandbox, allowLoopbackDebug)
        if (returnMatch != null) return CheckoutNavigation.ReturnToApp(returnMatch)

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return CheckoutNavigation.Block
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return CheckoutNavigation.Block

        if (scheme in UPI_SCHEMES || scheme == "intent") {
            return CheckoutNavigation.ExternalPaymentApp(trimmed)
        }

        val host = uri.host?.lowercase(Locale.ROOT) ?: return CheckoutNavigation.Block
        if (scheme == "https") return CheckoutNavigation.AllowInWebView
        if (scheme == "http" && (sandbox || allowLoopbackDebug) && (host == "127.0.0.1" || host == "localhost")) {
            return CheckoutNavigation.AllowInWebView
        }
        return CheckoutNavigation.Block
    }

    fun parseReturnUri(
        rawUrl: String?,
        apiBaseUrl: String = BuildConfig.API,
        sandbox: Boolean = BuildConfig.CASHFREE_ENV == "sandbox",
        allowLoopbackDebug: Boolean = BuildConfig.DEBUG,
    ): PaymentReturnPayload? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path.orEmpty().trimEnd('/').ifEmpty { "/" }

        val matchesCustomScheme =
            scheme == "aibus" &&
                ((host == "payment-result" && (path == "/" || path == "")) ||
                    (host == "payment" && path == "/complete") ||
                    (host == "payment" && path == "/result"))

        val apiHost = runCatching { URI(apiBaseUrl).host?.lowercase(Locale.ROOT) }.getOrNull()
        val allowedHosts = buildSet {
            addAll(RETURN_HOSTS)
            if (!apiHost.isNullOrBlank()) add(apiHost)
            if (sandbox || allowLoopbackDebug) {
                add("127.0.0.1")
                add("localhost")
            }
        }
        val schemeAllowedForWeb =
            scheme == "https" ||
                (scheme == "http" && (sandbox || allowLoopbackDebug) && (host == "127.0.0.1" || host == "localhost"))

        val matchesWebReturn =
            schemeAllowedForWeb &&
                host in allowedHosts &&
                path in RETURN_PATHS

        if (!matchesCustomScheme && !matchesWebReturn) return null

        val params = parseQuery(uri.rawQuery)
        val orderId =
            listOf("order_id", "merchantTxnId", "orderId", "txnid")
                .firstNotNullOfOrNull { sanitizeOrderId(params[it]) }
        val bookingId =
            listOf("bookingId", "booking_id")
                .firstNotNullOfOrNull { params[it]?.trim()?.takeIf(BOOKING_ID_REGEX::matches) }

        val statusRaw =
            listOf("status", "txStatus", "payment_status", "order_status")
                .firstNotNullOfOrNull { params[it]?.trim()?.uppercase(Locale.ROOT) }
        val interrupted =
            statusRaw in setOf("FAILED", "FAILURE", "CANCELLED", "CANCELED", "ABORTED", "USER_DROPPED")
        val errorCode =
            when (statusRaw) {
                "CANCELLED", "CANCELED", "ABORTED", "USER_DROPPED" -> "payment_aborted"
                "FAILED", "FAILURE" -> "payment_failed"
                else -> null
            }

        return PaymentReturnPayload(
            orderId = orderId,
            bookingId = bookingId,
            interrupted = interrupted,
            errorCode = errorCode,
        )
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val key = decode(if (idx >= 0) pair.substring(0, idx) else pair)
            val value = if (idx >= 0) decode(pair.substring(idx + 1)) else ""
            if (key.isNotEmpty() && !map.containsKey(key)) map[key] = value
        }
        return map
    }

    private fun decode(part: String): String =
        runCatching { URLDecoder.decode(part, StandardCharsets.UTF_8.name()) }.getOrDefault(part)
}
