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

    @Test fun paymentOptionsPayloadDecodesAlongsideSdkPayload() {
        val payload = """{
            "merchantTxnId":"booking-02",
            "gatewayOrderId":"booking-02",
            "gateway":"CASHFREE",
            "sdkPayload":{"orderId":"booking-02","paymentSessionId":"sess_2","environment":"sandbox"},
            "paymentOptions":{
                "gateway":"CASHFREE",
                "environment":"sandbox",
                "source":"cashfree_session",
                "enabledModes":["UPI","CARD","NETBANKING","WALLET","PAY_LATER"],
                "upi":[{"category":"UPI","code":"gpay","displayName":"Google Pay","nick":"gpay"}],
                "netbanking":[{"category":"NETBANKING","code":"3003","displayName":"HDFC Bank","nick":"HDFCR"}],
                "wallets":[{"category":"WALLET","code":"phonepe","displayName":"PhonePe Wallet","nick":"phonepe"}],
                "payLater":[{"category":"PAY_LATER","code":"lazypay","displayName":"LazyPay","nick":"lazypay"}]
            }
        }"""
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<Payment>(payload)
        assertEquals("cashfree_session", decoded.paymentOptions?.source)
        assertEquals("3003", decoded.paymentOptions?.netbanking?.single()?.code)
        assertEquals("phonepe", decoded.paymentOptions?.wallets?.single()?.nick)
        assertEquals("lazypay", decoded.paymentOptions?.payLater?.single()?.nick)
    }

    @Test fun fareBreakdownSeparatesBaseFareAndTaxAccurately() {
        val s1 = Seat("25", seat_type = 2, seat_status = 1, row = 0, column = 0, deck = 1, total_fare = 2300.55, base_fare = 2191.0)
        val hold = Hold("hold-1", totalFare = 2300.55, expiresAt = "2030-01-01T10:00:00Z")
        val breakup =
            computeFareBreakdown(
                selected = listOf(s1),
                hold = hold,
                discount = null,
                useWallet = true,
                walletBalance = 42.0,
            )
        assertEquals(2191.0, breakup.baseFare, 0.01)
        assertEquals(109.55, breakup.taxAmount, 0.01)
        assertEquals(42.0, breakup.walletApplied, 0.01)
        assertEquals(2258.55, breakup.finalPayable, 0.01)
    }

    @Test fun qrCodecStripsDataUrlPrefixAndWhitespaceSafely() {
        val codec = com.worknai.aibus.payment.UpiQrCodec
        assertEquals(
            "iVBORw0KGgo=",
            codec.stripDataUrlPrefix("data:image/png;base64,iVBORw0K\nGgo="),
        )
        assertEquals("RAWBASE64==", codec.stripDataUrlPrefix("  RAWBASE64== \r\n"))
        assertEquals("", codec.stripDataUrlPrefix("data:image/png;base64,   "))
    }

    @Test fun dynamicQrResponseAndQrPaymentMethodDecodeCleanly() {
        val raw = """
            {
                "kind":"booking",
                "gateway":"CASHFREE",
                "bookingId":"11111111-1111-4111-8111-111111111111",
                "merchantTxnId":"ord_qr_android_1",
                "gatewayOrderId":"ord_qr_android_1",
                "cfPaymentId":"cf_99001",
                "qrCode":"data:image/png;base64,iVBORw0KGgo=",
                "channel":"qrcode",
                "amount":640.0,
                "currency":"INR"
            }
        """
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<DynamicQrResponse>(raw)
        assertEquals("ord_qr_android_1", decoded.merchantTxnId)
        assertEquals("qrcode", decoded.channel)
        assertEquals(640.0, decoded.amount, 0.01)
        assertTrue(PaymentMethodRequest.entries.contains(PaymentMethodRequest.UpiQrCode))
    }
}
