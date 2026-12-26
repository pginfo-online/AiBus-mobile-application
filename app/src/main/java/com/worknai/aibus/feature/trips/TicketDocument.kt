package com.worknai.aibus.feature.trips

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

private fun page(file: File, index: Int): Pair<Bitmap, Int> {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { doc ->
            doc.openPage(index).use { p ->
                val scale = 1600f / maxOf(p.width, p.height).coerceAtLeast(1)
                val image =
                    createBitmap(
                        (p.width * scale).toInt().coerceAtLeast(1),
                        (p.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                image.eraseColor(android.graphics.Color.WHITE)
                p.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return image to doc.pageCount
            }
        }
    }
}

@Composable
fun TicketDocument(t: Trip, vm: TravelViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember(t.id) { mutableStateOf<File?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val save =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            val src = file
            if (uri != null && src != null) {
                saving = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            requireNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                                .use { out -> src.inputStream().use { it.copyTo(out) } }
                        }
                        notice = "PDF saved"
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        notice = "Could not save the ticket. Choose another location."
                    } finally {
                        saving = false
                    }
                }
            }
        }
    LaunchedEffect(t.id, index, attempt) {
        preview = null
        notice = null
        try {
            val src = file ?: fetchTicket(context, vm, t)
            val rendered = withContext(Dispatchers.IO) { page(src, index) }
            file = src
            preview = rendered.first
            pages = rendered.second
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            file = null
            notice = "PDF unavailable. Check the connection and ticket status."
        }
    }
    Dialog(
        { if (!saving) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = colors.surface) {
            Column(
                Modifier.safeDrawingPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close, enabled = !saving) { Icon(Icons.Outlined.Close, "Close PDF") }
                    Box(Modifier.weight(1f)) { Title("Ticket PDF") }
                    IconButton({ zoom = !zoom }) {
                        Icon(
                            if (zoom) Icons.Outlined.ZoomOut else Icons.Outlined.ZoomIn,
                            "Toggle zoom",
                        )
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val width = maxWidth
                    val bitmap = preview
                    var pinchScale by remember(bitmap) { mutableFloatStateOf(1f) }
                    val targetWidth by
                        animateDpAsState(
                            targetValue = width * (if (zoom) 2f else pinchScale),
                            animationSpec = tween(180),
                            label = "PdfZoomWidth",
                        )
                    if (bitmap != null) {
                        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                        Box(
                            Modifier.fillMaxSize()
                                .pointerInput(bitmap) {
                                    detectTransformGestures { _, _, zoomChange, _ ->
                                        pinchScale = (pinchScale * zoomChange).coerceIn(1f, 3f)
                                    }
                                }
                                .horizontalScroll(rememberScrollState())
                                .verticalScroll(rememberScrollState())
                        ) {
                            Image(
                                imageBitmap,
                                "Ticket page ${index + 1} of $pages",
                                Modifier.width(targetWidth)
                                    .aspectRatio(
                                        bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
                                    ),
                            )
                        }
                    } else if (notice == null) Loading(2)
                }
                if (pages > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ index-- }, enabled = index > 0) { Text("Previous") }
                        Text("${index + 1} / $pages")
                        TextButton({ index++ }, enabled = index + 1 < pages) { Text("Next") }
                    }
                }
                notice?.let { Text(it) }
                val src = file
                if (src == null && notice != null) Action("Retry") { attempt++ }
                if (src != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    shareTicketPdfFile(context, src)
                                } catch (e: Exception) {
                                    notice = "Could not open sharing."
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                            enabled = !saving,
                        ) {
                            Text("Share PDF")
                        }
                        Button(
                            onClick = {
                                try {
                                    save.launch("AiBus-ticket.pdf")
                                } catch (e: Exception) {
                                    notice = "No document picker available."
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                            enabled = !saving,
                        ) {
                            Text(if (saving) "Saving…" else "Download PDF")
                        }
                    }
                }
            }
        }
    }
}

private val headerDateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

