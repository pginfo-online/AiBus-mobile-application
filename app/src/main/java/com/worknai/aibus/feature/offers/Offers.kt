package com.worknai.aibus.feature.offers

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.State
import com.worknai.aibus.ui.*
import kotlinx.coroutines.ensureActive

@Composable
fun Deal(o: Offer, modifier: Modifier = Modifier, open: () -> Unit) {
    val percent = o.type == "PERCENTAGE"
    val bg = if (percent) colors.secondaryContainer else colors.primaryContainer
    val ink = if (percent) colors.onSecondaryContainer else colors.onPrimaryContainer
    Surface(
        onClick = open,
        modifier = modifier,
        shape = curves,
        color = bg,
        contentColor = ink,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(gap), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = ink, contentColor = bg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        o.discountBadge,
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.weight(1f))
                Coach(ink, bg)
            }
            Title(o.title)
            Text(o.subtitle, style = MaterialTheme.typography.bodyMedium)
            Text(o.formattedExpiry, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(color = ink.copy(alpha = 0.24f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocalOffer, null, Modifier.size(18.dp))
                Text(
                    o.code,
                    Modifier.weight(1f).padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
                Text("View terms", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Offers(model: OffersViewModel, picking: Boolean, choose: (String) -> Unit) {
    val catalog by model.state.collectAsStateWithLifecycle()
    var code by rememberSaveable { mutableStateOf(model.selectedCode) }
    LaunchedEffect(Unit) { model.selectedCode = null }
    val list = rememberLazyListState()
    LaunchedEffect(catalog.type) { list.scrollToItem(0) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Dark-to-crimson RedBus-inspired Offers hero strip
        Surface(color = Color.Transparent, contentColor = Color.White) {
            Row(
                Modifier.fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF1F2128), Color(0xFF3E1924), Color(0xFF701D29))
                        )
                    )
                    .padding(horizontal = gap, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Bus ticket offers",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        "Instant savings with verified promo codes",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                IconButton({ model.load() }, enabled = !catalog.loading) {
                    Icon(Icons.Outlined.Refresh, "Refresh offers", tint = Color.White)
                }
            }
        }
        Surface(color = colors.surface, shadowElevation = 1.dp) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = gap, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(null to "All", "FLAT" to "Flat savings", "PERCENTAGE" to "Percentage").forEach {
                    (type, label) ->
                    val active = catalog.type == type
                    FilterChip(
                        selected = active,
                        onClick = { model.load(type) },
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
        if (catalog.loading && catalog.items.isNotEmpty()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(gap),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (catalog.items.isEmpty() && (catalog.loading || catalog.error == null)) {
                item(key = "offers_empty") {
                    when {
                        catalog.loading -> Loading()
                        catalog.error == null ->
                            Panel {
                                Title("No offers available")
                                Note("Check back before your next journey.")
                            }
                    }
                }
            }
            items(catalog.items, key = { it.code }, contentType = { "offer" }) { o ->
                Deal(o, Modifier.fillMaxWidth().animateItem()) { code = o.code }
            }
            catalog.error?.let {
                item(key = "offers_error") {
                    Panel {
                        Text(it)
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

    code?.let { selected ->
        ModalBottomSheet(
            onDismissRequest = { code = null },
            containerColor = colors.surface,
            sheetState = rememberExpandedSheetState(),
        ) {
            var offer by remember(selected) { mutableStateOf<Offer?>(null) }
            var failure by remember(selected) { mutableStateOf<String?>(null) }
            var attempt by remember { mutableIntStateOf(0) }
            var copied by remember { mutableStateOf(false) }
            val context = LocalContext.current
            LaunchedEffect(selected, attempt) {
                failure = null
                try {
                    offer = model.detail(selected)
                } catch (e: Exception) {
                    ensureActive()
                    failure =
                        if (e is retrofit2.HttpException && e.code() == 404)
                            "This offer is no longer available."
                        else errorText(e, false)
                }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = gap)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeading("Terms & conditions") { code = null }
                val item = offer
                when {
                    failure != null -> {
                        Text(failure.orEmpty())
                        Action("Retry") { attempt++ }
                    }
                    item == null -> Loading(1)
                    else -> {
                        Title(item.title)
                        Note(item.subtitle + "  •  " + item.formattedExpiry)
                        item.termsAndConditions.forEach { Text("•  " + it, fontSize = 14.sp) }
                        OutlinedButton(
                            onClick = {
                                context
                                    .getSystemService(android.content.ClipboardManager::class.java)
                                    .setPrimaryClip(
                                        android.content.ClipData.newPlainText(
                                            "AiBus offer",
                                            selected,
                                        )
                                    )
                                copied = true
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(if (copied) "Copied $selected" else "Copy code $selected")
                        }
                        Action(if (picking) "Apply code" else "Use on my next trip") {
                            code = null
                            choose(selected)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Coupon(s: State, vm: TravelViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Title("Offers") }
        TextButton({ vm.go(Page.PickOffer) }, enabled = !s.busy) {
            Text("Browse offers", fontWeight = FontWeight.Bold)
        }
    }
    if (s.discount == null) {
        Field("Coupon code (optional)", s.coupon) {
            if (!s.busy) vm.options(coupon = it.trim().uppercase().take(50))
        }
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extras.successSoft,
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    "${s.coupon} applied • You save ${s.discount.discountAmount.rupees()}",
                    fontWeight = FontWeight.Bold,
                    color = extras.success,
                )
                Title("Payable   ${s.discount.finalPayableAmount.rupees()}")
            }
        }
    }
    if (s.coupon.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.discount == null) {
                Button({ vm.applyOffer() }, enabled = !s.busy, shape = CircleShape) {
                    Text("Apply code")
                }
            }
            TextButton({ vm.options(coupon = "") }, enabled = !s.busy) {
                Text("Remove code")
            }
        }
    }
}

@Composable
private fun Coach(ink: Color, bg: Color) {
    Canvas(Modifier.size(88.dp, 44.dp)) {
        scale(size.width / 88f, pivot = Offset.Zero) {
            drawCircle(ink.copy(alpha = .1f), 21f, Offset(58f, 22f))
            drawCircle(Color(0xffffbd49), 8f, Offset(76f, 11f))
            drawLine(ink.copy(alpha = .55f), Offset(3f, 38f), Offset(86f, 38f), 1f)
            drawRoundRect(ink, Offset(12f, 8f), Size(60f, 26f), CornerRadius(6f))
            repeat(4) { i ->
                drawRoundRect(bg, Offset(15f + i * 10f, 11f), Size(8f, 10f), CornerRadius(1.5f))
            }
            drawRoundRect(bg, Offset(56f, 11f), Size(14f, 13f), CornerRadius(2f))
            drawLine(Color(0xffffbd49), Offset(12f, 26f), Offset(53f, 26f), 2f)
            drawCircle(Color(0xffffdf8f), 2f, Offset(69f, 29f))
            listOf(24f, 60f).forEach { x ->
                drawCircle(ink, 5f, Offset(x, 33f))
                drawCircle(bg, 2.5f, Offset(x, 33f))
            }
        }
    }
}
