package com.worknai.aibus.feature.bus

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(s: State, vm: TravelViewModel, offers: com.worknai.aibus.feature.offers.OffersViewModel) {
    var explainWomen by rememberSaveable { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val today = remember { today() }
    val haptics = LocalHapticFeedback.current
    var swapTurns by rememberSaveable { mutableIntStateOf(0) }
    val swapRotation by
        animateFloatAsState(
            targetValue = swapTurns * 180f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "SwapRotate",
        )
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                    Triple("Bus", Icons.Outlined.DirectionsBus, Page.Origin),
                    Triple("Tickets", Icons.Outlined.ConfirmationNumber, Page.Trips),
                    Triple("Deals", Icons.Outlined.LocalOffer, Page.Offers),
                    Triple("Support", Icons.Outlined.SupportAgent, Page.Help),
                )
                .forEach { (label, icon, dest) ->
                    Surface(
                        onClick = { vm.go(dest) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 3.dp,
                    ) {
                        Column(
                            Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                icon,
                                null,
                                Modifier.size(32.dp),
                                tint = if (dest == Page.Origin) colors.primary else colors.onSurface,
                            )
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
        }
        Text("Book bus tickets", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.background(Color(0xff18377d), curves)) {
            Text(
                "Search routes across India",
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 5.dp),
                fontSize = 13.sp,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
            Surface(shape = curves, border = BorderStroke(1.dp, colors.outline)) {
                Column {
                    Box {
                        Column {
                            listOf(Page.Origin to s.from, Page.Destination to s.to).forEach {
                                (p, city) ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { vm.go(p) }
                                        .heightIn(min = 64.dp)
                                        .padding(start = gap, end = 66.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (p == Page.Origin) Icons.Outlined.DirectionsBus
                                        else Icons.Outlined.LocationOn,
                                        null,
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    if (city == null) Text(p.title, color = colors.onSurfaceVariant)
                                    else
                                        Column {
                                            Note(p.title)
                                            Title(city.name)
                                        }
                                }
                                HorizontalDivider()
                            }
                        }
                        FilledIconButton(
                            {
                                swapTurns++
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.swap()
                            },
                            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                            colors =
                                IconButtonDefaults.filledIconButtonColors(
                                    containerColor = colors.onSurface,
                                    contentColor = colors.surface,
                                ),
                        ) {
                            Icon(
                                Icons.Outlined.SwapVert,
                                "Swap cities",
                                Modifier.graphicsLayer { rotationZ = swapRotation },
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f).clickable { calendar = true }.heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.CalendarMonth,
                                "Choose date",
                                Modifier.padding(horizontal = 5.dp),
                            )
                            Column {
                                Note("Date of Journey")
                                Text(
                                    s.date.format(dateFormat),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                        listOf("Today", "Tomorrow").forEachIndexed { i, label ->
                            val d = today.plusDays(i.toLong())
                            TextButton(
                                { vm.date(d) },
                                contentPadding = PaddingValues(horizontal = 7.dp),
                                colors =
                                    ButtonDefaults.textButtonColors(
                                        containerColor =
                                            if (s.date == d) colors.primaryContainer
                                            else colors.primaryContainer.copy(alpha = .55f),
                                        contentColor = colors.onSurface,
                                    ),
                            ) {
                                Text(label, fontSize = 13.sp)
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.PersonOutline, null)
                        Column(
                            Modifier.weight(1f)
                                .clickable { explainWomen = true }
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Text("Booking for women")
                            Text(
                                "Know more",
                                color = colors.primary,
                                fontSize = 13.sp,
                                textDecoration =
                                    androidx.compose.ui.text.style.TextDecoration.Underline,
                            )
                        }
                        Switch(
                            s.women,
                            vm::women,
                            modifier =
                                Modifier.semantics { contentDescription = "Booking for women" },
                        )
                    }
                }
            }
        }
        if (s.from != null && s.to != null && !s.validRoute)
            Text("Choose different cities and a current travel date.", color = colors.error)
        Action("Search buses", s.validRoute && !s.busy) { vm.search() }
        val featured by offers.preview.collectAsStateWithLifecycle()
        if (s.preferredCode.isNotEmpty())
            TextButton({ vm.prefer("") }) {
                Text("Remove ${s.preferredCode} • Checked at checkout")
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Offers", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Note("Get deals on bus tickets")
            }
            TextButton({ vm.go(Page.Offers) }) {
                Text(
                    "View all offers",
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                )
            }
        }
        var kind by rememberSaveable { mutableStateOf("All") }
        val deals =
            featured.filter { kind == "All" || (it.type == "PERCENTAGE") == (kind == "Percentage") }
        if (featured.isNotEmpty())
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf("All", "Flat savings", "Percentage").forEach { label ->
                    FilterChip(
                        kind == label,
                        { kind = label },
                        { Text(label) },
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer
                            ),
                    )
                }
            }
        if (deals.isEmpty() && featured.isNotEmpty()) Note("No featured deals in this category.")
        if (featured.isEmpty()) {
            val catalog by offers.state.collectAsStateWithLifecycle()
            when {
                catalog.loading -> Loading(1)
                catalog.error != null -> OutlinedButton({ offers.load() }) { Text("Retry offers") }
                else -> Note("No offers available right now.")
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(deals, key = { it.code }, contentType = { "offer" }) { o ->
                com.worknai.aibus.feature.offers.Deal(o, Modifier.width(266.dp)) {
                    offers.selectedCode = o.code
                    vm.go(Page.Offers)
                }
            }
        }
        if (s.recent.isNotEmpty()) {
            Title("Recent searches")
            s.recent.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.use(r) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.History, null)
                    Text(r.title, Modifier.weight(1f).padding(horizontal = 12.dp))
                    Icon(Icons.Outlined.NorthWest, null)
                }
            }
        }
        HorizontalDivider()
        Title("Your journey")
        listOf(
                Page.Trips to "Tickets, cancellations and refunds",
                Page.Help to "Help with a booking",
            )
            .forEach { (p, label) ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.go(p) }.heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (p == Page.Trips) Icons.Outlined.ConfirmationNumber
                        else Icons.Outlined.SupportAgent,
                        null,
                        tint = colors.primary,
                    )
                    Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 15.sp)
                    Icon(Icons.Outlined.ChevronRight, null)
                }
            }
    }
    if (explainWomen)
        ModalBottomSheet(onDismissRequest = { explainWomen = false }) {
            Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                Title("Booking for women")
                Text(
                    "We’ll preselect Female for unrestricted seats. You can change this for each passenger. Seats marked F are reserved for women and M for men."
                )
                Action("Got it") { explainWomen = false }
            }
        }
    if (calendar) {
        JourneyCalendar(s.date, { calendar = false }, vm::date)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyCalendar(date: LocalDate, close: () -> Unit, select: (LocalDate) -> Unit) {
    val today = today()
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDay() * 86400000,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) =
                        utcTimeMillis >= today.toEpochDay() * 86400000
                },
        )
    DatePickerDialog(
        { close() },
        confirmButton = {
            TextButton(
                {
                    picker.selectedDateMillis?.let { select(LocalDate.ofEpochDay(it / 86400000)) }
                    close()
                },
                enabled = picker.selectedDateMillis != null,
            ) {
                Text("Select date")
            }
        },
        dismissButton = { TextButton({ close() }) { Text("Close") } },
    ) {
        DatePicker(picker, showModeToggle = false)
    }
}

