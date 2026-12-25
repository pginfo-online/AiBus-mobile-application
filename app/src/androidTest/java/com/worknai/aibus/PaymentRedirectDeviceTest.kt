package com.worknai.aibus

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.worknai.aibus.domain.PaymentReturn
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaymentRedirectDeviceTest {
    private var socket: ServerSocket? = null

    @After
    fun tearDown() {
        runCatching { socket?.close() }
        socket = null
    }

    private fun startHtmlServer(htmlBody: String): Int {
        val srv = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        socket = srv
        thread(isDaemon = true) {
            while (!srv.isClosed) {
                val client = runCatching { srv.accept() }.getOrNull() ?: break
                runCatching {
                    client.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val bytes = htmlBody.toByteArray(Charsets.UTF_8)
                        val headers =
                            "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                        s.getOutputStream().apply {
                            write(headers.toByteArray(Charsets.US_ASCII))
                            write(bytes)
                            flush()
                        }
                    }
                }
            }
        }
        return srv.localPort
    }

    @Test
    fun checkoutWebViewInterceptsCashfreeReturnUrlAndReturnsToApp() {
        Assume.assumeTrue(BuildConfig.DEBUG)
        val html =
            """
            <!doctype html>
            <html><body>
            <h1>Simulated Cashfree</h1>
            <script>
            setTimeout(function() {
              window.location.assign("https://aibus.in/payment/complete?order_id=ORD_E2E_1");
            }, 150);
            </script>
            </body></html>
            """
                .trimIndent()
        val port = startHtmlServer(html)

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val launchIntent =
            PaymentCheckoutActivity.createIntent(
                context = context,
                checkoutUrl = "http://127.0.0.1:$port/api/v1/payments/checkout/ORD_E2E_1",
                orderId = "ORD_E2E_1",
            )

        ActivityScenario.launchActivityForResult<PaymentCheckoutActivity>(launchIntent).use { scenario ->
            val deadline = System.currentTimeMillis() + 15000
            while (
                scenario.state != androidx.lifecycle.Lifecycle.State.DESTROYED &&
                    System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(100)
            }
            val result = scenario.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val data = result.resultData
            assertNotNull(data)
            assertEquals("ORD_E2E_1", data!!.getStringExtra(PaymentReturn.EXTRA_ORDER_ID))
            assertFalse(data.getBooleanExtra(PaymentReturn.EXTRA_INTERRUPTED, true))
        }
    }

    @Test
    fun checkoutWebViewInterceptsFailedReturnAndPreservesErrorCode() {
        Assume.assumeTrue(BuildConfig.DEBUG)
        val html =
            """
            <!doctype html>
            <html><body>
            <script>
            setTimeout(function() {
              window.location.assign("https://www.aibus.in/payment/complete?order_id=ORD_FAIL_1&status=FAILED");
            }, 150);
            </script>
            </body></html>
            """
                .trimIndent()
        val port = startHtmlServer(html)

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val launchIntent =
            PaymentCheckoutActivity.createIntent(
                context = context,
                checkoutUrl = "http://127.0.0.1:$port/api/v1/payments/checkout/ORD_FAIL_1",
                orderId = "ORD_FAIL_1",
            )

        ActivityScenario.launchActivityForResult<PaymentCheckoutActivity>(launchIntent).use { scenario ->
            val deadline = System.currentTimeMillis() + 15000
            while (
                scenario.state != androidx.lifecycle.Lifecycle.State.DESTROYED &&
                    System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(100)
            }
            val result = scenario.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val data = result.resultData
            assertNotNull(data)
            assertEquals("ORD_FAIL_1", data!!.getStringExtra(PaymentReturn.EXTRA_ORDER_ID))
            assertTrue(data.getBooleanExtra(PaymentReturn.EXTRA_INTERRUPTED, false))
            assertEquals("payment_failed", data.getStringExtra(PaymentReturn.EXTRA_ERROR_CODE))
        }
    }

    @Test
    fun paymentRedirectTrampolineHandlesCustomSchemeAndHttpsReturn() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf(
                "aibus://payment-result?order_id=ORD_DL_1",
                "https://aibus.in/payment/complete?order_id=ORD_DL_2",
            )
            .forEach { uri ->
                val redirectIntent =
                    Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                        .setClass(context, PaymentRedirectActivity::class.java)
                ActivityScenario.launch<PaymentRedirectActivity>(redirectIntent).use { scenario ->
                    val deadline = System.currentTimeMillis() + 5000
                    while (
                        scenario.state != androidx.lifecycle.Lifecycle.State.DESTROYED &&
                            System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(50)
                    }
                    assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state)
                }
            }
    }
}
