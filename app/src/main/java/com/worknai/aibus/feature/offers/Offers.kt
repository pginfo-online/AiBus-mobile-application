package com.worknai.aibus.feature.offers

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.feature.bus.JourneyCalendar
import com.worknai.aibus.ui.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tripDateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersHubScreen(
    s: State,
    vm: TravelViewModel,
    model: OffersViewModel,
) {
    val catalog by model.state.collectAsStateWithLifecycle()
    val hub by model.hubState.collectAsStateWithLifecycle()
    val featured by model.preview.collectAsStateWithLifecycle()
    val activeRoute = remember(s.from, s.to, s.date, s.recent) {
        if (s.validRoute) s.route else s.recent.firstOrNull()?.copy(date = s.date.toString())
    }

    LaunchedEffect(s.signed) { model.loadSummary(s.signed) }
    LaunchedEffect(activeRoute) { model.loadRouteDeals(activeRoute) }

    val listState = rememberLazyListState()
    val stickyRoute by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2 ||
                (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset > 140)
        }
    }
    var showTripEditor by rememberSaveable { mutableStateOf(false) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()

    val shownOffers = remember(catalog.items, featured, catalog.type) {
        if (catalog.items.isNotEmpty()) catalog.items else featured
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        PullToRefreshBox(
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            isRefreshing = catalog.refreshing,
            onRefresh = { model.refresh(s.signed, activeRoute) },
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = catalog.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
                    containerColor = colors.surface,
                    color = colors.primary,
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. RedBus Dark Obsidian Offers Hero Banner (03_offers_tab.png)
                item(key = "offers_hero") {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF141519),
                                        Color(0xFF191A20),
                                        Color(0xFF1E1F26),
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .padding(top = 12.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Top pill category chips matching RedBus "Bus Tickets" etc.
                        Row(
                            Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = gap),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                Triple(null, Icons.Outlined.DirectionsBus, "Bus Tickets"),
                                Triple("FLAT", Icons.Outlined.CurrencyRupee, "Flat Deals"),
                                Triple("PERCENTAGE", Icons.Outlined.Percent, "Percentage"),
                            ).forEach { (type, icon, label) ->
                                val selected = catalog.type == type
                                Surface(
                                    onClick = { model.load(type = type) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) colors.primary else Color.Transparent,
                                    border = if (selected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
                                        Text(
                                            label,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        Text(
                            "AiBus guarantees",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Verified bus savings",
                            color = Color(0xFFFFA73B),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )

                        OctagonalGuaranteeSeal(
                            topText = "VERIFIED",
                            centerText = "OFFERS",
                            bottomText = "ON AIBUS",
                        )

                        val walletNumeric =
                            if (s.signed) (hub.summary.walletBalance.takeIf { it > 0 } ?: s.walletBalanceNumeric)
                            else 0.0
                        val bestOfferSample = shownOffers.firstOrNull()
                        val headlineSave =
                            when {
                                walletNumeric > 0 -> "Save up to ${walletNumeric.rupees()}"
                                bestOfferSample != null -> bestOfferSample.discountBadge
                                else -> "Great deals on every trip"
                            }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                if (s.signed) "Your earned offers and balance" else "Unlock instant promo discounts",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 13.sp,
                            )
                            Text(
                                headlineSave,
                                color = if (walletNumeric > 0) Color(0xFF4ADE80) else Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }

                        Box(Modifier.padding(horizontal = 28.dp)) {
                            NotchedWalletBalanceCard(
                                balance =
                                    if (s.signed) {
                                        val bal = hub.summary.walletBalance.takeIf { it > 0 } ?: s.walletBalanceNumeric
                                        bal.toBigDecimal().stripTrailingZeros().toPlainString()
                                    } else null,
                                signedIn = s.signed,
                                onClick = { vm.go(if (s.signed) Page.Wallet else Page.Account) },
                            )
                        }

                        val savingsText =
                            when {
                                s.signed && hub.summary.totalCouponSavings > 0 ->
                                    "You saved ${hub.summary.totalCouponSavings.rupees()} on AiBus so far"
                                s.signed -> "Apply verified promo codes at checkout to save"
                                else -> "Sign in to track your wallet & total savings"
                            }
                        Text(
                            savingsText,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // 2. "Offers for your next trip" Route Selector Card (03_offers_tab.png)
                item(key = "next_trip_selector") {
                    OffersNextTripCard(
                        route = activeRoute,
                        fallbackDate = s.date,
                        onEdit = { showTripEditor = true },
                        modifier = Modifier.padding(horizontal = gap),
                    )
                }

                // 3. Offers Carousel Header + Cards (03e_offers_bus_cards.png)
                item(key = "offers_carousel_header") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Offers",
                            Modifier.weight(1f).semantics { heading() },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        TextButton({ vm.go(Page.OffersCatalog) }) {
                            Text("View all", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(2.dp))
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp))
                        }
                    }
                }

                item(key = "offers_carousel_body") {
                    when {
                        catalog.loading && shownOffers.isEmpty() -> {
                            Box(Modifier.padding(horizontal = gap)) { Loading(2) }
                        }
                        catalog.error != null && shownOffers.isEmpty() -> {
                            Panel(Modifier.padding(horizontal = gap)) {
                                Text(catalog.error.orEmpty())
                                Action("Retry") { model.load() }
                            }
                        }
                        shownOffers.isEmpty() -> {
                            Panel(Modifier.padding(horizontal = gap)) {
                                Title("No offers in this category")
                                Note("Switch back to Bus Tickets or refresh to see all available offers.")
                            }
                        }
                        else -> {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = gap),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(shownOffers, key = { it.code }, contentType = { "offer_banner" }) { offer ->
                                    RedBusOfferCard(
                                        offer = offer,
                                        modifier = Modifier.width(308.dp),
                                        compact = true,
                                        showCategoryPill = false,
                                    ) {
                                        model.openOffer(offer.code)
                                        vm.go(Page.OfferDetail)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. "High value bus deals" section powered by real route search + real offers
                if (activeRoute != null && (hub.routeBusesLoading || hub.routeBuses.isNotEmpty())) {
                    item(key = "route_deals_header") {
                        Column(
                            Modifier.padding(horizontal = gap).padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "High value bus deals",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Note("Real-time fares for ${activeRoute.title} with eligible offers")
                        }
                    }

                    item(key = "route_deals_list") {
                        if (hub.routeBusesLoading && hub.routeBuses.isEmpty()) {
                            Box(Modifier.padding(horizontal = gap)) { Loading(1) }
                        } else {
                            val walletBal =
                                if (s.signed) (hub.summary.walletBalance.takeIf { it > 0 } ?: s.walletBalanceNumeric)
                                else 0.0
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = gap),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    hub.routeBuses,
                                    key = { "${it.RouteBusId}_${it.TripId}" },
                                ) { bus ->
                                    val bestOffer =
                                        shownOffers
                                            .filter {
                                                it.ineligibilityReason(
                                                    bus.TotalFare,
                                                    activeRoute,
                                                    bus.CompanyName,
                                                ) == null
                                            }
                                            .maxByOrNull { it.estimateSavings(bus.TotalFare) ?: 0.0 }
                                    RouteDealBusCard(
                                        bus = bus,
                                        offer = bestOffer,
                                        walletBalance = walletBal,
                                        onBook = {
                                            vm.bookDealBus(activeRoute, bus, bestOffer?.code)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Browse All Offers Footer CTA
                item(key = "browse_all_footer") {
                    Box(Modifier.padding(horizontal = gap).padding(top = 4.dp)) {
                        OutlinedButton(
                            onClick = { vm.go(Page.OffersCatalog) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                        ) {
                            Icon(Icons.Outlined.LocalOffer, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Explore all bus offers", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Sticky floating trip bar when scrolled past hero (matching RedBus 03b_offers_scroll.png)
        AnimatedVisibility(
            visible = stickyRoute,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                color = colors.surface.copy(alpha = 0.98f),
                shadowElevation = 4.dp,
            ) {
                Box(Modifier.statusBarsPadding().padding(horizontal = gap, vertical = 10.dp)) {
                    Surface(
                        onClick = { showTripEditor = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, Color(0xFFE9963A)),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    activeRoute?.title ?: "Select your bus route",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "on ${s.date.format(tripDateFmt)}",
                                    fontSize = 12.sp,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Outlined.KeyboardArrowDown, "Edit trip")
                        }
                    }
                }
            }
        }
    }

    if (showTripEditor) {
        ModalBottomSheet(
            onDismissRequest = { showTripEditor = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            val todayDate = today()
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SheetHeading("Search Bus") { showTripEditor = false }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column {
                        Box {
                            Column {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            showTripEditor = false
                                            vm.go(Page.Origin)
                                        }
                                        .padding(start = 16.dp, end = 64.dp, top = 14.dp, bottom = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(21.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("From", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                        Text(
                                            (s.from ?: activeRoute?.from)?.name ?: "Select origin city",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                        )
                                    }
                                }
                                HorizontalDivider(color = colors.outlineVariant)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            showTripEditor = false
                                            vm.go(Page.Destination)
                                        }
                                        .padding(start = 16.dp, end = 64.dp, top = 14.dp, bottom = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(21.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("To", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                        Text(
                                            (s.to ?: activeRoute?.to)?.name ?: "Select destination city",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                        )
                                    }
                                }
                            }
                            FilledIconButton(
                                onClick = { vm.swap() },
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(40.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color(0xFF2B2E36),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.SwapVert, "Swap cities", Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = colors.outlineVariant)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.weight(1f).clickable { showCalendar = true },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(21.dp))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Date of Journey", fontSize = 11.sp, color = colors.onSurfaceVariant)
                                    Text(s.date.format(tripDateFmt), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                            listOf("Today", "Tomorrow").forEachIndexed { idx, label ->
                                val d = todayDate.plusDays(idx.toLong())
                                val active = s.date == d
                                Surface(
                                    onClick = { vm.date(d) },
                                    shape = CircleShape,
                                    color = if (active) colors.primaryContainer else extras.blushSoft,
                                ) {
                                    Text(
                                        label,
                                        Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) colors.primary else colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
                val chosenRoute =
                    if (s.validRoute) s.route
                    else activeRoute
                Action("Search", chosenRoute != null && !s.busy) {
                    showTripEditor = false
                    chosenRoute?.let { vm.applyOfferAndSearch(it) }
                }
            }
        }
    }

    if (showCalendar) {
        JourneyCalendar(s.date, { showCalendar = false }, vm::date)
    }
}

@Composable
private fun OffersNextTripCard(
    route: Route?,
    fallbackDate: java.time.LocalDate,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.2.dp, Color(0xFFE9963A)),
        shadowElevation = 2.dp,
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth()
                    .background(Color(0xFFFFF3C7))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Surface(shape = CircleShape, color = colors.primary) {
                    Icon(
                        Icons.Outlined.Percent,
                        null,
                        Modifier.padding(3.dp).size(12.dp),
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    "Offers for your next trip",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2B2418),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        route?.title ?: "Choose your route",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (route != null) "on ${fallbackDate.format(tripDateFmt)}"
                        else "Tap to pick origin, destination & date",
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, "Edit trip", tint = colors.onSurface)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersCatalogScreen(
    model: OffersViewModel,
    onOpenOffer: (String) -> Unit,
) {
    val catalog by model.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Filter & Sort chip strip matching RedBus 04e_offers_all_screen.png
        Surface(color = colors.surface, shadowElevation = 1.dp) {
            Column {
                Row(
                    Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = gap, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(null to "All", "FLAT" to "Flat savings", "PERCENTAGE" to "Percentage").forEach {
                        (type, label) ->
                        val active = catalog.type == type
                        FilterChip(
                            selected = active,
                            onClick = { model.load(type = type) },
                            label = {
                                Text(label, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surface,
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.primary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = colors.outlineVariant,
                                selectedBorderWidth = 0.dp,
                            ),
                        )
                    }
                    FilterChip(
                        selected = catalog.sort == "EXPIRING_SOON",
                        onClick = {
                            model.setSort(if (catalog.sort == "EXPIRING_SOON") null else "EXPIRING_SOON")
                        },
                        leadingIcon = { Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp)) },
                        label = { Text("Expiring soon") },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surface,
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.primary,
                        ),
                    )
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(
                            if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                            if (searchOpen) "Close search" else "Search offers",
                        )
                    }
                }
                AnimatedVisibility(visible = searchOpen) {
                    Box(Modifier.padding(horizontal = gap).padding(bottom = 10.dp)) {
                        Field(
                            label = "Search offer code or keyword",
                            value = catalog.query,
                            trailingIcon = if (catalog.query.isNotEmpty()) {
                                {
                                    IconButton({ model.setQuery("") }) {
                                        Icon(Icons.Outlined.Close, "Clear search")
                                    }
                                }
                            } else null,
                        ) { model.setQuery(it) }
                    }
                }
            }
        }

        if (catalog.loading && catalog.items.isNotEmpty()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        PullToRefreshBox(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = pullState,
            isRefreshing = catalog.refreshing,
            onRefresh = { model.load(more = false, refreshing = true) },
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = catalog.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = colors.surface,
                    color = colors.primary,
                )
            },
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(gap),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (catalog.items.isEmpty() && (catalog.loading || catalog.error == null)) {
                    item(key = "offers_empty") {
                        when {
                            catalog.loading -> Loading(3)
                            else ->
                                Panel {
                                    Title("No matching offers")
                                    Note(
                                        if (catalog.query.isNotBlank())
                                            "No promo codes matched \"${catalog.query}\"."
                                        else "Check back before your next bus journey."
                                    )
                                    if (catalog.query.isNotBlank() || catalog.type != null) {
                                        Action("Reset filters") {
                                            model.load(type = null, query = "", sort = null)
                                        }
                                    }
                                }
                        }
                    }
                }
                items(catalog.items, key = { it.code }, contentType = { "offer_card" }) { offer ->
                    RedBusOfferCard(
                        offer = offer,
                        modifier = Modifier.fillMaxWidth().animateItem(),
                    ) {
                        onOpenOffer(offer.code)
                    }
                }
                catalog.error?.let { err ->
                    item(key = "offers_error") {
                        Panel {
                            Text(err)
                            Action("Retry") { model.load(more = catalog.next != null) }
                        }
                    }
                }
                if (catalog.next != null && catalog.error == null) {
                    item(key = "offers_more") {
                        Action("More offers", !catalog.loading) { model.load(more = true) }
                    }
                }
            }
        }
    }
}

@Composable
fun OfferDetailScreen(
    model: OffersViewModel,
    picking: Boolean,
    onUseCode: (String) -> Unit,
) {
    val detail by model.detailState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val code = detail.code.orEmpty()
    var copied by remember(code) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(colors.surface)) {
        if (detail.loading && detail.offer == null) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(gap)) { Loading(2) }
            return
        }
        val err = detail.error
        val offer = detail.offer
        if (err != null && offer == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(gap), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Panel {
                    Title("Offer unavailable")
                    Text(err)
                    Action("Retry") { model.retryOffer() }
                }
            }
            return
        }
        if (offer == null) return

        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = gap, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RedBusOfferCard(
                offer = offer,
                modifier = Modifier.fillMaxWidth(),
                showCategoryPill = false,
                onCopy = { copied = true },
                onClick = {
                    if (copyOfferCodeToClipboard(context, offer.code)) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        copied = true
                    }
                },
            )

            // Quick metadata chips
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                offer.minOrderValue?.let {
                    StatusPill("Min. fare ${it.rupees()}", extras.subtleSurface, colors.onSurface)
                }
                offer.maxDiscount?.let {
                    StatusPill("Max savings ${it.rupees()}", extras.successSoft, extras.success)
                }
                offer.userRemainingUses?.let { rem ->
                    StatusPill(
                        if (rem > 0) "$rem uses left" else "Limit reached",
                        if (rem > 0) colors.secondaryContainer else colors.errorContainer,
                        if (rem > 0) colors.secondary else colors.error,
                    )
                }
            }

            Text(
                "Terms & Conditions",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onSurface,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                offer.termsAndConditions.forEachIndexed { index, point ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${index + 1}.",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            point,
                            Modifier.weight(1f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }

        // Bottom RedBus-style sticky CTA bar (03f_offer_detail.png)
        Surface(color = colors.surface, shadowElevation = 6.dp) {
            Column(
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = gap, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Action(if (copied) "Copied ${offer.code}" else "Copy code ${offer.code}") {
                    if (copyOfferCodeToClipboard(context, offer.code)) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        copied = true
                    }
                }
                OutlinedButton(
                    onClick = { onUseCode(offer.code) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(
                        if (picking) "Apply code" else "Use on my next trip",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun OfferPickScreen(
    s: State,
    vm: TravelViewModel,
    model: OffersViewModel,
    onOpenTerms: (String) -> Unit,
    onPicked: (String) -> Unit,
) {
    val catalog by model.state.collectAsStateWithLifecycle()
    val fare = s.hold?.totalFare ?: s.selected.sumOf { it.total_fare }
    var manual by rememberSaveable(s.coupon) { mutableStateOf(s.coupon) }

    val sortedOffers = remember(catalog.items, fare, s.bus, s.from, s.to) {
        val route = if (s.validRoute) s.route else null
        catalog.items.sortedWith(
            compareByDescending<Offer> {
                it.ineligibilityReason(fare, route, s.bus?.CompanyName) == null
            }.thenByDescending { it.estimateSavings(fare) ?: 0.0 }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(gap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "manual_entry") {
            Panel {
                Title("Apply coupon code")
                Note("Booking fare ${fare.rupees()}")
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = manual,
                        onValueChange = { manual = it.trim().uppercase().take(50) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text("Enter promo code") },
                    )
                    Button(
                        onClick = { onPicked(manual) },
                        enabled = manual.isNotBlank() && !s.busy,
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 50.dp),
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item(key = "available_heading") {
            Text(
                "Available offers",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (catalog.loading && sortedOffers.isEmpty()) {
            item(key = "pick_loading") { Loading(3) }
        } else if (sortedOffers.isEmpty()) {
            item(key = "pick_empty") {
                Panel {
                    Title("No offers available")
                    Note("Check back before your next journey.")
                }
            }
        } else {
            items(sortedOffers, key = { it.code }) { offer ->
                OfferEligibilityRow(
                    offer = offer,
                    fare = fare,
                    route = if (s.validRoute) s.route else null,
                    operatorName = s.bus?.CompanyName,
                    applied = s.discount != null && s.coupon.equals(offer.code, ignoreCase = true),
                    onTerms = { onOpenTerms(offer.code) },
                    onApply = { onPicked(offer.code) },
                )
            }
        }
    }
}
