package com.worknai.aibus.feature.trips

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import kotlinx.coroutines.delay

@Composable
fun Account(s: State, vm: TravelViewModel, mode: String) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var mobile by rememberSaveable { mutableStateOf(true) }
    var id by rememberSaveable { mutableStateOf("") }
    var secret by rememberSaveable { mutableStateOf("") }
    var resendCycle by rememberSaveable { mutableIntStateOf(0) }
    var cooldown by
        rememberSaveable(s.otpPhone, resendCycle) {
            mutableIntStateOf(if (s.otpPhone != null) s.otpCooldownSeconds.coerceAtLeast(30) else 0)
        }
    LaunchedEffect(s.otpPhone, resendCycle) {
        while (cooldown > 0) {
            delay(1000)
            cooldown = (cooldown - 1).coerceAtLeast(0)
        }
    }
    val launchPhoneHint = rememberPhoneNumberHintLauncher { picked ->
        id = picked
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    SmsOtpAutofillEffect(active = !s.signed && s.otpPhone != null) { code ->
        val phone = s.otpPhone ?: return@SmsOtpAutofillEffect
        secret = code
        if (!s.busy && code.length in 4..6) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.login(phone, code, true)
            secret = ""
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Panel {
            when {
                s.signed -> AccountMenu(s, vm)
                s.otpPhone != null -> {
                    Title("Enter your OTP")
                    Text("Sent to +91 ${s.otpPhone}")
                    s.testCode?.let { Note("Local test mode • $it") }
                    Field(
                        "One-time password",
                        secret,
                        KeyboardType.NumberPassword,
                        contentType = ContentType.SmsOtpCode,
                        imeAction = ImeAction.Done,
                        onImeAction = {
                            if (!s.busy && secret.length in 4..6) {
                                vm.login(s.otpPhone, secret, true)
                                secret = ""
                            }
                        },
                    ) { raw ->
                        val prevLen = secret.length
                        val next = normalizeOtp(raw)
                        secret = next
                        // Auto-submit when a full 6-digit OTP is pasted or autofilled at once
                        if (next.length == 6 && prevLen <= 1 && !s.busy) {
                            vm.login(s.otpPhone, next, true)
                            secret = ""
                        }
                    }
                    Action("Verify OTP", !s.busy && secret.length in 4..6) {
                        vm.login(s.otpPhone, secret, true)
                        secret = ""
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(
                            {
                                vm.send(s.otpPhone, getSmsRetrieverHash(context))
                                resendCycle++
                            },
                            enabled = !s.busy && cooldown <= 0,
                        ) {
                            Text(if (cooldown > 0) "Resend in ${cooldown}s" else "Resend OTP")
                        }
                        TextButton(
                            {
                                vm.editPhone()
                                secret = ""
                            },
                            enabled = !s.busy,
                        ) {
                            Text("Change number")
                        }
                    }
                }
                else -> {
                    Title("Sign in to AiBus")
                    Note("Access your bookings and wallet across devices.")
                    if (mobile)
                        Field(
                            "+91   Mobile number",
                            id,
                            KeyboardType.Phone,
                            contentType = ContentType.PhoneNumberNational,
                            imeAction = ImeAction.Done,
                            trailingIcon = {
                                IconButton(onClick = launchPhoneHint, enabled = !s.busy) {
                                    Icon(
                                        Icons.Outlined.ContactPhone,
                                        "Choose phone number from device",
                                    )
                                }
                            },
                            onImeAction = {
                                if (!s.busy && id.matches(Regex("[6-9][0-9]{9}"))) {
                                    vm.send(id, getSmsRetrieverHash(context))
                                }
                            },
                        ) {
                            id = normalizeIndianPhone(it)
                        }
                    else {
                        Field(
                            "Email",
                            id,
                            KeyboardType.Email,
                            contentType = ContentType.EmailAddress,
                            imeAction = ImeAction.Next,
                        ) {
                            id = it.trim()
                        }
                        Field(
                            "Password",
                            secret,
                            KeyboardType.Password,
                            contentType = ContentType.Password,
                            imeAction = ImeAction.Done,
                            onImeAction = {
                                if (!s.busy && id.contains('@') && secret.isNotBlank()) {
                                    vm.login(id, secret, false)
                                    secret = ""
                                }
                            },
                        ) {
                            secret = it
                        }
                    }
                    Action(
                        if (mobile) "Get OTP" else "Sign in",
                        !s.busy &&
                            if (mobile) id.matches(Regex("[6-9][0-9]{9}"))
                            else id.contains('@') && secret.isNotBlank(),
                    ) {
                        if (mobile) vm.send(id, getSmsRetrieverHash(context))
                        else vm.login(id, secret, false)
                        secret = ""
                    }
                    TextButton(
                        {
                            mobile = !mobile
                            id = ""
                            secret = ""
                        },
                        enabled = !s.busy,
                    ) {
                        Text(if (mobile) "Use email instead" else "Use mobile instead")
                    }
                }
            }
        }
        Panel {
            Title("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("System", "Light", "Dark").forEach {
                    FilterChip(mode == it, { vm.mode(it) }, { Text(it) })
                }
            }
        }
    }
}

