package com.worknai.aibus

import com.worknai.aibus.domain.CheckoutNavigation
import com.worknai.aibus.domain.PaymentReturn
import org.junit.Assert.*
import org.junit.Test

class PaymentReturnTest {
    private val prodApi = "https://api.aibus.store/api/v1/"

    @Test
    fun interceptsCashfreeReturnUrlsConfiguredInBackendEnv() {
        val apex =
            PaymentReturn.classifyNavigation(
                "https://aibus.in/payment/complete?order_id=ORD-2026-01",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertTrue(apex is CheckoutNavigation.ReturnToApp)
        val p1 = (apex as CheckoutNavigation.ReturnToApp).payload
        assertEquals("ORD-2026-01", p1.orderId)
        assertFalse(p1.interrupted)
        assertNull(p1.errorCode)

        val www =
            PaymentReturn.classifyNavigation(
                "https://www.aibus.in/payment/complete?order_id=ORD-2026-01",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertTrue(www is CheckoutNavigation.ReturnToApp)
        assertEquals("ORD-2026-01", (www as CheckoutNavigation.ReturnToApp).payload.orderId)

        val shop =
            PaymentReturn.classifyNavigation(
                "https://aibus.shop/payment-result?merchantTxnId=TXN_99&bookingId=bk-123456",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertTrue(shop is CheckoutNavigation.ReturnToApp)
        val p3 = (shop as CheckoutNavigation.ReturnToApp).payload
        assertEquals("TXN_99", p3.orderId)
        assertEquals("bk-123456", p3.bookingId)

        val backendRedirect =
            PaymentReturn.classifyNavigation(
                "https://api.aibus.store/api/v1/payments/redirect?order_id=ORD_77",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertTrue(backendRedirect is CheckoutNavigation.ReturnToApp)
        assertEquals("ORD_77", (backendRedirect as CheckoutNavigation.ReturnToApp).payload.orderId)
    }

    @Test
    fun interceptsCustomSchemeAndExtractsStatusHints() {
        val custom =
            PaymentReturn.parseReturnUri(
                "aibus://payment-result?merchantTxnId=ORD_55&bookingId=abc-12345",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertNotNull(custom)
        assertEquals("ORD_55", custom!!.orderId)
        assertEquals("abc-12345", custom.bookingId)
        assertFalse(custom.interrupted)

        val aborted =
            PaymentReturn.parseReturnUri(
                "https://aibus.in/payment/complete?order_id=ORD_56&status=USER_DROPPED",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertNotNull(aborted)
        assertTrue(aborted!!.interrupted)
        assertEquals("payment_aborted", aborted.errorCode)

        val placeholderOrder =
            PaymentReturn.parseReturnUri(
                "https://aibus.in/payment/complete?order_id=%7Border_id%7D",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        assertNotNull(placeholderOrder)
        assertNull(placeholderOrder!!.orderId)
    }

    @Test
    fun keepsCashfreeGatewayPagesInsideWebViewAndHandlesUpiSchemes() {
        assertEquals(
            CheckoutNavigation.AllowInWebView,
            PaymentReturn.classifyNavigation(
                "https://api.aibus.store/api/v1/payments/checkout/ORD_01",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertEquals(
            CheckoutNavigation.AllowInWebView,
            PaymentReturn.classifyNavigation(
                "https://payments.cashfree.com/links?order_id=ORD_01",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertEquals(
            CheckoutNavigation.ExternalPaymentApp("upi://pay?pa=test@icici&tr=ORD_01"),
            PaymentReturn.classifyNavigation(
                "upi://pay?pa=test@icici&tr=ORD_01",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertEquals(
            CheckoutNavigation.ExternalPaymentApp("tez://upi/pay?pa=test@okaxis"),
            PaymentReturn.classifyNavigation(
                "tez://upi/pay?pa=test@okaxis",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
    }

    @Test
    fun blocksUntrustedDomainsCleartextProdAndUnsafeSchemes() {
        // Untrusted third-party site mimicking /payment/complete must not redirect back as verified return
        assertEquals(
            CheckoutNavigation.AllowInWebView,
            PaymentReturn.classifyNavigation(
                "https://other-bank.example/payment/complete?order_id=ORD_99",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        // Non-HTTPS return URL or non-HTTPS checkout page blocked in production
        assertEquals(
            CheckoutNavigation.Block,
            PaymentReturn.classifyNavigation(
                "http://aibus.in/payment/complete?order_id=ORD_99",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertEquals(
            CheckoutNavigation.Block,
            PaymentReturn.classifyNavigation(
                "file:///data/data/com.worknai.aibus/cache/x.html",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertEquals(
            CheckoutNavigation.Block,
            PaymentReturn.classifyNavigation(
                "javascript:alert(1)",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            ),
        )
        assertTrue(
            PaymentReturn.isAllowedCheckoutUrl(
                "https://api.aibus.store/api/v1/payments/checkout/ORD-123",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        )
        assertFalse(
            PaymentReturn.isAllowedCheckoutUrl(
                "https://evil.example/api/v1/payments/checkout/ORD-123",
                apiBaseUrl = prodApi,
                sandbox = false,
                allowLoopbackDebug = false,
            )
        )
    }
}
