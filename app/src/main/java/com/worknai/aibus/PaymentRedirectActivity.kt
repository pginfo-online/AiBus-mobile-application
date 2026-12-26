package com.worknai.aibus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.worknai.aibus.domain.PaymentReturn

/**
 * Trampoline activity that receives deep-link / App-Link payment return redirects
 * (e.g. aibus://payment-result or https://aibus.in/payment/complete) and routes
 * cleanly back to the single MainActivity instance, clearing any stacked browser tab.
 */
class PaymentRedirectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rawUri = intent?.data?.toString()
        val parsed = PaymentReturn.parseReturnUri(rawUri)
        if (parsed?.orderId == null) {
            finish()
            return
        }
        val forward =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(PaymentReturn.EXTRA_FROM_REDIRECT, true)
                putExtra(PaymentReturn.EXTRA_ORDER_ID, parsed.orderId)
                putExtra(PaymentReturn.EXTRA_INTERRUPTED, parsed.interrupted)
                parsed.errorCode?.let { putExtra(PaymentReturn.EXTRA_ERROR_CODE, it) }
            }
        startActivity(forward)
        finish()
    }
}