@Composable
fun Ticket(s: State, vm: TravelViewModel) {
    val t = s.trip
    if (t == null) {
        if (s.busy) TicketPlaceholder() else Action("Check booking") { vm.details() }
        return
    }
    var waiting by remember(t.id) { mutableStateOf(true) }
    LaunchedEffect(t.id, t.awaitingOperator) {
        waiting = t.awaitingOperator
        delay(12000)
        waiting = false
    }
    if (waiting && t.awaitingOperator && !s.cached && s.message == null) {
        Column(
            Modifier.fillMaxSize().background(colors.surface).padding(gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(
                Modifier.size(152.dp),
                strokeWidth = 10.dp,
                trackColor = colors.primaryContainer,
            )
            Spacer(Modifier.height(38.dp))
            Title("Confirming your booking…")
            Text("We’ve received your payment")
        }
        return
    }
    if (s.busy && s.cached) {
        TicketPlaceholder()
        return
    }
    var section by rememberSaveable(t.id) { mutableIntStateOf(0) }
    Column {
        PrimaryTabRow(selectedTabIndex = section) {
            listOf("Ticket", "Updates", "Boarding").forEachIndexed { index, label ->
                Tab(selected = section == index, onClick = { section = index }, text = { Text(label) })
            }
        }
        if (section != 0) {
            key(section) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(gap)) {
                    Panel {
                        if (section == 2) BoardingDetails(t)
                        else {
                            Title(t.operatorName)
                            Text(t.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
                            if (s.cached) Note("Saved copy • Refresh online for current status")
                            if (t.status == "CONFIRMED") Note("Live vehicle location is unavailable for this booking.")
                            t.refunds.forEach { Text("Refund ₹${it.amount.content} • ${it.status}") }
                            Action("Refresh status", !s.busy) { vm.details() }
                        }
                    }
                }
            }
        } else TicketBody(t, s, vm)
    }
}

@Composable
private fun TicketPlaceholder() {
    Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Surface(shape = curves, color = colors.surface) {
            Column {
                Spacer(Modifier.fillMaxWidth().height(138.dp).background(colors.primaryContainer))
                repeat(3) {
                    Spacer(Modifier.padding(gap).fillMaxWidth(if (it == 0) .7f else .4f)
                        .height(18.dp).background(colors.surfaceVariant, CircleShape))
                }
            }
        }
        repeat(3) { Spacer(Modifier.fillMaxWidth().height(64.dp).background(colors.surfaceVariant, curves)) }
    }
}

