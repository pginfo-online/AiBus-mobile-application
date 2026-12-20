package com.worknai.aibus

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.*
import com.razorpay.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.feature.bus.*
import com.worknai.aibus.feature.offers.*
import com.worknai.aibus.feature.trips.*
import com.worknai.aibus.ui.*
import dagger.hilt.android.*
import org.json.JSONObject

@HiltAndroidApp class AiBusApp : Application()

@AndroidEntryPoint
class MainActivity : ComponentActivity(), PaymentResultWithDataListener {
    private val offers: OffersViewModel by viewModels()
    private val model: TravelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by model.theme.collectAsStateWithLifecycle()
            AiTheme(mode) {
                Root(model, offers, mode) { payload ->
                    try {
                        val options = JSONObject(payload)
                        val key = options.getString("key")
                        require(key.startsWith(if (BuildConfig.DEBUG) "rzp_test_" else "rzp_live_"))
                        Checkout().apply {
                            setImage(R.drawable.aibus)
                            setKeyID(key)
                            open(this@MainActivity, options)
                        }
                    } catch (_: Exception) {
                        model.paymentResult(null, null)
                    }
                }
            }
        }
    }

    override fun onPaymentSuccess(id: String?, data: PaymentData?) =
        model.paymentResult(data?.paymentId ?: id, data?.signature, data?.orderId)

    override fun onPaymentError(code: Int, message: String?, data: PaymentData?) =
        model.paymentResult(null, null)
}

