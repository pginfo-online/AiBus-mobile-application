package com.worknai.aibus.feature.trips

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.serialization.json.*

private fun JsonObject.field(key: String) = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()

@Composable
private fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String? = null,
    click: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = click)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurface)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (!subtitle.isNullOrBlank()) Note(subtitle)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
fun AccountMenu(s: State, vm: TravelViewModel) {
    val p = s.personal
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Atmospheric nature banner matching RedBus 08_account.png
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = 128.dp)
                .clip(curves)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xff122c39), Color(0xff156084), Color(0xff47b5dd))
                    ),
                    curves,
                )
        ) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val sun = Offset(w * .83f, h * .27f)
                drawCircle(Color(0xffffe2a0).copy(alpha = .26f), h * .23f, sun)
                drawCircle(Color(0xffffdc83), h * .155f, sun)
                drawOval(Color(0xff84c69f), Offset(w * .54f, h * .72f), Size(w * .8f, h * .48f))
                drawOval(Color(0xff367967), Offset(-w * .25f, h * .83f), Size(w * 1.2f, h * .5f))
                for ((x, scale) in listOf(.66f to .85f, .73f to .57f, .96f to .48f)) {
                    drawLine(
                        Color(0xff224437),
                        Offset(w * x, h * .94f),
                        Offset(w * x, h * .6f),
                        3.dp.toPx(),
                    )
                    drawOval(
                        Color(0xff265c50),
                        Offset(w * x - h * .09f * scale, h * (.8f - .45f * scale)),
                        Size(h * .18f * scale, h * .45f * scale),
                    )
                }
            }
            Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.72f).padding(16.dp)) {
                Text(
                    p?.field("firstName")
                        ?.ifBlank { p.field("phone") }
                        ?.ifBlank { "AiBus traveller" } ?: "AiBus traveller",
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontSize = 21.sp,
                )
                p?.field("phone")?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                }
                p?.field("createdAt")
                    ?.takeIf { it.length >= 10 }
                    ?.let {
                        Text(
                            "Member since " +
                                LocalDate.parse(it.take(10))
                                    .format(DateTimeFormatter.ofPattern("MMM yyyy")),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                        )
                    }
            }
        }

        // RedBus-style Wallet Pass Card
        Surface(
            onClick = { vm.go(Page.Wallet) },
            shape = curves,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            shadowElevation = 2.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "₹" + (s.balance ?: "—"),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Note("Wallet balance   ₹" + (s.balance ?: "—"))
                }
                IconButton(vm::profile, enabled = !s.busy) {
                    Icon(Icons.Outlined.Refresh, "Refresh account")
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
            }
        }

        Title("My details")
        Surface(
            shape = curves,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column {
                MenuRow(Icons.Outlined.ConfirmationNumber, "My bookings") { vm.go(Page.Trips) }
                HorizontalDivider(color = colors.outlineVariant)
                MenuRow(Icons.Outlined.PersonOutline, "Personal information") {
                    vm.go(Page.Personal)
                }
                HorizontalDivider(color = colors.outlineVariant)
                MenuRow(Icons.Outlined.Groups, "Saved passengers") { vm.go(Page.Directory) }
            }
        }

        Title("More")
        Surface(
            shape = curves,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column {
                MenuRow(Icons.Outlined.AccountBalanceWallet, "Wallet transactions") {
                    vm.go(Page.Wallet)
                }
                HorizontalDivider(color = colors.outlineVariant)
                MenuRow(Icons.Outlined.LocalOffer, "Offers") { vm.go(Page.Offers) }
                HorizontalDivider(color = colors.outlineVariant)
                MenuRow(Icons.Outlined.SupportAgent, "Help") { vm.go(Page.Help) }
            }
        }

        OutlinedButton(
            onClick = vm::logout,
            enabled = !s.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = CircleShape,
            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
        ) {
            Text("Sign out", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun WalletScreen(s: State, vm: TravelViewModel) {
    if (!s.signed) {
        Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            Panel {
                Title("Sign in required")
                Note("Sign in to view your AiBus wallet balance and transaction history.")
                Action("Sign in") { vm.go(Page.Account) }
            }
        }
        return
    }
    val info = s.walletInfo
    LazyColumn(
        Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "wallet_card") {
            Surface(
                shape = curves,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
                shadowElevation = 2.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Note("Available wallet balance")
                        Text(
                            info?.walletBalance?.rupees() ?: ("₹" + (s.balance ?: "—")),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Note("Usable instantly on bus bookings & refunds")
                    }
                    IconButton(vm::loadWallet, enabled = !s.walletLoading) {
                        Icon(Icons.Outlined.Refresh, "Refresh wallet")
                    }
                }
            }
        }
        item(key = "tx_heading") {
            Title("Transaction history")
        }
        if (s.walletLoading && info == null) {
            item(key = "wallet_loading") { Loading(3) }
        } else if (info == null || info.transactions.isEmpty()) {
            item(key = "wallet_empty") {
                Panel {
                    Title("No wallet transactions yet")
                    Note("Wallet credits, booking debits, and instant cancellation refunds appear here.")
                }
            }
        } else {
            items(info.transactions, key = { it.id }) { tx ->
                val credit = tx.type in listOf("CREDIT", "REFUND")
                Surface(
                    shape = curves,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.7f)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (credit) extras.successSoft else colors.primaryContainer
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (credit) Icons.Outlined.ArrowDownward
                                else Icons.Outlined.ArrowUpward,
                                null,
                                Modifier.size(18.dp),
                                tint = if (credit) extras.success else colors.primary,
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                tx.description.ifBlank { tx.type },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Note(
                                listOf(
                                        tx.createdAt.take(10),
                                        "Bal ${tx.balanceAfter.rupees()}",
                                    )
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                            )
                        }
                        Text(
                            (if (credit) "+" else "-") + tx.amount.rupees(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (credit) extras.success else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

private fun validDate(d: String) =
    runCatching {
        val birth = LocalDate.parse(d)
        birth <= today() && birth > today().minusYears(121)
    }.getOrDefault(false)

private fun validMobile(value: String) = value.isEmpty() || value.matches(Regex("[6-9][0-9]{9}"))

@Composable
private fun Gender(g: String, onChange: (String) -> Unit) {
    Note("Gender")
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf("Male", "Female", "Other").forEach { label ->
            FilterChip(
                selected = g == label.take(1),
                onClick = { onChange(label.take(1)) },
                label = { Text(label) },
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

@Composable
fun Personal(s: State, vm: TravelViewModel) {
    if (!s.signed) {
        Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            Panel {
                Title("Sign in required")
                Note("Sign in with your mobile number to view or edit your personal details.")
                Action("Sign in") { vm.go(Page.Account) }
            }
        }
        return
    }
    val p = s.personal
    if (p == null) {
        Column(Modifier.padding(gap)) {
            if (s.busy) Loading() else Action("Reload profile") { vm.profile() }
        }
        return
    }
    var first by rememberSaveable(p.toString()) { mutableStateOf(p.field("firstName")) }
    var last by rememberSaveable(p.toString()) { mutableStateOf(p.field("lastName")) }
    var dob by rememberSaveable(p.toString()) { mutableStateOf(p.field("dateOfBirth").take(10)) }
    var gender by rememberSaveable(p.toString()) { mutableStateOf(p.field("gender")) }
    var mobile by rememberSaveable(p.toString()) { mutableStateOf(p.field("personalPhone")) }
    var email by rememberSaveable(p.toString()) { mutableStateOf(p.field("contactEmail")) }
    var region by rememberSaveable(p.toString()) { mutableStateOf(p.field("state")) }
    var expanded by remember { mutableStateOf(false) }
    val initial = remember { s.formVersion }

    Column(
        Modifier.fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel {
            Title("Personal details")
            Field("First name", first) { first = it.take(100) }
            Field("Last name", last) { last = it.take(100) }
            Field("Date of birth (YYYY-MM-DD)", dob) { dob = it.take(10) }
            if (dob.isNotEmpty() && !validDate(dob)) {
                Note("Enter a valid date, for example 1995-03-21.")
            }
            Gender(gender) { gender = it }
            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(region.ifBlank { "Choose state" }, Modifier.weight(1f))
                    Icon(Icons.Outlined.ArrowDropDown, null)
                }
                DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 300.dp)) {
                    states.forEach { v ->
                        DropdownMenuItem(
                            { Text(v.ifBlank { "Clear state" }) },
                            {
                                region = v
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
        Panel {
            Title("Contact details")
            Note("Login • " + p.field("phone").ifEmpty { p.field("email") })
            Field(
                "Contact mobile",
                mobile,
                KeyboardType.Phone,
                contentType = ContentType.PhoneNumberNational,
            ) {
                mobile = normalizeIndianPhone(it)
            }
            Field(
                "Contact email",
                email,
                KeyboardType.Email,
                contentType = ContentType.EmailAddress,
                imeAction = ImeAction.Done,
            ) {
                email = it.trim().take(254)
            }
            Note("Contact details do not change how you sign in.")
            if (s.formVersion != initial) Text("Profile saved", color = positive, fontWeight = FontWeight.SemiBold)
            Action(
                "Save changes",
                !s.busy &&
                    first.isNotBlank() &&
                    validMobile(mobile) &&
                    (dob.isEmpty() || validDate(dob)) &&
                    (email.isBlank() ||
                        android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()),
            ) {
                vm.updatePersonal(
                    buildJsonObject {
                        put("firstName", first.trim())
                        put("lastName", last.trim())
                        mapOf(
                                "gender" to gender,
                                "dateOfBirth" to dob,
                                "personalPhone" to mobile,
                                "contactEmail" to email,
                                "state" to region,
                            )
                            .forEach { (k, v) -> put(k, JsonPrimitive(v.ifBlank { null })) }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Directory(s: State, vm: TravelViewModel) {
    if (!s.signed) {
        Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            Panel {
                Title("Sign in required")
                Note("Sign in to manage your saved passengers.")
                Action("Sign in") { vm.go(Page.Account) }
            }
        }
        return
    }
    var edit by remember { mutableStateOf<SavedPassenger?>(null) }
    var creating by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<SavedPassenger?>(null) }
    LaunchedEffect(s.formVersion) {
        edit = null
        creating = false
        removing = null
    }
    LazyColumn(
        Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Title("My passengers") }
                    IconButton(vm::directory, enabled = !s.busy) {
                        Icon(Icons.Outlined.Refresh, "Refresh passengers")
                    }
                }
                Action("Add new passenger", !s.busy && s.directoryLoaded) { creating = true }
            }
        }
        if (!s.directoryLoaded && s.busy) item(key = "loading") { Loading() }
        if (s.directoryLoaded && s.savedRiders.isEmpty()) {
            item(key = "empty") {
                Panel {
                    Title("No saved passengers")
                    Note("Add someone here to fill their details faster at checkout.")
                }
            }
        }
        items(s.savedRiders, key = { it.id }, contentType = { "person" }) { p ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.PersonOutline,
                            null,
                            tint = colors.secondary,
                        )
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Title(p.name)
                        Note(
                            listOfNotNull(
                                    p.ageAt(today())?.let { "$it years" },
                                    when (p.gender) {
                                        "M" -> "Male"
                                        "F" -> "Female"
                                        else -> "Other"
                                    },
                                )
                                .joinToString(" • ")
                        )
                    }
                    IconButton({ edit = p }, enabled = !s.busy) {
                        Icon(Icons.Outlined.Edit, "Edit ${p.name}")
                    }
                    IconButton({ removing = p }, enabled = !s.busy) {
                        Icon(Icons.Outlined.DeleteOutline, "Remove ${p.name}")
                    }
                }
            }
        }
    }
    removing?.let { p ->
        AlertDialog(
            { if (!s.busy) removing = null },
            title = { Title("Remove ${p.name}?") },
            text = { Text(s.message ?: "Existing tickets will stay unchanged.") },
            confirmButton = {
                TextButton({ vm.removePassenger(p.id) }, enabled = !s.busy) { Text("Remove") }
            },
            dismissButton = { TextButton({ removing = null }, enabled = !s.busy) { Text("Keep") } },
        )
    }
    if (creating || edit != null) {
        ModalBottomSheet(
            onDismissRequest = {
                if (!s.busy) {
                    creating = false
                    edit = null
                }
            },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            val person = edit
            var name by remember(creating, person?.id) { mutableStateOf(person?.name.orEmpty()) }
            var gender by remember(creating, person?.id) { mutableStateOf(person?.gender.orEmpty()) }
            var age by remember(creating, person?.id) { mutableStateOf(person?.age?.toString().orEmpty()) }
            var dob by remember(creating, person?.id) { mutableStateOf(person?.dateOfBirth?.take(10).orEmpty()) }
            var byDate by remember(creating, person?.id) { mutableStateOf(dob.isNotEmpty()) }
            var mobile by remember(creating, person?.id) { mutableStateOf(person?.mobile.orEmpty()) }
            val key =
                remember(name, gender, age, dob, byDate, mobile) { UUID.randomUUID().toString() }
            Column(
                Modifier.imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeading(if (creating) "Add passenger" else "Edit passenger") {
                    if (!s.busy) {
                        creating = false
                        edit = null
                    }
                }
                Field("Passenger name", name) { name = it.take(100) }
                Gender(gender) { gender = it }
                if (byDate) Field("Date of birth (YYYY-MM-DD)", dob) { dob = it.take(10) }
                else {
                    Field("Age in years", age, KeyboardType.Number) {
                        age = it.filter(Char::isDigit).take(3)
                    }
                }
                TextButton({ byDate = !byDate }) {
                    Text(if (byDate) "Use age instead" else "Use date of birth")
                }
                Field(
                    "Mobile (optional)",
                    mobile,
                    KeyboardType.Phone,
                    contentType = ContentType.PhoneNumberNational,
                    imeAction = ImeAction.Done,
                ) {
                    mobile = normalizeIndianPhone(it)
                }
                s.message?.let { Text(it, color = colors.error) }
                Action(
                    "Save passenger",
                    !s.busy &&
                        name.trim().length >= 2 &&
                        gender.isNotEmpty() &&
                        validMobile(mobile) &&
                        (if (byDate) validDate(dob) else age.toIntOrNull() in 1..120),
                ) {
                    vm.writePassenger(
                        person?.id,
                        buildJsonObject {
                            put("name", name.trim())
                            put("gender", gender)
                            if (byDate) put("dateOfBirth", dob) else put("age", age.toInt())
                            if (mobile.isNotEmpty()) put("mobile", mobile)
                        },
                        key,
                    )
                }
            }
        }
    }
}

private val states =
    listOf(
        "",
        "Andaman and Nicobar Islands",
        "Andhra Pradesh",
        "Arunachal Pradesh",
        "Assam",
        "Bihar",
        "Chandigarh",
        "Chhattisgarh",
        "Dadra and Nagar Haveli and Daman and Diu",
        "Delhi",
        "Goa",
        "Gujarat",
        "Haryana",
        "Himachal Pradesh",
        "Jammu and Kashmir",
        "Jharkhand",
        "Karnataka",
        "Kerala",
        "Ladakh",
        "Lakshadweep",
        "Madhya Pradesh",
        "Maharashtra",
        "Manipur",
        "Meghalaya",
        "Mizoram",
        "Nagaland",
        "Odisha",
        "Puducherry",
        "Punjab",
        "Rajasthan",
        "Sikkim",
        "Tamil Nadu",
        "Telangana",
        "Tripura",
        "Uttar Pradesh",
        "Uttarakhand",
        "West Bengal",
    )
