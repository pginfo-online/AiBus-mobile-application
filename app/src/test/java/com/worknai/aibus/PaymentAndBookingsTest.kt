package com.worknai.aibus

import androidx.lifecycle.SavedStateHandle
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.worknai.aibus.data.Recent
import com.worknai.aibus.data.Repository
import com.worknai.aibus.data.Routes
import com.worknai.aibus.data.TravelStore
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

private class FakeRoutesDao : Routes {
    private val rows = ConcurrentHashMap<String, Recent>()

    override suspend fun save(item: Recent) {
        rows[item.pair] = item
    }

    override suspend fun recent(): List<Recent> =
        rows.values.sortedByDescending { it.used }.take(4)

    override suspend fun trim() {
        val keep = recent().mapTo(HashSet()) { it.pair }
        rows.keys.removeIf { it !in keep }
    }
}

private class FakeTravelStore : TravelStore {
    private val themeState = MutableStateFlow("System")
    private val data = ConcurrentHashMap<String, String>()
    override val theme: Flow<String> = themeState
    override val routes: Routes = FakeRoutesDao()

    override suspend fun setTheme(value: String) {
        themeState.value = value
    }

    override fun cleanTickets(all: Boolean) = Unit

    override fun write(name: String, value: String?) {
        if (value == null) data.remove(name) else data[name] = value
    }

    override fun read(name: String): String? = data[name]
}

