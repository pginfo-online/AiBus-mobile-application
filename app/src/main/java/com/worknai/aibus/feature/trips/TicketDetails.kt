package com.worknai.aibus.feature.trips

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.payment.UpiQrCodec
import com.worknai.aibus.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Ticket(s: State, vm: TravelViewModel) {
    val t = s.trip
    if (t == null) {
        Column(Modifier.fillMaxSize().background(colors.background).padding(gap)) {
            if (s.busy) TicketPlaceholder() else Action("Check booking") { vm.details() }
        }
        return
    }
    var waiting by remember(t.id) { mutableStateOf(t.awaitingOperator) }
    LaunchedEffect(t.id, t.awaitingOperator) {
        waiting = t.awaitingOperator
        if (t.awaitingOperator) {
            delay(12000)
            waiting = false
        }
    }
    if (waiting && t.awaitingOperator && !s.cached && s.message == null) {
        Column(
            Modifier.fillMaxSize().background(colors.surface).padding(gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(
                Modifier.size(140.dp),
                strokeWidth = 10.dp,
                color = colors.primary,
                trackColor = colors.primaryContainer,
            )
            Spacer(Modifier.height(34.dp))
            Title("Confirming your booking…")
            Spacer(Modifier.height(6.dp))
            Note("We’ve received your payment")
        }
        return
    }

    var section by rememberSaveable(t.id) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        if (s.busy && s.cached) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Surface(color = colors.surface, shadowElevation = 1.dp) {
            PrimaryTabRow(
                selectedTabIndex = section,
                containerColor = colors.surface,
                contentColor = colors.primary,
            ) {
                listOf("Ticket", "Updates", "Boarding").forEachIndexed { index, label ->
                    Tab(
                        selected = section == index,
                        onClick = { section = index },
                        text = {
                            Text(
                                label,
                                fontWeight = if (section == index) FontWeight.Bold else FontWeight.Medium,
                                color = if (section == index) colors.primary else colors.onSurface,
                            )
                        },
                    )
                }
            }
        }
        when (section) {
            0 -> TicketBody(t, s, vm)
            1 -> UpdatesTab(t, s, vm)
            else -> BoardingTab(t)
        }
    }

    val activeQr = s.upiQr?.takeIf { it.bookingId == t.id }
    if (activeQr != null) {
        UpiQrPaymentBottomSheet(
            qrState = activeQr,
            busy = s.busy,
            onDismiss = vm::dismissQr,
            onCheckStatus = vm::verifyQrNow,
            onRetryQr = { vm.resumePayment(PaymentMethodRequest.UpiQrCode) },
            onSwitchToCheckout = {
                vm.dismissQr()
                vm.resumePayment(PaymentMethodRequest.AllCashfreeCheckout)
            },
        )
    }
}

@Composable
private fun TicketPlaceholder() {
    Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Loading(3)
    }
}

@Composable
private fun UpdatesTab(t: Trip, s: State, vm: TravelViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel {
            Title(t.operatorName)
            StatusPill(
                t.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                colors.primaryContainer,
                colors.primary,
            )
            if (s.cached) Note("Saved copy • Refresh online for current status")
            if (t.status == "CONFIRMED") {
                Note("Live vehicle tracking is not available for this service.")
            }
            Action("Refresh status", !s.busy) { vm.details() }
        }
        if (t.refunds.isNotEmpty() || t.cancellations.isNotEmpty() || t.status == "CANCELLATION_REQUESTED") {
            RefundTrackerCard(t)
        }
        FareBreakupCard(t)
    }
}

