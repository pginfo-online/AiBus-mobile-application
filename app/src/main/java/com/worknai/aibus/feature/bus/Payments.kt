package com.worknai.aibus.feature.bus

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.Rider
import com.worknai.aibus.feature.State
import com.worknai.aibus.feature.TravelViewModel
import com.worknai.aibus.feature.offers.OffersViewModel
import com.worknai.aibus.payment.CashfreeCheckoutEngine
import com.worknai.aibus.ui.*
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private fun Double.rupeesBreakup(): String =
    NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())
        .apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        .format(this)

private fun fallbackPopularBanks(apiBanks: List<PaymentOptionChoice>): List<PaymentOptionChoice> {
    if (apiBanks.isNotEmpty()) return apiBanks
    return listOf(
        PaymentOptionChoice("NETBANKING", "0", "HDFC Bank", nick = "HDFC Bank"),
        PaymentOptionChoice("NETBANKING", "0", "ICICI Bank", nick = "ICICI Bank"),
        PaymentOptionChoice("NETBANKING", "0", "State Bank of India", nick = "SBI"),
        PaymentOptionChoice("NETBANKING", "0", "Axis Bank", nick = "Axis Bank"),
        PaymentOptionChoice("NETBANKING", "0", "Kotak Mahindra Bank", nick = "Kotak"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Review(
    s: State,
    vm: TravelViewModel,
    offers: OffersViewModel,
    onBack: () -> Unit,
) {
    val hold = s.hold ?: return
    val fare = remember(s.selected, hold, s.discount, s.wallet, s.balance, s.walletInfo) {
        s.fareBreakdown
    }
    val expiry =
        remember(hold) {
            runCatching { java.time.Instant.parse(hold.expiresAt).epochSecond }
                .getOrDefault(java.time.Instant.now().epochSecond + 600)
        }
    var secondsLeft by
        remember(hold) { mutableLongStateOf(expiry - java.time.Instant.now().epochSecond) }
    LaunchedEffect(hold) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft = expiry - java.time.Instant.now().epochSecond
        }
    }

    var showFareBreakup by rememberSaveable { mutableStateOf(false) }
    var infoSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var showCouponField by rememberSaveable { mutableStateOf(true) }
    var showOffersSheet by rememberSaveable { mutableStateOf(false) }
    var showCardSheet by rememberSaveable { mutableStateOf(false) }
    var showAllBanksSheet by rememberSaveable { mutableStateOf(false) }
    var selectedOptionKey by rememberSaveable { mutableStateOf("") }
    var vpaInput by rememberSaveable { mutableStateOf("") }
    var showWalletDetails by rememberSaveable { mutableStateOf(false) }

    val offersState by offers.state.collectAsStateWithLifecycle()
    LaunchedEffect(showOffersSheet) {
        if (showOffersSheet && offersState.items.isEmpty()) offers.load()
    }

    val options = s.paymentOptions
    val canPay = secondsLeft > 0 && !s.busy && !s.writing && !s.uncertain && (s.coupon.isEmpty() || s.discount != null)

    fun triggerPay(method: PaymentMethodRequest) {
        if (!canPay) return
        vm.checkout(method)
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // RedBus Payments Top App Bar: Pay ₹Total + Fare breakup + Countdown timer pill
        Surface(color = colors.surface, shadowElevation = 2.dp) {
            Column(Modifier.statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, enabled = !s.writing) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Pay ${fare.finalPayable.rupees()}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onSurface,
                        )
                        Text(
                            "Fare breakup",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.secondary,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { showFareBreakup = true },
                        )
                    }
                    val timerColor =
                        when {
                            secondsLeft <= 0 -> colors.error
                            secondsLeft < 90 -> colors.primary
                            else -> extras.warning
                        }
                    val timerBg =
                        when {
                            secondsLeft <= 0 -> colors.errorContainer
                            secondsLeft < 90 -> colors.primaryContainer
                            else -> extras.warningSoft
                        }
                    Surface(
                        shape = CircleShape,
                        color = timerBg,
                        border = BorderStroke(1.5.dp, timerColor),
                    ) {
                        Text(
                            if (secondsLeft > 0) "%02d:%02d".format(secondsLeft / 60, secondsLeft % 60)
                            else "00:00",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = timerColor,
                        )
                    }
                }
                if (s.busy || s.writing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                AnimatedVisibility(visible = s.message != null) {
                    s.message?.let { msg ->
                        Surface(color = colors.errorContainer) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = gap),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    msg,
                                    Modifier.weight(1f).padding(vertical = 8.dp),
                                    fontSize = 13.sp,
                                    color = colors.onErrorContainer,
                                )
                                IconButton(vm::clear) { Icon(Icons.Outlined.Close, "Dismiss") }
                            }
                        }
                    }
                }
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // RedBus Journey Summary Strip + Quick Pills
            Surface(color = colors.surface, shadowElevation = 1.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${s.pickup?.PickupTime.orEmpty().clockTime()} • ${s.date.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                s.pickup?.PickupName.orEmpty(),
                                fontSize = 13.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            null,
                            Modifier.padding(horizontal = 8.dp).size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(
                                "${s.drop?.DropoffTime.orEmpty().clockTime()} • ${s.drop?.DropoffTime.orEmpty().shortTripDate().ifBlank { s.date.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)) }}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                s.drop?.DropoffName.orEmpty(),
                                fontSize = 13.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = extras.subtleSurface,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.PersonOutline, null, Modifier.size(15.dp))
                                Text(
                                    " ${s.selected.size} " + if (s.selected.size == 1) "seat" else "seats",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Booking details",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.secondary,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { infoSheet = "booking" },
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                                Triple("trip", Icons.Outlined.DirectionsBus, "Trip info"),
                                Triple("cancel", Icons.AutoMirrored.Outlined.ReceiptLong, "Cancellation policy"),
                                Triple("pax", Icons.Outlined.PersonOutline, "Passenger info"),
                            )
                            .forEach { (key, icon, label) ->
                                Surface(
                                    onClick = { infoSheet = key },
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(icon, null, Modifier.size(16.dp), tint = colors.onSurface)
                                        Text(
                                            label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                    }
                }
            }

            Column(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 3 Trust badges row
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf(
                            Icons.Outlined.VerifiedUser to "Secure\nPayment",
                            Icons.Outlined.AccountBalanceWallet to "Superfast\nRefunds",
                            Icons.Outlined.ThumbUp to "Verified\nOperators",
                        )
                        .forEach { (icon, text) ->
                            Row(
                                Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = extras.successSoft,
                                ) {
                                    Icon(
                                        icon,
                                        null,
                                        Modifier.padding(6.dp).size(18.dp),
                                        tint = extras.success,
                                    )
                                }
                                Text(
                                    text,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface,
                                )
                            }
                        }
                }

                // Collapsible "Have a coupon code?" Card (matching rb_30_payments.png)
                Panel {
                    Row(
                        Modifier.fillMaxWidth().clickable { showCouponField = !showCouponField },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.ConfirmationNumber, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (s.discount != null) "Coupon applied (${s.coupon})"
                            else "Have a coupon code?",
                            Modifier.weight(1f),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(
                            if (showCouponField) Icons.Outlined.KeyboardArrowUp
                            else Icons.Outlined.KeyboardArrowDown,
                            null,
                            tint = colors.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = showCouponField) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (s.discount != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extras.successSoft,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "${s.coupon} applied",
                                                fontWeight = FontWeight.Bold,
                                                color = extras.success,
                                            )
                                            Note("You save ${s.discount.discountAmount.rupees()}")
                                        }
                                        TextButton({ vm.options(coupon = "") }, enabled = !s.busy) {
                                            Text("Remove")
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = s.coupon,
                                        onValueChange = {
                                            if (!s.busy) vm.options(coupon = it.trim().uppercase().take(50))
                                        },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        placeholder = { Text("Coupon code") },
                                    )
                                    Button(
                                        onClick = { vm.applyOffer() },
                                        enabled = s.coupon.isNotBlank() && !s.busy,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                        modifier = Modifier.heightIn(min = 50.dp),
                                    ) {
                                        Text("Apply", fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "View available offers",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.secondary,
                                        textDecoration = TextDecoration.Underline,
                                        modifier = Modifier.clickable { showOffersSheet = true },
                                    )
                                    if (s.coupon.isNotBlank()) {
                                        Text(
                                            "Clear",
                                            fontSize = 12.sp,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.clickable { vm.options(coupon = "") },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // AiBus Wallet Card (matching rb_30_payments.png)
                if (s.signed) {
                    Panel {
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(s.wallet, role = Role.Checkbox) {
                                    vm.options(wallet = it)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extras.warningSoft,
                            ) {
                                Icon(
                                    Icons.Outlined.AccountBalanceWallet,
                                    null,
                                    Modifier.padding(8.dp).size(20.dp),
                                    tint = extras.warning,
                                )
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("AiBus Wallet", fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Use ${s.walletBalanceNumeric.rupeesBreakup()}",
                                        fontSize = 13.sp,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Text(
                                        "Details",
                                        fontSize = 13.sp,
                                        color = colors.secondary,
                                        textDecoration = TextDecoration.Underline,
                                        modifier = Modifier.clickable { showWalletDetails = true },
                                    )
                                }
                            }
                            Checkbox(
                                checked = s.wallet,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                            )
                        }
                        if (s.wallet && fare.finalPayable < 1.0) {
                            Action("Pay via AiBus Wallet", canPay) {
                                triggerPay(PaymentMethodRequest.AllCashfreeCheckout)
                            }
                        }
                    }
                }

                if (fare.finalPayable >= 1.0) {
                    if (s.paymentOptionsLoading && options == null) {
                        Surface(
                            shape = curves,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Note("Loading Cashfree payment methods…")
                            }
                        }
                    }

                    // 1. Preferred Options + Installed UPI Apps + Enter UPI ID + Pay by any UPI App
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("UPI", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Surface(shape = RoundedCornerShape(6.dp), color = extras.successSoft) {
                                Text(
                                    "Instant",
                                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extras.success,
                                )
                            }
                        }

                        s.deviceUpiApps.forEachIndexed { idx, app ->
                            val key = "upi_app:${app.appId}"
                            val chosen = selectedOptionKey == key
                            val iconBitmap = remember(app.iconBase64) {
                                CashfreeCheckoutEngine.decodeIconBytes(app.iconBase64)?.let { bytes ->
                                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
                                        .getOrNull()
                                }
                            }
                            if (idx > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { selectedOptionKey = key }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (iconBitmap != null) {
                                        Image(
                                            bitmap = iconBitmap,
                                            contentDescription = app.displayName,
                                            modifier = Modifier.size(30.dp).clip(CircleShape),
                                        )
                                    } else {
                                        Icon(
                                            Icons.Outlined.AccountBalanceWallet,
                                            null,
                                            Modifier.size(26.dp),
                                            tint = colors.primary,
                                        )
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text("${app.displayName} UPI", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    }
                                    RadioButton(
                                        selected = chosen,
                                        onClick = { selectedOptionKey = key },
                                        colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                                    )
                                }
                                AnimatedVisibility(visible = chosen) {
                                    Action("Pay ${fare.finalPayable.rupees()} via ${app.displayName}", canPay) {
                                        triggerPay(PaymentMethodRequest.UpiIntentApp(app.appId, app.displayName))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                        val collectKey = "upi_collect"
                        val collectSelected = selectedOptionKey == collectKey
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { selectedOptionKey = collectKey }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.QrCode2,
                                    null,
                                    Modifier.size(26.dp),
                                    tint = colors.secondary,
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text("Enter UPI ID", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Note("Pay using name@bank or phone@upi")
                                }
                                RadioButton(
                                    selected = collectSelected,
                                    onClick = { selectedOptionKey = collectKey },
                                    colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                                )
                            }
                            AnimatedVisibility(visible = collectSelected) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = vpaInput,
                                        onValueChange = { vpaInput = it.trim().take(100) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        label = { Text("UPI ID / VPA") },
                                        placeholder = { Text("yourname@okaxis") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Email,
                                            imeAction = ImeAction.Done,
                                        ),
                                    )
                                    val validVpa = vpaInput.matches(Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z0-9]{2,64}$"))
                                    Action(
                                        "Verify & Pay ${fare.finalPayable.rupees()}",
                                        canPay && validVpa,
                                    ) {
                                        triggerPay(PaymentMethodRequest.UpiCollect(vpaInput))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canPay) {
                                    triggerPay(
                                        PaymentMethodRequest.UpiIntentChooser(
                                            fallbackToWeb = s.deviceUpiApps.isEmpty()
                                        )
                                    )
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.PhonelinkSetup,
                                null,
                                Modifier.size(26.dp),
                                tint = extras.success,
                            )
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("Pay by any UPI App", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Note(
                                    if (s.deviceUpiApps.isEmpty()) "Opens UPI QR & Cashfree UPI checkout"
                                    else "Choose from all installed UPI apps"
                                )
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                    }

                    // 2. Credit / Debit Card (matching rb_33_payments_scroll2.png)
                    Panel {
                        Text("Credit/Debit Card", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canPay) { showCardSheet = true }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.CreditCard, null, Modifier.size(26.dp), tint = colors.onSurface)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("Add credit / debit card", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Note("Visa, Master Card, RuPay and more")
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                    }

                    // 3. Net Banking (populated live from Cashfree API options + bank picker sheet)
                    val banks = remember(options) { fallbackPopularBanks(options?.netbanking.orEmpty()) }
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Net banking", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (banks.size > 4) {
                                Text(
                                    "View all banks",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.secondary,
                                    modifier = Modifier.clickable { showAllBanksSheet = true },
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canPay) { showAllBanksSheet = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.AccountBalance, null, Modifier.size(26.dp), tint = colors.onSurface)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("Net banking", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Note("All major banks available")
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            banks.take(6).forEach { bank ->
                                val key = "nb:${bank.code}:${bank.displayName}"
                                val bankCode = bank.code.toIntOrNull() ?: 0
                                FilterChip(
                                    selected = selectedOptionKey == key,
                                    onClick = {
                                        selectedOptionKey = key
                                        triggerPay(PaymentMethodRequest.NetBanking(bankCode, bank.displayName))
                                    },
                                    enabled = canPay,
                                    label = { Text(bank.displayName, maxLines = 1) },
                                    shape = RoundedCornerShape(10.dp),
                                )
                            }
                        }
                    }

                    // 4. Wallets (from Cashfree options)
                    val wallets = options?.wallets.orEmpty()
                    if (wallets.isNotEmpty()) {
                        Panel {
                            Text("Wallets", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            wallets.forEachIndexed { idx, w ->
                                val key = "wallet:${w.code}"
                                val selected = selectedOptionKey == key
                                if (idx > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { selectedOptionKey = key }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.AccountBalanceWallet,
                                            null,
                                            Modifier.size(24.dp),
                                            tint = colors.onSurface,
                                        )
                                        Text(
                                            w.displayName,
                                            Modifier.weight(1f).padding(horizontal = 12.dp),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        RadioButton(
                                            selected = selected,
                                            onClick = { selectedOptionKey = key },
                                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                                        )
                                    }
                                    AnimatedVisibility(visible = selected) {
                                        Action("Pay ${fare.finalPayable.rupees()} via ${w.displayName}", canPay) {
                                            triggerPay(
                                                PaymentMethodRequest.Wallet(
                                                    provider = w.nick ?: w.code,
                                                    displayName = w.displayName,
                                                    phone = s.phone,
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Pay Later (when supported by Cashfree merchant config)
                    val payLater = options?.payLater.orEmpty()
                    if (payLater.isNotEmpty()) {
                        Panel {
                            Text("Pay Later", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            payLater.forEachIndexed { idx, p ->
                                val key = "paylater:${p.code}"
                                val selected = selectedOptionKey == key
                                if (idx > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { selectedOptionKey = key }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.Schedule,
                                            null,
                                            Modifier.size(24.dp),
                                            tint = colors.onSurface,
                                        )
                                        Text(
                                            p.displayName,
                                            Modifier.weight(1f).padding(horizontal = 12.dp),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        RadioButton(
                                            selected = selected,
                                            onClick = { selectedOptionKey = key },
                                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                                        )
                                    }
                                    AnimatedVisibility(visible = selected) {
                                        Action("Pay ${fare.finalPayable.rupees()} with ${p.displayName}", canPay) {
                                            triggerPay(
                                                PaymentMethodRequest.PayLater(
                                                    provider = p.nick ?: p.code,
                                                    displayName = p.displayName,
                                                    phone = s.phone,
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 6. All Cashfree Payment Options fallback card (EMI / Pay Later / QR / Simulator)
                    Panel {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canPay) {
                                    triggerPay(PaymentMethodRequest.AllCashfreeCheckout)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Lock, null, Modifier.size(24.dp), tint = extras.success)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("Cashfree Secure Checkout", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Note("Browse all UPI, Saved Cards, EMI, Wallets & Pay Later options")
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    // Fare breakup ModalBottomSheet (ONLY screen displaying Taxes & GST cleanly per RedBus rb_31)
    if (showFareBreakup) {
        ModalBottomSheet(
            onDismissRequest = { showFareBreakup = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Fare breakup", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Note("${s.selected.size} " + if (s.selected.size == 1) "seat" else "seats")
                    }
                    IconButton({ showFareBreakup = false }) {
                        Icon(Icons.Outlined.Close, "Close")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Base Fare", fontSize = 15.sp)
                    Text(fare.baseFare.rupeesBreakup(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("GST / Taxes & fees", fontSize = 15.sp)
                    Text(fare.taxAmount.rupeesBreakup(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                if (fare.couponDiscount > 0.0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Coupon discount (${s.coupon})", fontSize = 15.sp, color = extras.success)
                        Text(
                            "-${fare.couponDiscount.rupeesBreakup()}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = extras.success,
                        )
                    }
                }
                if (fare.walletApplied > 0.0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("AiBus Wallet", fontSize = 15.sp, color = extras.success)
                        Text(
                            "-${fare.walletApplied.rupeesBreakup()}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = extras.success,
                        )
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(fare.finalPayable.rupeesBreakup(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Action("Got it") { showFareBreakup = false }
            }
        }
    }

    // Credit / Debit Card entry sheet
    if (showCardSheet) {
        var cardNumber by rememberSaveable { mutableStateOf("") }
        var holderName by rememberSaveable { mutableStateOf("") }
        var expiryText by rememberSaveable { mutableStateOf("") }
        var cvv by rememberSaveable { mutableStateOf("") }
        var saveCard by rememberSaveable { mutableStateOf(false) }

        val cleanCard = cardNumber.filter(Char::isDigit)
        val cleanExp = expiryText.filter(Char::isDigit)
        val mm = cleanExp.take(2)
        val yy = cleanExp.drop(2).take(2)
        val validCard =
            cleanCard.length in 13..19 &&
                holderName.trim().length >= 2 &&
                mm.toIntOrNull() in 1..12 &&
                yy.length == 2 &&
                cvv.length in 3..4

        ModalBottomSheet(
            onDismissRequest = { showCardSheet = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            Column(
                Modifier.imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeading("Add credit / debit card") { showCardSheet = false }
                OutlinedTextField(
                    value = cardNumber,
                    onValueChange = { cardNumber = it.filter(Char::isDigit).take(19) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text("Card number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = holderName,
                    onValueChange = { holderName = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text("Card holder name") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = expiryText,
                        onValueChange = { expiryText = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text("Expiry (MMYY)") },
                        placeholder = { Text("0829") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        value = cvv,
                        onValueChange = { cvv = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text("CVV") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(saveCard, role = Role.Checkbox) { saveCard = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(saveCard, null)
                    Text("Save card securely with Cashfree", fontSize = 13.sp)
                }
                Action("Pay ${fare.finalPayable.rupees()}", validCard && canPay) {
                    showCardSheet = false
                    triggerPay(
                        PaymentMethodRequest.CardDirect(
                            number = cleanCard,
                            holderName = holderName.trim(),
                            expiryMM = mm,
                            expiryYY = yy,
                            cvv = cvv,
                            saveCard = saveCard,
                        )
                    )
                }
                TextButton(
                    onClick = {
                        showCardSheet = false
                        triggerPay(PaymentMethodRequest.AllCashfreeCheckout)
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    enabled = canPay,
                ) {
                    Text("Or pay inside Cashfree card page")
                }
            }
        }
    }

    // Net banking full bank selector sheet
    if (showAllBanksSheet) {
        val banks = remember(options) { fallbackPopularBanks(options?.netbanking.orEmpty()) }
        var bankQuery by rememberSaveable { mutableStateOf("") }
        val filteredBanks =
            remember(banks, bankQuery) {
                if (bankQuery.isBlank()) banks
                else banks.filter { it.displayName.contains(bankQuery.trim(), ignoreCase = true) }
            }
        ModalBottomSheet(
            onDismissRequest = { showAllBanksSheet = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            Column(
                Modifier.fillMaxHeight(0.75f).padding(horizontal = gap).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeading("Select Net banking bank") { showAllBanksSheet = false }
                OutlinedTextField(
                    value = bankQuery,
                    onValueChange = { bankQuery = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = CircleShape,
                    placeholder = { Text("Search bank") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                )
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    filteredBanks.forEach { bank ->
                        val bankCode = bank.code.toIntOrNull() ?: 0
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canPay) {
                                    showAllBanksSheet = false
                                    triggerPay(PaymentMethodRequest.NetBanking(bankCode, bank.displayName))
                                }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.AccountBalance, null, Modifier.size(22.dp))
                            Text(
                                bank.displayName,
                                Modifier.weight(1f).padding(horizontal = 12.dp),
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }

    // Inline offers sheet
    if (showOffersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOffersSheet = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            Column(
                Modifier.fillMaxHeight(0.75f).padding(horizontal = gap).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeading("Available offers") { showOffersSheet = false }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (offersState.loading && offersState.items.isEmpty()) {
                        Loading(2)
                    } else if (offersState.items.isEmpty()) {
                        Note("No active coupon offers available right now.")
                    } else {
                        offersState.items.forEach { offer ->
                            Surface(
                                shape = curves,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        StatusPill(offer.code, colors.primaryContainer, colors.primary)
                                        Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Note(offer.subtitle)
                                    }
                                    TextButton(
                                        onClick = {
                                            showOffersSheet = false
                                            vm.options(coupon = offer.code)
                                            vm.applyOffer(offer.code)
                                        }
                                    ) {
                                        Text("Apply", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Booking / Trip / Cancellation / Passenger details sheets from quick pills
    infoSheet?.let { mode ->
        ModalBottomSheet(
            onDismissRequest = { infoSheet = null },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (mode) {
                    "booking", "trip" -> {
                        SheetHeading(if (mode == "booking") "Booking details" else "Trip info") {
                            infoSheet = null
                        }
                        Title(s.bus?.CompanyName.orEmpty())
                        Note("${s.selected.size} seat(s) • ${s.bus?.BusTypeName.orEmpty()}")
                        HorizontalDivider(color = colors.outlineVariant)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.pickup?.PickupTime.orEmpty().clockTime(), fontWeight = FontWeight.Bold)
                                Text(s.pickup?.PickupName.orEmpty(), fontWeight = FontWeight.Medium)
                                if (!s.pickup?.Address.isNullOrBlank()) Note(s.pickup.Address)
                            }
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(horizontal = 8.dp))
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(s.drop?.DropoffTime.orEmpty().clockTime(), fontWeight = FontWeight.Bold)
                                Text(s.drop?.DropoffName.orEmpty(), fontWeight = FontWeight.Medium)
                                if (!s.drop?.Address.isNullOrBlank()) Note(s.drop.Address)
                            }
                        }
                    }
                    "cancel" -> {
                        SheetHeading("Cancellation policy") { infoSheet = null }
                        val slabs = runCatching { s.chart?.CancellationPolicy?.jsonArray }.getOrNull().orEmpty()
                        if (slabs.isEmpty()) {
                            Text("Cancellation policy is verified live from the bus operator.")
                        } else {
                            slabs.forEach { elem ->
                                val obj = runCatching { elem.jsonObject }.getOrNull()
                                val mins = obj?.get("Mins")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                                val pct = obj?.get("Pct")?.jsonPrimitive?.contentOrNull
                                val amt = obj?.get("Amt")?.jsonPrimitive?.contentOrNull
                                val whenText =
                                    if (mins != null && mins > 0) "${mins / 60}h+ before departure"
                                    else "Before departure"
                                val charge = pct?.let { "$it% fee" } ?: amt?.let { "₹$it fee" } ?: "As per operator"
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(whenText, fontSize = 14.sp)
                                    Text(charge, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                    "pax" -> {
                        SheetHeading("Passenger info") { infoSheet = null }
                        s.selected.forEach { seat ->
                            val r = s.riders[seat.seat_no] ?: Rider()
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, fontWeight = FontWeight.SemiBold)
                                    Note("${r.gender} • ${r.age} years")
                                }
                                StatusPill("Seat ${seat.seat_no}", extras.subtleSurface, colors.onSurface)
                            }
                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                        }
                        Note("Contact: +91 ${s.phone}  •  ${s.email}")
                        if (s.hasGst && s.gstNumber.isNotBlank()) {
                            Note("GSTIN: ${s.gstNumber} ${s.gstCompany}".trim())
                        }
                    }
                }
            }
        }
    }

    if (showWalletDetails) {
        ModalBottomSheet(
            onDismissRequest = { showWalletDetails = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeading("AiBus Wallet") { showWalletDetails = false }
                Text(
                    "Available balance: ${s.walletBalanceNumeric.rupeesBreakup()}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Note("Wallet balance covers up to the full payable fare. Any remaining amount can be paid securely using Cashfree.")
                Action("Got it") { showWalletDetails = false }
            }
        }
    }
}
