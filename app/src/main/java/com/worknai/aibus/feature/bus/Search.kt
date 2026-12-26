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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
private val monthYearFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(s: State, vm: TravelViewModel, offers: com.worknai.aibus.feature.offers.OffersViewModel) {
    var explainWomen by rememberSaveable { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val today = today()
    val haptics = LocalHapticFeedback.current
    var swapTurns by rememberSaveable { mutableIntStateOf(0) }
    val swapRotation by
        animateFloatAsState(
            targetValue = swapTurns * 180f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "SwapRotate",
        )
    val featured by offers.preview.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        // Warm cream-to-mint RedBus-inspired hero backdrop containing shortcuts + search card
        Box(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(extras.headerTop, extras.headerBottom, colors.background)
                    )
                )
        ) {
            Column(
                Modifier.padding(horizontal = gap, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 4 quick-action tiles strictly matching available AiBus bus services
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val offerTag =
                        featured.firstOrNull()?.discountBadge?.takeIf { it.length <= 11 }
                            ?: "Deals"
                    data class QuickTile(
                        val label: String,
                        val badge: String?,
                        val icon: androidx.compose.ui.graphics.vector.ImageVector,
                        val tint: Color,
                        val click: () -> Unit,
                    )
                    listOf(
                            QuickTile("Bus", offerTag, Icons.Outlined.DirectionsBus, colors.primary) {
                                vm.go(Page.Origin)
                            },
                            QuickTile("Tickets", null, Icons.Outlined.ConfirmationNumber, colors.secondary) {
                                vm.go(Page.Trips)
                            },
                            QuickTile("Offers", if (featured.isNotEmpty()) "Save" else null, Icons.Outlined.LocalOffer, extras.success) {
                                vm.go(Page.Offers)
                            },
                            QuickTile("Help", "24×7", Icons.Outlined.SupportAgent, colors.onSurface) {
                                vm.go(Page.Help)
                            },
                        )
                        .forEach { tile ->
                            Surface(
                                onClick = tile.click,
                                modifier = Modifier.weight(1f).height(94.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surface,
                                shadowElevation = 3.dp,
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    if (tile.badge != null) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = extras.successSoft,
                                            contentColor = extras.success,
                                        ) {
                                            Text(
                                                tile.badge,
                                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.height(18.dp))
                                    }
                                    Icon(
                                        tile.icon,
                                        null,
                                        Modifier.size(24.dp),
                                        tint = tile.tint,
                                    )
                                    Text(
                                        tile.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                }

                Text(
                    "Book bus tickets",
                    fontSize = 23.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )

                // RedBus-style Navy Cap + White Search Card
                Column {
                    Surface(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                        color = extras.navyCap,
                        contentColor = Color.White,
                    ) {
                        Text(
                            "Verified operators • Best fares • Instant M-ticket",
                            Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 12.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        shadowElevation = 4.dp,
                    ) {
                        Column {
                            Box {
                                Column {
                                    listOf(Page.Origin to s.from, Page.Destination to s.to)
                                        .forEachIndexed { index, (p, city) ->
                                            Row(
                                                Modifier.fillMaxWidth()
                                                    .clickable { vm.go(p) }
                                                    .heightIn(min = 66.dp)
                                                    .padding(start = gap, end = 68.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    if (p == Page.Origin) Icons.Outlined.DirectionsBus
                                                    else Icons.Outlined.LocationOn,
                                                    null,
                                                    Modifier.size(22.dp),
                                                    tint =
                                                        if (city == null) colors.onSurfaceVariant
                                                        else colors.onSurface,
                                                )
                                                Spacer(Modifier.width(14.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        p.title,
                                                        fontSize = 12.sp,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        city?.name
                                                            ?: if (p == Page.Origin) "Select departure"
                                                            else "Select destination",
                                                        fontSize = 17.sp,
                                                        fontWeight =
                                                            if (city != null) FontWeight.Bold
                                                            else FontWeight.Medium,
                                                        color =
                                                            if (city != null) colors.onSurface
                                                            else colors.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (index == 0) HorizontalDivider(color = colors.outlineVariant)
                                        }
                                }
                                // Circular dark swap button straddling divider
                                FilledIconButton(
                                    onClick = {
                                        swapTurns++
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.swap()
                                    },
                                    modifier =
                                        Modifier.align(Alignment.CenterEnd)
                                            .padding(end = 14.dp)
                                            .size(44.dp),
                                    colors =
                                        IconButtonDefaults.filledIconButtonColors(
                                            containerColor = Color(0xFF2B2E36),
                                            contentColor = Color.White,
                                        ),
                                ) {
                                    Icon(
                                        Icons.Outlined.SwapVert,
                                        "Swap cities",
                                        Modifier.size(22.dp).graphicsLayer { rotationZ = swapRotation },
                                    )
                                }
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            // Date of Journey + Today / Tomorrow pills
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = gap, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    Modifier.weight(1f)
                                        .clickable { calendar = true }
                                        .heightIn(min = 48.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Choose date"
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.CalendarMonth,
                                        "Choose date",
                                        Modifier.size(22.dp),
                                        tint = colors.onSurface,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            "Date of Journey",
                                            fontSize = 11.sp,
                                            color = colors.onSurfaceVariant,
                                        )
                                        Text(
                                            s.date.format(dateFormat),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                listOf("Today", "Tomorrow").forEachIndexed { i, label ->
                                    val d = today.plusDays(i.toLong())
                                    val active = s.date == d
                                    Surface(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            vm.date(d)
                                        },
                                        shape = CircleShape,
                                        color =
                                            if (active) colors.primaryContainer
                                            else extras.blushSoft,
                                        border =
                                            if (active) BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f))
                                            else null,
                                    ) {
                                        Text(
                                            label,
                                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            fontSize = 12.sp,
                                            fontWeight =
                                                if (active) FontWeight.Bold else FontWeight.SemiBold,
                                            color =
                                                if (active) colors.primary else colors.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            // Booking for women row
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = gap, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(32.dp)
                                        .clip(CircleShape)
                                        .background(extras.femaleSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.Face3,
                                        null,
                                        Modifier.size(19.dp),
                                        tint = extras.female,
                                    )
                                }
                                Column(
                                    Modifier.weight(1f)
                                        .clickable { explainWomen = true }
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        "Booking for women",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        "Know more",
                                        color = colors.secondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = TextDecoration.Underline,
                                    )
                                }
                                Switch(
                                    checked = s.women,
                                    onCheckedChange = vm::women,
                                    modifier =
                                        Modifier.semantics {
                                            contentDescription = "Booking for women"
                                        },
                                    colors =
                                        SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = colors.primary,
                                            uncheckedThumbColor = colors.onSurface,
                                            uncheckedTrackColor = colors.surface,
                                            uncheckedBorderColor = colors.onSurfaceVariant,
                                        ),
                                )
                            }
                        }
                    }
                }

                if (s.from != null && s.to != null && !s.validRoute) {
                    Text(
                        "Choose different cities and a current travel date.",
                        color = colors.error,
                        fontSize = 13.sp,
                    )
                }

                Action("Search buses", s.validRoute && !s.busy) { vm.search() }
            }
        }

        // Rest of Home content below hero gradient
        Column(
            Modifier.padding(horizontal = gap).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            if (s.preferredCode.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.successSoft,
                    border = BorderStroke(1.dp, extras.success.copy(alpha = 0.25f)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.LocalOffer, null, Modifier.size(18.dp), tint = extras.success)
                        Text(
                            "${s.preferredCode} selected for checkout",
                            Modifier.weight(1f).padding(horizontal = 10.dp),
                            fontWeight = FontWeight.SemiBold,
                            color = extras.success,
                            fontSize = 13.sp,
                        )
                        TextButton({ vm.prefer("") }) { Text("Remove") }
                    }
                }
            }

            // Wallet highlight card when signed in (inspired by RedBus 02_home_scroll.png)
            if (s.signed && s.balance != null) {
                Surface(
                    onClick = { vm.go(Page.Wallet) },
                    shape = curves,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    shadowElevation = 1.dp,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(extras.warningSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.AccountBalanceWallet,
                                null,
                                tint = extras.warning,
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                "₹${s.balance} in your AiBus wallet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            Note("Tap to view balance & transaction history")
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                    }
                }
            }

            // Offers header + carousel
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Offers", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Note("Get deals on bus tickets")
                }
                TextButton({ vm.go(Page.OffersCatalog) }) {
                    Text(
                        "View all offers",
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
            var kind by rememberSaveable { mutableStateOf("All") }
            val deals =
                featured.filter { kind == "All" || (it.type == "PERCENTAGE") == (kind == "Percentage") }
            if (featured.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("All", "Flat savings", "Percentage").forEach { label ->
                        FilterChip(
                            selected = kind == label,
                            onClick = { kind = label },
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
            if (deals.isEmpty() && featured.isNotEmpty()) Note("No featured deals in this category.")
            if (featured.isEmpty()) {
                val catalog by offers.state.collectAsStateWithLifecycle()
                when {
                    catalog.loading -> Loading(1)
                    catalog.error != null -> OutlinedButton({ offers.load() }) { Text("Retry offers") }
                    else -> Note("No offers available right now.")
                }
            }
            if (deals.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(deals, key = { it.code }, contentType = { "offer" }) { o ->
                        com.worknai.aibus.feature.offers.RedBusOfferCard(
                            offer = o,
                            modifier = Modifier.width(296.dp),
                            compact = true,
                            showCategoryPill = false,
                        ) {
                            offers.openOffer(o.code)
                            vm.go(Page.OfferDetail)
                        }
                    }
                }
            }

            if (s.recent.isNotEmpty()) {
                Title("Recent searches")
                Surface(
                    shape = curves,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column {
                        s.recent.forEachIndexed { idx, r ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { vm.use(r) }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    null,
                                    Modifier.size(20.dp),
                                    tint = colors.onSurfaceVariant,
                                )
                                Text(
                                    r.title,
                                    Modifier.weight(1f).padding(horizontal = 12.dp),
                                    fontWeight = FontWeight.Medium,
                                )
                                Icon(
                                    Icons.Outlined.NorthWest,
                                    null,
                                    Modifier.size(18.dp),
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                            if (idx < s.recent.lastIndex) {
                                HorizontalDivider(color = colors.outlineVariant)
                            }
                        }
                    }
                }
            }

            Title("Your journey")
            Surface(
                shape = curves,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column {
                    listOf(
                            Page.Trips to "Tickets, cancellations and refunds",
                            Page.Help to "Help with a booking",
                        )
                        .forEachIndexed { idx, (p, label) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { vm.go(p) }
                                    .heightIn(min = 56.dp)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (p == Page.Trips) Icons.Outlined.ConfirmationNumber
                                    else Icons.Outlined.SupportAgent,
                                    null,
                                    tint = colors.primary,
                                )
                                Text(
                                    label,
                                    Modifier.weight(1f).padding(horizontal = 12.dp),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                            }
                            if (idx == 0) HorizontalDivider(color = colors.outlineVariant)
                        }
                }
            }
        }
    }

    if (explainWomen) {
        ModalBottomSheet(
            onDismissRequest = { explainWomen = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            Column(
                Modifier.padding(horizontal = gap).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton({ explainWomen = false }) {
                        Icon(Icons.Outlined.Close, "Close")
                    }
                }
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(shape = RoundedCornerShape(10.dp), color = extras.femaleSoft) {
                        Text(
                            "TRAVEL EQUAL",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = extras.female,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                        )
                    }
                    Text("Booking for women", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Note("Safer, simpler seat selection for women travellers")
                }
                val perks =
                    listOf(
                        Icons.Outlined.EventSeat to "Preselects Female for unrestricted seats",
                        Icons.Outlined.VerifiedUser to "Highlights women-reserved (F) seats",
                        Icons.Outlined.Edit to "Editable anytime per passenger",
                        Icons.Outlined.SupportAgent to "24×7 booking help & support",
                    )
                perks.chunked(2).forEach { pair ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { (icon, text) ->
                            Surface(
                                Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = extras.femaleSoft,
                            ) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(icon, null, tint = extras.female)
                                    Text(text, fontSize = 13.sp, lineHeight = 18.sp)
                                }
                            }
                        }
                    }
                }
                Action("Yes, booking for women") {
                    vm.women(true)
                    explainWomen = false
                }
                OutlinedButton(
                    onClick = { explainWomen = false },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text("Not Now", fontWeight = FontWeight.SemiBold)
                }
            }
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
    val months = remember(today) { (0L..5L).map { YearMonth.from(today).plusMonths(it) } }
    ModalBottomSheet(
        onDismissRequest = close,
        containerColor = colors.surface,
        sheetState = rememberExpandedSheetState(),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.84f)) {
            Box(Modifier.padding(horizontal = gap)) {
                SheetHeading("Select Date", close)
            }
            // Sticky weekday header Mon..Sun matching RedBus 11_calendar.png
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                    Text(
                        d,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                items(months, key = { it.toString() }) { ym ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            ym.format(monthYearFormat),
                            Modifier.padding(horizontal = 8.dp),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        val firstDayOffset = ym.atDay(1).dayOfWeek.value - 1 // Mon=0..Sun=6
                        val totalDays = ym.lengthOfMonth()
                        val totalCells = firstDayOffset + totalDays
                        val weeks = (totalCells + 6) / 7
                        repeat(weeks) { week ->
                            Row(Modifier.fillMaxWidth()) {
                                repeat(7) { col ->
                                    val dayNumber = week * 7 + col - firstDayOffset + 1
                                    if (dayNumber !in 1..totalDays) {
                                        Spacer(Modifier.weight(1f).height(46.dp))
                                    } else {
                                        val d = ym.atDay(dayNumber)
                                        val past = d.isBefore(today)
                                        val selected = d == date
                                        val isToday = d == today
                                        val weekend =
                                            d.dayOfWeek == DayOfWeek.SATURDAY ||
                                                d.dayOfWeek == DayOfWeek.SUNDAY
                                        Box(
                                            Modifier.weight(1f)
                                                .height(46.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !past) {
                                                    select(d)
                                                    close()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                Modifier.size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            selected -> colors.onSurface
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .then(
                                                        if (isToday && !selected)
                                                            Modifier.border(
                                                                1.5.dp,
                                                                colors.primary,
                                                                CircleShape,
                                                            )
                                                        else Modifier
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    dayNumber.toString(),
                                                    fontSize = 15.sp,
                                                    fontWeight =
                                                        if (selected || isToday) FontWeight.Bold
                                                        else FontWeight.Medium,
                                                    textDecoration =
                                                        if (past) TextDecoration.LineThrough
                                                        else null,
                                                    color =
                                                        when {
                                                            selected -> colors.surface
                                                            past ->
                                                                colors.onSurfaceVariant.copy(
                                                                    alpha = 0.45f
                                                                )
                                                            weekend -> colors.primary
                                                            else -> colors.onSurface
                                                        },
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

@Composable
fun Cities(s: State, vm: TravelViewModel, origin: Boolean, back: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        if (q.isNotBlank()) vm.cities(q)
    }
    Column(Modifier.fillMaxSize().background(colors.surface).padding(horizontal = gap)) {
        OutlinedTextField(
            value = q,
            onValueChange = {
                q = it.take(80)
                vm.cities(q)
            },
            modifier = Modifier.statusBarsPadding().padding(top = 10.dp).fillMaxWidth().focusRequester(focus),
            singleLine = true,
            shape = CircleShape,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = extras.subtleSurface,
                    unfocusedContainerColor = extras.subtleSurface,
                    focusedBorderColor = colors.outlineVariant,
                    unfocusedBorderColor = colors.outlineVariant,
                ),
            leadingIcon = {
                IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            },
            trailingIcon = {
                if (q.isNotEmpty()) {
                    IconButton({
                        q = ""
                        vm.cities("")
                    }) {
                        Icon(Icons.Outlined.Close, "Clear search")
                    }
                }
            },
            placeholder = {
                Text(if (origin) "Search boarding point or city" else "Search destination or city")
            },
        )
        Spacer(Modifier.height(14.dp))
        val other = if (origin) s.to else s.from
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (origin) "Leaving from" else "Going to",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            IconButton({ vm.cities(q, force = true) }, enabled = !s.busy) {
                Icon(Icons.Outlined.Refresh, "Refresh cities")
            }
        }
        if (s.busy) {
            Spacer(Modifier.height(8.dp))
            Loading(3)
        } else if (s.cities.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Panel {
                Title(if (s.message != null) "Cities unavailable" else "No cities found")
                Note(s.message ?: "Check the spelling or try a nearby city.")
                if (s.message != null) Action("Retry") { vm.cities(q) }
                else Action("Show top cities") { q = ""; vm.cities("") }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (q.isNotBlank()) {
                    item {
                        PaddingNote(
                            if (s.cities.size == 1) "1 matching city"
                            else "${s.cities.size} matching cities"
                        )
                    }
                }
                if (q.isBlank()) {
                    if (s.recent.isNotEmpty()) {
                        item {
                            Text(
                                "Recent searches",
                                Modifier.padding(top = 8.dp, bottom = 4.dp),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                        items(s.recent) { route ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        vm.use(route)
                                        back()
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    null,
                                    Modifier.size(22.dp),
                                    tint = colors.onSurfaceVariant,
                                )
                                Text(
                                    route.title,
                                    Modifier.weight(1f).padding(horizontal = 14.dp),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Icon(
                                    Icons.Outlined.ChevronRight,
                                    null,
                                    tint = colors.outline,
                                )
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                        }
                    }
                    item {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Top cities",
                            Modifier.padding(bottom = 4.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                }
                items(s.cities, key = { it.providerCityId }, contentType = { "city" }) { city ->
                    val sameAsOther = city.providerCityId == other?.providerCityId
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = !sameAsOther) {
                                vm.choose(city, origin)
                                back()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp)
                                .background(extras.subtleSurface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.LocationCity,
                                null,
                                Modifier.size(20.dp),
                                tint = if (sameAsOther) colors.onSurfaceVariant else colors.primary,
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(
                                city.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color =
                                    if (sameAsOther) colors.onSurfaceVariant else colors.onSurface,
                            )
                            if (sameAsOther) {
                                Note(
                                    if (origin) "Already your destination"
                                    else "Already your departure"
                                )
                            } else if (city.State.isNotBlank()) {
                                Note(city.State)
                            }
                        }
                        if (!sameAsOther) {
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.outline)
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun PaddingNote(text: String) {
    Box(Modifier.padding(vertical = 6.dp)) { Note(text) }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ResultsScreen(s: State, vm: TravelViewModel) {
    var selected by rememberSaveable(s.route.toString()) { mutableStateOf(listOf<String>()) }
    var sort by rememberSaveable(s.route.toString()) { mutableStateOf(sortModes.first()) }
    var keyword by rememberSaveable(s.route.toString()) { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf(false) }
    val buses =
        remember(s.buses, selected, sort, keyword) { s.buses.matching(selected, sort, keyword) }
    val allAmenities =
        remember(s.buses) { s.buses.flatMap { it.Amenities }.distinct().sorted() }
    val groups =
        remember(s.buses, allAmenities) {
            buildMap {
                put("Bus type", "" to busFeatures)
                put("Departure time", "Depart:" to timeBands)
                put("Arrival time", "Arrive:" to timeBands)
                if (allAmenities.isNotEmpty()) put("Amenities", "Amenity:" to allAmenities)
                put("Operators", "Operator:" to s.buses.map { it.CompanyName }.distinct().sorted())
                put(
                    "Boarding points",
                    "Board:" to
                        s.buses
                            .flatMap { it.BoardingPoints }
                            .map { it.PickupName }
                            .distinct()
                            .sorted(),
                )
                put(
                    "Dropping points",
                    "Drop:" to
                        s.buses
                            .flatMap { it.DroppingPoints }
                            .map { it.DropoffName }
                            .distinct()
                            .sorted(),
                )
            }
        }
    fun List<String>.flip(item: String) = if (item in this) this - item else this + item
    val state = rememberLazyListState()
    LaunchedEffect(selected, sort, keyword, s.date) { state.scrollToItem(0) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        if (s.busy && s.buses.isEmpty()) {
            SearchResultsSkeleton()
            return@Column
        }

        // Sticky RedBus filter bar + quick bus search
        Surface(color = colors.surface, shadowElevation = 2.dp) {
            Column {
                Row(
                    Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selected.isNotEmpty() || sort != sortModes.first(),
                        onClick = { sheet = true },
                        label = {
                            Text(
                                if (selected.isEmpty()) "Filter & Sort"
                                else "Filter & Sort (${selected.size})",
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(10.dp),
                    )
                    listOf("AC", "Sleeper", "Seater", "GPS", "M-ticket", "Refundable").forEach { tag ->
                        val active = tag in selected
                        FilterChip(
                            selected = active,
                            onClick = { selected = selected.flip(tag) },
                            label = { Text(tag) },
                            shape = RoundedCornerShape(10.dp),
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.primary,
                                ),
                        )
                    }
                    FilterChip(
                        selected = sort == "Lowest fare",
                        onClick = {
                            sort = if (sort == "Lowest fare") sortModes.first() else "Lowest fare"
                        },
                        label = { Text("Lowest fare") },
                        shape = RoundedCornerShape(10.dp),
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.primary,
                            ),
                    )
                }
                if (s.buses.size > 1) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it.take(60) },
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 10.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(
                                "Search operator, bus type, or stop",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (keyword.isNotEmpty()) {
                                IconButton({ keyword = "" }) {
                                    Icon(Icons.Outlined.Close, "Clear filter", Modifier.size(18.dp))
                                }
                            }
                        },
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = extras.subtleSurface,
                                unfocusedContainerColor = extras.subtleSurface,
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outlineVariant,
                            ),
                    )
                }
            }
        }

        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (s.signed && !s.balance.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.successSoft,
                    border = BorderStroke(1.dp, extras.success.copy(alpha = 0.2f)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            null,
                            Modifier.size(17.dp),
                            tint = extras.success,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "₹${s.balance} in your wallet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                    }
                }
            }
            if (selected.isNotEmpty() || sort != sortModes.first() || keyword.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        Note("${buses.size} of ${s.buses.size} buses • $sort")
                    }
                    if (selected.isNotEmpty() || keyword.isNotBlank()) {
                        TextButton({
                            selected = emptyList()
                            keyword = ""
                        }) {
                            Text("Clear filters")
                        }
                    }
                }
            }
            if (buses.isEmpty()) {
                Spacer(Modifier.height(14.dp))
                Panel {
                    Title(
                        when {
                            s.message != null -> "Search unavailable"
                            selected.isNotEmpty() || keyword.isNotBlank() -> "No matching buses"
                            else -> "No buses found"
                        }
                    )
                    if (s.message == null) {
                        Note("Change the date, route or filters to see more options.")
                    }
                    if ((selected.isNotEmpty() || keyword.isNotBlank()) && s.message == null) {
                        Action("Reset filters") {
                            selected = emptyList()
                            keyword = ""
                        }
                    } else {
                        Action("Retry") { vm.search(false) }
                    }
                }
            } else {
                LazyColumn(
                    state = state,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp),
                ) {
                    items(
                        buses,
                        key = { "${it.RouteBusId}:${it.TripId}" },
                        contentType = { "bus" },
                    ) { b ->
                        RedBusResultCard(b) { vm.chart(b) }
                    }
                }
            }
        }
    }

    if (sheet) {
        var draft by rememberSaveable { mutableStateOf(selected) }
        var order by rememberSaveable { mutableStateOf(sort) }
        val count = remember(s.buses, draft, order, keyword) { s.buses.matching(draft, order, keyword).size }
        ModalBottomSheet(
            onDismissRequest = { sheet = false },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            var section by rememberSaveable { mutableStateOf("Sort by") }
            var subQuery by remember(section) { mutableStateOf("") }
            Column(Modifier.fillMaxHeight(0.9f)) {
                Row(
                    Modifier.padding(horizontal = gap, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Filter Buses",
                        Modifier.weight(1f),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton({ sheet = false }) { Icon(Icons.Outlined.Close, "Close filters") }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.weight(1f)) {
                    Column(
                        Modifier.fillMaxHeight()
                            .weight(0.36f)
                            .background(extras.subtleSurface)
                            .verticalScroll(rememberScrollState())
                    ) {
                        (listOf("Sort by") + groups.filterValues { it.second.isNotEmpty() }.keys)
                            .forEach { label ->
                                val active = label == section
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(
                                            if (active) colors.surface else extras.subtleSurface
                                        )
                                        .clickable { section = label }
                                        .heightIn(min = 58.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.width(3.5.dp)
                                            .height(44.dp)
                                            .background(
                                                if (active) colors.primary else Color.Transparent,
                                                RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                            )
                                    )
                                    Text(
                                        label,
                                        Modifier.padding(12.dp),
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        fontWeight =
                                            if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) colors.primary else colors.onSurface,
                                    )
                                }
                                HorizontalDivider(color = colors.outlineVariant)
                            }
                    }
                    val group = groups[section]
                    val rawOptions = group?.second ?: sortModes
                    val visibleOptions =
                        remember(rawOptions, subQuery) {
                            if (subQuery.isBlank()) rawOptions
                            else rawOptions.filter { it.contains(subQuery.trim(), ignoreCase = true) }
                        }
                    Column(Modifier.weight(0.64f).fillMaxHeight()) {
                        if (rawOptions.size > 7) {
                            OutlinedTextField(
                                value = subQuery,
                                onValueChange = { subQuery = it.take(40) },
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                placeholder = { Text("Search $section", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                            )
                        }
                        LazyColumn(Modifier.weight(1f)) {
                            items(visibleOptions) { option ->
                                val tag = group?.first.orEmpty() + option
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            if (group == null) order = option
                                            else draft = draft.flip(tag)
                                        }
                                        .heightIn(min = 54.dp)
                                        .padding(horizontal = 14.dp),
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
                                            Modifier.padding(end = 8.dp).size(19.dp),
                                            tint = colors.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        option,
                                        Modifier.weight(1f),
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (section == "Bus type" || section == "Amenities") {
                                        val available =
                                            remember(s.buses, tag) {
                                                s.buses.matching(listOf(tag), sortModes.first()).size
                                            }
                                        Note(available.toString())
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    if (group == null) RadioButton(order == option, null)
                                    else Checkbox(tag in draft, null)
                                }
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().padding(gap),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            draft = emptyList()
                            order = sortModes.first()
                        },
                        modifier = Modifier.heightIn(min = 50.dp),
                        shape = CircleShape,
                    ) {
                        Text("Clear all", fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.weight(1f)) {
                        Action(
                            if (count == 1) "Apply (1 bus)" else "Apply ($count buses)",
                            count > 0,
                        ) {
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

@Composable
private fun RedBusResultCard(b: Bus, click: () -> Unit) {
    val enabled = b.IsBookingOpen && b.AvailableSeats > 0
    val overnight = b.ArrivalTime.clockTime() < b.DepartureTime.clockTime()
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = click),
        shape = curves,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 2.dp,
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Boarding highlight chip (matching RedBus "Via ..." pill at top of card)
            b.BoardingPoints.firstOrNull()?.let { firstStop ->
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = extras.subtleSurface,
                ) {
                    val nextName = b.BoardingPoints.getOrNull(1)?.PickupName
                    val extra = b.BoardingPoints.size - (if (nextName != null) 2 else 1)
                    val summary =
                        buildString {
                            append("Via ${firstStop.PickupName}")
                            if (nextName != null) append(" › $nextName")
                            if (extra > 0) append("  +$extra stops")
                        }
                    Text(
                        summary,
                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Departure —— Arrival & Base Fare (Tax excluded per RedBus UX)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            b.DepartureTime.clockTime(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            color = colors.onSurface,
                        )
                        Box(
                            Modifier.width(16.dp)
                                .height(1.5.dp)
                                .background(colors.outline, RoundedCornerShape(1.dp))
                        )
                        Text(
                            b.ArrivalTime.clockTime(),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                            color = colors.onSurfaceVariant,
                        )
                        if (overnight) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = colors.primaryContainer,
                            ) {
                                Text(
                                    "+1d",
                                    Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                )
                            }
                        }
                    }
                    val seatsText =
                        when (b.AvailableSeats) {
                            0 -> "Sold out"
                            1 -> "1 Seat"
                            else -> "${b.AvailableSeats} Seats"
                        }
                    Text(
                        listOf(b.Duration, seatsText).filter { it.isNotBlank() }.joinToString(" • "),
                        fontSize = 12.5.sp,
                        fontWeight =
                            if (b.AvailableSeats in 1..4) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                            if (b.AvailableSeats in 1..4 || !enabled) colors.error
                            else colors.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        b.displayFare.rupees(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = colors.onSurface,
                    )
                    if (b.HasDiscount && b.DiscountPct != null && b.DiscountPct > 0) {
                        Text(
                            "${b.DiscountPct.toInt()}% OFF • Onwards",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.success,
                        )
                    } else {
                        Text(
                            "Onwards",
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            // Operator + Bus type + RedBus stacked Green Rating Pill
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        b.CompanyName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (b.IsPremium) {
                            Icon(
                                Icons.Outlined.Diamond,
                                null,
                                Modifier.size(13.dp),
                                tint = colors.secondary,
                            )
                        }
                        Text(
                            b.BusTypeName,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                b.ratingLabel?.let { rating ->
                    Spacer(Modifier.width(8.dp))
                    RatingBadge(rating)
                }
                    ?: if (!enabled) {
                        StatusPill("Closed", colors.surfaceVariant, colors.onSurfaceVariant)
                    } else Unit
            }

            // Checkmark trust highlights matching RedBus bus card footer
            val highlights =
                buildList {
                    if (b.IsGPS) add("Live Tracking")
                    if (b.MTicket) add("M-ticket")
                    if (!b.NonRefundable) add("Refundable")
                    addAll(b.Amenities)
                }.distinct().take(3)
            if (highlights.isNotEmpty() || enabled) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.65f))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        highlights.forEach { tag ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Check,
                                    null,
                                    Modifier.size(13.dp),
                                    tint = colors.secondary,
                                )
                                Text(
                                    tag,
                                    fontSize = 12.sp,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (enabled) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            Modifier.align(Alignment.Bottom),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Select seats",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                            Icon(
                                Icons.Outlined.ChevronRight,
                                null,
                                Modifier.size(18.dp),
                                tint = colors.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
