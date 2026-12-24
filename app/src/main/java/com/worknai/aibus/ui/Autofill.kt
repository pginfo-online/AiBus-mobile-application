package com.worknai.aibus.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.identity.GetPhoneNumberHintIntentRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Normalizes pasted/autofilled phone strings (e.g. "+91 98765-43210", "09876543210",
 * or non-ASCII Unicode digits) into a clean 10-digit ASCII Indian mobile number.
 */
fun normalizeIndianPhone(raw: String): String {
    val asciiDigits = buildString(raw.length) {
        for (ch in raw) {
            if (ch in '0'..'9') {
                append(ch)
            } else if (Character.isDigit(ch)) {
                val numeric = Character.getNumericValue(ch)
                if (numeric in 0..9) append(('0'.code + numeric).toChar())
            }
        }
    }
    return when {
        asciiDigits.length > 10 && asciiDigits.startsWith("91") -> asciiDigits.takeLast(10)
        asciiDigits.length == 11 && asciiDigits.startsWith("0") -> asciiDigits.drop(1)
        else -> asciiDigits.take(10)
    }
}

/**
 * Normalizes an OTP string to clean ASCII digits (up to 6 digits).
 */
fun normalizeOtp(raw: String): String {
    val asciiDigits = buildString(raw.length) {
        for (ch in raw) {
            if (ch in '0'..'9') {
                append(ch)
            } else if (Character.isDigit(ch)) {
                val numeric = Character.getNumericValue(ch)
                if (numeric in 0..9) append(('0'.code + numeric).toChar())
            }
        }
    }
    return asciiDigits.take(6)
}

/**
 * Extracts a 4- to 6-digit OTP code from an SMS message body.
 */
fun extractOtpFromSms(message: String?): String? {
    if (message.isNullOrBlank()) return null
    val six = Regex("(?<!\\d)\\d{6}(?!\\d)").find(message)?.value
    if (six != null) return six
    return Regex("(?<!\\d)\\d{4,5}(?!\\d)").find(message)?.value
}

/**
 * Computes the 11-character Android SMS Retriever app signature hash for the current APK.
 */
@Suppress("DEPRECATION")
fun getSmsRetrieverHash(context: Context): String? = runCatching {
    val pm = context.packageManager
    val pkg = context.packageName
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo ?: return@runCatching null
        if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
        else signingInfo.signingCertificateHistory
    } else {
        pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
    } ?: return@runCatching null

    val cert = signatures.firstOrNull()?.toCharsString() ?: return@runCatching null
    val appInfo = "$pkg $cert"
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(appInfo.toByteArray(StandardCharsets.UTF_8))
    val hashBytes = digest.digest().copyOfRange(0, 9)
    val base64 = Base64.encodeToString(hashBytes, Base64.NO_PADDING or Base64.NO_WRAP)
    base64.take(11)
}.getOrNull()

/**
 * Launches the Google Play Services Phone Number Hint selector for 1-tap mobile number fill.
 */
@Composable
fun rememberPhoneNumberHintLauncher(onPhonePicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onPhonePicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            if (res.resultCode == Activity.RESULT_OK && res.data != null) {
                runCatching {
                    val raw = Identity.getSignInClient(context).getPhoneNumberFromIntent(res.data)
                    val normalized = normalizeIndianPhone(raw)
                    if (normalized.isNotEmpty()) callback(normalized)
                }
            }
        }
    return remember(context, launcher) {
        {
            runCatching {
                val req = GetPhoneNumberHintIntentRequest.builder().build()
                Identity.getSignInClient(context)
                    .getPhoneNumberHintIntent(req)
                    .addOnSuccessListener { pendingIntent ->
                        runCatching {
                            launcher.launch(IntentSenderRequest.Builder(pendingIntent).build())
                        }
                    }
            }
        }
    }
}

/**
 * Listens for incoming OTP SMS via SMS Retriever (zero-tap when app hash is available),
 * falling back to SMS User Consent (1-tap OS sheet) if Retriever cannot register or hash is absent.
 */
@Composable
fun SmsOtpAutofillEffect(
    active: Boolean,
    preferRetriever: Boolean = true,
    onOtpReceived: (String) -> Unit,
) {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onOtpReceived)

    val consentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode == Activity.RESULT_OK) {
                val sms = res.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
                extractOtpFromSms(sms)?.let(callback)
            }
        }

    DisposableEffect(active, preferRetriever, context) {
        if (!active) return@DisposableEffect onDispose {}

        val client = SmsRetriever.getClient(context)
        runCatching {
            if (preferRetriever) {
                // Do not start both simultaneously: calling startSmsUserConsent overrides startSmsRetriever.
                client.startSmsRetriever().addOnFailureListener {
                    runCatching { client.startSmsUserConsent(null) }
                }
            } else {
                client.startSmsUserConsent(null)
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
                val extras = intent.extras ?: return
                val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(SmsRetriever.EXTRA_STATUS, Status::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable(SmsRetriever.EXTRA_STATUS)
                } ?: return

                if (status.statusCode == CommonStatusCodes.SUCCESS) {
                    val message = extras.getString(SmsRetriever.EXTRA_SMS_MESSAGE)
                    val code = extractOtpFromSms(message)
                    if (code != null) {
                        callback(code)
                        return
                    }
                    val consentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        extras.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        extras.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT)
                    }
                    if (consentIntent != null) {
                        runCatching { consentLauncher.launch(consentIntent) }
                    }
                }
            }
        }

        val filter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            SmsRetriever.SEND_PERMISSION,
            null,
            ContextCompat.RECEIVER_EXPORTED,
        )

        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}

/**
 * Observes live device network availability using ConnectivityManager.
 */
@Composable
fun rememberNetworkAvailable(): State<Boolean> {
    val context = LocalContext.current
    val online = remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) return@DisposableEffect onDispose {}

        fun checkCurrent(): Boolean {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        online.value = runCatching { checkCurrent() }.getOrDefault(true)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online.value = true
            }

            override fun onLost(network: Network) {
                online.value = runCatching { checkCurrent() }.getOrDefault(false)
            }
        }

        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, callback) }

        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    return online
}
