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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*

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
                    "Upcoming trips" to upcoming.sortedWith(
                        compareBy({ it.journeyDate.take(10) }, { it.pickupTime.clockTime() })
                    ),
                    "Past bookings" to previous,
                )
            } else listOf("" to s.trips)
        }
    val listState = rememberLazyListState()
    LaunchedEffect(searching, s.filter) {
        if (searching) listState.scrollToItem(0)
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
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!s.signed) {
                item(key = "guest_note") {
                    Box(Modifier.padding(horizontal = gap).padding(top = 10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.7f)),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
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
                    Column(
                        Modifier.padding(horizontal = gap).padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (s.signed) {
                            Panel {
                                Title("Search bookings or ticket")
                                Field(
                                    label = "City, operator, booking ID or PNR",
                                    value = s.tripsQuery,
                                    trailingIcon = if (s.tripsQuery.isNotEmpty()) {
                                        {
                                            IconButton({ vm.searchTrips("") }) {
                                                Icon(Icons.Outlined.Close, "Clear search")
                                            }
                                        }
                                    } else null,
                                ) { vm.searchTrips(it) }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { vm.searchTrips(s.tripsQuery) },
                                        shape = CircleShape,
                                        enabled = !s.busy && !s.tripsLoading,
                                    ) {
                                        Text("Search list")
                                    }
                                    if (s.tripsQuery.trim().length >= 3) {
                                        Button(
                                            onClick = { vm.lookup(s.tripsQuery, "") },
                                            shape = CircleShape,
                                            enabled = !s.busy,
                                        ) {
                                            Text("Open ticket")
                                        }
                                    }
                                }
                            }
                        } else {
                            Panel {
                                Title("Find ticket")
                                Field("Ticket number, PNR or booking ID", number) {
                                    number = it.trim().take(80)
                                }
                                Field("Booking phone or email", contact) { contact = it.take(254) }
                                Note("Use the contact details entered at checkout.")
                                Action(
                                    "Find ticket",
                                    !s.busy &&
                                        number.length in 3..80 &&
                                        contact.trim().length >= 5,
                                ) {
                                    vm.lookup(number, contact)
                                }
                            }
                        }
                    }
                }
            }

            if (s.message != null && !s.tripsLoading) {
                item(key = "history_error") {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = gap).padding(top = 8.dp),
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
                    Box(Modifier.padding(horizontal = gap).padding(top = 4.dp)) {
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

            val initialLoading = s.trips.isEmpty() && s.tripsLoading && !s.refreshingTrips

            // RedBus empty upcoming hero (when All filter has no upcoming trips, or when Upcoming filter is empty after load)
            if (
                !initialLoading &&
                    ((s.filter == TripFilter.All && upcomingList.isEmpty()) ||
                        (s.filter == TripFilter.Upcoming && pastList.isEmpty()))
            ) {
                item(key = "empty_upcoming_hero") {
                    EmptyBookingsHero(
                        signedIn = s.signed,
                        onBook = { vm.go(Page.Home) },
                        onSignIn = { vm.go(Page.Account) },
                    )
                }
            }

            // Upcoming Trips Section (when present in All filter)
            if (s.filter == TripFilter.All && upcomingList.isNotEmpty()) {
                item(key = "heading_upcoming") {
                    Text(
                        "Upcoming trips",
                        Modifier.padding(horizontal = gap).padding(top = 8.dp).semantics { heading() },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(upcomingList, key = { it.id }, contentType = { "trip_upcoming" }) { t ->
                    BookingCard(
                        t = t,
                        vm = vm,
                        upcoming = true,
                        live = !s.tripsLoading && !s.refreshingTrips && !s.historyCached,
                        isResumable = t.id == s.resumableId,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            // Past bookings header + Tune filter icon + Quick filter chips (02_bookings.png)
            item(key = "past_header_and_filters") {
                Column(
                    Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when (s.filter) {
                                TripFilter.Upcoming -> "Upcoming trips"
                                TripFilter.Completed -> "Completed bookings"
                                TripFilter.Cancelled -> "Cancelled bookings"
                                TripFilter.Failed -> "Failed bookings"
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
                            BadgedBox(
                                badge = {
                                    if (s.filter != TripFilter.All) {
                                        Badge(containerColor = colors.primary)
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.Tune, "Filter bookings")
                            }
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

            if (s.tripsLoading && !s.refreshingTrips && s.trips.isEmpty()) {
                item(key = "trips_loading") {
                    Box(Modifier.padding(horizontal = gap)) { Loading(3) }
                }
            } else if (pastList.isEmpty() && s.filter != TripFilter.Upcoming && !(s.filter == TripFilter.All && upcomingList.isEmpty())) {
                item(key = "empty_filtered") {
                    FilteredEmptyBookingsState(
                        title =
                            when {
                                s.message != null -> "Bookings unavailable"
                                s.tripsQuery.isNotBlank() -> "No bookings matched \"${s.tripsQuery}\""
                                s.filter != TripFilter.All -> "No bookings for selected filter"
                                else -> "No past bookings"
                            },
                        subtitle =
                            when {
                                s.message != null -> "Pull down to refresh or retry."
                                s.filter != TripFilter.All -> "Try another status filter or clear filters."
                                else -> "Your completed and previous bus journeys will appear here."
                            },
                        hasActiveFilter = s.filter != TripFilter.All || s.tripsQuery.isNotBlank(),
                        signedIn = s.signed,
                        onClearFilter = {
                            vm.history(filter = TripFilter.All, query = "")
                        },
                        onBook = { vm.go(Page.Home) },
                        onSignIn = { vm.go(Page.Account) },
                    )
                }
            } else if (pastList.isNotEmpty()) {
                items(pastList, key = { it.id }, contentType = { "trip_past" }) { t ->
                    BookingCard(
                        t = t,
                        vm = vm,
                        upcoming = TripFilter.Upcoming.accepts(t, day),
                        live = !s.tripsLoading && !s.refreshingTrips && !s.historyCached,
                        isResumable = t.id == s.resumableId,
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

    if (filterSheet) {
        FilterBookingsSheet(
            current = s.filter,
            onDismiss = { filterSheet = false },
            onApply = { selected ->
                filterSheet = false
                if (selected != s.filter) vm.history(filter = selected)
            },
        )
    }
}
