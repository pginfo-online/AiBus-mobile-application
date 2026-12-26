package com.worknai.aibus.feature.offers

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.ui.*
import kotlin.math.cos
import kotlin.math.sin

data class OfferCardPalette(
    val bgStart: Color,
    val bgEnd: Color,
    val rayColor: Color,
    val badgeBg: Color,
    val badgeInk: Color,
    val inkColor: Color,
    val mutedInk: Color,
    val chipBg: Color,
    val chipInk: Color,
    val accentArt: Color,
)

fun Offer.palette(): OfferCardPalette {
    val key = code.uppercase().hashCode().let { if (it < 0) -it else it }
    val slot =
        if (code.contains("FEST", ignoreCase = true) || code.contains("SALE", ignoreCase = true)) 0
        else key % 5
    return when (slot) {
        0 ->
            OfferCardPalette(
                bgStart = Color(0xFFE53143),
                bgEnd = Color(0xFFC4192C),
                rayColor = Color(0x24FFFFFF),
                badgeBg = Color(0xFF1F2128),
                badgeInk = Color.White,
                inkColor = Color.White,
                mutedInk = Color.White.copy(alpha = 0.88f),
                chipBg = Color.White,
                chipInk = Color(0xFF181A20),
                accentArt = Color(0xFFFFD66B),
            )
        1 ->
            OfferCardPalette(
                bgStart = Color(0xFFFDF0B4),
                bgEnd = Color(0xFFF7D969),
                rayColor = Color(0x45FFF8DC),
                badgeBg = Color(0xFF1D1F25),
                badgeInk = Color.White,
                inkColor = Color(0xFF181A20),
                mutedInk = Color(0xFF454954),
                chipBg = Color.White,
                chipInk = Color(0xFF181A20),
                accentArt = Color(0xFF18356C),
            )
        2 ->
            OfferCardPalette(
                bgStart = Color(0xFFFDE8D9),
                bgEnd = Color(0xFFF9C8A8),
                rayColor = Color(0x48FFFFFF),
                badgeBg = Color(0xFF1D1F25),
                badgeInk = Color.White,
                inkColor = Color(0xFF181A20),
                mutedInk = Color(0xFF454954),
                chipBg = Color.White,
                chipInk = Color(0xFF181A20),
                accentArt = Color(0xFFD84E55),
            )
        3 ->
            OfferCardPalette(
                bgStart = Color(0xFFE2EFFD),
                bgEnd = Color(0xFFC4DDFB),
                rayColor = Color(0x45FFFFFF),
                badgeBg = Color(0xFF122B59),
                badgeInk = Color.White,
                inkColor = Color(0xFF13223D),
                mutedInk = Color(0xFF3E506E),
                chipBg = Color.White,
                chipInk = Color(0xFF13223D),
                accentArt = Color(0xFF2F6FED),
            )
        else ->
            OfferCardPalette(
                bgStart = Color(0xFFDCF3E6),
                bgEnd = Color(0xFFBCE6CE),
                rayColor = Color(0x45FFFFFF),
                badgeBg = Color(0xFF144229),
                badgeInk = Color.White,
                inkColor = Color(0xFF12281D),
                mutedInk = Color(0xFF355444),
                chipBg = Color.White,
                chipInk = Color(0xFF12281D),
                accentArt = Color(0xFF188038),
            )
    }
}

fun copyOfferCodeToClipboard(context: android.content.Context, code: String): Boolean =
    runCatching {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return false
        cm.setPrimaryClip(ClipData.newPlainText("AiBus offer code", code))
        true
    }.getOrDefault(false)

