package com.worknai.aibus.feature.trips

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.graphics.createBitmap
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import java.io.File
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
        Surface(Modifier.fillMaxSize()) {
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
                                "Ticket page ${index+1} of $pages",
                                Modifier.width(targetWidth)
                                    .aspectRatio(
                                        bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
                                    ),
                            )
                        }
                    } else if (notice == null) Loading(2)
                }
                if (pages > 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ index-- }, enabled = index > 0) { Text("Previous") }
                        Text("${index+1} / $pages")
                        TextButton({ index++ }, enabled = index + 1 < pages) { Text("Next") }
                    }
                notice?.let { Text(it) }
                val src = file
                if (src == null && notice != null) Action("Retry") { attempt++ }
                if (src != null)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            {
                                try {
                                    shareTicket(context, src)
                                } catch (e: Exception) {
                                    notice = "Could not open sharing."
                                }
                            },
                            Modifier.weight(1f),
                            enabled = !saving,
                        ) {
                            Text("Share PDF")
                        }
                        Button(
                            {
                                try {
                                    save.launch("AiBus-ticket.pdf")
                                } catch (e: Exception) {
                                    notice = "No document picker available."
                                }
                            },
                            Modifier.weight(1f),
                            enabled = !saving,
                        ) {
                            Text(if (saving) "Saving…" else "Download PDF")
                        }
                    }
            }
        }
    }
}

@Composable
private fun Stop(city: String, place: String, time: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Title(city)
            Text(place, style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Title(time.clockTime())
            if (time.length >= 10)
                Text(
                    runCatching {
                            LocalDate.parse(time.take(10))
                                .format(DateTimeFormatter.ofPattern("EEE, d MMM"))
                        }
                        .getOrDefault(""),
                    style = MaterialTheme.typography.bodySmall,
                )
        }
    }
}

@Composable
fun JourneyCard(t: Trip, s: State, vm: TravelViewModel) {
    var document by remember(t.id) { mutableStateOf(false) }
    var expanded by rememberSaveable(t.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val status =
        when (t.status) {
            "CONFIRMED" ->
                if (t.journeyDate.take(10) < today().toString()) "Past trip"
                else "Booking confirmed"
            "CANCELLED" -> "Booking cancelled"
            "HELD",
            "PAYMENT_PENDING",
            "PAYMENT_SUCCESS",
            "BOOKING_UNKNOWN",
            "BOOKING_REQUESTED" -> "Confirmation pending"
            else -> t.status.replace('_', ' ')
        }
    Surface(shape = curves, shadowElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            TicketHeader(t, status)
            Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Title(t.operatorName) }
                    Brand(40.dp)
                }
                Note(
                    listOf(
                            t.busType.replace('_', ' ').lowercase().replaceFirstChar {
                                it.uppercase()
                            },
                            "${t.seats.size} " + if (t.seats.size == 1) "seat" else "seats",
                        )
                        .filter { it.isNotBlank() }
                        .joinToString("  •  ")
                )
                if (s.cached) Note("Saved copy • Refresh online to verify status")
                t.passengers.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, Modifier.weight(1f))
                        Surface(shape = CircleShape, color = colors.tertiaryContainer) {
                            Text(r.seatNo, Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                        }
                    }
                }
                if (t.passengers.isEmpty()) Text("Seats   " + t.seats.joinToString { it.seatNo })
                HorizontalDivider()
                Text("Fare   ₹${t.totalFare.content}")
                t.discountAmount
                    ?.content
                    ?.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 }
                    ?.let { Text("Offer savings   ₹$it") }
                if (t.providerTicketNo != null || t.providerPnrNo != null) {
                    TextButton({ expanded = !expanded }, Modifier.fillMaxWidth()) {
                        Text(if (expanded) "Hide ticket details" else "View ticket details")
                    }
                    if (expanded)
                        Dialog({ expanded = false }) {
                            Column(
                                Modifier.verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                IconButton({ expanded = false }) {
                                    Icon(Icons.Outlined.Close, "Close ticket", tint = Color.White)
                                }
                                Surface(shape = curves) {
                                    Column {
                                        TicketHeader(t, status)
                                        Column(
                                            Modifier.padding(gap),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Title(t.operatorName)
                                            Note(
                                                t.busType
                                                    .replace('_', ' ')
                                                    .lowercase()
                                                    .replaceFirstChar { it.uppercase() }
                                            )
                                            HorizontalDivider()
                                            t.passengers.forEach { passenger ->
                                                Row {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(passenger.name)
                                                        Note(
                                                            listOfNotNull(
                                                                    passenger.gender.takeIf {
                                                                        it.isNotBlank()
                                                                    },
                                                                    passenger.age?.let {
                                                                        "$it years"
                                                                    },
                                                                )
                                                                .joinToString(" • ")
                                                        )
                                                    }
                                                    Title(passenger.seatNo)
                                                }
                                            }
                                            HorizontalDivider()
                                            listOf(
                                                    "Ticket" to t.providerTicketNo,
                                                    "PNR" to t.providerPnrNo,
                                                )
                                                .forEach { (label, value) ->
                                                    if (value != null)
                                                        Row(
                                                            verticalAlignment =
                                                                Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                "$label   $value",
                                                                Modifier.weight(1f),
                                                            )
                                                            IconButton({
                                                                context
                                                                    .getSystemService(
                                                                        android.content
                                                                                .ClipboardManager::class
                                                                            .java
                                                                    )
                                                                    .setPrimaryClip(
                                                                        ClipData.newPlainText(
                                                                            label,
                                                                            value,
                                                                        )
                                                                    )
                                                            }) {
                                                                Icon(
                                                                    Icons.Outlined.ContentCopy,
                                                                    "Copy $label",
                                                                )
                                                            }
                                                        }
                                                }
                                            Title("Fare   ₹${t.totalFare.content}")
                                        }
                                    }
                                }
                                Spacer(Modifier.height(gap))
                                val shareScope = rememberCoroutineScope()
                                var sharing by remember { mutableStateOf(false) }
                                var error by remember { mutableStateOf(false) }
                                if (error)
                                    Text(
                                        "Unable to share. Check your connection and try again.",
                                        color = Color.White,
                                    )
                                Action(
                                    if (sharing) "Preparing ticket…" else "Share your ticket",
                                    !sharing && !s.cached && !s.busy && !t.missingCodes,
                                ) {
                                    sharing = true
                                    error = false
                                    shareScope.launch {
                                        try {
                                            shareTicket(context, fetchTicket(context, vm, t))
                                        } catch (c: CancellationException) {
                                            throw c
                                        } catch (_: Exception) {
                                            error = true
                                        } finally {
                                            sharing = false
                                        }
                                    }
                                }
                            }
                        }
                    if (!t.missingCodes)
                        Action("View PDF", !s.cached && !s.busy) { document = true }
                }
                if (status == "Confirmation pending")
                    Note(
                        "Check the status before paying again. Travel only with a confirmed ticket."
                    )
            }
        }
    }
    if (document) TicketDocument(t, vm) { document = false }
}

