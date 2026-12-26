package com.worknai.aibus

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.*
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.callback.CFQRCallback
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.bus.*
import com.worknai.aibus.feature.offers.*
import com.worknai.aibus.feature.trips.*
import com.worknai.aibus.payment.CashfreeCheckoutEngine
import com.worknai.aibus.ui.*
import dagger.hilt.android.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@HiltAndroidApp class AiBusApp : Application()

@AndroidEntryPoint
class MainActivity : ComponentActivity(), CFCheckoutResponseCallback, CFQRCallback {
    private val offers: OffersViewModel by viewModels()
    private val model: TravelViewModel by viewModels()

    private var browserOrder: String? = null
    // Persist only the order identity. Never put a session token in saved state.
    private var sdkOrder: String? = null
    private var qrPendingOrder: String? = null
    private var returnCheck: kotlinx.coroutines.Job? = null
    private var qrFetchTimeout: kotlinx.coroutines.Job? = null

    override fun onResume() {
        super.onResume()
        checkForMissingCallback()
    }

    override fun onPause() {
        returnCheck?.cancel()
        super.onPause()
    }

    private fun checkForMissingCallback(delayMillis: Long = 1500) {
        val expected = sdkOrder ?: return
        returnCheck?.cancel()
        returnCheck = lifecycleScope.launch {
            // Give the SDK time to deliver a result or present its own activity.
            kotlinx.coroutines.delay(delayMillis)
            if (sdkOrder == expected && lifecycle.currentState == Lifecycle.State.RESUMED) {
                sdkOrder = null
                model.paymentResult(expected, interrupted = true)
            }
        }
    }