@Composable
private fun Root(
    vm: TravelViewModel,
    offers: OffersViewModel,
    mode: String,
    pay: (String) -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val page = Page.fromRoute(entry?.destination?.route)
    val s by vm.state.collectAsStateWithLifecycle()
    val isOnline by rememberNetworkAvailable()
    if (s.initializing) {
        com.worknai.aibus.ui.Loading()
        return
    }
    // Navigation Compose can restore a destination after the OS discarded its in-memory form.
    // Jump to a safe route or re-hydrate screen data once initialization finishes.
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
        } else {
            vm.restoreRoute(restored)
        }
    }
    val tabs = remember {
        mapOf(
            Page.Home to Icons.Outlined.Home,
            Page.Trips to Icons.Outlined.ConfirmationNumber,
            Page.Offers to Icons.Outlined.LocalOffer,
            Page.Help to Icons.AutoMirrored.Outlined.HelpOutline,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(s.uncertain, isOnline, lifecycleOwner, page) {
        if (s.uncertain && isOnline && page != Page.Ticket)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.retryInterruptedCheckout()
            }
    }
    val historyPending = page == Page.Trips && isOnline && s.trips.any { it.needsUpdates }
    LaunchedEffect(historyPending, lifecycleOwner, s.filter) {
        if (historyPending)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watchHistory() }
    }
    LaunchedEffect(page, s.signed, isOnline) {
        if (page == Page.Home && s.signed && isOnline) vm.refreshBalance()
    }
    val watched =
        s.trip?.takeIf { page == Page.Ticket && isOnline && (it.needsUpdates || s.uncertain) }
    LaunchedEffect(watched, lifecycleOwner) {
        if (watched != null)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watchTicket(watched) }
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
                                } else if (event.page in tabs) {
                                    // Restore tab roots only. Restoring Home's saved children can
                                    // reopen Account, a passenger form or a completed checkout.
                                    popUpTo(Page.Home.name) {
                                        saveState = currentRoute in tabs.keys.map { it.name }
                                    }
                                    restoreState = event.page != Page.Home
                                }
                            }
                        }
                        is Effect.Pay -> pay(event.options)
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
    if (changeDate)
        JourneyCalendar(s.date, { changeDate = false }) {
            vm.date(it)
            vm.search(false)
        }
    var ticketSearch by rememberSaveable(page) { mutableStateOf(false) }
    Scaffold(
        containerColor =
            if (page in listOf(Page.Home, Page.Origin, Page.Destination, Page.Trips)) colors.surface
            else colors.background,
        topBar = {
            Surface {
                Column(Modifier.statusBarsPadding()) {
                    if (page != Page.Origin && page != Page.Destination)
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (page !in tabs)
                                IconButton(::back) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                                }
                            else if (page == Page.Home) Brand()
                            Column(Modifier.weight(1f)) {
                                if (page in tabs && page != Page.Home)
                                    Text(
                                        if (page == Page.Trips) "My bookings" else page.title,
                                        Modifier.padding(start = 8.dp).semantics { heading() },
                                        fontSize = 22.sp,
                                        lineHeight = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                else if (page != Page.Home)
                                    Title(
                                        if (page == Page.Results && s.validRoute) s.route.title
                                        else page.title
                                    )
                                if (
                                    page in
                                        listOf(
                                            Page.Seats,
                                            Page.Points,
                                            Page.Passengers,
                                            Page.Results,
                                            Page.Review,
                                        ) && s.validRoute
                                )
                                    Note(
                                        if (page == Page.Results)
                                            "${s.buses.size} ${if(s.buses.size==1) "bus" else "buses"}"
                                        else s.route.title
                                    )
                            }
                            if (page == Page.Ticket) {
                                IconButton({ vm.go(Page.Help) }) { Icon(Icons.AutoMirrored.Outlined.HelpOutline, "Booking support") }
                            }
                            if (page == Page.Home)
                                listOf(
                                        "Wallet" to Icons.Outlined.AccountBalanceWallet,
                                        "My Account" to Icons.Outlined.PersonOutline,
                                    )
                                    .forEach { (label, icon) ->
                                        Surface(
                                            onClick = { vm.go(Page.Account) },
                                            shape = CircleShape,
                                            shadowElevation = 3.dp,
                                            modifier = Modifier.padding(4.dp),
                                        ) {
                                            Row(
                                                Modifier.padding(
                                                    horizontal = 10.dp,
                                                    vertical = 8.dp,
                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(icon, null, Modifier.size(17.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(label, fontSize = 13.sp)
                                                if (
                                                    label == "Wallet" &&
                                                        s.signed &&
                                                        s.balance != null
                                                )
                                                    Text(
                                                        " ₹${s.balance}",
                                                        color = positive,
                                                        fontSize = 12.sp,
                                                    )
                                            }
                                        }
                                    }
                            if (page == Page.Trips) {
                                if (s.signed)
                                    IconButton({ ticketSearch = !ticketSearch }) {
                                        Icon(
                                            if (ticketSearch) Icons.Outlined.Close
                                            else Icons.Outlined.Search,
                                            if (ticketSearch) "Close ticket search"
                                            else "Search ticket",
                                        )
                                    }
                                IconButton({ vm.history() }, enabled = !s.busy) {
                                    Icon(Icons.Outlined.Refresh, "Refresh trips")
                                }
                            }
                            if (page == Page.Results)
                                TextButton(
                                    { changeDate = true },
                                    colors =
                                        ButtonDefaults.textButtonColors(
                                            containerColor = colors.primaryContainer,
                                            contentColor = colors.onSurface,
                                        ),
                                ) {
                                    Text(
                                        s.date.format(
                                            java.time.format.DateTimeFormatter.ofPattern("d MMM")
                                        )
                                    )
                                }
                            if (page == Page.Results)
                                IconButton({ vm.search(false) }) {
                                    Icon(Icons.Outlined.Refresh, "Refresh buses")
                                }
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
                        s.busy,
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
                        s.message != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        s.message?.let { msg ->
                            Surface(color = colors.errorContainer) {
                                Row(
                                    Modifier.padding(start = gap),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(msg, Modifier.weight(1f))
                                    IconButton(vm::clear) { Icon(Icons.Outlined.Close, "Dismiss") }
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                page in tabs || page == Page.Account,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NavigationBar(containerColor = colors.surface) {
                    tabs.forEach { (p, icon) ->
                        NavigationBarItem(
                            page == p,
                            { if (page != p) vm.go(p) },
                            { Icon(icon, null) },
                            label = {
                                Text(
                                    when (p) {
                                        Page.Home -> "Home"
                                        Page.Trips -> "Bookings"
                                        else -> p.title
                                    }
                                )
                            },
                            colors =
                                NavigationBarItemDefaults.colors(
                                    indicatorColor = colors.surface,
                                    selectedTextColor = colors.primary,
                                    selectedIconColor = colors.primary,
                                ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val tabNames = remember { tabs.keys.mapTo(mutableSetOf()) { it.name } }
        NavHost(
            nav,
            Page.Home.name,
            Modifier.padding(padding).imePadding(),
            enterTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeIn(tween(200))
                } else {
                    fadeIn(tween(240)) +
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 }
                }
            },
            exitTransition = {
                if (
                    initialState.destination.route in tabNames &&
                        targetState.destination.route in tabNames
                ) {
                    fadeOut(tween(150))
                } else {
                    fadeOut(tween(180)) +
                        slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 10 }
                }
            },
            popEnterTransition = {
                fadeIn(tween(220)) +
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 10 }
            },
            popExitTransition = {
                fadeOut(tween(200)) +
                    slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 5 }
            },
        ) {
            Page.entries.forEach { p ->
                composable(p.name) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                            when (p) {
                                Page.Home -> Home(s, vm, offers)
                                Page.PickOffer,
                                Page.Offers ->
                                    Offers(offers, p == Page.PickOffer) { code ->
                                        if (p == Page.PickOffer) {
                                            if (
                                                nav.currentBackStackEntry?.destination?.route ==
                                                    Page.PickOffer.name
                                            ) {
                                                nav.popBackStack()
                                            }
                                            vm.applyOffer(code)
                                        } else vm.prefer(code)
                                    }
                                Page.Origin,
                                Page.Destination -> Cities(s, vm, p == Page.Origin) { back() }
                                Page.Results -> ResultsScreen(s, vm)
                                Page.Seats -> Seats(s, vm)
                                Page.Points -> Points(s, vm)
                                Page.Passengers -> Passengers(s, vm)
                                Page.Review -> Review(s, vm)
                                Page.Account -> Account(s, vm, mode)
                                Page.Directory -> Directory(s, vm)
                                Page.Personal -> Personal(s, vm)
                                Page.Trips -> Trips(s, vm, ticketSearch)
                                Page.Ticket -> Ticket(s, vm)
                                Page.Help -> Help(vm)
                            }
                        }
                    }
                }
            }
        }
    }
    BackHandler(page != Page.Home || s.writing) { back() }
}
