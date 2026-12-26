package com.worknai.aibus.payment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.base.CFPayment
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.callback.CFQRCallback
import com.cashfree.pg.core.api.qrcode.CFQRCodePayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckout
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckoutPayment
import com.worknai.aibus.domain.Payment
import com.worknai.aibus.domain.PaymentMethodRequest
import java.io.File
import java.io.FileOutputStream

object UpiQrCodec {
    /** Strips optional `data:image/...;base64,` prefix and whitespace for Base64 decoding. */
    fun stripDataUrlPrefix(raw: String): String {
        val trimmed = raw.trim()
        val commaIndex = trimmed.indexOf(',')
        val payload =
            if (trimmed.startsWith("data:", ignoreCase = true) && commaIndex in 1..128) {
                trimmed.substring(commaIndex + 1)
            } else {
                trimmed
            }
        return payload.replace("\n", "").replace("\r", "").trim()
    }

    fun decodeBitmap(raw: String): Bitmap? {
        val clean = stripDataUrlPrefix(raw)
        if (clean.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.takeIf {
                it.width > 0 && it.height > 0
            }
        }.getOrNull()
    }

    fun writeSharePng(context: Context, orderId: String, bitmap: Bitmap): File {
        val safeOrder = orderId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48).ifBlank { "qr" }
        val dir = File(context.cacheDir, "ticket-share").apply { mkdirs() }
        val outFile = File(dir, "upi-qr-$safeOrder.png")
        FileOutputStream(outFile).use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Could not encode UPI QR image."
            }
            stream.flush()
        }
        return outFile
    }
}

object CashfreeCheckoutEngine {
    private fun getOrInitService(activity: ComponentActivity): CFPaymentGatewayService =
        try {
            CFPaymentGatewayService.getInstance()
        } catch (_: Exception) {
            CFPaymentGatewayService.initialize(activity.applicationContext)
            CFPaymentGatewayService.getInstance()
        }

    fun register(activity: ComponentActivity, callback: CFCheckoutResponseCallback): CFPaymentGatewayService {
        val service = getOrInitService(activity)
        service.setCheckoutCallback(callback)
        return service
    }

    fun registerQr(activity: ComponentActivity, callback: CFQRCallback): CFPaymentGatewayService {
        val service = getOrInitService(activity)
        service.setQRCodeCallback(callback)
        return service
    }

    private fun buildSession(payload: Payment, expectedEnv: String): CFSession {
        val data = payload.validatedSession(expectedEnv)
        val environment =
            if (data.environment == "sandbox") CFSession.Environment.SANDBOX
            else CFSession.Environment.PRODUCTION
        return CFSession.CFSessionBuilder()
            .setEnvironment(environment)
            .setOrderId(data.orderId)
            .setPaymentSessionID(data.paymentSessionId)
            .build()
    }

    private fun buildPayment(
        payload: Payment,
        method: PaymentMethodRequest,
        expectedEnv: String,
    ): CFPayment {
        val session = buildSession(payload, expectedEnv)
        // The SDK owns provider selection, credentials and external app handoff.
        return when (method) {
            PaymentMethodRequest.AllCashfreeCheckout -> {
                val theme = CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
                    .setNavigationBarBackgroundColor("#D84E55")
                    .setNavigationBarTextColor("#FFFFFF")
                    .build()
                CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder()
                    .setSession(session)
                    .setCFWebCheckoutUITheme(theme)
                    .build()
            }
            PaymentMethodRequest.UpiIntentChooser ->
                CFUPIIntentCheckoutPayment.CFUPIIntentPaymentBuilder()
                    .setSession(session)
                    .setCfUPIIntentCheckout(CFUPIIntentCheckout.CFUPIIntentBuilder().build())
                    .build()
            PaymentMethodRequest.UpiQrCode ->
                CFQRCodePayment.CFQRCodePaymentBuilder()
                    .setSession(session)
                    .build()
        }
    }

    fun launch(
        activity: ComponentActivity,
        callback: CFCheckoutResponseCallback,
        payload: Payment,
        method: PaymentMethodRequest,
        expectedEnv: String,
    ) {
        check(!activity.isFinishing && !activity.isDestroyed &&
            activity.lifecycle.currentState == Lifecycle.State.RESUMED)
        val payment = buildPayment(payload, method, expectedEnv)
        register(activity, callback).doPayment(activity, payment)
    }

    fun launchQr(
        activity: ComponentActivity,
        callback: CFQRCallback,
        payload: Payment,
        expectedEnv: String,
    ) {
        check(!activity.isFinishing && !activity.isDestroyed &&
            activity.lifecycle.currentState == Lifecycle.State.RESUMED)
        val payment = buildPayment(payload, PaymentMethodRequest.UpiQrCode, expectedEnv)
        registerQr(activity, callback).doPayment(activity, payment)
    }
}
