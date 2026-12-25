package com.worknai.aibus.feature.trips

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val travelDate =
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("en-IN"))

private fun Trip.displayDate() =
    runCatching { LocalDate.parse(journeyDate.take(10)).format(travelDate) }
        .getOrDefault(journeyDate.take(10))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Trips(s: State, vm: TravelViewModel, searching: Boolean) {
    var contact by remember(s.signed) { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    val day = today()
    val sections =
        remember(s.trips, s.filter, day) {
            if (s.filter == TripFilter.All) {
                val (upcoming, previous) =
                    s.trips.partition { TripFilter.Upcoming.accepts(it, day) }
                listOf("Upcoming trips" to upcoming.sortedWith(compareBy({ it.journeyDate }, { it.pickupTime })), "Past bookings" to previous)
            } else listOf("" to s.trips)
        }
    val listState = rememberLazyListState()
    LaunchedEffect(searching, s.filter) {
        if (searching || listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }
    PullToRefreshBox(
        modifier = Modifier.fillMaxSize(),
        isRefreshing = s.refreshingTrips,
        onRefresh = vm::refreshTrips,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("trip-list"),
            state = listState,
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!s.signed)
                item(key = "guest_note") {
                    Box(Modifier.padding(horizontal = gap)) { Note("Guest trips on this device") }
                }
            item(key = "ticket_search") {
                    AnimatedVisibility(
                        visible = searching,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Panel(Modifier.padding(horizontal = gap)) {
                            Field("Ticket number, PNR or booking ID", number) {
                                number = it.trim().take(80)
                            }
                            if (!s.signed) {
                                Field("Booking phone or email", contact) { contact = it.take(254) }
                                Note("Use the contact details entered at checkout.")
                            }
                            Action("Find ticket", !s.busy && number.length in 3..80 &&
                                (s.signed || contact.trim().length >= 5)) {
                                vm.lookup(number, contact)
                            }
                        }
                    }
                }
            fun LazyListScope.filters() =
                item(key = "filters") {
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = gap),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TripFilter.entries.forEach { filter ->
                            val active = s.filter == filter
                            FilterChip(
                                active,
                                { if (!active) vm.history(filter = filter) },
                                {
                                    Text(
                                        filter.label,
                                        fontWeight =
                                            if (active) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                shape = RoundedCornerShape(9.dp),
                                colors =
                                    FilterChipDefaults.filterChipColors(
                                        containerColor = colors.surface,
                                        selectedContainerColor = colors.primaryContainer,
                                        selectedLabelColor = colors.onPrimaryContainer,
                                    ),
                                border =
                                    FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = active,
                                        borderColor = colors.outlineVariant,
                                        selectedBorderWidth = 0.dp,
                                    ),
                            )
                        }
                    }
                }
            filters()
            if (s.message != null && !s.busy) item(key = "history_error") {
                Panel(Modifier.padding(horizontal = gap)) {
                    Note(s.message)
                    TextButton({ vm.history() }) { Text("Retry") }
                }
            }
            if (s.filter == TripFilter.Past)
                item(key = "past_heading") { GroupHeading("Past bookings") }
            if (s.historyCached)
                item(key = "cached_notice") {
                    Box(Modifier.padding(horizontal = gap)) {
                        Note("Saved copy • Check online for the latest status.")
                    }
                }
            if (s.trips.isEmpty())
                item(key = "empty_trips") {
                    if (s.busy && !s.refreshingTrips) Loading()
                    else
                        Panel(Modifier.padding(horizontal = gap)) {
                            Title(
                                if (s.message == null)
                                    when (s.filter) {
                                        TripFilter.Past -> "No past bookings"
                                        TripFilter.Upcoming -> "No upcoming trips"
                                        TripFilter.Cancelled -> "No cancelled trips"
                                        else -> "No bookings yet"
                                    }
                                else "Bookings unavailable"
                            )
                            if (!s.signed)
                                TextButton({ vm.go(Page.Account) }) {
                                    Text("Sign in to see account bookings")
                                }
                            Action("Find a bus") { vm.go(Page.Home) }
                        }
                }
            sections.forEach { (heading, trips) ->
                if (heading.isNotEmpty() && trips.isNotEmpty()) {
                    item(key = "heading_$heading") { GroupHeading(heading) }
                }
                items(trips, key = { it.id }, contentType = { "trip" }) { t ->
                    BookingCard(
                        t,
                        vm,
                        TripFilter.Upcoming.accepts(t, day),
                        !s.busy && !s.historyCached,
                        Modifier.animateItem(),
                    )
                }
            }
            if (s.cursor != null)
                item(key = "load_more") { Action("Load more", !s.busy) { vm.history(true) } }
        }
    }
}