@Composable
private fun StopRow(
    city: String,
    place: String,
    timeRaw: String,
    localDateTime: java.time.LocalDateTime?,
    isDeparture: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = CircleShape,
            color = Color.White,
            modifier = Modifier.size(20.dp),
        ) {
            Icon(
                if (isDeparture) Icons.Outlined.NorthEast else Icons.Outlined.SouthEast,
                null,
                Modifier.padding(3.dp),
                tint = Color(0xFF1E2026),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(city, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
            Text(
                place,
                fontSize = 12.5.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                timeRaw.clockTime(),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                color = Color.White,
            )
            localDateTime?.let { dt ->
                Text(
                    dt.toLocalDate().format(headerDateFmt),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
fun JourneyCard(
    t: Trip,
    s: State,
    vm: TravelViewModel,
    showTicketPass: Boolean = false,
    onShowTicketPass: (Boolean) -> Unit = {},
) {
    var localPass by rememberSaveable(t.id) { mutableStateOf(false) }
    val passOpen = showTicketPass || localPass
    fun setPass(open: Boolean) {
        localPass = open
        onShowTicketPass(open)
    }
    var document by remember(t.id) { mutableStateOf(false) }

    val status =
        when (t.status) {
            "CONFIRMED" ->
                if (t.isCompleted()) "Trip completed"
                else "Booking confirmed"
            "CANCELLED" -> "Booking cancelled"
            "REFUNDED" -> "Booking refunded"
            "HELD",
            "PAYMENT_PENDING",
            "PAYMENT_SUCCESS",
            "BOOKING_UNKNOWN",
            "BOOKING_REQUESTED" -> "Confirmation pending"
            else -> t.status.replace('_', ' ')
        }

    val ticketShape = remember {
        NotchedTicketShape(cornerRadius = 20.dp, notchRadius = 10.dp, notchFractionsY = listOf(0.46f))
    }

    Surface(
        shape = ticketShape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.75f)),
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            TicketHeader(t, status)
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            t.operatorName,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        Text(
                            listOf(
                                    t.busType.replace('_', ' ').lowercase().replaceFirstChar {
                                        it.uppercase()
                                    },
                                    "${t.passengerCount} " + if (t.passengerCount == 1) "Seat" else "Seats",
                                )
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            fontSize = 12.5.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Brand(36.dp)
                }

                if (s.cached) Note("Saved copy • Refresh online to verify status")

                DashedTicketDivider(colors.outlineVariant)

                t.passengers.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFE7EFFD),
                        ) {
                            Text(
                                r.seatNo,
                                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF18356C),
                            )
                        }
                    }
                }
                if (t.passengers.isEmpty() && t.seats.isNotEmpty()) {
                    Text("Seats   " + t.seats.joinToString { it.seatNo }, fontSize = 14.sp)
                }

                if (t.providerTicketNo != null || t.providerPnrNo != null) {
                    TextButton(
                        onClick = { setPass(true) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "View ticket details",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF18356C),
                            textDecoration = TextDecoration.Underline,
                        )
                    }
                    if (!t.missingCodes) {
                        Action("View PDF", !s.cached && !s.busy) { document = true }
                    }
                } else {
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.7f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Note("Total fare")
                        Text("₹${t.totalFare.content}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }

                if (status == "Confirmation pending") {
                    Note(
                        "Check the status before paying again. Travel only with a confirmed ticket."
                    )
                }
            }
        }
    }

    if (passOpen) {
        TicketPassDialog(
            t = t,
            status = status,
            s = s,
            vm = vm,
            onDismiss = { setPass(false) },
            onViewPdf = {
                setPass(false)
                document = true
            },
        )
    }

    if (document) TicketDocument(t, vm) { document = false }
}