@Composable
private fun TicketBody(t: Trip, s: State, vm: TravelViewModel) {
    val confirmed = t.status == "CONFIRMED"
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (t.needsUpdates) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Note(
                when {
                    t.status == "PAYMENT_PENDING" ->
                        "Checking payment automatically. If debited, wait for confirmation before paying again."
                    t.awaitingOperator ->
                        "Payment received. Waiting for the operator to confirm your seats."
                    else -> "Checking for updates automatically…"
                }
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visibleState = remember(t.id) {
                androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true }
            },
            enter = fadeIn() + slideInVertically { it / 12 },
        ) { JourneyCard(t, s, vm) }
        if (confirmed && !s.cached && t.journeyDate.take(10) >= today().toString())
            AddTripToCalendar(t)
        t.refunds.forEach {
            Panel {
                Title("Refund   ₹${it.amount.content}")
                Text(
                    it.status.replace('_', ' ') +
                        "  •  " +
                        it.destination.orEmpty().lowercase().replace('_', ' ')
                )
            }
        }
        if (t.status == "HOLD_EXPIRED")
            Note("The seat hold expired. Check any debit before booking again.")
        if (t.status == "PAYMENT_FAILED")
            Note(
                "Payment failed. No ticket was issued. Check any debit with your bank before booking again."
            )
        if (t.status == "BOOKING_FAILED")
            Note(
                "The operator could not confirm your ticket. Check refund details or contact booking help."
            )
        if (t.id == s.resumableId && !s.cached && !s.uncertain)
            OutlinedButton(vm::resumePayment, Modifier.fillMaxWidth(), enabled = !s.busy) {
                Text("Resume original payment")
            }
        Action("Check latest status", !s.busy) { vm.details() }
        if (!t.needsUpdates && t.fromCityId != null && t.toCityId != null)
            OutlinedButton({ vm.rebook(t) }, Modifier.fillMaxWidth(), enabled = !s.busy) {
                Text("Book this route again")
            }
        if (confirmed && !s.cached && t.journeyDate.take(10) >= today().toString())
            OutlinedButton(vm::quote, Modifier.fillMaxWidth(), enabled = !s.busy && !s.uncertain) {
                Text("Review cancellation")
            }
        TextButton({ vm.go(Page.Help) }) { Text("Booking help") }
    }
    var refundToWallet by rememberSaveable(t.id) { mutableStateOf(false) }
    s.quote?.let { q ->
        val seatsSummary = t.seats.joinToString(", ") { it.seatNo }
        AlertDialog(
            { if (!s.busy && !s.writing) vm.clear() },
            title = {
                Title(if (q.IsCancellable) "Cancel entire ticket?" else "Cancellation unavailable")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.IsCancellable) {
                        if (seatsSummary.isNotBlank()) {
                            Text("All seats on this ticket ($seatsSummary) will be cancelled.")
                        }
                        Text(
                            "Cancellation fee: ${q.CancellationCharge.rupees()}\n" +
                                "Estimated refund: ${q.RefundAmount.rupees()}"
                        )
                        if (s.signed) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(refundToWallet, { refundToWallet = it })
                                Text("Instant refund to AiBus Wallet")
                            }
                        } else {
                            Note("Refund will be returned to the original payment source.")
                        }
                    } else {
                        Text("This operator is not offering cancellation for this ticket.")
                    }
                }
            },
            confirmButton = {
                if (q.IsCancellable)
                    TextButton(
                        { vm.cancel(refundToWallet = refundToWallet && s.signed) },
                        enabled = !s.busy && !s.writing,
                    ) {
                        Text("Cancel ticket")
                    }
            },
            dismissButton = {
                TextButton(vm::clear, enabled = !s.busy && !s.writing) { Text("Keep booking") }
            },
        )
    }
}

@Composable
fun Help(vm: TravelViewModel) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Panel {
            Title("Paid but waiting for a ticket?")
            Text(
                "Open the booking and check its latest status. Keep your payment reference and avoid paying again while confirmation is pending."
            )
        }
        Panel {
            Title("Cancellations and refunds")
            Text(
                "Open a confirmed trip and review the operator’s fee and refund quote before cancelling. Refund status updates automatically on the ticket."
            )
        }
        Panel {
            Title("Can’t find a trip?")
            Text(
                "Use the account you booked with. Guest trips are available when signed out on the original device."
            )
        }
        Action("View bookings") { vm.go(Page.Trips) }
    }
}
