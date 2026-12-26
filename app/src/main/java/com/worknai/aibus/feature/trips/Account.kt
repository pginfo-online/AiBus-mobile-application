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