@Composable
fun TicketPassDialog(
    t: Trip,
    status: String,
    s: State,
    vm: TravelViewModel,
    onDismiss: () -> Unit,
    onViewPdf: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val shareScope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf(false) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    val passShape = remember {
        NotchedTicketShape(
            cornerRadius = 22.dp,
            notchRadius = 10.dp,
            notchFractionsY = listOf(0.415f, 0.615f),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Centered dark circular X button matching RedBus 02j_ticket_full.png
                Surface(
                    onClick = onDismiss,
                    modifier = Modifier.padding(bottom = 14.dp).size(44.dp),
                    shape = CircleShape,
                    color = Color(0xFF23252C),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, "Close ticket", tint = Color.White)
                    }
                }

                Surface(
                    shape = passShape,
                    color = colors.surface,
                    shadowElevation = 8.dp,
                ) {
                    Column {
                        TicketHeader(t, status)
                        Column(
                            Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    t.operatorName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    listOf(
                                            t.busType.replace('_', ' ').lowercase().replaceFirstChar {
                                                it.uppercase()
                                            },
                                            "${t.passengerCount} " + if (t.passengerCount == 1) "Seat" else "Seats",
                                        )
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    fontSize = 13.sp,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            DashedTicketDivider(colors.outlineVariant)

                            t.passengers.forEach { passenger ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            buildString {
                                                append(passenger.name)
                                                if (passenger.gender.isNotBlank()) {
                                                    append(" (${passenger.gender})")
                                                }
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                        )
                                        passenger.age?.let {
                                            Text(
                                                "($it yrs)",
                                                fontSize = 12.5.sp,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF2B2E36),
                                    ) {
                                        Text(
                                            passenger.seatNo,
                                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }

                            DashedTicketDivider(colors.outlineVariant)

                            listOf(
                                    "Ticket" to t.providerTicketNo,
                                    "PNR" to t.providerPnrNo,
                                    "Booking" to t.bookingNumber,
                                )
                                .forEach { (label, value) ->
                                    if (!value.isNullOrBlank()) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "$label #",
                                                Modifier.weight(1f),
                                                color = colors.onSurfaceVariant,
                                                fontSize = 14.sp,
                                            )
                                            IconButton(
                                                onClick = {
                                                    context
                                                        .getSystemService(ClipboardManager::class.java)
                                                        ?.setPrimaryClip(ClipData.newPlainText(label, value))
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    copiedLabel = label
                                                },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(
                                                    if (copiedLabel == label) Icons.Outlined.Check
                                                    else Icons.Outlined.ContentCopy,
                                                    "Copy $label",
                                                    Modifier.size(16.dp),
                                                    tint = if (copiedLabel == label) extras.success else colors.onSurface,
                                                )
                                            }
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                value,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                            )
                                        }
                                    }
                                }

                            Row(
                                Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Fare", color = colors.onSurfaceVariant, fontSize = 14.sp)
                                Text(
                                    "₹${t.totalFare.content}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = colors.onSurface,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (shareError) {
                    Text(
                        "Unable to share. Check your connection and try again.",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Button(
                    onClick = {
                        sharing = true
                        shareError = false
                        shareScope.launch {
                            try {
                                shareTicketPdfFile(context, fetchTicket(context, vm, t))
                            } catch (c: CancellationException) {
                                throw c
                            } catch (_: Exception) {
                                shareError = true
                            } finally {
                                sharing = false
                            }
                        }
                    },
                    enabled = !sharing && !s.cached && !s.busy && !t.missingCodes,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                ) {
                    Icon(Icons.Outlined.Share, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (sharing) "Preparing ticket…" else "Share your ticket",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (!t.missingCodes && !s.cached) {
                    TextButton(onClick = onViewPdf) {
                        Text("Open PDF viewer", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketHeader(t: Trip, status: String) {
    val dep = remember(t.pickupTime, t.journeyDate) { t.pickupLocalDateTime() }
    val arr = remember(t.dropoffTime, t.pickupTime, t.journeyDate) { t.dropoffLocalDateTime() }
    val duration = remember(t.pickupTime, t.dropoffTime, t.journeyDate) { t.durationLabel() }

    Surface(color = Color.Transparent, contentColor = Color.White) {
        Column(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF23252C), Color(0xFF2C2E36))
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StopRow(t.fromCityName, t.pickupLocation, t.pickupTime, dep, isDeparture = true)

            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(Modifier.weight(1f), color = Color.White.copy(alpha = 0.22f))
                Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(17.dp), tint = Color.White)
                Text(status, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                if (duration != null) {
                    Text(
                        "• $duration",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
                HorizontalDivider(Modifier.weight(1f), color = Color.White.copy(alpha = 0.22f))
            }

            StopRow(t.toCityName, t.dropoffLocation, t.dropoffTime, arr, isDeparture = false)
        }
    }
}

@Composable
fun AddTripToCalendar(t: Trip) {
    val context = LocalContext.current
    val times =
        remember(t.pickupTime, t.dropoffTime, t.journeyDate) {
            val start = t.pickupEpochMillis() ?: return@remember null
            val end = t.dropoffEpochMillis() ?: (start + 4 * 3600_000L)
            start to maxOf(end, start + 1800_000L)
        } ?: return
    if (times.first <= System.currentTimeMillis()) return
    Surface(
        onClick = {
            val insert =
                Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI)
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, times.first)
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, times.second)
                    .putExtra(android.provider.CalendarContract.Events.TITLE, "Bus • ${t.title}")
                    .putExtra(
                        android.provider.CalendarContract.Events.EVENT_LOCATION,
                        t.pickupLocation,
                    )
                    .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, t.operatorName)
            try {
                context.startActivity(insert)
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(
                        context,
                        "No calendar app available",
                        android.widget.Toast.LENGTH_SHORT,
                    )
                    .show()
            }
        },
        shape = curves,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 1.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp))
            Text(
                "Add trip to calendar",
                Modifier.weight(1f).padding(horizontal = 12.dp),
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
            )
            Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
        }
    }
}

suspend fun shareTicketForTrip(context: android.content.Context, vm: TravelViewModel, t: Trip) {
    shareTicketPdfFile(context, fetchTicket(context, vm, t))
}

private fun shareTicketPdfFile(context: android.content.Context, src: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".tickets", src)
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Ticket", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(send, "Share ticket"))
}

private suspend fun fetchTicket(
    context: android.content.Context,
    vm: TravelViewModel,
    t: Trip,
): File =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "ticket-share").apply { mkdirs() }
        dir.listFiles()
            ?.filter { it.lastModified() < System.currentTimeMillis() - 3600000 }
            ?.forEach { it.delete() }
        val target = File.createTempFile("AiBus-", ".pdf", dir)
        try {
            vm.fetchPdf(t.id, target)
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

@Composable
fun BoardingDetails(t: Trip) {
    val context = LocalContext.current
    val details =
        listOf("address", "landmark")
            .mapNotNull { key ->
                (t.pickupSnapshot?.get(key) as? JsonPrimitive)
                    ?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
            .distinct()
    val contactPhone =
        (t.pickupSnapshot?.get("contact") as? JsonPrimitive)
            ?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title(t.pickupLocation.ifBlank { t.fromCityName })
        details.forEach { Text(it, fontSize = 14.sp) }
        Text("${t.fromCityName} • ${t.pickupTime.clockTime()}", fontWeight = FontWeight.Medium)
        Note(t.pickupTime.takeIf { it.length >= 10 }?.take(10) ?: t.journeyDate.take(10))
        if (contactPhone != null) {
            Note("Boarding contact: $contactPhone")
        }
        OutlinedButton(
            onClick = {
                val place = android.net.Uri.encode("${t.pickupLocation}, ${t.fromCityName}")
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, "geo:0,0?q=$place".toUri()))
                } catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(
                            context,
                            "No maps app available",
                            android.widget.Toast.LENGTH_SHORT,
                        )
                        .show()
                }
            },
            shape = CircleShape,
        ) {
            Icon(Icons.Outlined.LocationOn, null)
            Spacer(Modifier.width(4.dp))
            Text("Find on map")
        }
    }
}
