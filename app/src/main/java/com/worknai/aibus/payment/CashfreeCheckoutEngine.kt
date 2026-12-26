package com.worknai.aibus.payment

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.ComponentActivity
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.base.CFPayment
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.card.CFCard
import com.cashfree.pg.core.api.card.CFCardPayment
import com.cashfree.pg.core.api.netbanking.CFNetBanking
import com.cashfree.pg.core.api.netbanking.CFNetBankingPayment
import com.cashfree.pg.core.api.paylater.CFPayLater
import com.cashfree.pg.core.api.paylater.CFPayLaterPayment
import com.cashfree.pg.core.api.upi.CFUPI
import com.cashfree.pg.core.api.upi.CFUPIPayment
import com.cashfree.pg.core.api.utils.CFUPIApp
import com.cashfree.pg.core.api.utils.CFUPIUtil
import com.cashfree.pg.core.api.wallet.CFWallet
import com.cashfree.pg.core.api.wallet.CFWalletPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme
import com.cashfree.pg.ui.api.upi.intent.CFIntentTheme
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckout
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckoutPayment
import com.worknai.aibus.domain.DeviceUpiApp
import com.worknai.aibus.domain.Payment
import com.worknai.aibus.domain.PaymentMethodRequest
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject

object CashfreeCheckoutEngine {
    private val upiAppOrder =
        listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "com.phonepe.app.preprod",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.dreamplug.androidapp",
            "in.amazon.mShop.android.shopping",
            "com.whatsapp",
        )

    private const val REDBUS_CRIMSON = "#D84E55"
    private const val WHITE = "#FFFFFF"
    private const val DARK_TEXT = "#1D1D24"

    suspend fun installedUpiApps(context: Context): List<DeviceUpiApp> =
        suspendCancellableCoroutine { cont ->
            try {
                CFUPIUtil.getInstalledUPIApps(
                    context.applicationContext,
                    object : CFUPIUtil.UPIAppsCallback {
                        override fun onUPIAppsFetched(upiAppList: ArrayList<CFUPIApp>) {
                            if (!cont.isActive) return
                            val sorted =
                                upiAppList
                                    .distinctBy { it.appId }
                                    .sortedWith(
                                        compareBy<CFUPIApp> {
                                            val idx = upiAppOrder.indexOf(it.appId)
                                            if (idx >= 0) idx else Int.MAX_VALUE
                                        }.thenBy { it.displayName.lowercase() }
                                    )
                                    .map {
                                        DeviceUpiApp(
                                            appId = it.appId,
                                            displayName = it.displayName,
                                            iconBase64 = it.base64Icon ?: "",
                                        )
                                    }
                            cont.resume(sorted)
                        }
                    },
                )
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(emptyList())
            }
        }

    fun buildAppListJson(context: Context): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"))
        val pm = context.packageManager
        val list = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val arr = JSONArray()
        for (info in list) {
            val item =
                runCatching {
                    val pkg = info.activityInfo.packageName
                    val name = pm.getApplicationLabel(info.activityInfo.applicationInfo).toString()
                    val iconBytes =
                        runCatching { CFUPIUtil.encodeIcon(info.activityInfo.loadIcon(pm)) }
                            .getOrNull()
                    JSONObject().apply {
                        put("id", pkg)
                        put("packageName", pkg)
                        put("displayName", name)
                        put("appName", name)
                        if (iconBytes != null) put("icon", String(iconBytes))
                    }
                }.getOrNull()
            if (item != null) arr.put(item)
        }
        return arr.toString()
    }

    fun decodeIconBytes(base64: String): ByteArray? {
        if (base64.isBlank()) return null
        return runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
    }

    private fun webTheme(): CFWebCheckoutTheme =
        CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
            .setNavigationBarBackgroundColor(REDBUS_CRIMSON)
            .setNavigationBarTextColor(WHITE)
            .build()

    private fun intentTheme(): CFIntentTheme =
        CFIntentTheme.CFIntentThemeBuilder()
            .setPrimaryTextColor(DARK_TEXT)
            .setBackgroundColor(WHITE)
            .build()

    private fun buildWebCheckout(session: CFSession): CFWebCheckoutPayment =
        CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder()
            .setSession(session)
            .setCFWebCheckoutUITheme(webTheme())
            .build()

    private fun cleanPhone(phone: String?): String? {
        val digits =
            (phone ?: "")
                .filter(Char::isDigit)
                .let { if (it.length == 12 && it.startsWith("91")) it.drop(2) else it }
        return digits.takeIf { it.length == 10 && it.first() in '6'..'9' }
    }

    private fun resolveBankCode(
        requestedCode: Int,
        bankName: String,
        payload: Payment,
    ): Int {
        if (requestedCode > 0) return requestedCode
        val banks = payload.paymentOptions?.netbanking.orEmpty()
        val match =
            banks.firstOrNull {
                it.displayName.equals(bankName, ignoreCase = true) ||
                    it.nick.equals(bankName, ignoreCase = true)
            } ?: banks.firstOrNull {
                it.displayName.contains(bankName, ignoreCase = true) ||
                    bankName.contains(it.displayName, ignoreCase = true)
            }
        return match?.code?.toIntOrNull()?.takeIf { it > 0 } ?: 0
    }

    private fun resolveWalletOrPayLaterProvider(
        requestedProvider: String,
        displayName: String,
        payload: Payment,
        isPayLater: Boolean,
    ): String {
        val options =
            if (isPayLater) payload.paymentOptions?.payLater.orEmpty()
            else payload.paymentOptions?.wallets.orEmpty()
        val matched =
            options.firstOrNull {
                it.nick.equals(requestedProvider, ignoreCase = true) ||
                    it.code.equals(requestedProvider, ignoreCase = true) ||
                    it.displayName.equals(displayName, ignoreCase = true)
            } ?: options.firstOrNull {
                it.displayName.contains(displayName, ignoreCase = true) ||
                    displayName.contains(it.displayName, ignoreCase = true)
            }
        return matched?.nick?.takeIf { it.isNotBlank() } ?: requestedProvider.lowercase()
    }

    fun buildPayment(
        payload: Payment,
        method: PaymentMethodRequest,
        expectedEnv: String,
        fallbackPhone: String?,
    ): CFPayment {
        val data = payload.validatedSession(expectedEnv)
        val cfEnv =
            if (data.environment == "sandbox") CFSession.Environment.SANDBOX
            else CFSession.Environment.PRODUCTION
        val session =
            CFSession.CFSessionBuilder()
                .setEnvironment(cfEnv)
                .setOrderId(data.orderId)
                .setPaymentSessionID(data.paymentSessionId)
                .build()

        return when (method) {
            PaymentMethodRequest.AllCashfreeCheckout -> buildWebCheckout(session)
            is PaymentMethodRequest.UpiIntentChooser -> {
                if (method.fallbackToWeb) {
                    buildWebCheckout(session)
                } else {
                    val checkout = CFUPIIntentCheckout.CFUPIIntentBuilder().build()
                    CFUPIIntentCheckoutPayment.CFUPIIntentPaymentBuilder()
                        .setSession(session)
                        .setCfUPIIntentCheckout(checkout)
                        .setCfIntentTheme(intentTheme())
                        .build()
                }
            }
            is PaymentMethodRequest.UpiIntentApp -> {
                val upi =
                    CFUPI.CFUPIBuilder()
                        .setMode(CFUPI.Mode.INTENT)
                        .setUPIID(method.packageName)
                        .build()
                CFUPIPayment.CFUPIPaymentBuilder()
                    .setSession(session)
                    .setCfUPI(upi)
                    .build()
            }
            is PaymentMethodRequest.UpiCollect -> {
                val upi =
                    CFUPI.CFUPIBuilder()
                        .setMode(CFUPI.Mode.COLLECT)
                        .setUPIID(method.upiId.trim())
                        .build()
                CFUPIPayment.CFUPIPaymentBuilder()
                    .setSession(session)
                    .setCfUPI(upi)
                    .build()
            }
            is PaymentMethodRequest.CardDirect -> {
                val cleanNumber = method.number.filter(Char::isDigit)
                val card =
                    CFCard.CFCardBuilder()
                        .setCardNumber(cleanNumber)
                        .setCardHolderName(method.holderName.trim())
                        .setCardExpiryMonth(method.expiryMM.padStart(2, '0'))
                        .setCardExpiryYear(method.expiryYY.takeLast(2))
                        .setCVV(method.cvv.trim())
                        .build()
                CFCardPayment.CFCardPaymentBuilder()
                    .setSession(session)
                    .setCard(card)
                    .setSaveCardDetail(method.saveCard)
                    .build()
            }
            is PaymentMethodRequest.NetBanking -> {
                val resolvedCode = resolveBankCode(method.bankCode, method.bankName, payload)
                if (resolvedCode > 0) {
                    val nb = CFNetBanking.CFNetBankingBuilder().setBankCode(resolvedCode).build()
                    CFNetBankingPayment.CFNetBankingPaymentBuilder()
                        .setSession(session)
                        .setCfNetBanking(nb)
                        .build()
                } else {
                    buildWebCheckout(session)
                }
            }
            is PaymentMethodRequest.Wallet -> {
                val phone = cleanPhone(method.phone) ?: cleanPhone(fallbackPhone)
                if (phone == null) {
                    buildWebCheckout(session)
                } else {
                    val provider =
                        resolveWalletOrPayLaterProvider(
                            method.provider,
                            method.displayName,
                            payload,
                            isPayLater = false,
                        )
                    val wallet = CFWallet.CFWalletBuilder().setProvider(provider).setPhone(phone).build()
                    CFWalletPayment.CFWalletPaymentBuilder()
                        .setSession(session)
                        .setCfWallet(wallet)
                        .build()
                }
            }
            is PaymentMethodRequest.PayLater -> {
                val phone = cleanPhone(method.phone) ?: cleanPhone(fallbackPhone)
                if (phone == null) {
                    buildWebCheckout(session)
                } else {
                    val provider =
                        resolveWalletOrPayLaterProvider(
                            method.provider,
                            method.displayName,
                            payload,
                            isPayLater = true,
                        )
                    val payLater =
                        CFPayLater.CFPayLaterBuilder().setProvider(provider).setPhone(phone).build()
                    CFPayLaterPayment.CFPayLaterPaymentBuilder()
                        .setSession(session)
                        .setCfPayLater(payLater)
                        .build()
                }
            }
        }
    }

    fun launch(
        activity: ComponentActivity,
        callback: CFCheckoutResponseCallback,
        payload: Payment,
        method: PaymentMethodRequest,
        expectedEnv: String,
        fallbackPhone: String?,
    ) {
        val service =
            runCatching { CFPaymentGatewayService.getInstance() }
                .getOrElse {
                    CFPaymentGatewayService.initialize(activity.applicationContext)
                    CFPaymentGatewayService.getInstance()
                }
        val payment = buildPayment(payload, method, expectedEnv, fallbackPhone)
        service.setCheckoutCallback(callback)
        service.doPayment(activity, payment)
    }
}