@Composable
fun Cities(s: State, vm: TravelViewModel, origin: Boolean, back: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        if (q.isNotBlank()) vm.cities(q)
    }
    Column(Modifier.padding(horizontal = gap)) {
        OutlinedTextField(
            q,
            {
                q = it.take(80)
                vm.cities(q)
            },
            Modifier.padding(top = 14.dp).fillMaxWidth().focusRequester(focus),
            singleLine = true,
            shape = CircleShape,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.background,
                    unfocusedContainerColor = colors.background,
                    focusedBorderColor = colors.outlineVariant,
                    unfocusedBorderColor = colors.outlineVariant,
                ),
            leadingIcon = {
                IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            },
            trailingIcon = {
                if (q.isNotEmpty())
                    IconButton({
                        q = ""
                        vm.cities("")
                    }) {
                        Icon(Icons.Outlined.Close, "Clear search")
                    }
            },
            placeholder = { Text(if (origin) "From • City or state" else "To • City or state") },
        )
        Spacer(Modifier.height(12.dp))
        val other = if (origin) s.to else s.from
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (origin) "Leaving from" else "Going to", Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconButton({ vm.cities(q) }, enabled = !s.busy) {
                Icon(Icons.Outlined.Refresh, "Refresh cities")
            }
        }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (s.cities.isEmpty()) {
            Panel {
                Title(if (s.message != null) "Cities unavailable" else "No cities found")
                Note(s.message ?: "Check the spelling or try a nearby city.")
                if (s.message != null) Action("Retry") { vm.cities(q) }
                else Action("Show top cities") { q = ""; vm.cities("") }
            }
        } else
            LazyColumn {
                if (q.isBlank()) {
                    if (s.recent.isNotEmpty()) {
                        item { Title("Recent searches") }
                        items(s.recent) { route ->
                            ListItem(
                                content = { Text(route.title) },
                                leadingContent = { Icon(Icons.Outlined.History, null) },
                                modifier =
                                    Modifier.clickable {
                                        vm.use(route)
                                        back()
                                    },
                            )
                            HorizontalDivider()
                        }
                    }
                    item {
                        Spacer(Modifier.height(20.dp))
                        Title("Top cities")
                    }
                }
                items(s.cities, key = { it.providerCityId }, contentType = { "city" }) { city ->
                    ListItem(
                        content = { Text(city.name) },
                        supportingContent =
                            if (city.providerCityId == other?.providerCityId)
                                ({ Note(if (origin) "Already your destination" else "Already your departure") })
                            else if (city.State.isBlank()) null else ({ Note(city.State) }),
                        leadingContent = { Icon(Icons.Outlined.LocationCity, null) },
                        modifier =
                            Modifier.clickable(enabled = city.providerCityId != other?.providerCityId) {
                                vm.choose(city, origin)
                                back()
                            },
                    )
                    HorizontalDivider()
                }
            }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ResultsScreen(s: State, vm: TravelViewModel) {
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sort by rememberSaveable { mutableStateOf(sortModes.first()) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    val buses = remember(s.buses, selected, sort) { s.buses.matching(selected, sort) }
    val groups =
        remember(s.buses) {
            mapOf(
                "Bus type" to ("" to busFeatures),
                "Departure time" to ("Depart:" to timeBands),
                "Arrival time" to ("Arrive:" to timeBands),
                "Operators" to ("Operator:" to s.buses.map { it.CompanyName }.distinct().sorted()),
                "Boarding points" to
                    ("Board:" to
                        s.buses
                            .flatMap { it.BoardingPoints }
                            .map { it.PickupName }
                            .distinct()
                            .sorted()),
                "Dropping points" to
                    ("Drop:" to
                        s.buses
                            .flatMap { it.DroppingPoints }
                            .map { it.DropoffName }
                            .distinct()
                            .sorted()),
            )
        }
    fun List<String>.flip(item: String) = if (item in this) this - item else this + item
    val state = rememberLazyListState()
    LaunchedEffect(selected, sort) { state.scrollToItem(0) }
    Column {
        Surface(shadowElevation = 2.dp) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                FilterChip(
                    selected.isNotEmpty() || sort != sortModes.first(),
                    { sheet = true },
                    {
                        Text(
                            if (selected.isEmpty()) "Sort & Filter"
                            else "Filters (${selected.size})"
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                )
                listOf("AC", "Sleeper", "Seater", "Available", "Non-AC").forEach { tag ->
                    FilterChip(tag in selected, { selected = selected.flip(tag) }, { Text(tag) })
                }
                FilterChip(
                    sort == "Lowest fare",
                    { sort = if (sort == "Lowest fare") sortModes.first() else "Lowest fare" },
                    { Text("Lowest fare") },
                )
            }
        }
        Column(Modifier.padding(horizontal = 12.dp)) {
            if (selected.isNotEmpty() || sort != sortModes.first())
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        Note(
                            if (s.buses.size == 1) "${buses.size} of 1 bus • $sort"
                            else "${buses.size} of ${s.buses.size} buses • $sort"
                        )
                    }
                    if (selected.isNotEmpty())
                        TextButton({ selected = emptyList() }) { Text("Clear filters") }
                }
            when {
                s.busy && buses.isEmpty() -> Loading()
                buses.isEmpty() ->
                    Panel {
                        Title(if (selected.isNotEmpty()) "No matching buses" else "No buses found")
                        Note("Change the date, route or filters to see more options.")
                        if (selected.isNotEmpty())
                            Action("Reset filters") { selected = emptyList() }
                        else Action("Retry") { vm.search(false) }
                    }
                else ->
                    LazyColumn(
                        state = state,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                    ) {
                        items(
                            buses,
                            key = { "${it.RouteBusId}:${it.TripId}" },
                            contentType = { "bus" },
                        ) { b ->
                            val enabled = b.IsBookingOpen && b.AvailableSeats > 0
                            Panel(
                                Modifier.animateItem().clickable(enabled) { vm.chart(b) },
                                compact = true,
                            ) {
                                if (b.BoardingPoints.isNotEmpty()) {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .background(colors.background, RoundedCornerShape(8.dp))
                                            .padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "From",
                                            Modifier.background(
                                                    Color(0xffffde78),
                                                    RoundedCornerShape(4.dp),
                                                )
                                                .padding(horizontal = 5.dp),
                                            color = Color(0xff292120),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Note(
                                            b.BoardingPoints.take(2).joinToString("  ›  ") {
                                                it.PickupName
                                            } +
                                                if (b.BoardingPoints.size > 2)
                                                    "  +${b.BoardingPoints.size - 2} stops"
                                                else ""
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${b.DepartureTime.clockTime()}    —    ${b.ArrivalTime.clockTime()}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp,
                                        )
                                        Note("${b.Duration}  •  ${b.AvailableSeats} seats left")
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            b.TotalFare.rupees(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp,
                                        )
                                        Note("Onwards")
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Title(b.CompanyName)
                                        Note(
                                            listOfNotNull(
                                                    b.BusTypeName,
                                                    if (b.IsGPS) "GPS" else null,
                                                    if (b.MTicket) "M-ticket" else null,
                                                    if (b.NonRefundable) "Non-refundable" else null,
                                                )
                                                .joinToString(" • ")
                                        )
                                    }
                                    if (enabled)
                                        Icon(
                                            Icons.Outlined.ChevronRight,
                                            "View seats",
                                            tint = colors.primary,
                                        )
                                    else Note("Booking closed")
                                }
                            }
                        }
                    }
            }
        }
    }
    if (sheet) {
        var draft by rememberSaveable { mutableStateOf(selected) }
        var order by rememberSaveable { mutableStateOf(sort) }
        val count = remember(s.buses, draft, order) { s.buses.matching(draft, order).size }
        ModalBottomSheet(
            onDismissRequest = { sheet = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            var section by rememberSaveable { mutableStateOf("Sort by") }
            Column(Modifier.fillMaxHeight(.91f)) {
                Row(
                    Modifier.padding(horizontal = gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Filter Buses",
                        Modifier.weight(1f),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton({ sheet = false }) { Icon(Icons.Outlined.Close, "Close filters") }
                }
                HorizontalDivider()
                Row(Modifier.weight(1f)) {
                    Column(
                        Modifier.fillMaxHeight()
                            .weight(.36f)
                            .background(colors.background)
                            .verticalScroll(rememberScrollState())
                    ) {
                        (listOf("Sort by") + groups.filterValues { it.second.isNotEmpty() }.keys)
                            .forEach { label ->
                                val active = label == section
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(
                                            if (active) colors.surface else colors.background
                                        )
                                        .clickable { section = label }
                                        .heightIn(min = 62.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.width(3.dp)
                                            .height(50.dp)
                                            .background(
                                                if (active) colors.primary else Color.Transparent
                                            )
                                    )
                                    Text(
                                        label,
                                        Modifier.padding(12.dp),
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        color = if (active) colors.primary else colors.onSurface,
                                    )
                                }
                                HorizontalDivider()
                            }
                    }
                    val group = groups[section]
                    key(section) {
                        LazyColumn(Modifier.weight(.64f)) {
                            items(group?.second ?: sortModes) { option ->
                                val tag = group?.first.orEmpty() + option
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            if (group == null) order = option
                                            else draft = draft.flip(tag)
                                        }
                                        .heightIn(min = 58.dp)
                                        .padding(horizontal = gap),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (section == "Bus type") {
                                        Icon(
                                            when (option) {
                                                "Sleeper" -> Icons.Outlined.Hotel
                                                "Seater" -> Icons.Outlined.EventSeat
                                                "AC" -> Icons.Outlined.AcUnit
                                                "GPS" -> Icons.Outlined.LocationOn
                                                else -> Icons.Outlined.DirectionsBus
                                            },
                                            null,
                                            Modifier.padding(end = 8.dp).size(20.dp),
                                        )
                                    }
                                    Text(option, Modifier.weight(1f), fontSize = 15.sp)
                                    if (section == "Bus type") {
                                        val available =
                                            remember(s.buses, tag) {
                                                s.buses
                                                    .matching(listOf(tag), sortModes.first())
                                                    .size
                                            }
                                        Note(available.toString())
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    if (group == null) RadioButton(order == option, null)
                                    else Checkbox(tag in draft, null)
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(gap),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        {
                            draft = emptyList()
                            order = sortModes.first()
                        },
                        Modifier.heightIn(min = 52.dp),
                    ) {
                        Text("Clear all")
                    }
                    Box(Modifier.weight(1f)) {
                        Action(if (count == 1) "Show 1 bus" else "Show $count buses", count > 0) {
                            selected = draft
                            sort = order
                            sheet = false
                        }
                    }
                }
            }
        }
    }
}
