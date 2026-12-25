package com.worknai.aibus.feature.bus

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Composable
private fun Footer(label: String, enabled: Boolean, summary: String = "", action: () -> Unit) {
    Surface(shadowElevation = 8.dp) {
        Column(
            Modifier.padding(horizontal = gap, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary.isNotEmpty()) Title(summary)
            Action(label, enabled, action)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Seats(s: State, vm: TravelViewModel) {
    val chart = s.chart
    if (chart == null) {
        Column(Modifier.padding(gap)) {
            if (s.busy) Loading() else s.bus?.let { Action("Reload seats") { vm.chart(it, false) } }
        }
        return
    }
    val haptics = LocalHapticFeedback.current
    val decks = remember(chart) { chart.Layout.groupBy { it.deck }.toSortedMap() }
    val deckKeys = remember(decks) { decks.keys.toList() }
    var price by rememberSaveable { mutableStateOf(false) }
    var legend by rememberSaveable { mutableStateOf(false) }
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                val limit = minOf(6, chart.MaxAllowedSeats)
                Note("Select up to $limit " + if (limit == 1) "seat" else "seats")
            }
            if (chart.CancellationPolicy != null) {
                TextButton({ showPolicy = true }) { Text("Policy") }
            }
            TextButton({ legend = true }) { Text("Seat guide") }
        }
        var activeDeck by rememberSaveable(s.bus?.RouteBusId) { mutableStateOf(deckKeys.firstOrNull()) }
        val widest = decks.values.maxOfOrNull { deck ->
            deck.maxOf { it.column + it.width.coerceAtLeast(1) }
        } ?: 1
        val window = androidx.compose.ui.platform.LocalWindowInfo.current
        val screen = with(androidx.compose.ui.platform.LocalDensity.current) { window.containerSize.width.toDp() }
        val compact = deckKeys.size > 2 || minOf(screen, 640.dp) < (84 + widest * 96).dp
        if (compact && deckKeys.size > 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                deckKeys.forEach { deck ->
                    val count = s.selected.count { it.deck == deck }
                    FilterChip(
                        selected = activeDeck == deck,
                        onClick = { activeDeck = deck },
                        label = { Text((if (deck == 1) "Lower deck" else "Upper deck") +
                            if (count > 0) " ($count)" else "") },
                    )
                }
            }
        }
        if (decks.isEmpty())
            Panel {
                Title("No seats available")
                Action("Refresh seats") { s.bus?.let { vm.chart(it, false) } }
            }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val availableWidth = if (!compact && deckKeys.size > 1) (maxWidth - 12.dp) / 2 else maxWidth
            Row(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                deckKeys.filter { !compact || it == activeDeck || activeDeck !in deckKeys }.forEach { deckNo ->
                    val seats = decks[deckNo].orEmpty()
                    if (seats.isNotEmpty()) {
                        val cols = seats.maxOf { it.column + it.width.coerceAtLeast(1) }
                        val rows = seats.maxOf { it.row + it.length.coerceAtLeast(1) }
                        val cell = ((availableWidth - 24.dp) / cols).coerceIn(48.dp, 72.dp)
                        val rowHeight = if (seats.any { it.length > 1 }) 62.dp else 78.dp
                        val width = cell * cols
                        Surface(
                            Modifier.width(width + 16.dp),
                            shape = curves,
                            shadowElevation = 1.dp,
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 40.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (deckNo == 1) "Lower deck" else "Upper deck",
                                        Modifier.weight(1f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (deckNo == 1)
                                        Icon(Icons.Outlined.DirectionsBus, "Front of bus")
                                }
                                HorizontalDivider()
                                Spacer(Modifier.height(12.dp))
                                Box(Modifier.size(width, rowHeight * rows)) {
                                    seats.forEach { seat ->
                                        val selected = seat in s.selected
                                        val tint =
                                            when {
                                                !seat.available -> colors.outlineVariant
                                                seat.restriction == "F" -> colors.primary
                                                seat.restriction == "M" -> colors.tertiary
                                                else -> positive
                                            }
                                        val bgColor by
                                            animateColorAsState(
                                                targetValue =
                                                    when {
                                                        selected -> tint
                                                        seat.available -> colors.surface
                                                        else -> colors.surfaceVariant
                                                    },
                                                animationSpec = tween(160),
                                                label = "SeatBg",
                                            )
                                        val seatScale by
                                            animateFloatAsState(
                                                targetValue = if (selected) 1.05f else 1f,
                                                animationSpec =
                                                    spring(stiffness = Spring.StiffnessMediumLow),
                                                label = "SeatScale",
                                            )
                                        val label =
                                            if (seat.available) seat.total_fare.rupees() else "Sold"
                                        val description =
                                            when (seat.restriction) {
                                                "F" -> "Women only"
                                                "M" -> "Men only"
                                                else -> ""
                                            }
                                        Column(
                                            Modifier.offset(
                                                    cell * seat.column,
                                                    rowHeight * seat.row,
                                                )
                                                .size(
                                                    cell * seat.width.coerceAtLeast(1),
                                                    rowHeight * seat.length.coerceAtLeast(1),
                                                )
                                                .graphicsLayer {
                                                    scaleX = seatScale
                                                    scaleY = seatScale
                                                }
                                                .semantics(mergeDescendants = true) {
                                                    contentDescription =
                                                        "Seat ${seat.seat_no} $description, $label"
                                                }
                                                .toggleable(
                                                    selected,
                                                    enabled = seat.available,
                                                    role = Role.Checkbox,
                                                ) {
                                                    haptics.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove
                                                    )
                                                    vm.toggle(seat)
                                                }
                                                .padding(horizontal = 5.dp, vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Surface(
                                                Modifier.weight(1f).fillMaxWidth(),
                                                shape = RoundedCornerShape(7.dp),
                                                color = bgColor,
                                                border = BorderStroke(1.5.dp, tint),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    if (!seat.available)
                                                        Icon(
                                                            Icons.Outlined.Close,
                                                            null,
                                                            Modifier.size(18.dp),
                                                            tint = colors.outline,
                                                        )
                                                    else
                                                        Text(
                                                            if (selected) "✓"
                                                            else seat.seat_no + seat.restriction,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color =
                                                                if (selected) colors.surface
                                                                else tint,
                                                        )
                                                    Box(
                                                        Modifier.align(Alignment.BottomCenter)
                                                            .padding(bottom = 3.dp)
                                                            .fillMaxWidth(.68f)
                                                            .height(5.dp)
                                                            .border(
                                                                1.dp,
                                                                if (selected) colors.surface
                                                                else tint,
                                                                RoundedCornerShape(2.dp),
                                                            )
                                                    )
                                                }
                                            }
                                            Text(
                                                label,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Surface(
            shadowElevation = 10.dp,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(gap),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val bus = s.bus
                Column(
                    Modifier.fillMaxWidth().testTag("journey-summary")
                        .pointerInput(Unit) {
                            var travel = 0f
                            detectVerticalDragGestures(
                                onDragStart = { travel = 0f },
                                onDragEnd = { if (travel < -24.dp.toPx()) showPolicy = true },
                            ) { change, delta ->
                                change.consume()
                                travel += delta
                            }
                        }.clickable(onClickLabel = "Show journey details") { showPolicy = true },
                ) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp)
                        .background(colors.outlineVariant, CircleShape))
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(bus?.CompanyName.orEmpty(), fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Note("${bus?.DepartureTime?.clockTime()} – ${bus?.ArrivalTime?.clockTime()}  •  " +
                                s.date.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM")))
                        }
                        Surface(shape = CircleShape, color = colors.surfaceVariant) {
                            Text(bus?.ratingLabel ?: "☆  Not rated", Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Icon(Icons.Outlined.KeyboardArrowUp, null)
                    }
                }
                if (s.selected.isNotEmpty()) {
                    HorizontalDivider()
                    FareSummary(s) { price = true }
                    Action("Select boarding & dropping") { vm.go(Page.Points) }
                }
            }
        }
    }
    if (price && s.selected.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { price = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                SheetHeading("Price breakup") { price = false }
                s.selected.forEach { seat ->
                    Row {
                        Text("Seat ${seat.seat_no}", Modifier.weight(1f))
                        Title(seat.total_fare.rupees())
                    }
                }
                HorizontalDivider()
                FareSummary(s, expanded = true) { price = false }
                Action("Select boarding & dropping") {
                    price = false
                    vm.go(Page.Points)
                }
            }
        }
    }
    if (legend)
        AlertDialog(
            onDismissRequest = { legend = false },
            title = { Title("Seat guide") },
            text = {
                Text(
                    "Outlined seats are available. A check marks your selection. Grey seats are sold. F and M are reserved for women and men respectively. Swipe sideways to see more seats and decks. Prices are per seat."
                )
            },
            confirmButton = { TextButton({ legend = false }) { Text("Got it") } },
        )
    if (showPolicy) {
        val slabs = runCatching { chart.CancellationPolicy?.jsonArray }.getOrNull().orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showPolicy = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            val sections = listOf("Cancellation policy", "Bus route", "Boarding points", "Dropping points")
            val list = rememberLazyListState()
            val scope = rememberCoroutineScope()
            var target by rememberSaveable { mutableIntStateOf(0) }
            val active by remember {
                derivedStateOf {
                    if (!list.canScrollForward && target >= list.firstVisibleItemIndex) target
                    else list.firstVisibleItemIndex.coerceAtMost(sections.lastIndex)
                }
            }
            Column(Modifier.fillMaxWidth().fillMaxHeight(.9f)) {
                Box(Modifier.padding(horizontal = gap)) {
                    SheetHeading("Journey details") { showPolicy = false }
                }
                PrimaryScrollableTabRow(selectedTabIndex = active, edgePadding = 4.dp) {
                    sections.forEachIndexed { index, label ->
                        Tab(selected = index == active,
                            onClick = { target = index; scope.launch { list.animateScrollToItem(index) } },
                            text = { Text(label) })
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                    contentPadding = PaddingValues(horizontal = gap, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Title(sections[0])
                            Row(Modifier.fillMaxWidth().background(colors.background, curves).padding(12.dp)) {
                                Text("Cancellation time", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Text("Operator fee", fontWeight = FontWeight.Bold)
                            }
                            if (slabs.isNotEmpty()) Note("Check the final fee in the cancellation quote before cancelling.")
                            HorizontalDivider()
                            if (slabs.isEmpty()) {
                                Text(
                                    "Operator cancellation slabs are verified live before confirming cancellation."
                                )
                            } else {
                                slabs.forEach { elem ->
                                    val obj = runCatching { elem.jsonObject }.getOrNull()
                                    val mins = obj?.get("Mins")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                                    val pct = obj?.get("Pct")?.jsonPrimitive?.contentOrNull
                                    val amt = obj?.get("Amt")?.jsonPrimitive?.contentOrNull
                                    val whenText =
                                        if (mins != null && mins > 0)
                                            listOfNotNull(
                                                    if (mins >= 60) "${mins / 60}h" else null,
                                                    if (mins % 60 > 0) "${mins % 60}m" else null,
                                                )
                                                .joinToString(" ") + "+ before departure"
                                        else "Before departure"
                                    val chargeText =
                                        when {
                                            pct != null -> "$pct% fee"
                                            amt != null -> "₹$amt fee"
                                            else -> "As per operator"
                                        }
                                    Row(Modifier.fillMaxWidth()) {
                                        Text(whenText, Modifier.weight(1f))
                                        Text(chargeText, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider()
                                }
                            }
                            if (s.bus?.NonRefundable == true) Note("Non-refundable fare")
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Title(sections[1])
                            Surface(shape = curves, color = colors.primaryContainer) {
                                Column(Modifier.fillMaxWidth().padding(gap)) {
                                    Title(s.route.title)
                                    Text(listOfNotNull(s.bus?.CompanyName, s.bus?.Duration?.takeIf { it.isNotBlank() })
                                        .joinToString("  •  "))
                                    Text(s.bus?.BusTypeName.orEmpty())
                                }
                            }
                            Note((chart.BoardingPoints.map { it.PickupName } +
                                chart.DroppingPoints.map { it.DropoffName }).distinct().joinToString("  →  "))
                        }
                    }
                    item {
                        JourneyStops(sections[2], s.from?.name.orEmpty(),
                            chart.BoardingPoints.map { it.PickupTime to it.PickupName })
                    }
                    item {
                        JourneyStops(sections[3], s.to?.name.orEmpty(),
                            chart.DroppingPoints.map { it.DropoffTime to it.DropoffName })
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneyStops(title: String, city: String, stops: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title(title)
        Note(city)
        if (stops.isEmpty()) Note("No stops supplied by the operator.")
        stops.forEach { (time, name) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(time.tripTime(), Modifier.weight(.38f), style = MaterialTheme.typography.labelMedium)
                Box(Modifier.padding(horizontal = 10.dp).size(7.dp).background(colors.primary, CircleShape))
                Text(name, Modifier.weight(.62f))
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun FareSummary(s: State, expanded: Boolean = false, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = "Price breakup", onClick = click)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(s.selected.joinToString(", ", prefix = "Selected • ") { it.seat_no }, Modifier.weight(1f))
        Title(s.selected.sumOf { it.total_fare.toBigDecimal() }.toDouble().rupees())
        Icon(
            if (expanded) Icons.Outlined.IndeterminateCheckBox else Icons.Outlined.AddBox,
            "Price breakup",
            Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
fun Points(s: State, vm: TravelViewModel) {
    val chart = s.chart ?: return
    var boardingSelected by rememberSaveable { mutableStateOf(true) }
    val board = boardingSelected
    Column {
        PrimaryTabRow(if (board) 0 else 1) {
            Tab(board, { boardingSelected = true }, text = { Text("Boarding points") })
            Tab(!board, { boardingSelected = false }, text = { Text("Dropping points") })
        }
        val count = if (board) chart.BoardingPoints.size else chart.DroppingPoints.size
        if (count == 0) Text("No stops available. Choose another bus.", Modifier.padding(gap))
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(count, key = { "${board}_$it" }, contentType = { "stop" }) { index ->
                val p = if (board) chart.BoardingPoints[index] else null
                val d = if (!board) chart.DroppingPoints[index] else null
                val selected = if (board) p == s.pickup else d == s.drop
                Panel(
                    Modifier.clickable {
                        if (p != null) {
                            vm.board(p)
                            boardingSelected = false
                        } else vm.drop(d!!)
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title(p?.PickupName ?: d!!.DropoffName)
                            Note((p?.PickupTime ?: d!!.DropoffTime).tripTime())
                        }
                        RadioButton(selected, null)
                    }
                }
            }
        }
        Footer("Proceed", s.pickup != null && s.drop != null) { vm.go(Page.Passengers) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Passengers(s: State, vm: TravelViewModel) {
    var details by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if (details)
        ModalBottomSheet(onDismissRequest = { details = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                SheetHeading("Booking details") { details = false }
                Title(s.bus?.CompanyName.orEmpty())
                Note(s.bus?.BusTypeName.orEmpty())
                listOf(
                        s.pickup?.PickupTime to s.pickup?.PickupName,
                        s.drop?.DropoffTime to s.drop?.DropoffName,
                    )
                    .forEachIndexed { i, (time, stop) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Title(time.orEmpty().clockTime())
                            Icon(
                                Icons.Outlined.LocationOn,
                                null,
                                Modifier.padding(horizontal = 10.dp),
                                tint = positive,
                            )
                            Column {
                                Title(stop.orEmpty())
                                Note(time.orEmpty().tripTime())
                            }
                        }
                        if (i == 0) Note("Journey duration  •  ${s.bus?.Duration.orEmpty()}")
                    }
                HorizontalDivider()
                Title("Seat details")
                s.selected.forEach {
                    Surface(shape = CircleShape, color = positive.copy(alpha = .1f)) {
                        Text(
                            "${it.seat_no}  •  " + if (it.deck == 1) "Lower deck" else "Upper deck",
                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    Column {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = curves) {
                Column(
                    Modifier.fillMaxWidth().padding(gap),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        s.bus?.CompanyName.orEmpty(),
                        Modifier.align(Alignment.CenterHorizontally),
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.pickup?.PickupTime.orEmpty().tripTime(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(s.pickup?.PickupName.orEmpty())
                        }
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(horizontal = 8.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(
                                s.drop?.DropoffTime.orEmpty().tripTime(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(s.drop?.DropoffName.orEmpty())
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.EventSeat, null, Modifier.size(18.dp))
                        Text(
                            "  ${s.selected.size} " + if (s.selected.size == 1) "seat" else "seats",
                            Modifier.weight(1f),
                        )
                        TextButton({ details = true }) {
                            Text(
                                "View details",
                                textDecoration =
                                    androidx.compose.ui.text.style.TextDecoration.Underline,
                            )
                        }
                    }
                }
            }
            Panel {
                var editContact by rememberSaveable { mutableStateOf(true) }
                val validContact =
                    s.phone.matches(Regex("[6-9][0-9]{9}")) &&
                        android.util.Patterns.EMAIL_ADDRESS.matcher(s.email).matches()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Title("Contact details") }
                    if (validContact)
                        TextButton({ editContact = !editContact }) {
                            Text(if (editContact) "Done" else "Edit")
                        }
                }
                if (!editContact && validContact) {
                    Text("+91 ${s.phone}")
                    Text(s.email)
                } else {
                    Field(
                        "Mobile number",
                        s.phone,
                        KeyboardType.Phone,
                        contentType = ContentType.PhoneNumberNational,
                        imeAction = ImeAction.Next,
                    ) {
                        vm.contact(phone = normalizeIndianPhone(it))
                    }
                    Field(
                        "Email address",
                        s.email,
                        KeyboardType.Email,
                        contentType = ContentType.EmailAddress,
                        imeAction = ImeAction.Next,
                    ) {
                        vm.contact(email = it.trim())
                    }
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(s.rememberContact, role = Role.Checkbox,
                        onValueChange = vm::rememberContact).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(s.rememberContact, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Remember phone and email on this device")
                }
                if (s.rememberContact) Note("Saved securely when you hold seats. Uncheck to forget.")
            }
            Panel {
                Title("Passenger details")
                Note(
                    "${s.selected.count { s.riders[it.seat_no]?.valid(it) == true }}/${s.selected.size} selected"
                )
                s.selected.forEach { seat ->
                    val rider = s.riders[seat.seat_no] ?: Rider()
                    Row(
                        Modifier.fillMaxWidth()
                            .background(
                                if (rider.valid(seat)) colors.surface else colors.primaryContainer,
                                CircleShape,
                            )
                            .clickable { editing = seat.seat_no }
                            .padding(horizontal = 14.dp)
                            .heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.PersonOutline, null)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(
                                if (rider.valid(seat)) rider.name else "Add new passenger",
                                fontWeight = FontWeight.Bold,
                            )
                            Note(
                                "Seat ${seat.seat_no}" +
                                    if (rider.valid(seat)) " • ${rider.age} years • ${rider.gender}"
                                    else ""
                            )
                        }
                        Icon(
                            if (rider.valid(seat)) Icons.Outlined.Edit else Icons.Outlined.Add,
                            "Edit passenger",
                        )
                    }
                }
                s.savedRiders.forEach { saved ->
                    val candidate =
                        Rider(saved.name, saved.ageAt(s.date)?.toString().orEmpty(), saved.gender)
                    val assigned = s.selected.firstOrNull { s.riders[it.seat_no] == candidate }
                    val available =
                        s.selected.firstOrNull {
                            s.riders[it.seat_no]?.valid(it) != true && candidate.valid(it)
                        }
                    if (assigned != null || available != null) {
                        HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(assigned != null, role = Role.Checkbox) {
                                    if (assigned != null)
                                        vm.rider(assigned, Rider(gender = assigned.restriction))
                                    else if (available != null) vm.rider(available, candidate)
                                }
                                .heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.PersonOutline,
                                null,
                                Modifier.background(colors.tertiaryContainer, CircleShape)
                                    .padding(8.dp),
                            )
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(saved.name)
                                Note("${candidate.gender}  •  ${candidate.age} years")
                            }
                            Checkbox(assigned != null, null)
                        }
                    }
                }
            }
            s.selected
                .firstOrNull { it.seat_no == editing }
                ?.let { seat ->
                    var r by remember(seat) { mutableStateOf(s.riders[seat.seat_no] ?: Rider()) }
                    ModalBottomSheet(
                        onDismissRequest = { editing = null },
                        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
                    ) {
                        Column(
                            Modifier.imePadding()
                                .verticalScroll(rememberScrollState())
                                .padding(gap),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SheetHeading("Add passenger") { editing = null }
                            Note("Seat ${seat.seat_no}")
                            if (s.savedRiders.isNotEmpty())
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    s.savedRiders.forEach { saved ->
                                        AssistChip(
                                            {
                                                r =
                                                    Rider(
                                                        saved.name,
                                                        saved.ageAt(s.date)?.toString().orEmpty(),
                                                        saved.gender,
                                                    )
                                            },
                                            { Text(saved.name) },
                                            enabled =
                                                saved.gender in listOf("M", "F") &&
                                                    (seat.restriction.isBlank() ||
                                                        saved.gender == seat.restriction),
                                        )
                                    }
                                }
                            Field(
                                "Full name",
                                r.name,
                                isError = r.name.isNotEmpty() && !r.validName,
                                supportingText =
                                    if (r.name.isNotEmpty() && !r.validName)
                                        "Use at least two letters and no numbers."
                                    else null,
                                contentType = ContentType.PersonFullName,
                                imeAction = ImeAction.Next,
                            ) {
                                r = r.copy(name = it.take(100))
                            }
                            if (
                                s.signed &&
                                    r.valid(seat) &&
                                    s.savedRiders.none {
                                        it.name == r.name && it.gender == r.gender
                                    }
                            )
                                TextButton({ vm.save(r) }, enabled = !s.busy) {
                                    Text("Save passenger to account")
                                }
                            Field(
                                "Age in years",
                                r.age,
                                KeyboardType.Number,
                                imeAction = ImeAction.Done,
                                isError = r.age.isNotEmpty() && r.age.toIntOrNull() !in 1..120,
                                supportingText =
                                    if (r.age.isNotEmpty() && r.age.toIntOrNull() !in 1..120)
                                        "Enter an age from 1 to 120."
                                    else null,
                            ) {
                                r = r.copy(age = it.filter(Char::isDigit).take(3))
                            }
                            Note("Gender")
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("Male", "Female").forEach { label ->
                                    val g = label.take(1)
                                    val allowed =
                                        seat.restriction.isEmpty() || seat.restriction == g
                                    OutlinedButton(
                                        { r = r.copy(gender = g) },
                                        Modifier.weight(1f).heightIn(min = 48.dp),
                                        enabled = allowed,
                                    ) {
                                        Text(label, Modifier.weight(1f))
                                        RadioButton(r.gender == g, null, enabled = allowed)
                                    }
                                }
                            }
                            Action("Add to passengers list", r.valid(seat)) {
                                vm.rider(seat, r)
                                editing = null
                            }
                        }
                    }
                }
            Panel {
                com.worknai.aibus.feature.offers.Coupon(s, vm)
                if (s.signed)
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(s.wallet, role = Role.Checkbox) { vm.options(wallet = it) }
                            .heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(s.wallet, null, Modifier.padding(end = 12.dp))
                        Text("Use available wallet balance")
                    }
                else Note("Guest bookings are accessible on this device. Keep your ticket number.")
                Note(
                    if (s.coupon.isNotEmpty() && s.discount == null)
                        "Tap Apply to verify your coupon code before holding seats."
                    else
                        "Use the passenger’s full name and an age between 1 and 120. Select a gender for each seat."
                )
            }
        }
        Footer(
            if (s.writing) "Holding seats…" else "Hold seats & review",
            s.validForm && (s.coupon.isEmpty() || s.discount != null) && !s.busy && !s.uncertain,
        ) {
            vm.reserve()
        }
    }
}

@Composable
fun Review(s: State, vm: TravelViewModel) {
    val hold = s.hold ?: return
    val expiry =
        remember(hold) {
            runCatching { Instant.parse(hold.expiresAt).epochSecond }
                .getOrDefault(Instant.now().epochSecond + 600)
        }
    var left by remember(hold) { mutableLongStateOf(expiry - Instant.now().epochSecond) }
    LaunchedEffect(hold) {
        while (left > 0) {
            delay(1000)
            left = expiry - Instant.now().epochSecond
        }
    }
    val baseFare =
        remember(s.selected) { s.selected.sumOf { it.base_fare.toBigDecimal() }.toDouble() }
    val taxFare =
        remember(hold, baseFare) {
            (hold.totalFare.toBigDecimal() - baseFare.toBigDecimal()).toDouble().coerceAtLeast(0.0)
        }
    val finalPayable = s.discount?.finalPayableAmount ?: hold.totalFare
    Column {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Panel {
                Title(
                    if (left > 0) "Seats held for %d:%02d".format(left / 60, left % 60)
                    else "Hold expired. Search again."
                )
                Text(s.bus?.CompanyName.orEmpty())
                Text("${s.pickup?.PickupName}  •  ${s.pickup?.PickupTime.orEmpty().tripTime()}")
                Text("${s.drop?.DropoffName}  •  ${s.drop?.DropoffTime.orEmpty().tripTime()}")
                HorizontalDivider()
                s.selected.forEach {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title(s.riders[it.seat_no]?.name.orEmpty())
                            Note("Seat ${it.seat_no} • " + if (it.deck == 1) "Lower deck" else "Upper deck")
                        }
                        Text(it.total_fare.rupees())
                    }
                }
                Note("${s.email}  •  ${s.phone}")
            }
            Panel {
                Title("Fare breakdown")
                if (baseFare > 0 && taxFare > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Base fare")
                        Note(baseFare.rupees())
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Taxes & operator fees")
                        Note(taxFare.rupees())
                    }
                }
                s.discount?.let { d ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Coupon (${d.coupon.code})", color = positive)
                        Text("-${d.discountAmount.rupees()}", color = positive)
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Title("Payable total")
                    Title(finalPayable.rupees())
                }
                com.worknai.aibus.feature.offers.Coupon(s, vm)
                Note(
                    if (s.wallet)
                        "Your wallet will be charged up to the payable amount. Pay any remainder through Cashfree."
                    else "Cashfree opens in your browser. Close the tab after payment to check your ticket. If debited, wait for confirmation before retrying."
                )
                if (left in 1..89) {
                    Text(
                        "Seat hold expires in less than 90 seconds — complete payment promptly or reselect seats if checkout declines.",
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Note("Leaving this page returns home. Unpaid holds expire automatically.")
            }
        }
        Footer(
            if (s.writing) "Processing…"
            else if (s.wallet) "Pay with wallet" else "Continue to Cashfree",
            left > 0 && (s.coupon.isEmpty() || s.discount != null) && !s.busy && !s.uncertain,
            summary = "Total  ${finalPayable.rupees()}",
        ) {
            vm.checkout()
        }
    }
}
