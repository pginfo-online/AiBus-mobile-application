package com.worknai.aibus.feature.bus

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Composable
private fun Footer(label: String, enabled: Boolean, summary: String = "", action: () -> Unit) {
    Surface(color = colors.surface, shadowElevation = 10.dp) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = gap, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total fare", color = colors.onSurfaceVariant, fontSize = 14.sp)
                    Title(summary.removePrefix("Total  ").trim())
                }
            }
            Action(label, enabled, action)
        }
    }
}

@Composable
private fun SteeringWheelIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(32.dp)) {
        val stroke = 2.6.dp.toPx()
        val r = size.minDimension / 2f - stroke
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(tint, r, c, style = Stroke(stroke))
        drawCircle(tint, r * 0.25f, c)
        // Spokes
        drawLine(tint, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke)
        drawLine(tint, Offset(c.x, c.y), Offset(c.x, c.y + r), stroke)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Seats(s: State, vm: TravelViewModel) {
    val chart = s.chart
    if (chart == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            if (s.busy) SeatMapSkeleton()
            else {
                Box(Modifier.padding(gap)) {
                    Panel {
                        Title("Seat layout unavailable")
                        Note(s.message ?: "Check your connection and reload seats.")
                        s.bus?.let { Action("Reload seats") { vm.chart(it, false) } }
                    }
                }
            }
        }
        return
    }

    val haptics = LocalHapticFeedback.current
    val decks = remember(chart) { chart.Layout.groupBy { it.deck }.toSortedMap() }
    val deckKeys = remember(decks) { decks.keys.toList() }
    val fareTiers =
        remember(chart) {
            chart.baseFareTiers
                .filter { it > 0 }
                .distinct()
                .sorted()
        }
    var selectedFareFilter by rememberSaveable(s.bus?.RouteBusId) { mutableStateOf<Double?>(null) }
    var price by rememberSaveable { mutableStateOf(false) }
    var legend by rememberSaveable { mutableStateOf(false) }
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    var policyInitialTab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Top guidance + fare pills bar
        Surface(color = colors.surface, shadowElevation = 1.dp) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val limit = minOf(6, chart.MaxAllowedSeats)
                    Text(
                        "Select up to $limit " + if (limit == 1) "seat" else "seats",
                        Modifier.weight(1f),
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                    if (chart.CancellationPolicy != null) {
                        TextButton({
                            policyInitialTab = 0
                            showPolicy = true
                        }) {
                            Text("Policy", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton({ legend = true }) {
                        Text("Seat guide", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (fareTiers.size > 1) {
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = gap)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedFareFilter == null,
                            onClick = { selectedFareFilter = null },
                            label = { Text("All fares") },
                            shape = CircleShape,
                        )
                        fareTiers.forEach { fare ->
                            FilterChip(
                                selected = selectedFareFilter == fare,
                                onClick = {
                                    selectedFareFilter =
                                        if (selectedFareFilter == fare) null else fare
                                },
                                label = { Text(fare.rupees()) },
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

        var activeDeck by rememberSaveable(s.bus?.RouteBusId) { mutableStateOf(deckKeys.firstOrNull()) }
        val compact = deckKeys.size > 2

        if (compact && deckKeys.size > 1) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                deckKeys.forEach { deck ->
                    val count = s.selected.count { it.deck == deck }
                    val active = activeDeck == deck
                    Surface(
                        onClick = { activeDeck = deck },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) colors.onSurface else colors.surface,
                        border = BorderStroke(1.dp, if (active) colors.onSurface else colors.outlineVariant),
                    ) {
                        Text(
                            (if (deck == 1) "Lower deck" else "Upper deck") +
                                if (count > 0) " ($count)" else "",
                            Modifier.padding(vertical = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) colors.surface else colors.onSurface,
                        )
                    }
                }
            }
        }

        if (decks.isEmpty()) {
            Box(Modifier.weight(1f).padding(gap)) {
                Panel {
                    Title("No seats available")
                    Action("Refresh seats") { s.bus?.let { vm.chart(it, false) } }
                }
            }
        } else {
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val dual = !compact && deckKeys.size > 1
                val availableWidth =
                    if (dual) (maxWidth * 0.62f).coerceIn(220.dp, 310.dp)
                    else maxWidth - 24.dp
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement =
                            if (dual) Arrangement.spacedBy(12.dp)
                            else Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    ) {
                        deckKeys
                            .filter { !compact || it == activeDeck || activeDeck !in deckKeys }
                            .forEach { deckNo ->
                                val seats = decks[deckNo].orEmpty()
                                if (seats.isNotEmpty()) {
                                    val cols = seats.maxOf { it.column + it.width.coerceAtLeast(1) }
                                    val rows = seats.maxOf { it.row + it.length.coerceAtLeast(1) }
                                    val hasSleeper = seats.any { it.isSleeper }
                                    val innerPad = 10.dp
                                    val outerPad = 8.dp
                                    val cell =
                                        if (dual) ((availableWidth - (innerPad + outerPad) * 2) / cols).coerceIn(48.dp, 68.dp)
                                        else ((availableWidth - (innerPad + outerPad) * 2) / cols).coerceIn(50.dp, 74.dp)
                                    val rowHeight = if (hasSleeper) 64.dp else 72.dp
                                    val width = cell * cols
                                    Surface(
                                        Modifier.width(width + (innerPad + outerPad) * 2),
                                        shape = RoundedCornerShape(20.dp),
                                        color = extras.subtleSurface.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.8f)),
                                    ) {
                                        Column(Modifier.padding(outerPad)) {
                                            Row(
                                                Modifier.fillMaxWidth()
                                                    .heightIn(min = 42.dp)
                                                    .padding(horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    if (deckNo == 1) "Lower deck" else "Upper deck",
                                                    Modifier.weight(1f),
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                                if (deckNo == 1) {
                                                    SteeringWheelIcon(
                                                        colors.onSurfaceVariant.copy(alpha = 0.7f),
                                                        Modifier.size(28.dp),
                                                    )
                                                }
                                            }
                                            Surface(
                                                Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                color = colors.surface,
                                                border = BorderStroke(1.dp, colors.outlineVariant),
                                            ) {
                                                Box(
                                                    Modifier.padding(innerPad)
                                                        .size(width, rowHeight * rows)
                                                ) {
                                                    seats.forEach { seat ->
                                                        val selected = seat in s.selected
                                                        val matchesFare =
                                                            selectedFareFilter == null ||
                                                                !seat.available ||
                                                                seat.displayBaseFare == selectedFareFilter
                                                val tint =
                                                    when {
                                                        !seat.available && seat.isBookedFemale ->
                                                            extras.female.copy(alpha = 0.35f)
                                                        !seat.available && seat.isBookedMale ->
                                                            extras.male.copy(alpha = 0.35f)
                                                        !seat.available -> colors.outlineVariant
                                                        seat.restriction == "F" -> extras.female
                                                        seat.restriction == "M" -> extras.male
                                                        else -> extras.success
                                                    }
                                                val bgColor by
                                                    animateColorAsState(
                                                        targetValue =
                                                            when {
                                                                selected -> tint
                                                                !seat.available && seat.isBookedFemale ->
                                                                    extras.femaleSoft.copy(alpha = 0.55f)
                                                                !seat.available && seat.isBookedMale ->
                                                                    extras.maleSoft.copy(alpha = 0.55f)
                                                                seat.available -> colors.surface
                                                                else -> extras.subtleSurface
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
                                                    if (seat.available) seat.displayBaseFare.rupees()
                                                    else "Sold"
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
                                                        .alpha(if (matchesFare || selected) 1f else 0.32f)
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
                                                        .padding(horizontal = 5.dp, vertical = 3.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                ) {
                                                    RedBusSeatTile(
                                                        seat = seat,
                                                        selected = selected,
                                                        tint = tint,
                                                        fill = bgColor,
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        label,
                                                        fontSize = 11.sp,
                                                        lineHeight = 13.sp,
                                                        fontWeight =
                                                            if (selected) FontWeight.Bold
                                                            else FontWeight.Medium,
                                                        color =
                                                            if (seat.available) colors.onSurface
                                                            else colors.onSurfaceVariant,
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
            }
        }
    }

        // RedBus-style persistent bottom sheet + selected CTA
        Surface(
            color = colors.surface,
            shadowElevation = 12.dp,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = gap, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val bus = s.bus
                Column(
                    Modifier.fillMaxWidth()
                        .testTag("journey-summary")
                        .pointerInput(Unit) {
                            var travel = 0f
                            detectVerticalDragGestures(
                                onDragStart = { travel = 0f },
                                onDragEnd = {
                                    if (travel < -24.dp.toPx()) {
                                        policyInitialTab = 0
                                        showPolicy = true
                                    }
                                },
                            ) { change, delta ->
                                change.consume()
                                travel += delta
                            }
                        }
                        .clickable(onClickLabel = "Show journey details") {
                            policyInitialTab = 0
                            showPolicy = true
                        },
                ) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally)
                            .size(40.dp, 4.dp)
                            .background(colors.outlineVariant, CircleShape)
                    )
                    Row(
                        Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                bus?.CompanyName.orEmpty(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Note(
                                "${bus?.DepartureTime?.clockTime()} – ${bus?.ArrivalTime?.clockTime()}  •  " +
                                    s.date.format(
                                        java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM")
                                    )
                            )
                        }
                        bus?.ratingLabel?.let { RatingBadge(it) }
                            ?: Surface(shape = RoundedCornerShape(7.dp), color = extras.subtleSurface) {
                                Text(
                                    "☆ Not rated",
                                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.KeyboardArrowUp,
                            "Journey details",
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }

                // Quick highlight chips when no seats selected yet
                AnimatedVisibility(visible = s.selected.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                                0 to "Cancellation policy",
                                1 to "Bus route",
                                2 to "Boarding points",
                                3 to "Dropping points",
                            )
                            .forEach { (tabIdx, label) ->
                                Surface(
                                    onClick = {
                                        policyInitialTab = tabIdx
                                        showPolicy = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.subtleSurface,
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                ) {
                                    Text(
                                        label,
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                    }
                }

                AnimatedVisibility(visible = s.selected.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = colors.outlineVariant)
                        FareSummary(s) { price = true }
                        Action("Select boarding & dropping points") { vm.go(Page.Points) }
                    }
                }
            }
        }
    }

    if (price && s.selected.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { price = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SheetHeading("Price breakup") { price = false }
                s.selected.forEach { seat ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Seat ${seat.seat_no}", fontWeight = FontWeight.SemiBold)
                            Note(
                                (if (seat.deck == 1) "Lower deck" else "Upper deck") +
                                    if (seat.isSleeper) " • Sleeper" else " • Seater"
                            )
                        }
                        Title(seat.displayBaseFare.rupees())
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                FareSummary(s, expanded = true) { price = false }
                Action("Select boarding & dropping points") {
                    price = false
                    vm.go(Page.Points)
                }
            }
        }
    }

    if (legend) {
        ModalBottomSheet(
            onDismissRequest = { legend = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SheetHeading("Seat guide") { legend = false }
                listOf(
                        Triple(extras.success, "Available", "General seat open for anyone"),
                        Triple(extras.female, "Women only (F)", "Reserved for female passengers"),
                        Triple(extras.male, "Men only (M)", "Reserved for male passengers"),
                        Triple(colors.outlineVariant, "Sold", "Already booked or unavailable"),
                    )
                    .forEach { (tint, title, desc) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(30.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (title == "Sold") extras.subtleSurface else colors.surface)
                                    .border(1.8.dp, tint, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (title == "Sold") {
                                    Icon(Icons.Outlined.Close, null, Modifier.size(16.dp), tint = colors.outline)
                                }
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Note(desc)
                            }
                        }
                    }
                Action("Got it") { legend = false }
            }
        }
    }

    if (showPolicy) {
        val slabs = runCatching { chart.CancellationPolicy?.jsonArray }.getOrNull().orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showPolicy = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            val sections =
                listOf("Cancellation policy", "Bus route", "Boarding points", "Dropping points")
            val list = rememberLazyListState(initialFirstVisibleItemIndex = policyInitialTab)
            val scope = rememberCoroutineScope()
            var scrollJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            var target by rememberSaveable(policyInitialTab) { mutableIntStateOf(policyInitialTab) }
            val active by remember {
                derivedStateOf {
                    if (!list.canScrollForward && target >= list.firstVisibleItemIndex) target
                    else list.firstVisibleItemIndex.coerceAtMost(sections.lastIndex)
                }
            }
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
                Box(Modifier.padding(horizontal = gap)) {
                    SheetHeading("Journey details") { showPolicy = false }
                }
                PrimaryScrollableTabRow(
                    selectedTabIndex = active,
                    containerColor = colors.surface,
                    edgePadding = 8.dp,
                ) {
                    sections.forEachIndexed { index, label ->
                        Tab(
                            selected = index == active,
                            onClick = {
                                target = index
                                scrollJob?.cancel()
                                scrollJob = scope.launch { list.animateScrollToItem(index) }
                            },
                            text = { Text(label, fontWeight = FontWeight.SemiBold) },
                        )
                    }
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = list,
                    contentPadding = PaddingValues(horizontal = gap, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Title(sections[0])
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(extras.subtleSurface, RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    "Cancellation time",
                                    Modifier.weight(1f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    "Operator fee",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                            if (slabs.isNotEmpty()) {
                                Note("Final refund is confirmed live before cancelling.")
                            }
                            HorizontalDivider(color = colors.outlineVariant)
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
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Text(whenText, Modifier.weight(1f), fontSize = 14.sp)
                                        Text(chargeText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                                }
                            }
                            if (s.bus?.NonRefundable == true || chart.NonRefundable) {
                                StatusPill(
                                    "Non-refundable fare",
                                    colors.errorContainer,
                                    colors.error,
                                )
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Title(sections[1])
                            Surface(shape = curves, color = colors.primaryContainer) {
                                Column(
                                    Modifier.fillMaxWidth().padding(gap),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Title(s.route.title)
                                    Text(
                                        listOfNotNull(
                                                s.bus?.CompanyName,
                                                s.bus?.Duration?.takeIf { it.isNotBlank() },
                                            )
                                            .joinToString("  •  ")
                                    )
                                    Note(s.bus?.BusTypeName.orEmpty())
                                }
                            }
                            if (s.bus?.Amenities?.isNotEmpty() == true) {
                                Text("Amenities", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    s.bus.Amenities.forEach { amenity ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = extras.subtleSurface,
                                        ) {
                                            Text(
                                                amenity,
                                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            }
                            Note(
                                (chart.BoardingPoints.map { it.PickupName } +
                                        chart.DroppingPoints.map { it.DropoffName })
                                    .distinct()
                                    .joinToString("  →  ")
                            )
                        }
                    }
                    item {
                        JourneyStops(
                            sections[2],
                            s.from?.name.orEmpty(),
                            chart.BoardingPoints.map { it.PickupTime to it.PickupName },
                        )
                    }
                    item {
                        JourneyStops(
                            sections[3],
                            s.to?.name.orEmpty(),
                            chart.DroppingPoints.map { it.DropoffTime to it.DropoffName },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RedBusSeatTile(
    seat: Seat,
    selected: Boolean,
    tint: Color,
    fill: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (seat.isSleeper) 8.dp else 9.dp),
        color = fill,
        border = BorderStroke(if (selected) 2.dp else 1.5.dp, tint),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Subtle armrest / pillow accent matching RedBus sleeper & seater silhouettes
            if (seat.isSleeper) {
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .fillMaxWidth(0.64f)
                        .height(6.dp)
                        .background(
                            if (selected) Color.White.copy(alpha = 0.35f)
                            else tint.copy(alpha = 0.22f),
                            RoundedCornerShape(3.dp),
                        )
                )
            } else {
                // Seater bottom cushion bar
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .fillMaxWidth(0.76f)
                        .height(5.dp)
                        .background(
                            if (selected) Color.White.copy(alpha = 0.35f)
                            else tint.copy(alpha = 0.22f),
                            RoundedCornerShape(3.dp),
                        )
                )
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    !seat.available ->
                        Icon(
                            Icons.Outlined.PersonOff,
                            null,
                            Modifier.size(16.dp),
                            tint = colors.outline,
                        )
                    selected ->
                        Icon(
                            Icons.Outlined.Check,
                            null,
                            Modifier.size(18.dp),
                            tint = Color.White,
                        )
                    else ->
                        Text(
                            seat.seat_no + seat.restriction,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            maxLines = 1,
                        )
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
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    time.tripTime(),
                    Modifier.weight(0.38f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Box(
                    Modifier.padding(horizontal = 10.dp)
                        .size(8.dp)
                        .background(colors.primary, CircleShape)
                )
                Text(name, Modifier.weight(0.62f), fontSize = 14.sp)
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun FareSummary(s: State, expanded: Boolean = false, click: () -> Unit) {
    val count = s.selected.size
    val label =
        if (count == 1) "1 seat selected"
        else "$count seats selected"
    val baseTotal =
        remember(s.selected) {
            s.selected.sumOf { it.displayBaseFare.toBigDecimal() }.toDouble()
        }
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = "Price breakup", onClick = click)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            baseTotal.rupees(),
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Icon(
            if (expanded) Icons.Outlined.IndeterminateCheckBox else Icons.Outlined.AddBox,
            "Price breakup",
            Modifier.padding(start = 8.dp),
            tint = colors.onSurface,
        )
    }
}

@Composable
fun Points(s: State, vm: TravelViewModel) {
    val chart = s.chart ?: return
    var boardingSelected by rememberSaveable { mutableStateOf(true) }
    var search by rememberSaveable(boardingSelected) { mutableStateOf("") }
    val board = boardingSelected
    val rawPickups = chart.BoardingPoints
    val rawDrops = chart.DroppingPoints
    val filteredPickups =
        remember(rawPickups, search) {
            if (search.isBlank()) rawPickups
            else
                rawPickups.filter {
                    it.PickupName.contains(search.trim(), ignoreCase = true) ||
                        it.Address.contains(search.trim(), ignoreCase = true)
                }
        }
    val filteredDrops =
        remember(rawDrops, search) {
            if (search.isBlank()) rawDrops
            else
                rawDrops.filter {
                    it.DropoffName.contains(search.trim(), ignoreCase = true) ||
                        it.Address.contains(search.trim(), ignoreCase = true)
                }
        }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Surface(color = colors.surface, shadowElevation = 2.dp) {
            PrimaryTabRow(
                selectedTabIndex = if (board) 0 else 1,
                containerColor = colors.surface,
            ) {
                Tab(
                    selected = board,
                    onClick = { boardingSelected = true },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Boarding points", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                s.pickup?.PickupName ?: s.from?.name.orEmpty(),
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
                Tab(
                    selected = !board,
                    onClick = { boardingSelected = false },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Dropping points", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                s.drop?.DropoffName ?: s.to?.name.orEmpty(),
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
            }
        }

        val listSize = if (board) rawPickups.size else rawDrops.size
        if (listSize > 5) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it.take(60) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 10.dp),
                singleLine = true,
                shape = CircleShape,
                placeholder = {
                    Text(if (board) "Search boarding point" else "Search dropping point")
                },
                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton({ search = "" }) { Icon(Icons.Outlined.Close, "Clear") }
                    }
                },
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                    ),
            )
        }

        val activeCount = if (board) filteredPickups.size else filteredDrops.size
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(gap),
        ) {
            if (activeCount == 0) {
                item {
                    Panel {
                        Title("No stops found")
                        Note(
                            if (search.isNotBlank()) "Try a different keyword or clear search."
                            else "No stops available. Choose another bus."
                        )
                    }
                }
            } else {
                item {
                    // Single unified RedBus white card for all points
                    Surface(
                        Modifier.fillMaxWidth(),
                        shape = curves,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        shadowElevation = 2.dp,
                    ) {
                        Column {
                            Surface(color = extras.subtleSurface) {
                                Text(
                                    if (board) "All boarding points in ${s.from?.name.orEmpty()}"
                                    else "All dropping points in ${s.to?.name.orEmpty()}",
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            if (board) {
                                filteredPickups.forEachIndexed { index, p ->
                                    val selected = p == s.pickup
                                    PointRow(
                                        time = p.PickupTime.clockTime(),
                                        date = p.PickupTime.shortTripDate(),
                                        name = p.PickupName,
                                        detail =
                                            listOf(p.Address, p.Landmark.orEmpty())
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                        selected = selected,
                                    ) {
                                        vm.board(p)
                                        boardingSelected = false
                                    }
                                    if (index < filteredPickups.lastIndex) {
                                        HorizontalDivider(color = colors.outlineVariant)
                                    }
                                }
                            } else {
                                filteredDrops.forEachIndexed { index, d ->
                                    val selected = d == s.drop
                                    PointRow(
                                        time = d.DropoffTime.clockTime(),
                                        date = d.DropoffTime.shortTripDate(),
                                        name = d.DropoffName,
                                        detail =
                                            listOf(d.Address, d.Landmark.orEmpty())
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                        selected = selected,
                                    ) {
                                        vm.drop(d)
                                    }
                                    if (index < filteredDrops.lastIndex) {
                                        HorizontalDivider(color = colors.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Footer("Proceed", s.pickup != null && s.drop != null) { vm.go(Page.Passengers) }
    }
}

@Composable
private fun PointRow(
    time: String,
    date: String,
    name: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) extras.blushSoft else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(68.dp)) {
            Text(time, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (date.isNotBlank()) {
                Text(date, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (detail.isNotBlank()) {
                Note(detail)
            }
        }
        RadioButton(selected = selected, onClick = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Passengers(s: State, vm: TravelViewModel) {
    var details by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    if (details) {
        ModalBottomSheet(
            onDismissRequest = { details = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SheetHeading("Booking details") { details = false }
                Column {
                    Title(s.bus?.CompanyName.orEmpty())
                    Note(
                        "${s.selected.size} " +
                            (if (s.selected.size == 1) "seat" else "seats") +
                            " • " +
                            s.bus?.BusTypeName.orEmpty()
                    )
                }
                // RedBus-style timeline between Boarding & Dropping
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Column(
                        Modifier.width(60.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(s.pickup?.PickupTime.orEmpty().clockTime(), fontWeight = FontWeight.Bold)
                            Note(s.pickup?.PickupTime.orEmpty().shortTripDate())
                        }
                        if (!s.bus?.Duration.isNullOrBlank()) {
                            Text(
                                s.bus.Duration,
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Column {
                            Text(s.drop?.DropoffTime.orEmpty().clockTime(), fontWeight = FontWeight.Bold)
                            Note(s.drop?.DropoffTime.orEmpty().shortTripDate())
                        }
                    }
                    Column(
                        Modifier.padding(horizontal = 10.dp).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(9.dp).background(colors.onSurface, CircleShape))
                        Box(Modifier.weight(1f).width(2.dp).background(colors.outlineVariant))
                        Box(Modifier.size(9.dp).background(colors.primary, CircleShape))
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(s.pickup?.PickupName.orEmpty(), fontWeight = FontWeight.Bold)
                            if (!s.pickup?.Address.isNullOrBlank()) Note(s.pickup.Address)
                        }
                        Spacer(Modifier.height(22.dp))
                        Column {
                            Text(s.drop?.DropoffName.orEmpty(), fontWeight = FontWeight.Bold)
                            if (!s.drop?.Address.isNullOrBlank()) Note(s.drop.Address)
                        }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Title("Seat details")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    s.selected.forEach {
                        Surface(shape = RoundedCornerShape(10.dp), color = extras.successSoft) {
                            Text(
                                "${it.seat_no}  •  " +
                                    if (it.deck == 1) "Lower deck" else "Upper deck",
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = extras.success,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    var showPassengerBreakup by rememberSaveable { mutableStateOf(false) }
    val baseSelectedFare =
        remember(s.selected) {
            s.selected.sumOf { it.displayBaseFare.toBigDecimal() }.toDouble()
        }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Edge-to-edge RedBus summary header card (21_passengers.png)
            Surface(color = colors.surface, shadowElevation = 1.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(gap),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HorizontalDivider(Modifier.weight(1f), color = colors.outlineVariant)
                        Text(
                            s.bus?.CompanyName.orEmpty(),
                            Modifier.padding(horizontal = 10.dp),
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        HorizontalDivider(Modifier.weight(1f), color = colors.outlineVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.pickup?.PickupTime.orEmpty().tripTime(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                s.pickup?.PickupName.orEmpty(),
                                fontSize = 13.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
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
                                s.drop?.DropoffTime.orEmpty().tripTime(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                s.drop?.DropoffName.orEmpty(),
                                fontSize = 13.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = extras.subtleSurface,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.EventSeat, null, Modifier.size(16.dp))
                                Text(
                                    "  ${s.selected.size} " +
                                        if (s.selected.size == 1) "seat" else "seats",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton({ details = true }) {
                            Text(
                                "View details",
                                fontWeight = FontWeight.Bold,
                                textDecoration = TextDecoration.Underline,
                            )
                        }
                    }
                }
            }

            Column(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Panel {
                    var editContact by rememberSaveable { mutableStateOf(true) }
                    val validPhone = s.phone.matches(Regex("[6-9][0-9]{9}"))
                    val validEmail =
                        android.util.Patterns.EMAIL_ADDRESS.matcher(s.email).matches()
                    val validContact = validPhone && validEmail
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title("Contact details")
                            Note("Ticket details will be sent to")
                        }
                        if (validContact) {
                            TextButton({ editContact = !editContact }) {
                                Text(
                                    if (editContact) "Done" else "Edit",
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = TextDecoration.Underline,
                                )
                            }
                        }
                    }
                    if (!editContact && validContact) {
                        Text("+91 ${s.phone}", fontWeight = FontWeight.Medium)
                        Text(s.email, color = colors.onSurfaceVariant)
                    } else {
                        Field(
                            "Mobile number",
                            s.phone,
                            KeyboardType.Phone,
                            contentType = ContentType.PhoneNumberNational,
                            imeAction = ImeAction.Next,
                            isError = s.phone.isNotEmpty() && !validPhone,
                            supportingText =
                                if (s.phone.isNotEmpty() && !validPhone)
                                    "Enter a 10-digit Indian mobile number"
                                else null,
                        ) {
                            vm.contact(phone = normalizeIndianPhone(it))
                        }
                        Field(
                            "Email address",
                            s.email,
                            KeyboardType.Email,
                            contentType = ContentType.EmailAddress,
                            imeAction = ImeAction.Next,
                            isError = s.email.isNotEmpty() && !validEmail,
                            supportingText =
                                if (s.email.isNotEmpty() && !validEmail)
                                    "Enter a valid email address"
                                else null,
                        ) {
                            vm.contact(email = it.trim())
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(
                                s.rememberContact,
                                role = Role.Checkbox,
                                onValueChange = vm::rememberContact,
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(s.rememberContact, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Remember phone and email on this device", fontSize = 13.sp)
                    }
                    if (s.rememberContact) {
                        Note("Saved securely when you hold seats. Uncheck to forget.")
                    }
                }

                Panel {
                    val assignedCount = s.selected.count { s.riders[it.seat_no]?.valid(it) == true }
                    val nextUnfilledSeat =
                        s.selected.firstOrNull { s.riders[it.seat_no]?.valid(it) != true }
                            ?: s.selected.firstOrNull()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title("Passenger details")
                            Note("$assignedCount/${s.selected.size} Selected")
                        }
                    }
                    if (nextUnfilledSeat != null) {
                        Surface(
                            onClick = { editing = nextUnfilledSeat.seat_no },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primaryContainer,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.PersonAddAlt,
                                    null,
                                    Modifier.size(19.dp),
                                    tint = colors.onPrimaryContainer,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Add new passenger",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = colors.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    s.selected.forEach { seat ->
                        val rider = s.riders[seat.seat_no] ?: Rider()
                        val isFilled = rider.valid(seat)
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.65f))
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { editing = seat.seat_no }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.PersonOutline,
                                    null,
                                    Modifier.size(20.dp),
                                    tint = if (isFilled) colors.secondary else colors.onSurfaceVariant,
                                )
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    if (isFilled) rider.name else "Select passenger for seat ${seat.seat_no}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                )
                                Note(
                                    if (isFilled) {
                                        val genderName = if (rider.gender == "F") "Female" else "Male"
                                        "$genderName, ${rider.age} Years"
                                    } else {
                                        if (seat.restriction.isNotEmpty())
                                            "Tap to enter details (${if (seat.restriction == "F") "Women only" else "Men only"})"
                                        else "Tap to add passenger details"
                                    }
                                )
                            }
                            Text(
                                "Seat: ${seat.seat_no}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurfaceVariant,
                            )
                            Checkbox(
                                checked = isFilled,
                                onCheckedChange = { checked ->
                                    if (!checked && isFilled) {
                                        vm.rider(seat, Rider(gender = seat.restriction))
                                    } else {
                                        editing = seat.seat_no
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                            )
                        }
                    }

                    s.savedRiders.forEach { saved ->
                        val candidate =
                            Rider(
                                saved.name,
                                saved.ageAt(s.date)?.toString().orEmpty(),
                                saved.gender,
                            )
                        val alreadyAssigned = s.selected.any { s.riders[it.seat_no] == candidate }
                        val available =
                            s.selected.firstOrNull {
                                s.riders[it.seat_no]?.valid(it) != true && candidate.valid(it)
                            }
                        if (!alreadyAssigned && available != null) {
                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.65f))
                            Row(
                                Modifier.fillMaxWidth()
                                    .toggleable(false, role = Role.Checkbox) {
                                        vm.rider(available, candidate)
                                    }
                                    .heightIn(min = 56.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(38.dp)
                                        .clip(CircleShape)
                                        .background(extras.subtleSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.PersonOutline,
                                        null,
                                        Modifier.size(20.dp),
                                        tint = colors.onSurfaceVariant,
                                    )
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(saved.name, fontWeight = FontWeight.Medium)
                                    val genderName = if (candidate.gender == "F") "Female" else "Male"
                                    Note("$genderName, ${candidate.age} Years")
                                }
                                Checkbox(false, null)
                            }
                        }
                    }
                }

                // RedBus-style optional GSTIN card
                Panel {
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(s.hasGst, role = Role.Checkbox) {
                                vm.setGst(it)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "I have a GST number (optional)?",
                            Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Checkbox(
                            checked = s.hasGst,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                        )
                    }
                    AnimatedVisibility(visible = s.hasGst) {
                        Column(
                            Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Field(
                                "GSTIN",
                                s.gstNumber,
                                imeAction = ImeAction.Next,
                            ) {
                                vm.setGst(true, number = it, company = s.gstCompany)
                            }
                            Field(
                                "Business / Company name",
                                s.gstCompany,
                                imeAction = ImeAction.Done,
                            ) {
                                vm.setGst(true, number = s.gstNumber, company = it)
                            }
                        }
                    }
                    if (!s.signed) {
                        Note("Guest bookings are accessible on this device. Keep your ticket number.")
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
                        SheetHeading("Add passenger") { editing = null }
                        StatusPill("Seat ${seat.seat_no}", extras.subtleSurface, colors.onSurface)
                        if (s.savedRiders.isNotEmpty()) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                s.savedRiders.forEach { saved ->
                                    AssistChip(
                                        onClick = {
                                            r =
                                                Rider(
                                                    saved.name,
                                                    saved.ageAt(s.date)?.toString().orEmpty(),
                                                    saved.gender,
                                                )
                                        },
                                        label = { Text(saved.name) },
                                        enabled =
                                            saved.gender in listOf("M", "F") &&
                                                (seat.restriction.isBlank() ||
                                                    saved.gender == seat.restriction),
                                    )
                                }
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
                        ) {
                            TextButton({ vm.save(r) }, enabled = !s.busy) {
                                Text("Save passenger to account")
                            }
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
                                val allowed = seat.restriction.isEmpty() || seat.restriction == g
                                val chosen = r.gender == g
                                Surface(
                                    onClick = { if (allowed) r = r.copy(gender = g) },
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                                    shape = CircleShape,
                                    color =
                                        if (chosen) colors.primaryContainer else colors.surface,
                                    border =
                                        BorderStroke(
                                            1.dp,
                                            if (chosen) colors.primary else colors.outlineVariant,
                                        ),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            label,
                                            Modifier.weight(1f),
                                            fontWeight = FontWeight.Medium,
                                            color =
                                                if (allowed) colors.onSurface
                                                else colors.onSurfaceVariant.copy(alpha = 0.45f),
                                        )
                                        RadioButton(chosen, null, enabled = allowed)
                                    }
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

        if (showPassengerBreakup) {
            ModalBottomSheet(
                onDismissRequest = { showPassengerBreakup = false },
                containerColor = colors.surface,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState())
                        .padding(horizontal = gap)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHeading("Price breakup") { showPassengerBreakup = false }
                    s.selected.forEach { seat ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Seat", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Note("( ${seat.seat_no} )")
                            }
                            Text(
                                seat.displayBaseFare.rupees(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable { showPassengerBreakup = false },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Amount", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Note("Tax excluded")
                        }
                        Text(
                            baseSelectedFare.rupees(),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Icon(
                            Icons.Outlined.IndeterminateCheckBox,
                            "Hide breakup",
                            Modifier.padding(start = 8.dp),
                            tint = colors.onSurface,
                        )
                    }
                    Action(
                        if (s.writing) "Holding seats…" else "Pay now",
                        s.validForm && !s.busy && !s.uncertain,
                    ) {
                        showPassengerBreakup = false
                        vm.reserve()
                    }
                }
            }
        }

        // RedBus sticky bottom bar showing Amount / Tax excluded + Pay now CTA
        Surface(color = colors.surface, shadowElevation = 10.dp) {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = gap, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(onClickLabel = "Price breakup") { showPassengerBreakup = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Amount", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Tax excluded", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                    }
                    Text(
                        baseSelectedFare.rupees(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Icon(
                        if (showPassengerBreakup) Icons.Outlined.IndeterminateCheckBox
                        else Icons.Outlined.AddBox,
                        "Price breakup",
                        Modifier.padding(start = 8.dp),
                        tint = colors.onSurface,
                    )
                }
                Action(
                    if (s.writing) "Holding seats…" else "Pay now",
                    s.validForm && !s.busy && !s.uncertain,
                ) {
                    vm.reserve()
                }
            }
        }
    }
}