@Composable
private fun BoardingTab(t: Trip) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel {
            BoardingDetails(t)
        }
        Panel {
            Title("Dropping point")
            Text(t.dropoffLocation.ifBlank { t.toCityName }, fontWeight = FontWeight.Medium)
            Text("${t.toCityName} • ${t.dropoffTime.clockTime()}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicketBody(t: Trip, s: State, vm: TravelViewModel) {
    val confirmed = t.status == "CONFIRMED"
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (s.cached) {
            Note("Saved copy • Refresh for current ticket and refund details.")
        } else if (t.needsUpdates) {
            Surface(shape = curves, color = extras.warningSoft) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        when {
                            t.status == "PAYMENT_PENDING" ->
                                "Checking payment automatically. If debited, wait for confirmation before paying again."
                            t.awaitingOperator ->
                                "Payment received. Waiting for the operator to confirm your seats."
                            t.status == "CANCELLATION_REQUESTED" ->
                                "Cancellation requested. Wait for the operator before making another booking."
                            t.status == "REFUND_PENDING" ->
                                "Refund in progress. Check the amount and destination below."
                            else -> "Checking for updates automatically…"
                        },
                        fontSize = 13.sp,
                        color = colors.onSurface,
                    )
                }
            }
        }

        AnimatedVisibility(
            visibleState = remember(t.id) {
                androidx.compose.animation.core.MutableTransitionState(false).apply {
                    targetState = true
                }
            },
            enter = fadeIn() + slideInVertically { it / 12 },
        ) {
            JourneyCard(t, s, vm)
        }

        // Offer Savings Highlight Card
        val savedAmt = t.discountAmount?.content?.toDoubleOrNull() ?: 0.0
        if (savedAmt > 0.0) {
            Surface(
                shape = curves,
                color = extras.successSoft,
                border = BorderStroke(1.dp, extras.success.copy(alpha = 0.3f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.LocalOffer, null, Modifier.size(20.dp), tint = extras.success)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "You saved ${savedAmt.rupees()}${t.couponCode?.let { " with $it" } ?: ""} on this booking",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = extras.success,
                    )
                }
            }
        }

        if (confirmed && !s.cached && t.journeyDate.take(10) >= today().toString()) {
            AddTripToCalendar(t)
        }

        if (t.refunds.isNotEmpty() || t.cancellations.isNotEmpty() || t.status == "CANCELLATION_REQUESTED") {
            RefundTrackerCard(t)
        }

        FareBreakupCard(t)

        if (t.status == "HOLD_EXPIRED") {
            Note("The seat hold expired. Check any debit before booking again.")
        }
        if (t.status == "PAYMENT_FAILED") {
            Note(
                "Payment failed. No ticket was issued. Check any debit with your bank before booking again."
            )
        }
        if (t.status == "BOOKING_FAILED") {
            Note(
                "The operator could not confirm your ticket. Check refund details or contact booking help."
            )
        }

        if (t.status == "HELD" && t.payments.isEmpty() && !s.cached) {
            Note("Your seats are held. Continue to start payment for this booking.")
            Action("Continue to Cashfree", !s.busy) { vm.startHeldPayment() }
            OutlinedButton(
                onClick = { vm.startHeldPayment(PaymentMethodRequest.UpiQrCode) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Icon(Icons.Outlined.QrCode2, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pay via UPI QR Code", fontWeight = FontWeight.Bold)
            }
        }

        if (t.id == s.resumableId && !s.cached && !s.uncertain) {
            OutlinedButton(
                onClick = { vm.resumePayment(PaymentMethodRequest.AllCashfreeCheckout) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Text("Resume original payment", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { vm.resumePayment(PaymentMethodRequest.UpiQrCode) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Icon(Icons.Outlined.QrCode2, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pay via UPI QR Code", fontWeight = FontWeight.Bold)
            }
        }

        Action("Check latest status", !s.busy) { vm.details() }

        if (!t.needsUpdates && t.fromCityId != null && t.toCityId != null) {
            OutlinedButton(
                onClick = { vm.rebook(t) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Text("Book this route again", fontWeight = FontWeight.SemiBold)
            }
        }

        if (confirmed && !s.cached && t.journeyDate.take(10) >= today().toString()) {
            OutlinedButton(
                onClick = vm::quote,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy && !s.uncertain,
            ) {
                Text("Review cancellation", fontWeight = FontWeight.SemiBold)
            }
        }

        // RedBus-style Customer Care Help Card (02g_booking_detail_scroll.png)
        Surface(
            shape = curves,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            shadowElevation = 1.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SupportAgentAvatar()
                Text(
                    "Need help with ticket details?",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Note("24×7 support · Quick resolution")
                Surface(
                    onClick = { vm.go(Page.Help) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.SupportAgent, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Booking help", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }
                }
            }
        }
    }

    var refundToWallet by rememberSaveable(t.id) { mutableStateOf(false) }
    s.quote?.let { q ->
        val seatsSummary = t.seats.joinToString(", ") { it.seatNo }
        ModalBottomSheet(
            onDismissRequest = { if (!s.busy && !s.writing) vm.clear() },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            Column(
                Modifier.navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeading(if (q.IsCancellable) "Cancel entire ticket?" else "Cancellation unavailable") {
                    if (!s.busy && !s.writing) vm.clear()
                }
                if (q.IsCancellable) {
                    if (seatsSummary.isNotBlank()) {
                        Note("All seats on this ticket ($seatsSummary) will be cancelled.")
                    }
                    Surface(
                        shape = curves,
                        color = extras.subtleSurface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Note("Amount paid")
                                Text("₹${t.totalFare.content}", fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Note("Cancellation fee")
                                Text("-${q.CancellationCharge.rupees()}", color = colors.error, fontWeight = FontWeight.SemiBold)
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Estimated refund", fontWeight = FontWeight.Bold)
                                Text(q.RefundAmount.rupees(), fontWeight = FontWeight.ExtraBold, color = extras.success, fontSize = 17.sp)
                            }
                        }
                    }
                    if (s.signed) {
                        Surface(
                            onClick = { refundToWallet = !refundToWallet },
                            shape = curves,
                            color = colors.surface,
                            border = BorderStroke(1.dp, if (refundToWallet) colors.primary else colors.outlineVariant),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(refundToWallet, { refundToWallet = it })
                                Column(Modifier.weight(1f)) {
                                    Text("Instant refund to AiBus Wallet", fontWeight = FontWeight.SemiBold)
                                    Note("Available immediately for your next bus booking")
                                }
                            }
                        }
                    } else {
                        Note("Refund will be returned to the original payment source.")
                    }
                    Action(
                        "Cancel ticket",
                        !s.busy && !s.writing,
                    ) {
                        vm.cancel(refundToWallet = refundToWallet && s.signed)
                    }
                    OutlinedButton(
                        onClick = vm::clear,
                        enabled = !s.busy && !s.writing,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text("Keep booking", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text("This operator is not offering cancellation for this ticket.")
                    Action("Keep booking") { vm.clear() }
                }
            }
        }
    }
}

@Composable
private fun RefundTrackerCard(t: Trip) {
    val allRefundCompleted = t.refunds.isNotEmpty() && t.refunds.all { it.status == "COMPLETED" }
    val hasInitiatedRefund = t.refunds.isNotEmpty()
    val operatorDone = t.isCancelled || t.status == "REFUNDED"
    val steps =
        listOf(
            "Cancellation requested" to true,
            "Confirmed with operator" to operatorDone,
            "Refund initiated" to hasInitiatedRefund,
            "Refund completed" to allRefundCompleted,
        )

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AccountBalanceWallet, null, tint = colors.primary)
            Spacer(Modifier.width(10.dp))
            Title("Cancellation & refund status")
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEach { (label, done) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        null,
                        Modifier.size(17.dp),
                        tint = if (done) extras.success else colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        label,
                        fontSize = 13.5.sp,
                        fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (done) colors.onSurface else colors.onSurfaceVariant,
                    )
                }
            }
        }
        t.refunds.forEach { refund ->
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.7f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Refund ₹${refund.amount.content}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        listOfNotNull(
                                refund.status.replace('_', ' '),
                                refund.destination?.lowercase()?.replace('_', ' '),
                            )
                            .joinToString(" • "),
                        fontSize = 12.5.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
                StatusPill(
                    refund.status,
                    if (refund.status == "COMPLETED") extras.successSoft else extras.warningSoft,
                    if (refund.status == "COMPLETED") extras.success else extras.warning,
                )
            }
        }
    }
}