@Composable
fun RedBusOfferCard(
    offer: Offer,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showCategoryPill: Boolean = true,
    onCopy: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val pal = remember(offer.code, offer.type) { offer.palette() }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var copied by remember(offer.code) { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        shadowElevation = 2.dp,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(pal.bgStart, pal.bgEnd)))
        ) {
            // Sunburst rays + subtle halftone radial motif matching RedBus offer banners
            Canvas(Modifier.matchParentSize()) {
                val cx = size.width * 0.84f
                val cy = size.height * 0.62f
                val rayLen = size.maxDimension * 1.1f
                for (i in 0 until 14) {
                    val a1 = Math.toRadians(i * 25.7)
                    val a2 = Math.toRadians(i * 25.7 + 11.0)
                    val p = Path().apply {
                        moveTo(cx, cy)
                        lineTo(cx + (rayLen * cos(a1)).toFloat(), cy + (rayLen * sin(a1)).toFloat())
                        lineTo(cx + (rayLen * cos(a2)).toFloat(), cy + (rayLen * sin(a2)).toFloat())
                        close()
                    }
                    drawPath(p, pal.rayColor)
                }
                // Subtle dot texture in upper-left corner
                for (row in 0..3) {
                    for (col in 0..4) {
                        drawCircle(
                            pal.rayColor,
                            radius = 1.8.dp.toPx(),
                            center = Offset(14.dp.toPx() + col * 10.dp.toPx(), 14.dp.toPx() + row * 10.dp.toPx()),
                        )
                    }
                }
            }

            Column(
                Modifier.padding(horizontal = 16.dp, vertical = if (compact) 14.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showCategoryPill) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = pal.badgeBg,
                            contentColor = pal.badgeInk,
                        ) {
                            Text(
                                offer.category.ifBlank { "Bus" },
                                Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = pal.chipBg.copy(alpha = 0.92f),
                        contentColor = pal.chipInk,
                    ) {
                        Text(
                            offer.discountBadge,
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    if (offer.isExpiringSoon) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color(0xFFFFF4E5),
                            contentColor = Color(0xFF9A4D00),
                        ) {
                            Text(
                                "Ends soon",
                                Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = {
                            if (copyOfferCodeToClipboard(context, offer.code)) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                copied = true
                                onCopy?.invoke()
                            }
                        },
                        shape = CircleShape,
                        color = pal.chipBg.copy(alpha = 0.9f),
                        contentColor = if (copied) extras.success else pal.chipInk,
                    ) {
                        Icon(
                            if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = if (copied) "Copied ${offer.code}" else "Copy ${offer.code}",
                            modifier = Modifier.padding(6.dp).size(14.dp),
                        )
                    }
                }

                Text(
                    offer.title,
                    fontSize = if (compact) 16.sp else 18.sp,
                    lineHeight = if (compact) 21.sp else 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = pal.inkColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.86f),
                )

                Text(
                    listOf(offer.formattedExpiry, offer.subtitle)
                        .filter { it.isNotBlank() }
                        .joinToString("  •  "),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = pal.mutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(2.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = pal.chipBg,
                        contentColor = pal.chipInk,
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                Icons.Outlined.LocalOffer,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = pal.chipInk,
                            )
                            Text(
                                offer.code,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OfferCoachArtwork(ink = pal.inkColor, accent = pal.accentArt, bg = pal.chipBg)
                }
            }
        }
    }
}

@Composable
private fun OfferCoachArtwork(ink: Color, accent: Color, bg: Color) {
    Canvas(Modifier.size(76.dp, 40.dp)) {
        scale(size.width / 76f, pivot = Offset.Zero) {
            drawCircle(ink.copy(alpha = 0.1f), 18f, Offset(52f, 20f))
            drawCircle(accent, 7f, Offset(66f, 10f))
            drawRoundRect(ink, Offset(10f, 8f), Size(54f, 23f), CornerRadius(6f))
            repeat(4) { i ->
                drawRoundRect(bg, Offset(13f + i * 9f, 11f), Size(7f, 9f), CornerRadius(1.5f))
            }
            drawRoundRect(bg, Offset(50f, 11f), Size(11f, 11f), CornerRadius(2f))
            drawLine(accent, Offset(10f, 23f), Offset(47f, 23f), 2f)
            listOf(21f, 52f).forEach { x ->
                drawCircle(ink, 4.5f, Offset(x, 31f))
                drawCircle(bg, 2f, Offset(x, 31f))
            }
        }
    }
}

