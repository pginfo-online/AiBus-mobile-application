package com.worknai.aibus.feature.trips

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.TravelViewModel
import com.worknai.aibus.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val pastDateFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("en-IN"))

private val upcomingDateFormatter =
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("en-IN"))

private fun Trip.formatPastDateTime(): String {
    val dateLabel =
        runCatching { LocalDate.parse(journeyDate.take(10)).format(pastDateFormatter) }
            .getOrDefault(journeyDate.take(10))
    val clock = pickupTime.clockTime()
    return if (clock.isNotBlank()) "$dateLabel, $clock" else dateLabel
}

private fun Trip.formatUpcomingDate(): String =
    runCatching { LocalDate.parse(journeyDate.take(10)).format(upcomingDateFormatter) }
        .getOrDefault(journeyDate.take(10))

private fun Trip.countdownBadge(day: LocalDate = today()): String? {
    val jDate = runCatching { LocalDate.parse(journeyDate.take(10)) }.getOrNull() ?: return null
    val diff = ChronoUnit.DAYS.between(day, jDate)
    return when {
        diff == 0L -> "Today"
        diff == 1L -> "Tomorrow"
        diff in 2L..30L -> "In $diff days"
        else -> null
    }
}

@Composable
fun EmptyBookingsHero(
    signedIn: Boolean,
    onBook: () -> Unit,
    onSignIn: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = gap, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LuggageCatIllustration()
        Text(
            "You have no upcoming trips.\nPlan your next journey today!",
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Medium,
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
                Modifier.padding(horizontal = 36.dp, vertical = 13.dp),
                fontSize = 15.5.sp,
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

@Composable
fun FilteredEmptyBookingsState(
    title: String,
    subtitle: String,
    hasActiveFilter: Boolean,
    signedIn: Boolean,
    onClearFilter: () -> Unit,
    onBook: () -> Unit,
    onSignIn: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmptySuitcaseCatIllustration()
        Text(
            title,
            textAlign = TextAlign.Center,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            subtitle,
            textAlign = TextAlign.Center,
            fontSize = 13.5.sp,
            color = colors.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasActiveFilter) {
                OutlinedButton(
                    onClick = onClearFilter,
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 46.dp),
                ) {
                    Text("Clear filters", fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = onBook,
                shape = CircleShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Text(
                    "Find a bus",
                    Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (!signedIn) {
            TextButton(onClick = onSignIn) {
                Text("Sign in to view synced bookings")
            }
        }
    }
}

@Composable
fun BookingCard(
    t: Trip,
    vm: TravelViewModel,
    upcoming: Boolean,
    live: Boolean,
    isResumable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cancelled = t.isCancelled
    val failed = t.isFailed
    val confirmed = t.status == "CONFIRMED"
    val pending = t.status in setOf("HELD", "PAYMENT_PENDING", "PAYMENT_SUCCESS", "BOOKING_REQUESTED", "BOOKING_UNKNOWN", "CANCELLATION_REQUESTED", "REFUND_PENDING")
    val statusLabel =
        when {
            cancelled -> "Cancelled"
            confirmed && !upcoming -> "Completed"
            confirmed -> "Confirmed"
            t.status == "PAYMENT_FAILED" -> "Payment failed"
            t.status == "BOOKING_FAILED" -> "Booking failed"
            t.status == "HOLD_EXPIRED" -> "Hold expired"
            t.status == "REFUNDED" -> "Refunded"
            t.status == "PAYMENT_PENDING" -> "Payment pending"
            else -> t.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    val (badgeBg, badgeInk) =
        when {
            cancelled -> colors.surfaceVariant to colors.onSurfaceVariant
            failed -> colors.errorContainer to colors.error
            confirmed -> extras.successSoft to extras.success
            pending -> extras.warningSoft to extras.warning
            else -> colors.secondaryContainer to colors.secondary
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
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.78f)),
    ) {
        Column {
            if (upcoming) JourneySky(t)
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
                if (upcoming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Bus to ${t.toCityName}",
                            Modifier.weight(1f),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusPill(statusLabel, badgeBg, badgeInk)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(t.operatorName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(2.dp))
                    Note("${t.pickupLocation}, ${t.fromCityName} → ${t.dropoffLocation}, ${t.toCityName}")
                } else {
                    // RedBus 02b_bookings_scrolled.png clean Past Booking Header Row
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Brand(30.dp)
                        Spacer(Modifier.width(8.dp))
                        StatusPill(statusLabel, badgeBg, badgeInk)
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Outlined.PeopleOutline,
                            contentDescription = "Passengers",
                            modifier = Modifier.size(16.dp),
                            tint = colors.onSurfaceVariant,
                        )
                        Text(
                            " ${t.passengerCount}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            t.fromCityName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            null,
                            Modifier.size(17.dp),
                            tint = colors.onSurfaceVariant,
                        )
                        Text(
                            t.toCityName,
                            Modifier.weight(1f, fill = false),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        t.formatPastDateTime(),
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Bus · ${t.operatorName}",
                        fontSize = 13.5.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (upcoming) {
                        Icon(
                            Icons.Outlined.PeopleOutline,
                            null,
                            Modifier.size(16.dp),
                            tint = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    val seatLabel =
                        if (t.seats.isNotEmpty())
                            t.seats.joinToString(", ", prefix = "Seats ") { it.seatNo }
                        else "${t.passengerCount} seat(s)"
                    Text(
                        "$seatLabel  •  ${t.bookingNumber}",
                        Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "₹${t.totalFare.content}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = colors.onSurface,
                    )
                }

                val savedAmt = t.discountAmount?.content?.toDoubleOrNull() ?: 0.0
                if (savedAmt > 0.0 || t.refunds.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (savedAmt > 0.0) {
                            val codeSuffix = t.couponCode?.let { " ($it)" } ?: ""
                            StatusPill(
                                "Saved ${savedAmt.rupees()}$codeSuffix",
                                extras.successSoft,
                                extras.success,
                            )
                        }
                        t.refunds.forEach { refund ->
                            val completed = refund.status == "COMPLETED"
                            StatusPill(
                                "Refund ₹${refund.amount.content} • ${
                                    refund.status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
                                }",
                                if (completed) extras.successSoft else extras.warningSoft,
                                if (completed) extras.success else extras.warning,
                            )
                        }
                    }
                }

                if (isResumable && upcoming) {
                    Spacer(Modifier.height(10.dp))
                    Action("Resume payment") {
                        vm.details(t)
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
            .heightIn(min = 130.dp)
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
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                t.countdownBadge()?.let { badge ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.2f),
                    ) {
                        Text(
                            badge,
                            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    t.pickupTime.clockTime(),
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    t.formatUpcomingDate(),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBookingsSheet(
    current: TripFilter,
    onDismiss: () -> Unit,
    onApply: (TripFilter) -> Unit,
) {
    var draft by rememberSaveable(current) { mutableStateOf(current) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = gap).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeading("Filter bookings") { onDismiss() }
            Text("Service", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    leadingIcon = { Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(16.dp)) },
                    label = { Text("Bus", fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.primary,
                        selectedLeadingIconColor = colors.primary,
                    ),
                )
            }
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
                        onApply(draft)
                    }
                }
            }
        }
    }
}