@Composable
private fun GroupHeading(label: String) {
    Text(
        label,
        Modifier.padding(horizontal = gap, vertical = 2.dp).semantics { heading() },
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun BookingCard(
    t: Trip,
    vm: TravelViewModel,
    upcoming: Boolean,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    val cancelled = t.status == "CANCELLED"
    val status =
        when {
            cancelled -> "Cancelled"
            t.status == "CONFIRMED" && !upcoming -> "Past trip"
            else -> t.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    Surface(
        modifier
            .fillMaxWidth()
            .padding(horizontal = gap)
            .then(if (live) Modifier.testTag("live-booking") else Modifier)
            .clickable(onClickLabel = "See details") { vm.details(t) },
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        shadowElevation = if (upcoming) 2.dp else 0.dp,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .6f)),
    ) {
        Column {
            if (upcoming) JourneySky(t)
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!upcoming) Brand(34.dp)
                    Text(
                        if (upcoming) "Bus to ${t.toCityName}" else "  ${t.bookingNumber}",
                        Modifier.weight(1f),
                        fontSize = if (upcoming) 21.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color =
                            if (cancelled) colors.surfaceVariant
                            else if (t.status == "CONFIRMED") positive.copy(alpha = .12f)
                            else colors.tertiaryContainer,
                    ) {
                        Text(
                            status,
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color =
                                if (t.status == "CONFIRMED") positive
                                else if (cancelled) colors.onSurfaceVariant
                                else colors.onTertiaryContainer,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (!upcoming)
                    Text(
                        t.title,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                if (!upcoming)
                    Text(
                        t.displayDate() + "  •  " + t.pickupTime.clockTime(),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                Spacer(Modifier.height(4.dp))
                if (upcoming) {
                    Title(t.operatorName)
                    Note(
                        "${t.pickupLocation}, ${t.fromCityName} → ${t.dropoffLocation}, ${t.toCityName}"
                    )
                } else Note(t.operatorName)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PeopleOutline, null, Modifier.size(18.dp))
                    Box(Modifier.weight(1f)) { Note(" " + t.seats.joinToString(", ", prefix = "Seats  ") { it.seatNo } + if (upcoming) "  •  ${t.bookingNumber}" else "") }
                    Text("₹" + t.totalFare.content, fontWeight = FontWeight.Bold)
                }
                t.refunds.forEach { refund ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Refund ₹" +
                            refund.amount.content +
                            " • " +
                            refund.status.lowercase().replace('_', ' ').replaceFirstChar {
                                it.uppercase()
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (refund.status == "COMPLETED") positive else colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    Modifier.heightIn(min = 50.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "See details",
                        Modifier.weight(1f),
                        color = colors.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!upcoming && t.fromCityId != null && t.toCityId != null)
                        TextButton({ vm.rebook(t) }) { Text("Book again") }
                    else Icon(Icons.Outlined.ChevronRight, null, tint = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun JourneySky(t: Trip) {
    var boarding by rememberSaveable(t.id) { mutableStateOf(false) }
    if (boarding) AlertDialog(
        onDismissRequest = { boarding = false },
        title = { Title("Boarding point") },
        text = { BoardingDetails(t) },
        confirmButton = { TextButton({ boarding = false }) { Text("Close") } },
    )
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 132.dp)
            .background(Brush.verticalGradient(listOf(Color(0xff36317f), Color(0xff827ae0))))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            repeat(36) { n ->
                drawCircle(
                    Color.White.copy(alpha = .72f),
                    (1 + n % 3) * .6f,
                    Offset((n * 43 % 101) * w / 101, (n * 71 % 97) * h / 143),
                )
            }
            fun hill(y: Float, color: Color, rise: Float) {
                drawPath(
                    Path().apply {
                        moveTo(0f, y * h)
                        cubicTo(.32f * w, (y + rise) * h, .75f * w, (y - rise) * h, w, .71f * h)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    },
                    color,
                )
            }
            hill(.65f, Color(0xff6057a9), .55f)
            hill(.78f, Color(0xff413879), -.25f)
            hill(.91f, Color(0xff282451), .15f)
            fun triangle(x: Float, y: Float, span: Float, height: Float, color: Color) {
                drawPath(
                    Path().apply {
                        moveTo(w * x, h * y)
                        lineTo(w * (x - span), h * (y + height))
                        lineTo(w * (x + span), h * (y + height))
                        close()
                    },
                    color,
                )
            }
            listOf(.64f, .73f, .95f).forEach { x ->
                triangle(x, .49f, .032f, .34f, Color(0xff30265c))
                drawLine(Color(0xff30265c), Offset(w * x, h * .79f), Offset(w * x, h * .94f), 5f)
            }
            triangle(.84f, .64f, .084f, .33f, Color(0xffffaa35))
            triangle(.82f, .68f, .046f, .29f, Color(0xffffdf78))
            triangle(.82f, .77f, .026f, .2f, Color(0xff643536))
        }
        Row(Modifier.padding(gap), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    t.pickupTime.clockTime(),
                    color = Color.White,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                )
                Text((if (t.journeyDate.take(10) == today().toString()) "Today • " else "") + t.displayDate(), color = Color.White, fontSize = 14.sp)
            }
            Surface(onClick = { boarding = true }, shape = CircleShape, color = Color.White, contentColor = Color.Black) {
                Row(Modifier.padding(10.dp)) {
                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Boarding point", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