private data class RecordedCall(
    val method: String,
    val path: String,
    val query: String?,
    val idempotencyKey: String?,
    val cashfreeEnv: String?,
    val body: String,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentAndBookingsTest {
    private lateinit var server: HttpServer
    private lateinit var store: FakeTravelStore
    private lateinit var baseUrl: String
    private lateinit var testScope: CoroutineScope
    private val calls = CopyOnWriteArrayList<RecordedCall>()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Volatile
    private var handler: (RecordedCall) -> Pair<Int, String> = {
        404 to """{"success":false,"error":{"message":"Unhandled ${it.method} ${it.path}"}}"""
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        testScope = CoroutineScope(Dispatchers.Main.immediate)
        store = FakeTravelStore()
        calls.clear()
        server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                executor = Executors.newCachedThreadPool()
                createContext("/") { ex: HttpExchange ->
                    val rawBody = ex.requestBody.readBytes().decodeToString()
                    val rec =
                        RecordedCall(
                            method = ex.requestMethod,
                            path = ex.requestURI.path,
                            query = ex.requestURI.query,
                            idempotencyKey = ex.requestHeaders.getFirst("Idempotency-Key"),
                            cashfreeEnv = ex.requestHeaders.getFirst("X-Cashfree-Environment"),
                            body = rawBody,
                        )
                    calls += rec
                    val (code, payload) = handler(rec)
                    val bytes = payload.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(code, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
        baseUrl = "http://127.0.0.1:${server.address.port}/api/v1/"
    }

    @After
    fun tearDown() {
        testScope.cancel()
        server.stop(0)
        Dispatchers.resetMain()
    }

    private fun seedSession() {
        store.write("tokens", """{"accessToken":"acc-1","refreshToken":"ref-1"}""")
    }

    private fun createVm(): Pair<TravelViewModel, CopyOnWriteArrayList<Effect>> {
        val repo = Repository(store, baseUrl)
        val vm = TravelViewModel(repo, SavedStateHandle())
        val effects = CopyOnWriteArrayList<Effect>()
        testScope.launch { vm.effects.collect { effects += it } }
        return vm to effects
    }

    private fun waitUntil(timeoutMs: Long = 6000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (cond()) return
            Thread.sleep(20)
        }
        fail("Timed out waiting for condition after ${timeoutMs}ms")
    }

    private fun sampleBusJson() =
        """{"RouteBusId":543,"CompanyName":"GDS Demo Testpampa","BusTypeName":"AC Sleeper","TripId":"70734","DepartureTime":"13:00","ArrivalTime":"22:00","Duration":"9h 0m","AvailableSeats":12,"TotalFare":210.0,"IsAC":true,"IsSleeper":true}"""

    private fun sampleChartJson() =
        """{"TotalSeats":1,"MaxAllowedSeats":6,"Layout":[{"seat_no":"L1","seat_type":2,"seat_status":1,"row":1,"column":1,"deck":0,"length":2,"total_fare":210.0,"base_fare":200.0}],"BoardingPoints":[{"PickupCode":"P1","PickupName":"Koyambedu","PickupTime":"13:00","Address":"Main Gate"}],"DroppingPoints":[{"DropoffCode":"D1","DropoffName":"Madiwala","DropoffTime":"22:00","Address":"Bypass"}]}"""

    private fun tripJson(
        id: String,
        status: String,
        pnr: String? = null,
        ticket: String? = null,
        orderId: String? = "ord-$id",
        paymentStatus: String = "PENDING",
        refundStatus: String? = null,
        journeyDate: String = today().plusDays(1).toString(),
    ): String {
        val payments =
            if (orderId != null)
                """[{"gateway":"CASHFREE","status":"$paymentStatus","merchantTxnId":"$orderId","gatewayOrderId":"$orderId"}]"""
            else "[]"
        val refunds =
            if (refundStatus != null) """[{"status":"$refundStatus","amount":210.0}]"""
            else "[]"
        val pnrJson = pnr?.let { "\"$it\"" } ?: "null"
        val ticketJson = ticket?.let { "\"$it\"" } ?: "null"
        return """{"id":"$id","bookingNumber":"AIB-$id","status":"$status","fromCityId":1,"fromCityName":"Madras","toCityId":2,"toCityName":"Bangalore","journeyDate":"$journeyDate","operatorName":"GDS Demo Testpampa","busType":"AC Sleeper","totalFare":210.0,"pickupLocation":"Koyambedu","dropoffLocation":"Madiwala","pickupTime":"13:00","dropoffTime":"22:00","providerPnrNo":$pnrJson,"providerTicketNo":$ticketJson,"seats":[{"seatNo":"L1"}],"passengers":[{"seatNo":"L1","name":"Ananya","age":26,"gender":"F"}],"payments":$payments,"refunds":$refunds}"""
    }

    private fun prepareReviewStep(vm: TravelViewModel, effects: CopyOnWriteArrayList<Effect>) {
        waitUntil { !vm.state.value.initializing && !vm.state.value.busy }
        vm.choose(City(1, "Madras"), origin = true)
        vm.choose(City(2, "Bangalore"), origin = false)
        vm.date(today().plusDays(1))
        vm.search(navigate = true)
        waitUntil { vm.state.value.buses.size == 1 && !vm.state.value.busy }
        vm.chart(vm.state.value.buses.single(), navigate = true)
        waitUntil { vm.state.value.chart != null && !vm.state.value.busy }
        val chart = requireNotNull(vm.state.value.chart)
        vm.toggle(chart.Layout.single())
        vm.board(chart.BoardingPoints.single())
        vm.drop(chart.DroppingPoints.single())
        vm.rider(chart.Layout.single(), Rider("Ananya", "26", "F"))
        vm.contact(email = "ananya@example.com", phone = "9999999101")
        vm.reserve()
        waitUntil {
            vm.state.value.hold != null && effects.any { it == Effect.Open(Page.Review) }
        }
    }

    @Test
    fun checkoutCashfreePaymentSuccessFlowConfirmsAndClearsPending() {
        seedSession()
        val currentStatus = AtomicReference("PAYMENT_PENDING")
        val verifyCount = AtomicInteger(0)
        handler = { req ->
            when {
                req.path.endsWith("/users/profile") ->
                    200 to """{"success":true,"data":{"walletBalance":"1000.00"}}"""
                req.path.endsWith("/search") ->
                    200 to """{"success":true,"data":{"results":[${sampleBusJson()}]}}"""
                req.path.endsWith("/buses/543/chart") ->
                    200 to """{"success":true,"data":${sampleChartJson()}}"""
                req.path.endsWith("/holds") ->
                    200 to
                        """{"success":true,"data":{"id":"hold-01","totalFare":210.0,"expiresAt":"2030-01-01T12:00:00Z"}}"""
                req.path.endsWith("/bookings/checkout-session") ->
                    200 to
                        """{"success":true,"data":{"booking":${tripJson("bk-001", "PAYMENT_PENDING", orderId = "ord-001")},"paymentIntent":{"merchantTxnId":"ord-001","gatewayOrderId":"ord-001","gateway":"CASHFREE","amount":210.0,"currency":"INR","sdkPayload":{"orderId":"ord-001","paymentSessionId":"sess-001","environment":"${BuildConfig.CASHFREE_ENV}"}}}}"""
                req.path.endsWith("/payments/verify") -> {
                    verifyCount.incrementAndGet()
                    currentStatus.set("CONFIRMED")
                    200 to """{"success":true,"data":{"status":"SUCCESS"}}"""
                }
                req.path.endsWith("/bookings/bk-001") ->
                    200 to
                        """{"success":true,"data":${
                            if (currentStatus.get() == "CONFIRMED")
                                tripJson("bk-001", "CONFIRMED", pnr = "PNR123", ticket = "TKT123", paymentStatus = "SUCCESS")
                            else tripJson("bk-001", "PAYMENT_PENDING", orderId = "ord-001")
                        }}"""
                req.path.endsWith("/tickets/booking/bk-001") ->
                    200 to
                        """{"success":true,"data":{"bookingId":"bk-001","ticketNumber":"TKT123","pnrNumber":"PNR123","booking":${tripJson("bk-001", "CONFIRMED", pnr = "PNR123", ticket = "TKT123", paymentStatus = "SUCCESS")}}}"""
                else -> 404 to """{"success":false,"error":{"message":"Not found"}}"""
            }
        }

        val (vm, effects) = createVm()
        prepareReviewStep(vm, effects)

        vm.options(wallet = true)
        vm.checkout(PaymentMethodRequest.UpiIntentChooser)
        waitUntil {
            effects.any { it is Effect.Pay && it.options.gatewayOrderId == "ord-001" } &&
                vm.state.value.resumableId == "bk-001"
        }

        val checkoutCall = calls.first { it.path.endsWith("/bookings/checkout-session") }
        assertTrue(checkoutCall.body.contains(""""useWallet":true"""))
        assertNotNull(checkoutCall.idempotencyKey)
        assertEquals(BuildConfig.CASHFREE_ENV, checkoutCall.cashfreeEnv)
        assertNotNull(store.read("pending"))
        assertNull(store.read("checkoutHold"))

        vm.paymentResult("ord-001", interrupted = false)
        waitUntil { vm.state.value.trip?.status == "CONFIRMED" && !vm.state.value.busy }

        assertEquals(1, verifyCount.get())
        assertEquals("PNR123", vm.state.value.trip?.providerPnrNo)
        assertEquals("TKT123", vm.state.value.trip?.providerTicketNo)
        assertNull(vm.state.value.resumableId)
        assertNull(store.read("pending"))
        assertFalse(vm.state.value.uncertain)
    }

    @Test
    fun cashfreeAbortResumeAndFailureRecoveryCleansPendingAndAllowsRetry() {
        seedSession()
        val bookingStatus = AtomicReference("PAYMENT_PENDING")
        val paymentStatus = AtomicReference("PENDING")
        val resumeCount = AtomicInteger(0)
        handler = { req ->
            when {
                req.path.endsWith("/users/profile") ->
                    200 to """{"success":true,"data":{"walletBalance":"0.00"}}"""
                req.path.endsWith("/search") ->
                    200 to """{"success":true,"data":{"results":[${sampleBusJson()}]}}"""
                req.path.endsWith("/buses/543/chart") ->
                    200 to """{"success":true,"data":${sampleChartJson()}}"""
                req.path.endsWith("/holds") ->
                    200 to
                        """{"success":true,"data":{"id":"hold-02","totalFare":210.0,"expiresAt":"2030-01-01T12:00:00Z"}}"""
                req.path.endsWith("/bookings/checkout-session") ->
                    200 to
                        """{"success":true,"data":{"booking":${tripJson("bk-002", "PAYMENT_PENDING", orderId = "ord-002")},"paymentIntent":{"merchantTxnId":"ord-002","gatewayOrderId":"ord-002","gateway":"CASHFREE","amount":210.0,"currency":"INR","sdkPayload":{"orderId":"ord-002","paymentSessionId":"sess-002","environment":"${BuildConfig.CASHFREE_ENV}"}}}}"""
                req.path.endsWith("/payments/verify") -> {
                    val reqOrder =
                        json.parseToJsonElement(req.body).jsonObject["gatewayOrderId"]?.jsonPrimitive?.content
                    assertEquals("ord-002", reqOrder)
                    200 to """{"success":true,"data":{"status":"${paymentStatus.get()}"}}"""
                }
                req.path.endsWith("/payments/resume") -> {
                    resumeCount.incrementAndGet()
                    200 to
                        """{"success":true,"data":{"merchantTxnId":"ord-002","gatewayOrderId":"ord-002","gateway":"CASHFREE","amount":210.0,"currency":"INR","sdkPayload":{"orderId":"ord-002","paymentSessionId":"sess-002","environment":"${BuildConfig.CASHFREE_ENV}"}}}"""
                }
                req.path.endsWith("/bookings/bk-002") ->
                    200 to
                        """{"success":true,"data":${tripJson("bk-002", bookingStatus.get(), orderId = "ord-002", paymentStatus = paymentStatus.get())}}"""
                else -> 404 to """{"success":false,"error":{"message":"Not found"}}"""
            }
        }

        val (vm, effects) = createVm()
        prepareReviewStep(vm, effects)
        vm.checkout()
        waitUntil { vm.state.value.resumableId == "bk-002" && !vm.state.value.busy }

        vm.paymentResult("wrong-order", interrupted = false)
        vm.paymentResult(null, interrupted = true)
        Thread.sleep(100)
        assertTrue(calls.none { it.path.endsWith("/payments/verify") })

        // User closes Cashfree sheet before paying
        vm.paymentResult("ord-002", interrupted = true, errorCode = "payment_aborted")
        waitUntil { !vm.state.value.busy && vm.state.value.message != null }
        assertTrue(vm.state.value.message!!.contains("Resume original payment"))
        assertEquals("bk-002", vm.state.value.resumableId)
        assertNotNull(store.read("pending"))

        // Launching native sheet fails transiently -> preserves pending order & recovers clean message
        vm.paymentLaunchFailed("ord-002", null)
        waitUntil { !vm.state.value.busy && vm.state.value.message?.contains("Cashfree") == true }
        assertEquals("bk-002", vm.state.value.resumableId)
        assertNotNull(store.read("pending"))

        // Resuming reuses the exact backend order without double-charging
        val payCountBefore = effects.count { it is Effect.Pay }
        vm.resumePayment()
        waitUntil {
            effects.count { it is Effect.Pay } == payCountBefore + 1 && !vm.state.value.busy
        }
        assertEquals(1, resumeCount.get())
        assertEquals(BuildConfig.CASHFREE_ENV, calls.single { it.path.endsWith("/payments/resume") }.cashfreeEnv)

        // Gateway declines / fails payment on backend -> pending order cleared cleanly
        paymentStatus.set("FAILED")
        bookingStatus.set("PAYMENT_FAILED")
        vm.paymentResult("ord-002", interrupted = false, errorCode = "payment_failed")
        waitUntil { vm.state.value.trip?.status == "PAYMENT_FAILED" && !vm.state.value.busy }

        assertNull(vm.state.value.resumableId)
        assertNull(store.read("pending"))
        assertFalse(vm.state.value.uncertain)
    }

    @Test
    fun interruptedCreationRecoversHeldBookingOnlyOnExplicitPaymentAction() {
        store.write("guestCheckoutHold", "hold-before-order")
        val started = AtomicBoolean(false)
        handler = { req ->
            when {
                req.path.endsWith("/holds/hold-before-order") ->
                    200 to """{"success":true,"data":{"bookingId":"held-1"}}"""
                req.path.endsWith("/bookings/held-1") -> {
                    val trip = if (started.get()) tripJson("held-1", "PAYMENT_PENDING")
                        else tripJson("held-1", "HELD", orderId = null)
                    200 to """{"success":true,"data":$trip}"""
                }
                req.path.endsWith("/payments/intent") -> {
                    started.set(true)
                    200 to """{"success":true,"data":{"merchantTxnId":"ord-held-1","gatewayOrderId":"ord-held-1","gateway":"CASHFREE","amount":210,"currency":"INR","sdkPayload":{"orderId":"ord-held-1","paymentSessionId":"new-session","environment":"${BuildConfig.CASHFREE_ENV}"}}}"""
                }
                else -> 404 to "{}"
            }
        }
        val (vm, effects) = createVm()
        waitUntil { vm.state.value.trip?.status == "HELD" && !vm.state.value.busy }
        assertFalse(started.get())
        vm.startHeldPayment()
        vm.startHeldPayment()
        waitUntil { effects.any { it is Effect.Pay } && !vm.state.value.busy }
        assertEquals(1, calls.count { it.path.endsWith("/payments/intent") })
        assertEquals("held-1", vm.state.value.resumableId)
        assertFalse(store.read("guestPending")!!.contains("new-session"))
    }

    @Test
    fun checkoutMustMatchTheBookingAndWalletRemainder() {
        val trip = json.decodeFromString<Trip>(tripJson("one", "PAYMENT_PENDING"))
            .copy(walletAmount = JsonPrimitive("50.00"))
        val order = Payment("ord-one", "ord-one", "CASHFREE",
            CashfreeSession("ord-one", "token", "sandbox"), amount = 160.0, currency = "INR")
        order.validateFor(trip, "sandbox")
        for (bad in listOf(
            order.copy(amount = 210.0), order.copy(currency = "USD"),
            order.copy(expiresAt = "2000-01-01T00:00:00Z"),
            order.copy(sdkPayload = order.sdkPayload.copy(paymentSessionId = "bad token")),
        )) assertThrows(IllegalArgumentException::class.java) { bad.validateFor(trip, "sandbox") }
        assertThrows(IllegalArgumentException::class.java) {
            order.validateFor(trip.copy(payments = emptyList()), "sandbox")
        }
        val fare = computeFareBreakdown(emptyList(), Hold("held", 210.0, ""), null, true, 209.50)
        assertEquals(1.0, fare.finalPayable, 0.001)
        assertEquals(209.0, fare.walletApplied, 0.001)
    }

    @Test
    fun checkoutHoldProcessDeathRecoveryRebuildsPendingOrder() {
        seedSession()
        store.write("checkoutHold", "hold-crash-01")
        handler = { req ->
            when {
                req.path.endsWith("/holds/hold-crash-01") ->
                    200 to """{"success":true,"data":{"bookingId":"bk-rec-01"}}"""
                req.path.endsWith("/bookings/bk-rec-01") ->
                    200 to
                        """{"success":true,"data":${tripJson("bk-rec-01", "PAYMENT_PENDING", orderId = "ord-rec-01", paymentStatus = "PENDING")}}"""
                else -> 404 to """{"success":false,"error":{"message":"Not found"}}"""
            }
        }

        val (vm, effects) = createVm()
        waitUntil {
            !vm.state.value.initializing &&
                !vm.state.value.busy &&
                vm.state.value.trip?.id == "bk-rec-01"
        }

        assertEquals("bk-rec-01", vm.state.value.resumableId)
        assertNull(store.read("checkoutHold"))
        assertTrue(store.read("pending")?.contains("ord-rec-01") == true)
        assertTrue(effects.any { it == Effect.Open(Page.Ticket, true) })
    }

    @Test
    fun myBookingsPullToRefreshClearsStaleCursorResistsRaceAndSurvivesFailure() {
        seedSession()
        val mode = AtomicReference("page1")
        handler = { req ->
            when {
                req.path.endsWith("/bookings/my-bookings") -> {
                    val filter = req.query?.substringAfter("filter=")?.substringBefore("&")
                    when (mode.get()) {
                        "page1" ->
                            200 to
                                """{"success":true,"data":{"items":[${tripJson("bk-p1", "CONFIRMED", pnr = "P1", ticket = "T1", paymentStatus = "SUCCESS")}],"nextCursor":"cur-1"}}"""
                        "page2" ->
                            200 to
                                """{"success":true,"data":{"items":[${tripJson("bk-p2", "CONFIRMED", pnr = "P2", ticket = "T2", paymentStatus = "SUCCESS")}],"nextCursor":null}}"""
                        "raceSlow" -> {
                            Thread.sleep(220)
                            200 to
                                """{"success":true,"data":{"items":[${tripJson("bk-stale", "CONFIRMED", pnr = "S", ticket = "S", paymentStatus = "SUCCESS")}],"nextCursor":"stale-cur"}}"""
                        }
                        "fresh" ->
                            200 to
                                """{"success":true,"data":{"items":[${tripJson("bk-fresh", "CONFIRMED", pnr = "F1", ticket = "F1", paymentStatus = "SUCCESS")}],"nextCursor":null}}"""
                        "cancelled" -> {
                            assertEquals("CANCELLED", filter)
                            200 to
                                """{"success":true,"data":{"items":[${tripJson("bk-canc", "CANCELLED", orderId = null, refundStatus = "COMPLETED")}],"nextCursor":null}}"""
                        }
                        "error" -> 500 to """{"success":false,"error":{"message":"Temporary DB error"}}"""
                        else -> 500 to "{}"
                    }
                }
                else -> 404 to "{}"
            }
        }

        val (vm, _) = createVm()
        waitUntil { !vm.state.value.initializing && !vm.state.value.busy }

        vm.history(more = false)
        waitUntil {
            !vm.state.value.tripsLoading && vm.state.value.trips.map { it.id } == listOf("bk-p1")
        }
        assertEquals("cur-1", vm.state.value.cursor)

        mode.set("page2")
        vm.history(more = true)
        waitUntil {
            !vm.state.value.tripsLoading &&
                vm.state.value.trips.map { it.id } == listOf("bk-p1", "bk-p2")
        }
        assertNull(vm.state.value.cursor)

        // Start a slow refresh, then supersede it immediately with a newer pull-to-refresh
        mode.set("raceSlow")
        vm.refreshTrips()
        Thread.sleep(30)
        mode.set("fresh")
        vm.refreshTrips()
        waitUntil {
            !vm.state.value.refreshingTrips &&
                !vm.state.value.tripsLoading &&
                vm.state.value.trips.map { it.id } == listOf("bk-fresh")
        }
        Thread.sleep(260) // Wait past raceSlow completion so old generation can't overwrite
        assertEquals(listOf("bk-fresh"), vm.state.value.trips.map { it.id })

        // Pull-to-refresh error must stop spinners and retain existing bookings
        mode.set("error")
        vm.refreshTrips()
        waitUntil {
            !vm.state.value.refreshingTrips &&
                !vm.state.value.tripsLoading &&
                vm.state.value.message != null
        }
        assertEquals(listOf("bk-fresh"), vm.state.value.trips.map { it.id })
        assertFalse(vm.state.value.refreshingTrips)
        assertFalse(vm.state.value.tripsLoading)

        // Filter query propagates to backend and updates state filter
        mode.set("cancelled")
        vm.history(filter = TripFilter.Cancelled)
        waitUntil {
            !vm.state.value.tripsLoading && vm.state.value.filter == TripFilter.Cancelled
        }
        assertEquals(listOf("bk-canc"), vm.state.value.trips.map { it.id })
    }

    @Test
    fun walletAndCancellationRefundToWalletUpdateBalanceAndTrip() {
        seedSession()
        val cancelled = AtomicBoolean(false)
        handler = { req ->
            when {
                req.path.endsWith("/users/wallet") ->
                    200 to
                        """{"success":true,"data":{"walletBalance":1000.0,"transactions":[{"id":"tx-1","type":"CREDIT","amount":185.0,"balanceAfter":1000.0,"referenceType":"REFUND","description":"Refund to wallet","createdAt":"2026-12-25T10:00:00Z"}]}}"""
                req.path.endsWith("/bookings/bk-w1") ->
                    200 to
                        """{"success":true,"data":${
                            if (cancelled.get())
                                tripJson("bk-w1", "CANCELLED", pnr = "PW1", ticket = "TW1", orderId = null, refundStatus = "COMPLETED")
                            else tripJson("bk-w1", "CONFIRMED", pnr = "PW1", ticket = "TW1", orderId = null, paymentStatus = "SUCCESS")
                        }}"""
                req.path.endsWith("/cancellations/bk-w1/check") ->
                    200 to
                        """{"success":true,"data":{"IsCancellable":true,"RefundAmount":185.0,"CancellationCharge":25.0}}"""
                req.path.endsWith("/cancellations/bk-w1") -> {
                    val body = json.parseToJsonElement(req.body).jsonObject
                    assertEquals(true, body["refundToWallet"]?.jsonPrimitive?.booleanOrNull)
                    assertNotNull(req.idempotencyKey)
                    cancelled.set(true)
                    200 to """{"success":true,"data":{"bookingId":"bk-w1","status":"CANCELLED"}}"""
                }
                else -> 404 to "{}"
            }
        }

        val (vm, _) = createVm()
        waitUntil { !vm.state.value.initializing && !vm.state.value.busy }

        vm.loadWallet()
        waitUntil { !vm.state.value.walletLoading && vm.state.value.walletInfo != null }
        assertEquals(1000.0, vm.state.value.walletInfo!!.walletBalance, 0.01)
        assertEquals("1000", vm.state.value.balance)
        assertEquals(1, vm.state.value.walletInfo!!.transactions.size)

        vm.details(
            Trip(
                id = "bk-w1",
                bookingNumber = "AIB-w1",
                status = "CONFIRMED",
                fromCityName = "Madras",
                toCityName = "Bangalore",
                journeyDate = today().plusDays(1).toString(),
                operatorName = "Test",
                totalFare = JsonPrimitive(210),
                pickupLocation = "A",
                dropoffLocation = "B",
                pickupTime = "13:00",
                dropoffTime = "22:00",
            )
        )
        waitUntil { !vm.state.value.busy && vm.state.value.trip?.status == "CONFIRMED" }
        vm.quote()
        waitUntil { !vm.state.value.busy && vm.state.value.quote?.IsCancellable == true }
        vm.cancel(refundToWallet = true)
        waitUntil { !vm.state.value.busy && vm.state.value.trip?.status == "CANCELLED" }

        assertEquals("COMPLETED", vm.state.value.trip?.refunds?.firstOrNull()?.status)
    }
}