@Composable
private fun FareBreakupCard(t: Trip) {
    var expanded by rememberSaveable(t.id) { mutableStateOf(false) }
    val base = t.baseFare?.content?.toDoubleOrNull()
    val tax = t.serviceTax?.content?.toDoubleOrNull()
    val discount = t.discountAmount?.content?.toDoubleOrNull() ?: 0.0
    val walletUsed = t.walletAmount?.content?.toDoubleOrNull() ?: 0.0
    val totalPaid = t.totalFare.content.toDoubleOrNull()

    Panel {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Title("Fare breakup")
                Note("Booking #${t.bookingNumber}")
            }
            Text("₹${t.totalFare.content}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Spacer(Modifier.width(4.dp))
            Icon(
                if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                "Toggle fare breakup",
            )
        }
        AnimatedVisibility(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = colors.outlineVariant)
                if (base != null && base > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Base fare")
                        Text(base.rupees(), fontSize = 13.5.sp)
                    }
                }
                if (tax != null && tax > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Taxes & fees")
                        Text(tax.rupees(), fontSize = 13.5.sp)
                    }
                }
                if (discount > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Offer discount${t.couponCode?.let { " ($it)" } ?: ""}",
                            color = extras.success,
                            fontSize = 13.5.sp,
                        )
                        Text("-${discount.rupees()}", color = extras.success, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
                if (walletUsed > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Wallet applied")
                        Text("-${walletUsed.rupees()}", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    }
                }
                if (totalPaid != null) {
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Payable total", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(totalPaid.rupees(), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpiQrPaymentBottomSheet(
    qrState: ActiveUpiQrState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onCheckStatus: () -> Unit,
    onRetryQr: () -> Unit,
    onSwitchToCheckout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bitmap = remember(qrState.qrData) {
        qrState.qrData?.let { UpiQrCodec.decodeBitmap(it) }
    }
    var shareError by remember(qrState.qrData) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = gap)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.QrCode2, null, Modifier.size(22.dp), tint = colors.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Scan & Pay via UPI QR",
                    Modifier.weight(1f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Close")
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceVariant.copy(alpha = 0.55f),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Note("Locked payable amount")
                        Text(
                            qrState.amount.rupees(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    StatusPill("Dynamic UPI QR", colors.primaryContainer, colors.primary)
                }
            }

            when {
                qrState.loading -> {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = colors.primary)
                        Note("Generating Cashfree UPI QR code…")
                    }
                }
                qrState.error != null -> {
                    Surface(shape = curves, color = colors.errorContainer) {
                        Text(
                            qrState.error,
                            Modifier.fillMaxWidth().padding(14.dp),
                            color = colors.onErrorContainer,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onRetryQr,
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                            enabled = !busy,
                        ) {
                            Text("Retry QR")
                        }
                        Button(
                            onClick = onSwitchToCheckout,
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                            enabled = !busy,
                        ) {
                            Text("Cashfree Checkout")
                        }
                    }
                }
                bitmap != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Cashfree UPI QR Code for ${qrState.amount.rupees()}",
                                modifier = Modifier.size(220.dp),
                            )
                            Text(
                                "Scan with GPay, PhonePe, Paytm or any UPI app",
                                color = Color(0xFF475569),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Note("Waiting for automatic UPI confirmation • Order ${qrState.orderId}")

                    shareError?.let { msg ->
                        Text(msg, color = colors.error, fontSize = 12.5.sp)
                    }

                    Action("I've paid — Check status", !busy) {
                        onCheckStatus()
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    shareError = null
                                    val uri = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val file = UpiQrCodec.writeSharePng(context, qrState.orderId, bitmap)
                                            FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.tickets",
                                                file,
                                            )
                                        }.getOrNull()
                                    }
                                    if (uri == null) {
                                        shareError = "Could not prepare QR image for sharing."
                                        return@launch
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "AiBus UPI QR payment of ${qrState.amount.rupees()} (Order ${qrState.orderId})",
                                        )
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, "Share or pay via UPI app")
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                        ) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share QR")
                        }
                        OutlinedButton(
                            onClick = onSwitchToCheckout,
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                            enabled = !busy,
                        ) {
                            Text("Other methods")
                        }
                    }
                }
                else -> {
                    Note("Could not render UPI QR code image.")
                    Action("Switch to Cashfree Checkout", !busy) {
                        onSwitchToCheckout()
                    }
                }
            }
        }
    }
}