    private val checkoutTab =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val returnedOrder =
                PaymentReturn.sanitizeOrderId(data?.getStringExtra(PaymentReturn.EXTRA_ORDER_ID))
            val order = returnedOrder ?: browserOrder
            browserOrder = null
            val interrupted =
                if (data?.hasExtra(PaymentReturn.EXTRA_INTERRUPTED) == true)
                    data.getBooleanExtra(
                        PaymentReturn.EXTRA_INTERRUPTED,
                        result.resultCode != RESULT_OK,
                    )
                else result.resultCode != RESULT_OK
            val errorCode =
                data?.getStringExtra(PaymentReturn.EXTRA_ERROR_CODE)
                    ?: if (interrupted && result.resultCode == RESULT_CANCELED) "payment_aborted"
                    else null
            if (order != null) {
                model.paymentResult(order, interrupted = interrupted, errorCode = errorCode)
            }
        }

    override fun onSaveInstanceState(outState: Bundle) {
        sdkOrder?.let { outState.putString("sdkOrder", it) }
        browserOrder?.let { outState.putString("browserOrder", it) }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePaymentRedirectIntent(intent)
    }

    private fun handlePaymentRedirectIntent(incoming: Intent?) {
        if (incoming?.getBooleanExtra(PaymentReturn.EXTRA_FROM_REDIRECT, false) != true) return
        incoming.removeExtra(PaymentReturn.EXTRA_FROM_REDIRECT)
        val order =
            PaymentReturn.sanitizeOrderId(incoming.getStringExtra(PaymentReturn.EXTRA_ORDER_ID))
                ?: return
        if (order == sdkOrder) sdkOrder = null
        if (order == browserOrder) browserOrder = null
        val interrupted = incoming.getBooleanExtra(PaymentReturn.EXTRA_INTERRUPTED, false)
        val errorCode = incoming.getStringExtra(PaymentReturn.EXTRA_ERROR_CODE)
        model.paymentResult(order, interrupted = interrupted, errorCode = errorCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sdkOrder = savedInstanceState?.getString("sdkOrder")
        browserOrder = savedInstanceState?.getString("browserOrder")
        handlePaymentRedirectIntent(intent)
        if (BuildConfig.NATIVE_CHECKOUT) {
            try {
                CashfreeCheckoutEngine.register(this, this)
            } catch (e: Exception) {
                android.util.Log.w(
                    "AiBusCheckout",
                    "Gateway initialization failed: ${e.javaClass.simpleName}",
                )
            }
        }
        enableEdgeToEdge()
        setContent {
            val mode by model.theme.collectAsStateWithLifecycle()
            AiTheme(mode) {
                Root(model, offers, mode) { payload, method ->
                    val state = model.state.value
                    if (sdkOrder != null || browserOrder != null || qrPendingOrder != null ||
                        state.trip?.status != "PAYMENT_PENDING" || state.resumableId != state.trip.id
                    ) return@Root
                    try {
                        payload.validateFor(state.trip, BuildConfig.CASHFREE_ENV)
                        if (method == PaymentMethodRequest.UpiQrCode) {
                            if (!BuildConfig.NATIVE_CHECKOUT) {
                                model.fetchBackendQr(state.trip.id, payload)
                                return@Root
                            }
                            qrPendingOrder = payload.gatewayOrderId
                            val expectedAmt =
                                payload.amount
                                    ?: state.trip.totalFare.content.toDoubleOrNull()?.minus(
                                        state.trip.walletAmount?.content?.toDoubleOrNull() ?: 0.0
                                    )
                                    ?: 0.0
                            model.qrLoadingStarted(
                                state.trip.id,
                                payload.gatewayOrderId,
                                expectedAmt,
                            )
                            CashfreeCheckoutEngine.launchQr(
                                activity = this@MainActivity,
                                callback = this@MainActivity,
                                payload = payload,
                                expectedEnv = BuildConfig.CASHFREE_ENV,
                            )
                            qrFetchTimeout?.cancel()
                            qrFetchTimeout = lifecycleScope.launch {
                                kotlinx.coroutines.delay(20_000)
                                if (qrPendingOrder == payload.gatewayOrderId) {
                                    qrPendingOrder = null
                                    model.qrFetchFailed(
                                        payload.gatewayOrderId,
                                        "Timed out generating UPI QR. Try again or use Cashfree Checkout.",
                                    )
                                }
                            }
                            return@Root
                        }
                        if (!BuildConfig.NATIVE_CHECKOUT) {
                            val url = payload.checkoutUrl(BuildConfig.API, BuildConfig.CASHFREE_ENV)
                            browserOrder = payload.gatewayOrderId
                            checkoutTab.launch(
                                PaymentCheckoutActivity.createIntent(
                                    this@MainActivity,
                                    url,
                                    payload.gatewayOrderId,
                                    mode,
                                )
                            )
                            return@Root
                        }
                        sdkOrder = payload.gatewayOrderId
                        CashfreeCheckoutEngine.launch(
                            activity = this@MainActivity,
                            callback = this@MainActivity,
                            payload = payload,
                            method = method,
                            expectedEnv = BuildConfig.CASHFREE_ENV,
                        )
                        checkForMissingCallback(delayMillis = 15000)
                    } catch (e: Exception) {
                        sdkOrder = null
                        browserOrder = null
                        qrPendingOrder = null
                        qrFetchTimeout?.cancel()
                        android.util.Log.w(
                            "AiBusCheckout",
                            "Launch failed: ${e.javaClass.simpleName}",
                        )
                        if (method == PaymentMethodRequest.UpiQrCode) {
                            model.qrFetchFailed(
                                payload.gatewayOrderId,
                                if (payload.sdkPayload.environment != BuildConfig.CASHFREE_ENV)
                                    "This payment belongs to a different environment. Check your build and server."
                                else e.message,
                            )
                        } else {
                            model.paymentLaunchFailed(
                                payload.gatewayOrderId,
                                if (payload.sdkPayload.environment != BuildConfig.CASHFREE_ENV)
                                    "This payment belongs to a different environment. Check your build and server."
                                else if (e is android.content.ActivityNotFoundException)
                                    "Requested payment app is unavailable. Try another payment option or Cashfree Checkout."
                                else null,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        qrFetchTimeout?.cancel()
        super.onDestroy()
    }

    override fun onQRFetched(base64Icon: String) {
        runOnUiThread {
            qrFetchTimeout?.cancel()
            val activeQr = qrPendingOrder ?: return@runOnUiThread
            qrPendingOrder = null
            if (isDestroyed || isFinishing) return@runOnUiThread
            if (base64Icon.isBlank()) {
                model.qrFetchFailed(activeQr, "Cashfree returned an empty QR code.")
                return@runOnUiThread
            }
            model.onQrReady(activeQr, base64Icon)
        }
    }

    override fun onPaymentVerify(orderID: String?) {
        runOnUiThread {
            if (qrPendingOrder != null && (orderID.isNullOrBlank() || orderID.trim() == qrPendingOrder)) {
                val activeQr = qrPendingOrder
                qrFetchTimeout?.cancel()
                qrPendingOrder = null
                if (activeQr != null) {
                    model.paymentResult(activeQr, false, null, null)
                }
                return@runOnUiThread
            }
            finishCheckout(orderID, null, false)
        }
    }

    override fun onPaymentFailure(error: CFErrorResponse?, orderID: String?) {
        runOnUiThread {
            if (isDestroyed || isFinishing) return@runOnUiThread
            val activeQr = qrPendingOrder
            if (activeQr != null && (orderID.isNullOrBlank() || orderID.trim() == activeQr)) {
                qrFetchTimeout?.cancel()
                qrPendingOrder = null
                model.qrFetchFailed(activeQr, error?.message, error?.code)
                return@runOnUiThread
            }
            finishCheckout(orderID, error, true)
        }
    }

    private fun finishCheckout(orderID: String?, error: CFErrorResponse?, interrupted: Boolean) {
        runOnUiThread {
            if (isDestroyed || isFinishing) return@runOnUiThread
            val active = sdkOrder ?: return@runOnUiThread
            if (!orderID.isNullOrBlank() && orderID.trim() != active) return@runOnUiThread
            sdkOrder = null
            returnCheck?.cancel()
            model.paymentResult(active, interrupted, error?.message, error?.code)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Root(
    vm: TravelViewModel,
    offers: OffersViewModel,
    mode: String,
    pay: (Payment, PaymentMethodRequest) -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val page = Page.fromRoute(entry?.destination?.route)
    val s by vm.state.collectAsStateWithLifecycle()
    val isOnline by rememberNetworkAvailable()
    if (s.initializing) {
        Loading()
        return
    }
    LaunchedEffect(Unit) {
        val restored = nav.currentDestination?.route
        if (
            restored in listOf("PickOffer", "Passengers", "Review", "Seats", "Points", "Results") &&
                !vm.state.value.validRoute
        ) {
            nav.popBackStack(Page.Home.name, false)
        } else if (restored == Page.Ticket.name && vm.state.value.trip == null) {
            if (!nav.popBackStack(Page.Trips.name, false)) {
                nav.navigate(Page.Trips.name) { popUpTo(Page.Home.name) }
            }
            vm.history()
        } else if (restored == Page.OfferDetail.name && offers.detailState.value.code == null) {
            if (!nav.popBackStack(Page.OffersCatalog.name, false)) {
                nav.navigate(Page.Offers.name) { popUpTo(Page.Home.name) }
            }
        } else {
            vm.restoreRoute(restored)
        }
    }

    val tabs = remember {
        listOf(
            Triple(Page.Home, Icons.Outlined.Home, Icons.Filled.Home),
            Triple(Page.Trips, Icons.Outlined.ConfirmationNumber, Icons.Filled.ConfirmationNumber),
            Triple(Page.Offers, Icons.Outlined.LocalOffer, Icons.Filled.LocalOffer),
            Triple(Page.Help, Icons.AutoMirrored.Outlined.HelpOutline, Icons.AutoMirrored.Filled.Help),
        )
    }
    val tabPages = remember(tabs) { tabs.map { it.first }.toSet() }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(s.uncertain, isOnline, lifecycleOwner, page) {
        if (s.uncertain && isOnline && page != Page.Ticket) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.retryInterruptedCheckout()
            }
        }
    }
    val historyPending = page == Page.Trips && isOnline && s.trips.any { it.needsUpdates }
    LaunchedEffect(historyPending, lifecycleOwner, s.filter) {
        if (historyPending) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watchHistory() }
        }
    }
    LaunchedEffect(page, s.signed, isOnline) {
        if (page == Page.Home && s.signed && isOnline) vm.refreshBalance()
        if (page == Page.Offers && isOnline) offers.loadSummary(s.signed)
    }
    val watched =
        s.trip?.takeIf { page == Page.Ticket && isOnline && (it.needsUpdates || s.uncertain) }
    LaunchedEffect(watched, lifecycleOwner) {
        if (watched != null) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watchTicket(watched) }
        }
    }
    LaunchedEffect(nav, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.effects.collect { event ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    when (event) {
                        is Effect.Open -> {
                            val currentRoute = nav.currentDestination?.route
                            if (currentRoute == event.page.name && !event.reset) return@withContext
                            nav.navigate(event.page.name) {
                                launchSingleTop = true
                                if (event.reset) {
                                    popUpTo(Page.Home.name) { inclusive = event.page == Page.Home }
                                } else if (event.page in tabPages) {
                                    popUpTo(Page.Home.name) {
                                        saveState = currentRoute in tabPages.map { it.name }
                                    }
                                    restoreState = event.page != Page.Home
                                }
                            }
                        }
                        is Effect.Pay -> pay(event.options, event.method)
                    }
                }
            }
        }
    }

    fun back() {
        if (s.writing) return
        if (page == Page.Review) {
            vm.leave(clearCheckout = true)
            nav.popBackStack(Page.Home.name, false)
        } else {
            vm.leave()
            if (nav.previousBackStackEntry != null) nav.popBackStack()
        }
    }

    var changeDate by rememberSaveable(page) { mutableStateOf(false) }
    if (changeDate) {
        JourneyCalendar(s.date, { changeDate = false }) {
            vm.date(it)
            vm.search(false)
        }
    }
    var ticketSearch by rememberSaveable(page) { mutableStateOf(false) }

    Scaffold(
        containerColor =
            if (page in listOf(Page.Origin, Page.Destination)) colors.surface
            else colors.background,
        topBar = {
            if (page == Page.Review || page == Page.Offers) {
                // Dedicated RedBus-style immersive header rendered inside screen
            } else {
            Surface(
                color = if (page == Page.Home) extras.headerTop else colors.surface,
                shadowElevation = if (page in listOf(Page.Home, Page.Origin, Page.Destination)) 0.dp else 1.dp,
            ) {
                Column(Modifier.statusBarsPadding()) {
                    if (page != Page.Origin && page != Page.Destination) {
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (page !in tabPages) {
                                IconButton(::back) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                                }
                            } else if (page == Page.Home) {
                                Spacer(Modifier.width(6.dp))
                                Brand(42.dp)
                            }

                            Column(Modifier.weight(1f)) {
                                if (page in tabPages && page != Page.Home) {
                                    Text(
                                        if (page == Page.Trips) "My bookings" else page.title,
                                        Modifier.padding(start = 10.dp).semantics { heading() },
                                        fontSize = 22.sp,
                                        lineHeight = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                } else if (page != Page.Home) {
                                    Title(
                                        when {
                                            page == Page.Results && s.validRoute -> s.route.title
                                            else -> page.title
                                        }
                                    )
                                }
                                if (
                                    page in
                                        listOf(
                                            Page.Seats,
                                            Page.Points,
                                            Page.Passengers,
                                            Page.Results,
                                            Page.Review,
                                        ) && s.validRoute
                                ) {
                                    Note(
                                        when {
                                            page != Page.Results -> s.route.title
                                            s.busy && s.buses.isEmpty() -> "Checking availability…"
                                            s.message != null && s.buses.isEmpty() ->
                                                "Search unavailable"
                                            s.buses.size == 1 -> "1 bus"
                                            else -> "${s.buses.size} buses"
                                        }
                                    )
                                }
                                if (page == Page.Ticket && s.trip != null) {
                                    val tripRef =
                                        s.trip!!.providerTicketNo?.let { "Ticket #$it" }
                                            ?: s.trip!!.bookingNumber
                                    Note(tripRef)
                                }
                            }

                            if (page == Page.Ticket) {
                                val ticketContext = LocalContext.current
                                val ticketShareScope = rememberCoroutineScope()
                                IconButton({ vm.go(Page.Help) }) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.HelpOutline,
                                        "Booking support",
                                    )
                                }
                                val currentTrip = s.trip
                                if (currentTrip != null && !currentTrip.missingCodes && !s.cached) {
                                    IconButton(
                                        onClick = {
                                            ticketShareScope.launch {
                                                try {
                                                    shareTicketForTrip(ticketContext, vm, currentTrip)
                                                } catch (c: kotlinx.coroutines.CancellationException) {
                                                    throw c
                                                } catch (_: Exception) {
                                                    android.widget.Toast.makeText(
                                                        ticketContext,
                                                        "Unable to share ticket PDF right now.",
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        },
                                        enabled = !s.busy,
                                    ) {
                                        Icon(Icons.Outlined.Share, "Share ticket")
                                    }
                                }
                            }
                            if (page == Page.OffersCatalog) {
                                val catalogState by offers.state.collectAsStateWithLifecycle()
                                IconButton(
                                    onClick = { offers.load(more = false, refreshing = true) },
                                    enabled = !catalogState.loading && !catalogState.refreshing,
                                ) {
                                    Icon(Icons.Outlined.Refresh, "Refresh offers")
                                }
                            }
                            if (page == Page.Home) {
                                Surface(
                                    onClick = { vm.go(if (s.signed) Page.Wallet else Page.Account) },
                                    shape = CircleShape,
                                    color = colors.surface,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.padding(horizontal = 3.dp),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.AccountBalanceWallet,
                                            null,
                                            Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Wallet",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (s.signed && s.balance != null) {
                                            Spacer(Modifier.width(5.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = extras.successSoft,
                                            ) {
                                                Text(
                                                    "₹${s.balance}",
                                                    Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                    color = extras.success,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                                Surface(
                                    onClick = { vm.go(Page.Account) },
                                    shape = CircleShape,
                                    color = colors.surface,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.padding(horizontal = 3.dp),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.PersonOutline,
                                            null,
                                            Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "My Account",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (page == Page.Trips) {
                                IconButton({ ticketSearch = !ticketSearch }) {
                                    Icon(
                                        if (ticketSearch) Icons.Outlined.Close
                                        else Icons.Outlined.Search,
                                        if (ticketSearch) "Close ticket search"
                                        else "Search ticket",
                                    )
                                }
                                IconButton(vm::refreshTrips, enabled = !s.writing) {
                                    Icon(Icons.Outlined.Refresh, "Refresh trips")
                                }
                            }
                            if (page == Page.Results) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier =
                                        Modifier.clickable { changeDate = true }
                                            .padding(horizontal = 4.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.primaryContainer,
                                        contentColor = colors.onPrimaryContainer,
                                    ) {
                                        Text(
                                            s.date.format(
                                                DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
                                            ),
                                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        s.date.format(
                                            DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
                                        ),
                                        fontSize = 11.sp,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                IconButton({ vm.search(false) }) {
                                    Icon(Icons.Outlined.Refresh, "Refresh buses")
                                }
                            }
                        }
                    }

                    val stages = listOf(Page.Seats, Page.Points, Page.Passengers, Page.Review)
                    val stage = stages.indexOf(page)
                    if (stage >= 0) {
                        val progress by
                            androidx.compose.animation.core.animateFloatAsState(
                                (stage + 1f) / stages.size,
                                tween(280),
                                label = "Booking progress",
                            )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = colors.primary,
                            trackColor = colors.primaryContainer,
                        )
                    }

                    AnimatedVisibility(
                        !isOnline,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Surface(color = colors.errorContainer) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = gap, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.WifiOff, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "You are offline. Showing saved information.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        s.busy &&
                            !s.refreshingTrips &&
                            page !in
                                listOf(Page.Origin, Page.Destination, Page.Seats, Page.Results, Page.Trips),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }

                    AnimatedVisibility(
                        s.uncertain && !s.busy,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        TextButton(vm::reconcile) { Text("Check pending transaction") }
                    }

                    AnimatedVisibility(
                        s.message != null && page != Page.Trips,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        s.message?.let { msg ->
                            Surface(color = colors.errorContainer) {
                                Row(
                                    Modifier.padding(start = gap),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        msg,
                                        Modifier.weight(1f),
                                        fontSize = 13.sp,
                                        color = colors.onErrorContainer,
                                    )
                                    IconButton(vm::clear) { Icon(Icons.Outlined.Close, "Dismiss") }
                                }
                            }
                        }
                    }
                }
            }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                page in tabPages || page == Page.Account,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column {
                    HorizontalDivider(color = colors.outlineVariant)
                    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                        tabs.forEach { (p, outlinedIcon, filledIcon) ->
                            val selected = page == p
                            NavigationBarItem(
                                selected = selected,
                                onClick = { if (!selected) vm.go(p) },
                                icon = {
                                    Icon(
                                        if (selected) filledIcon else outlinedIcon,
                                        null,
                                        Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        when (p) {
                                            Page.Home -> "Home"
                                            Page.Trips -> "Bookings"
                                            else -> p.title
                                        },
                                        fontWeight =
                                            if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                    )
                                },
                                colors =
                                    NavigationBarItemDefaults.colors(
                                        indicatorColor = colors.primaryContainer,
                                        selectedTextColor = colors.primary,
                                        selectedIconColor = colors.primary,
                                        unselectedIconColor = colors.onSurfaceVariant,
                                        unselectedTextColor = colors.onSurfaceVariant,
                                    ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        val tabNames = remember(tabPages) { tabPages.mapTo(mutableSetOf()) { it.name } }
        val direction =
            if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) -1
            else 1
        NavHost(
            nav,
            Page.Home.name,
            Modifier.padding(padding).imePadding(),
            enterTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeIn(tween(180))
                } else {
                    fadeIn(tween(220)) +
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) {
                            direction * it / 3
                        }
                }
            },
            exitTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeOut(tween(140))
                } else {
                    fadeOut(tween(160)) +
                        slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                            -direction * it / 10
                        }
                }
            },
            popEnterTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeIn(tween(180))
                } else {
                    fadeIn(tween(200)) +
                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                            -direction * it / 10
                        }
                }
            },
            popExitTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeOut(tween(140))
                } else {
                    fadeOut(tween(180)) +
                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) {
                            direction * it / 3
                        }
                }
            },
        ) {
            Page.entries.forEach { p ->
                composable(p.name) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                            when (p) {
                                Page.Home -> Home(s, vm, offers)
                                Page.Offers -> OffersHubScreen(s, vm, offers)
                                Page.OffersCatalog ->
                                    OffersCatalogScreen(offers) { code ->
                                        offers.openOffer(code)
                                        vm.go(Page.OfferDetail)
                                    }
                                Page.OfferDetail -> {
                                    val prevRoute = nav.previousBackStackEntry?.destination?.route
                                    val fromCheckout =
                                        prevRoute == Page.PickOffer.name || prevRoute == Page.Review.name
                                    OfferDetailScreen(offers, picking = fromCheckout) { code ->
                                        if (fromCheckout) {
                                            if (prevRoute == Page.PickOffer.name) {
                                                nav.popBackStack(Page.Review.name, false)
                                            } else {
                                                nav.popBackStack()
                                            }
                                            vm.applyOffer(code)
                                        } else {
                                            vm.prefer(code)
                                        }
                                    }
                                }
                                Page.PickOffer ->
                                    OfferPickScreen(
                                        s = s,
                                        vm = vm,
                                        model = offers,
                                        onOpenTerms = { code ->
                                            offers.openOffer(code)
                                            vm.go(Page.OfferDetail)
                                        },
                                        onPicked = { code ->
                                            if (nav.currentBackStackEntry?.destination?.route == Page.PickOffer.name) {
                                                nav.popBackStack()
                                            }
                                            vm.applyOffer(code)
                                        },
                                    )
                                Page.Origin,
                                Page.Destination -> Cities(s, vm, p == Page.Origin) { back() }
                                Page.Results -> ResultsScreen(s, vm)
                                Page.Seats -> Seats(s, vm)
                                Page.Points -> Points(s, vm)
                                Page.Passengers -> Passengers(s, vm)
                                Page.Review -> Review(s, vm, offers, onBack = ::back)
                                Page.Account -> Account(s, vm, mode)
                                Page.Wallet -> WalletScreen(s, vm)
                                Page.Directory -> Directory(s, vm)
                                Page.Personal -> Personal(s, vm)
                                Page.Trips -> Trips(s, vm, ticketSearch)
                                Page.Ticket -> Ticket(s, vm)
                                Page.Help -> Help(s, vm)
                            }
                        }
                    }
                }
            }
        }
    }
    BackHandler(page != Page.Home || s.writing) { back() }
}