@Composable
fun NotchedWalletBalanceCard(
    balance: String?,
    signedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = remember { NotchedTicketShape(cornerRadius = 16.dp, notchRadius = 9.dp, notchFractionsY = listOf(0.5f)) }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().clip(shape),
        shape = shape,
        color = Color.Transparent,
        shadowElevation = 4.dp,
    ) {
        Box(
            Modifier.background(
                Brush.linearGradient(
                    listOf(Color(0xFFF3F6FA), Color(0xFFD5E1EE), Color(0xFFBAC8D8))
                )
            )
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (signedIn) "Your wallet balance" else "AiBus wallet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF2B303A),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            null,
                            Modifier.size(22.dp),
                            tint = Color(0xFF1C2029),
                        )
                        Text(
                            if (signedIn) "₹${balance ?: "0"}" else "Sign in to view",
                            fontSize = if (signedIn) 24.sp else 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF111318),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1B1D24),
                    contentColor = Color.White,
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(16.dp))
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun RouteDealBusCard(
    bus: Bus,
    offer: Offer?,
    walletBalance: Double,
    onBook: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val origFare = bus.TotalFare
    val offerSavings = offer?.estimateSavings(origFare) ?: 0.0
    val afterOffer = roundRupees((origFare - offerSavings).coerceAtLeast(1.0))
    val usableWallet =
        when {
            walletBalance <= 0.0 -> 0.0
            walletBalance >= afterOffer -> afterOffer
            else -> roundRupees(minOf(walletBalance, (afterOffer - 1.0).coerceAtLeast(0.0)))
        }
    val totalSavings = roundRupees(offerSavings + usableWallet)
    val finalPrice = roundRupees((origFare - totalSavings).coerceAtLeast(0.0))

    val cardShape = remember { NotchedTicketShape(cornerRadius = 18.dp, notchRadius = 9.dp, notchFractionsY = listOf(0.36f)) }
    Surface(
        onClick = onBook,
        modifier = modifier.width(292.dp).clip(cardShape),
        shape = cardShape,
        color = Color(0xFF3E0E3B),
        shadowElevation = 3.dp,
    ) {
        Column {
            // Purple-maroon savings header inspired by RedBus 03c_offers_scroll2.png
            Column(
                Modifier.fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF660E49), Color(0xFF331144)))
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (totalSavings > 0.0) {
                    Text(
                        if (offerSavings > 0 && usableWallet > 0) "Combine offer & wallet"
                        else if (offerSavings > 0) "Offer ${offer?.code} applicable"
                        else "Use wallet balance",
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Text(
                        "Save up to ${totalSavings.rupees()}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFFD859),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    Text(
                        "Verified bus service",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Text(
                        "Starting at ${origFare.rupees()}",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                if (offerSavings > 0.0 && offer != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Code ${offer.code}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                        Text("-${offerSavings.rupees()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                if (usableWallet > 0.0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Usable wallet balance", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                        Text("-${usableWallet.rupees()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            DashedTicketDivider(Color.White.copy(alpha = 0.35f))

            // White inner bus card
            Surface(
                Modifier.fillMaxWidth().padding(10.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                bus.CompanyName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                bus.BusTypeName,
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        bus.ratingLabel?.let { RatingBadge(it) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(bus.DepartureTime.clockTime(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                                Text(bus.ArrivalTime.clockTime(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Text(
                                listOfNotNull(
                                    bus.Duration.takeIf { it.isNotBlank() },
                                    "${bus.AvailableSeats} Seats",
                                ).joinToString(" • "),
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFB3F2AE),
                                shadowElevation = 2.dp,
                            ) {
                                Text(
                                    finalPrice.rupees(),
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF0E2B14),
                                )
                            }
                            if (totalSavings > 0.0) {
                                Text(
                                    origFare.rupees(),
                                    fontSize = 12.sp,
                                    color = colors.error,
                                    textDecoration = TextDecoration.LineThrough,
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onBook,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                    ) {
                        Text(
                            "Book now",
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OfferEligibilityRow(
    offer: Offer,
    fare: Double,
    route: Route? = null,
    operatorName: String? = null,
    applied: Boolean = false,
    onTerms: () -> Unit,
    onApply: () -> Unit,
) {
    val reason = remember(offer, fare, route, operatorName) {
        offer.ineligibilityReason(fare, route, operatorName)
    }
    val savings = remember(offer, fare, reason) {
        if (reason == null) offer.estimateSavings(fare) else null
    }
    val eligible = reason == null

    Surface(
        shape = curves,
        color = if (applied) extras.successSoft else colors.surface,
        border = BorderStroke(
            1.dp,
            if (applied) extras.success.copy(alpha = 0.45f)
            else if (eligible) colors.outlineVariant
            else colors.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPill(
                        offer.code,
                        if (eligible) colors.primaryContainer else colors.surfaceVariant,
                        if (eligible) colors.primary else colors.onSurfaceVariant,
                    )
                    if (savings != null) {
                        StatusPill("Save ${savings.rupees()}", extras.successSoft, extras.success)
                    } else {
                        StatusPill(offer.discountBadge, extras.subtleSurface, colors.onSurfaceVariant)
                    }
                }
                Text(
                    offer.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (eligible) colors.onSurface else colors.onSurfaceVariant,
                )
                Text(
                    reason ?: offer.subtitle,
                    fontSize = 12.sp,
                    color = if (reason != null) colors.error else colors.onSurfaceVariant,
                )
                Text(
                    "View terms",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.secondary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable(onClick = onTerms),
                )
            }
            Spacer(Modifier.width(10.dp))
            if (applied) {
                Surface(shape = CircleShape, color = extras.success) {
                    Text(
                        "Applied",
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Button(
                    onClick = onApply,
                    enabled = eligible,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("Apply", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