@Composable
private fun TicketHeader(t: Trip, status: String) {
    Surface(color = Color.Transparent, contentColor = Color.White) {
        Column(
            Modifier.fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(Color(0xff18356c), Color(0xff502052), Color(0xff880039))
                    )
                )
                .padding(gap),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val duration = remember(t.pickupTime, t.dropoffTime) {
                runCatching {
                    fun local(value: String) = java.time.LocalDateTime.parse(value.take(16).replace(' ', 'T'))
                    java.time.Duration.between(local(t.pickupTime), local(t.dropoffTime)).toMinutes()
                }.getOrNull()?.takeIf { it > 0 }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.bookingNumber, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                duration?.let { Text("${it / 60}h ${it % 60}m", style = MaterialTheme.typography.labelMedium) }
            }
            Stop(t.fromCityName, t.pickupLocation, t.pickupTime)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(Modifier.weight(1f), color = Color.Gray)
                Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(18.dp))
                Text(status, fontWeight = FontWeight.Bold)
                HorizontalDivider(Modifier.weight(1f), color = Color.Gray)
            }
            Stop(t.toCityName, t.dropoffLocation, t.dropoffTime)
        }
    }
}

@Composable
fun AddTripToCalendar(t: Trip) {
    val context = LocalContext.current
    val times =
        remember(t.pickupTime, t.dropoffTime) {
            runCatching {
                    fun millis(time: String) =
                        java.time.LocalDateTime.parse(time.take(16).replace(' ', 'T'))
                            .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                            .toInstant()
                            .toEpochMilli()
                    millis(t.pickupTime) to millis(t.dropoffTime)
                }
                .getOrNull()
        } ?: return
    if (times.second <= times.first || times.first <= System.currentTimeMillis()) return
    OutlinedButton(
        {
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
        Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Outlined.CalendarMonth, null)
        Text("  Add trip to calendar")
    }
}

private fun shareTicket(context: android.content.Context, src: File) {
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
    val details = listOf("address", "landmark").mapNotNull { key ->
        (t.pickupSnapshot?.get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    }.distinct()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title(t.pickupLocation.ifBlank { t.fromCityName })
        details.forEach { Text(it) }
        Text("${t.fromCityName} • ${t.pickupTime.clockTime()}")
        Note(t.pickupTime.takeIf { it.length >= 10 }?.take(10) ?: t.journeyDate.take(10))
        OutlinedButton({
            val place = android.net.Uri.encode("${t.pickupLocation}, ${t.fromCityName}")
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, "geo:0,0?q=$place".toUri()))
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, "No maps app available", android.widget.Toast.LENGTH_SHORT).show()
            }
        }) {
            Icon(Icons.Outlined.LocationOn, null)
            Spacer(Modifier.width(4.dp))
            Text("Find on map")
        }
    }
}
