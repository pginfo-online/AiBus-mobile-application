package com.worknai.aibus.feature.trips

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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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
    var secret by remember(mobile, s.otpPhone, s.signed) { mutableStateOf("") }
    var cooldown by remember(s.otpRetryAt) { mutableIntStateOf(0) }
    LaunchedEffect(s.otpRetryAt) {
        do {
            val remaining = s.otpRetryAt - android.os.SystemClock.elapsedRealtime()
            cooldown = ((remaining.coerceAtLeast(0) + 999) / 1000).toInt()
            if (cooldown > 0) delay(remaining.coerceAtMost(1000))
        } while (cooldown > 0)
    }
    val launchPhoneHint = rememberPhoneNumberHintLauncher { picked ->
        id = picked
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val appHash = remember(context) { getSmsRetrieverHash(context) }
    SmsOtpAutofillEffect(
        active = mobile && !s.signed && s.otpPhone != null,
        preferRetriever = appHash != null,
    ) { code ->
        val phone = s.otpPhone ?: return@SmsOtpAutofillEffect
        secret = code
        if (!s.busy && code.length in 4..6) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.login(phone, code, true)
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (s.signed) {
            AccountMenu(s, vm)
        } else {
            Panel {
                when {
                    s.otpPhone != null -> {
                        Title("Enter your OTP")
                        Text("Sent to +91 ${s.otpPhone}")
                        s.testCode?.let { Note("Local test mode • $it") }
                        Field(
                            "One-time password",
                            secret,
                            KeyboardType.Number,
                            contentType = ContentType.SmsOtpCode,
                            imeAction = ImeAction.Done,
                            onImeAction = {
                                if (!s.busy && secret.length in 4..6) {
                                    vm.login(s.otpPhone, secret, true)
                                }
                            },
                        ) { raw ->
                            val prevLen = secret.length
                            val next = normalizeOtp(raw)
                            secret = next
                            if (next.length == 6 && prevLen <= 1 && !s.busy) {
                                vm.login(s.otpPhone, next, true)
                            }
                        }
                        Action("Verify OTP", !s.busy && secret.length in 4..6) {
                            vm.login(s.otpPhone, secret, true)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(
                                {
                                    vm.send(s.otpPhone, appHash)
                                    secret = ""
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Brand(42.dp)
                            Column(Modifier.padding(start = 12.dp)) {
                                Title("Sign in to AiBus")
                                Note("Access your bookings and wallet across devices.")
                            }
                        }
                        if (mobile) {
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
                                        vm.send(id, appHash)
                                    }
                                },
                            ) {
                                id = normalizeIndianPhone(it)
                            }
                        } else {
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
                            if (mobile) vm.send(id, appHash)
                            else {
                                vm.login(id, secret, false)
                                secret = ""
                            }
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
        }
        Panel {
            Title("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("System", "Light", "Dark").forEach {
                    FilterChip(
                        selected = mode == it,
                        onClick = { vm.mode(it) },
                        label = { Text(it) },
                        shape = CircleShape,
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.primary,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
fun Ticket(s: State, vm: TravelViewModel) {
    val t = s.trip
    if (t == null) {
        Column(Modifier.fillMaxSize().background(colors.background).padding(gap)) {
            if (s.busy) TicketPlaceholder() else Action("Check booking") { vm.details() }
        }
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
    if (s.busy && s.cached) {
        TicketPlaceholder()
        return
    }
    var section by rememberSaveable(t.id) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        Surface(color = colors.surface, shadowElevation = 1.dp) {
            PrimaryTabRow(selectedTabIndex = section, containerColor = colors.surface) {
                listOf("Ticket", "Updates", "Boarding").forEachIndexed { index, label ->
                    Tab(
                        selected = section == index,
                        onClick = { section = index },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) },
                    )
                }
            }
        }
        if (section != 0) {
            key(section) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(gap)) {
                    Panel {
                        if (section == 2) BoardingDetails(t)
                        else {
                            Title(t.operatorName)
                            Text(
                                t.status.lowercase().replace('_', ' ').replaceFirstChar {
                                    it.uppercase()
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (s.cached) Note("Saved copy • Refresh online for current status")
                            if (t.status == "CONFIRMED") {
                                Note("Live vehicle location is unavailable for this booking.")
                            }
                            t.refunds.forEach { Text("Refund ₹${it.amount.content} • ${it.status}") }
                            Action("Refresh status", !s.busy) { vm.details() }
                        }
                    }
                }
            }
        } else {
            TicketBody(t, s, vm)
        }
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
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        if (confirmed && !s.cached && t.journeyDate.take(10) >= today().toString()) {
            AddTripToCalendar(t)
        }
        t.refunds.forEach {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccountBalanceWallet, null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Title("Refund   ₹${it.amount.content}")
                }
                Text(
                    it.status.replace('_', ' ') +
                        "  •  " +
                        it.destination.orEmpty().lowercase().replace('_', ' ')
                )
            }
        }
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
        if (t.id == s.resumableId && !s.cached && !s.uncertain) {
            OutlinedButton(
                onClick = vm::resumePayment,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Text("Resume original payment", fontWeight = FontWeight.Bold)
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
        TextButton({ vm.go(Page.Help) }, Modifier.align(Alignment.CenterHorizontally)) {
            Text("Booking help")
        }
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
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                if (q.IsCancellable) {
                    TextButton(
                        { vm.cancel(refundToWallet = refundToWallet && s.signed) },
                        enabled = !s.busy && !s.writing,
                    ) {
                        Text("Cancel ticket")
                    }
                }
            },
            dismissButton = {
                TextButton(vm::clear, enabled = !s.busy && !s.writing) { Text("Keep booking") }
            },
        )
    }
}

@Composable
fun Help(s: State, vm: TravelViewModel) {
    var compose by rememberSaveable(s.signed) { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("BOOKING") }
    var email by remember(s.signed) { mutableStateOf("") }
    val thread = s.thread
    var message by remember(thread?.id, thread?.replies?.size, s.receipt) { mutableStateOf("") }
    val writing = compose || thread != null
    fun close() {
        compose = false
        message = ""
        email = ""
        vm.closeRequest()
    }
    androidx.activity.compose.BackHandler(writing && !s.busy) { close() }

    Column(
        Modifier.fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (writing) {
            TextButton({ close() }, enabled = !s.busy) { Text("Back to help") }
            if (s.receipt != null) {
                Panel {
                    Title("Request received")
                    Text(s.receipt, fontWeight = FontWeight.Bold)
                    Note("Keep this reference for follow-up.")
                    Action("Done") { close() }
                }
                return@Column
            }
            if (thread != null) {
                Panel {
                    Title(thread.subject)
                    Note("${thread.ticketNumber} • ${thread.status}")
                    Text(thread.description)
                    thread.replies.forEach {
                        HorizontalDivider(color = colors.outlineVariant)
                        Note(if (it.authorType == "CUSTOMER") "You" else "AiBus support")
                        Text(it.message)
                    }
                }
                if (thread.status == "CLOSED") return@Column
            }
            Panel {
                if (thread == null) {
                    Title("What do you need help with?")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("BOOKING", "PAYMENT", "REFUND", "CANCELLATION", "ACCOUNT", "OTHER")
                            .forEach { item ->
                                FilterChip(
                                    selected = category == item,
                                    onClick = { category = item },
                                    label = {
                                        Text(
                                            item.lowercase().replaceFirstChar { it.uppercase() }
                                        )
                                    },
                                    shape = CircleShape,
                                )
                            }
                    }
                    if (!s.signed) {
                        Field("Contact email", email, KeyboardType.Email) {
                            email = it.trim().take(254)
                        }
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(2000) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !s.busy,
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text(if (thread == null) "Describe the issue" else "Your reply") },
                    supportingText = { Text("${message.length} / 2000") },
                )
                Note(
                    "Include your booking reference if relevant. Never share OTPs, passwords or card numbers."
                )
                Action(
                    if (thread == null) "Send request" else "Send reply",
                    !s.busy &&
                        message.trim().length >= (if (thread == null) 10 else 2) &&
                        (s.signed || android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()),
                ) {
                    vm.contactSupport(category, message, email)
                }
            }
        } else {
            // RedBus-style latest trip help card (06_help.png)
            val latestTrip = s.trip ?: s.trips.firstOrNull()
            if (latestTrip != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Need help with this trip?",
                        Modifier.weight(1f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton({ vm.go(Page.Trips) }) {
                        Text("View all", fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    onClick = { vm.details(latestTrip) },
                    shape = curves,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    shadowElevation = 2.dp,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Brand(30.dp)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Outlined.PeopleOutline, null, Modifier.size(16.dp))
                            Text(" ${latestTrip.seats.size.coerceAtLeast(1)}", fontSize = 13.sp)
                        }
                        Title(latestTrip.title)
                        Note(
                            "${latestTrip.journeyDate.take(10)} • ${latestTrip.pickupTime.clockTime()}"
                        )
                        Note("Bus · ${latestTrip.operatorName}")
                    }
                }
            } else {
                Text("How can we help?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            // Recent issues section
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Recent issues",
                    Modifier.weight(1f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (s.signed) {
                    TextButton(vm::requests, enabled = !s.busy) {
                        Text("My support requests", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (s.requests.isEmpty()) {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = curves,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = gap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.FolderOpen,
                                null,
                                tint = colors.secondary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text("No recent issues", fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                s.requests.forEach { request ->
                    Panel(Modifier.clickable(enabled = !s.busy) { vm.request(request.id) }) {
                        Title(request.subject)
                        Note("${request.ticketNumber} • ${request.status}")
                    }
                }
            }

            Text("FAQ", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Panel {
                listOf(
                        "Paid but waiting for a ticket?" to
                            "Check the latest booking status. If money was debited, avoid paying again while confirmation is pending.",
                        "Cancellations and refunds" to
                            "Open your confirmed ticket to review the fee and refund quote. Each payment method has a separate refund status.",
                        "Can’t find a trip?" to
                            "Use Search ticket in My bookings. Guests can enter their booking reference and the phone or email used at checkout.",
                    )
                    .forEachIndexed { idx, (question, answer) ->
                        var expanded by rememberSaveable { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { expanded = !expanded }
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(question, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Icon(
                                if (expanded) Icons.Outlined.ExpandLess
                                else Icons.Outlined.ExpandMore,
                                if (expanded) "Collapse" else "Expand",
                            )
                        }
                        AnimatedVisibility(expanded) {
                            Text(answer, color = colors.onSurfaceVariant, fontSize = 13.sp)
                        }
                        if (idx < 2) HorizontalDivider(color = colors.outlineVariant)
                    }
                Action("View bookings") { vm.go(Page.Trips) }
            }
            OutlinedButton(
                onClick = {
                    vm.closeRequest()
                    compose = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = CircleShape,
                enabled = !s.busy,
            ) {
                Text("Contact support", fontWeight = FontWeight.Bold)
            }
        }
    }
}
