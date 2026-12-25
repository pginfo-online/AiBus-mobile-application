package com.worknai.aibus

import com.worknai.aibus.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CashfreeTest {
    private val session = CashfreeSession("booking-01", "session", "sandbox")
    private val intent = Payment(session.orderId, session.orderId, "CASHFREE", session)

    @Test fun hostedCheckoutUsesOnlyTheConfiguredOriginAndOrder() {
        val api = "https://api.aibus.store/api/v1/"
        assertEquals(api + "payments/checkout/booking-01", intent.checkoutUrl(api, "sandbox"))
        assertThrows(IllegalArgumentException::class.java) { intent.checkoutUrl(api, "production") }
        assertThrows(IllegalArgumentException::class.java) { intent.checkoutUrl("http://test/api/v1/", "sandbox") }
        for (bad in listOf("../redirect", "foo?token=x", "order#fragment", "a".repeat(46))) {
            val tampered = Payment(bad, bad, "CASHFREE", session.copy(orderId = bad))
            assertThrows(IllegalArgumentException::class.java) { tampered.checkoutUrl(api, "sandbox") }
        }
    }

    @Test fun checkoutAndResumeUseBackendPayload() {
        val payload = """{"merchantTxnId":"booking-01","gatewayOrderId":"booking-01",
            "gateway":"CASHFREE","sdkPayload":{"orderId":"booking-01",
            "paymentSessionId":"session","environment":"sandbox"}}"""
        assertEquals(session, Json.decodeFromString<Payment>(payload).validatedSession(true))
        val live = session.copy(environment = "production")
        assertEquals(live, intent.copy(sdkPayload = live).validatedSession(false))
    }

    @Test fun rejectWrongSessionOrEnvironment() {
        listOf(
            intent.copy(gateway = "UNKNOWN"),
            intent.copy(merchantTxnId = "other"),
            intent.copy(gatewayOrderId = "other"),
            intent.copy(sdkPayload = session.copy(paymentSessionId = " ")),
            intent.copy(sdkPayload = session.copy(orderId = "other")),
            intent.copy(sdkPayload = session.copy(environment = "production")),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { invalid.validatedSession(true) }
        }
        assertThrows(IllegalArgumentException::class.java) { intent.validatedSession(false) }
    }

    @Test fun validatedSessionSupportsAutoAndExplicitEnvironments() {
        val live = session.copy(environment = "production")
        val liveIntent = intent.copy(sdkPayload = live)

        // "auto" accepts whichever environment the configured backend issued (sandbox or live).
        assertEquals(session, intent.validatedSession("auto"))
        assertEquals(live, liveIntent.validatedSession("auto"))
        assertEquals(live, liveIntent.validatedSession(null))
        assertEquals(live, liveIntent.validatedSession("PRODUCTION"))

        // Explicit modes enforce strict match.
        assertEquals(session, intent.validatedSession("sandbox"))
        assertEquals(live, liveIntent.validatedSession("production"))
        assertThrows(IllegalArgumentException::class.java) {
            intent.validatedSession("production")
        }
        assertThrows(IllegalArgumentException::class.java) {
            liveIntent.validatedSession("sandbox")
        }

        // Unrecognized environment names or unsupported sdkPayload environments fail closed.
        assertThrows(IllegalArgumentException::class.java) {
            liveIntent.validatedSession("staging")
        }
        assertThrows(IllegalArgumentException::class.java) {
            intent.copy(sdkPayload = session.copy(environment = "staging")).validatedSession("auto")
        }
    }
}
