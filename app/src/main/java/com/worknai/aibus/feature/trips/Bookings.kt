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
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    var filterSheet by rememberSaveable { mutableStateOf(false) }
    val day = today()
    val sections =
        remember(s.trips, s.filter, day) {
            if (s.filter == TripFilter.All) {
                val (upcoming, previous) =
                    s.trips.partition { TripFilter.Upcoming.accepts(it, day) }
                listOf(
                    "Upcoming trips" to upcoming.sortedWith(compareBy({ it.journeyDate }, { it.pickupTime })),
                    "Past bookings" to previous,
                )
            } else listOf("" to s.trips)
        }
    val listState = rememberLazyListState()
    LaunchedEffect(searching, s.filter) {
        if (searching || listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }
    val pullState = rememberPullToRefreshState()

    PullToRefreshBox(
        modifier = Modifier.fillMaxSize().background(colors.background),
        state = pullState,
        isRefreshing = s.refreshingTrips,
        onRefresh = vm::refreshTrips,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = s.refreshingTrips,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = colors.surface,
                color = colors.primary,
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("trip-list"),
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!s.signed) {
                item(key = "guest_note") {
                    Box(Modifier.padding(horizontal = gap)) {
                        Surface(shape = RoundedCornerShape(10.dp), color = colors.surface) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.Devices,
                                    null,
                                    Modifier.size(16.dp),
                                    tint = colors.primary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Note("Guest trips on this device • Sign in to sync across devices")
                            }
                        }
                    }
                }
            }

            item(key = "ticket_search") {
                AnimatedVisibility(
                    visible = searching,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Panel(Modifier.padding(horizontal = gap)) {
                        Title("Find ticket")
                        Field("Ticket number, PNR or booking ID", number) {
                            number = it.trim().take(80)
                        }
                        if (!s.signed) {
                            Field("Booking phone or email", contact) { contact = it.take(254) }
                            Note("Use the contact details entered at checkout.")
                        }
                        Action(
                            "Find ticket",
                            !s.busy &&
                                number.length in 3..80 &&
                                (s.signed || contact.trim().length >= 5),
                        ) {
                            vm.lookup(number, contact)
                        }
                    }
                }
            }

            if (s.message != null && !s.tripsLoading) {
                item(key = "history_error") {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = gap),
                        shape = curves,
                        color = colors.errorContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                s.message,
                                Modifier.weight(1f),
                                color = colors.onErrorContainer,
                                fontSize = 13.sp,
                            )
                            TextButton(vm::refreshTrips) { Text("Retry") }
                        }
                    }
                }
            }

            if (s.historyCached) {
                item(key = "cached_notice") {
                    Box(Modifier.padding(horizontal = gap)) {
                        Note("Saved copy • Pull down to refresh for the latest status.")
                    }
                }
            }

            val upcomingList =
                if (s.filter == TripFilter.All) sections.firstOrNull()?.second.orEmpty()
                else emptyList()
            val pastList =
                if (s.filter == TripFilter.All) sections.getOrNull(1)?.second.orEmpty()
                else s.trips

            // Loading skeleton on cold load
            if (s.trips.isEmpty() && s.tripsLoading && !s.refreshingTrips) {
                item(key = "trips_loading") {
                    Box(Modifier.padding(horizontal = gap)) { Loading(3) }
                }
            } else {
                // RedBus-style empty upcoming trips hero illustration (04_bookings.png)
                if (s.filter == TripFilter.All && upcomingList.isEmpty()) {
                    item(key = "empty_upcoming_hero") {
                        EmptyBookingsHero(
                            title = "You have no upcoming trips.\nPlan your next journey today!",
                            signedIn = s.signed,
                            onBook = { vm.go(Page.Home) },
                            onSignIn = { vm.go(Page.Account) },
                        )
                    }
                }

                // Upcoming Trips Section (when present in All filter)
                if (s.filter == TripFilter.All && upcomingList.isNotEmpty()) {
                    item(key = "heading_upcoming") { GroupHeading("Upcoming trips") }
                    items(upcomingList, key = { it.id }, contentType = { "trip" }) { t ->
                        BookingCard(
                            t = t,
                            vm = vm,
                            upcoming = true,
                            live = !s.tripsLoading && !s.refreshingTrips && !s.historyCached,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                // Past bookings header + Filter Tune icon + Quick filter chips (04_bookings.png)
                item(key = "past_header_and_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = gap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                when (s.filter) {
                                    TripFilter.Upcoming -> "Upcoming trips"
                                    TripFilter.Cancelled -> "Cancelled bookings"
                                    else -> "Past bookings"
                                },
                                Modifier.weight(1f).semantics { heading() },
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { filterSheet = true },
                                modifier = Modifier.semantics { contentDescription = "Filter bookings" },
                            ) {
                                Icon(Icons.Outlined.Tune, "Filter bookings")
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = gap),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TripFilter.entries.forEach { filter ->
                                val active = s.filter == filter
                                FilterChip(
                                    selected = active,
                                    onClick = { if (!active) vm.history(filter = filter) },
                                    label = {
                                        Text(
                                            filter.label,
                                            fontWeight =
                                                if (active) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors =
                                        FilterChipDefaults.filterChipColors(
                                            containerColor = colors.surface,
                                            selectedContainerColor = colors.primaryContainer,
                                            selectedLabelColor = colors.primary,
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
                }

                // Empty state for specific filter or when All has no past bookings
                if (pastList.isEmpty() && !(s.filter == TripFilter.All && upcomingList.isEmpty())) {
                    item(key = "empty_filtered") {
                        Panel(Modifier.padding(horizontal = gap)) {
                            Title(
                                if (s.message == null)
                                    when (s.filter) {
                                        TripFilter.Past -> "No past bookings"
                                        TripFilter.Upcoming -> "No upcoming trips"
                                        TripFilter.Cancelled -> "No cancelled trips"
                                        else -> "No past bookings"
                                    }
                                else "Bookings unavailable"
                            )
                            Note("Pull down to refresh or search for another journey.")
                            if (!s.signed) {
                                TextButton({ vm.go(Page.Account) }) {
                                    Text("Sign in to see account bookings")
                                }
                            }
                            Action("Find a bus") { vm.go(Page.Home) }
                        }
                    }
                } else if (pastList.isNotEmpty()) {
                    items(pastList, key = { it.id }, contentType = { "trip" }) { t ->
                        BookingCard(
                            t = t,
                            vm = vm,
                            upcoming = TripFilter.Upcoming.accepts(t, day),
                            live = !s.tripsLoading && !s.refreshingTrips && !s.historyCached,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (s.cursor != null) {
                    item(key = "load_more") {
                        Box(Modifier.padding(horizontal = gap)) {
                            Action("Load more", !s.tripsLoading && !s.refreshingTrips) {
                                vm.history(more = true)
                            }
                        }
                    }
                }
            }
        }
    }

    if (filterSheet) {
        var draft by rememberSaveable { mutableStateOf(s.filter) }
        ModalBottomSheet(
            onDismissRequest = { filterSheet = false },
            containerColor = colors.surface,
        ) {
            Column(
                Modifier.padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SheetHeading("Filter bookings") { filterSheet = false }
                Text("Booking status", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TripFilter.entries.forEach { f ->
                        val active = draft == f
                        FilterChip(
                            selected = active,
                            onClick = { draft = f },
                            label = {
                                Text(
                                    f.label,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    containerColor = colors.surface,
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.primary,
                                ),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { draft = TripFilter.All },
                        modifier = Modifier.heightIn(min = 50.dp),
                        shape = CircleShape,
                    ) {
                        Text("Clear all", fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.weight(1f)) {
                        Action("Apply") {
                            filterSheet = false
                            if (draft != s.filter) vm.history(filter = draft)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyBookingsHero(
    title: String,
    signedIn: Boolean,
    onBook: () -> Unit,
    onSignIn: () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = gap),
        shape = curves,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LuggageCatIllustration()
            Text(
                title,
                textAlign = TextAlign.Center,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = colors.onSurface,
            )
            Surface(
                onClick = onBook,
                shape = CircleShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Text(
                    "Book now",
                    Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!signedIn) {
                TextButton(onClick = onSignIn) {
                    Text("Sign in to view synced bookings")
                }
            }
        }
    }
}

@Composable
private fun GroupHeading(label: String) {
    Text(
        label,
        Modifier.padding(horizontal = gap, vertical = 2.dp).semantics { heading() },
        fontSize = 19.sp,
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
    val cancelled = t.cancelledAt != null || t.status == "CANCELLED"
    val failed = t.status in setOf("PAYMENT_FAILED", "BOOKING_FAILED", "HOLD_EXPIRED")
    val confirmed = t.status == "CONFIRMED"
    val statusLabel =
        when {
            cancelled -> "Cancelled"
            confirmed && !upcoming -> "Completed"
            confirmed -> "Confirmed"
            else -> t.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    val (badgeBg, badgeInk) =
        when {
            cancelled -> colors.surfaceVariant to colors.onSurfaceVariant
            failed -> colors.errorContainer to colors.error
            confirmed -> extras.successSoft to extras.success
            else -> extras.warningSoft to extras.warning
        }

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = gap)
                .then(if (live) Modifier.testTag("live-booking") else Modifier)
                .clickable(onClickLabel = "See details") { vm.details(t) },
        shape = curves,
        color = colors.surface,
        shadowElevation = if (upcoming) 3.dp else 1.dp,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.75f)),
    ) {
        Column {
            if (upcoming) JourneySky(t)
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!upcoming) {
                        Brand(30.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (upcoming) "Bus to ${t.toCityName}" else t.bookingNumber,
                        Modifier.weight(1f),
                        fontSize = if (upcoming) 20.sp else 13.sp,
                        fontWeight = if (upcoming) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (upcoming) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusPill(statusLabel, badgeBg, badgeInk)
                }
                Spacer(Modifier.height(10.dp))
                if (!upcoming) {
                    Text(
                        t.title,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t.displayDate() + "  •  " + t.pickupTime.clockTime(),
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (upcoming) {
                    Text(t.operatorName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(2.dp))
                    Note(
                        "${t.pickupLocation}, ${t.fromCityName} → ${t.dropoffLocation}, ${t.toCityName}"
                    )
                } else {
                    Note("Bus · ${t.operatorName}")
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.PeopleOutline,
                        null,
                        Modifier.size(17.dp),
                        tint = colors.onSurfaceVariant,
                    )
                    val seatLabel =
                        if (t.seats.isNotEmpty())
                            t.seats.joinToString(", ", prefix = "Seats ") { it.seatNo }
                        else "Bus seat"
                    val refSuffix = if (upcoming) "  •  ${t.bookingNumber}" else ""
                    Text(
                        " $seatLabel$refSuffix",
                        Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "₹" + t.totalFare.content,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                }
                t.refunds.forEach { refund ->
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color =
                            if (refund.status == "COMPLETED") extras.successSoft
                            else extras.subtleSurface,
                    ) {
                        Text(
                            "Refund ₹" +
                                refund.amount.content +
                                " • " +
                                refund.status.lowercase().replace('_', ' ').replaceFirstChar {
                                    it.uppercase()
                                },
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color =
                                if (refund.status == "COMPLETED") extras.success
                                else colors.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    Modifier.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "See details",
                        Modifier.weight(1f),
                        color = colors.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    if (!upcoming && t.fromCityId != null && t.toCityId != null) {
                        TextButton({ vm.rebook(t) }) {
                            Text("Book again", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Icon(Icons.Outlined.ChevronRight, null, tint = colors.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneySky(t: Trip) {
    var boarding by rememberSaveable(t.id) { mutableStateOf(false) }
    if (boarding) {
        AlertDialog(
            onDismissRequest = { boarding = false },
            title = { Title("Boarding point") },
            text = { BoardingDetails(t) },
            confirmButton = { TextButton({ boarding = false }) { Text("Close") } },
        )
    }
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 126.dp)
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
        Row(
            Modifier.padding(gap),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    t.pickupTime.clockTime(),
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    (if (t.journeyDate.take(10) == today().toString()) "Today • " else "") +
                        t.displayDate(),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = { boarding = true },
                shape = CircleShape,
                color = Color.White,
                contentColor = Color(0xFF1A1D24),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Boarding point", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
