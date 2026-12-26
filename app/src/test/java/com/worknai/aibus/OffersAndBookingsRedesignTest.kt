package com.worknai.aibus

import androidx.lifecycle.SavedStateHandle
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.worknai.aibus.data.Recent
import com.worknai.aibus.data.Repository
import com.worknai.aibus.data.Routes
import com.worknai.aibus.data.TravelStore
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.TravelViewModel
import com.worknai.aibus.feature.offers.OffersViewModel
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

private class RedesignFakeRoutes : Routes {
    private val map = ConcurrentHashMap<String, Recent>()
    override suspend fun save(item: Recent) {
        map[item.pair] = item
    }
    override suspend fun recent(): List<Recent> = map.values.toList()
    override suspend fun trim() = Unit
}

private class RedesignFakeStore : TravelStore {
    private val themeState = MutableStateFlow("System")
    private val map = ConcurrentHashMap<String, String>()
    override val theme: Flow<String> = themeState
    override val routes: Routes = RedesignFakeRoutes()
    override suspend fun setTheme(value: String) {
        themeState.value = value
    }
    override fun cleanTickets(all: Boolean) = Unit
    override fun write(name: String, value: String?) {
        if (value == null) map.remove(name) else map[name] = value
    }
    override fun read(name: String): String? = map[name]
}

@OptIn(ExperimentalCoroutinesApi::class)
class OffersAndBookingsRedesignTest {
    private lateinit var server: HttpServer
    private lateinit var store: RedesignFakeStore
    private lateinit var baseUrl: String
    private lateinit var scope: CoroutineScope
    private val requests = CopyOnWriteArrayList<String>()

    @Volatile
    private var handler: (String, String?) -> Pair<Int, String> = { _, _ ->
        404 to """{"success":false,"error":{"message":"Not found"}}"""
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(Dispatchers.Main.immediate)
        store = RedesignFakeStore()
        requests.clear()
        server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                executor = Executors.newCachedThreadPool()
                createContext("/") { ex: HttpExchange ->
                    val path = ex.requestURI.path
                    val query = ex.requestURI.query
                    requests += if (query != null) "$path?$query" else path
                    val (code, body) = handler(path, query)
                    val bytes = body.toByteArray()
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
        scope.cancel()
        server.stop(0)
        Dispatchers.resetMain()
    }

    private fun waitUntil(timeoutMs: Long = 5000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (cond()) return
            Thread.sleep(20)
        }
        fail("Timed out waiting for condition")
    }

    @Test
    fun offerSavingsAndEligibilityHelpersEnforceRules() {
        val pctOffer =
            Offer(
                code = "RIDE10",
                title = "10% off",
                subtitle = "Min ₹200",
                discountBadge = "UPTO ₹100 OFF",
                type = "PERCENTAGE",
                termsAndConditions = emptyList(),
                value = 10.0,
                maxDiscount = 100.0,
                minOrderValue = 200.0,
                applicableRoutes = listOf(OfferRouteRule(1, 2)),
                applicableOperators = listOf("Pampa Travels"),
            )

        val validRoute = Route(City(1, "Madras"), City(2, "Bangalore"), "2026-12-27")
        val wrongRoute = Route(City(3, "Pune"), City(4, "Udgir"), "2026-12-27")

        assertNull(pctOffer.ineligibilityReason(500.0, validRoute, "Pampa Travels"))
        assertEquals(50.0, pctOffer.estimateSavings(500.0) ?: 0.0, 0.01)
        assertEquals(100.0, pctOffer.estimateSavings(1500.0) ?: 0.0, 0.01)

        val lowFareReason = pctOffer.ineligibilityReason(150.0, validRoute, "Pampa Travels")
        assertNotNull(lowFareReason)
        assertTrue(lowFareReason!!.contains("Add ₹50 more"))
        assertNull(pctOffer.estimateSavings(150.0))

        assertNotNull(pctOffer.ineligibilityReason(500.0, wrongRoute, "Pampa Travels"))
        assertNotNull(pctOffer.ineligibilityReason(500.0, validRoute, "Other Travels"))
        assertNotNull(pctOffer.copy(userRemainingUses = 0).ineligibilityReason(500.0))
    }

    @Test
    fun tripDateAndDurationHelpersHandleClockOnlyAndOvernight() {
        val clockOnly =
            Trip(
                id = "t1",
                bookingNumber = "AIB-1",
                status = "CONFIRMED",
                fromCityName = "Pune",
                toCityName = "Udgir",
                journeyDate = "2026-12-28",
                operatorName = "Test",
                totalFare = JsonPrimitive(500),
                pickupLocation = "Stop A",
                dropoffLocation = "Stop B",
                pickupTime = "22:30",
                dropoffTime = "06:15",
            )
        assertEquals("7h 45m", clockOnly.durationLabel())
        assertNotNull(clockOnly.pickupEpochMillis())
        assertTrue(clockOnly.dropoffEpochMillis()!! > clockOnly.pickupEpochMillis()!!)

        val fullIso =
            clockOnly.copy(
                pickupTime = "2026-12-28T13:00:00",
                dropoffTime = "2026-12-28T22:00:00",
            )
        assertEquals("9h 0m", fullIso.durationLabel())
    }

    @Test
    fun tripFilterCompletedAndFailedMatchAccurately() {
        val day = java.time.LocalDate.parse("2026-12-26")
        val base =
            Trip(
                id = "1",
                bookingNumber = "AIB-1",
                status = "CONFIRMED",
                fromCityName = "A",
                toCityName = "B",
                journeyDate = "2026-12-25",
                operatorName = "Op",
                totalFare = JsonPrimitive(100),
                pickupLocation = "P",
                dropoffLocation = "D",
                pickupTime = "10:00",
                dropoffTime = "18:00",
            )
        assertTrue(TripFilter.Completed.accepts(base, day))
        assertFalse(TripFilter.Completed.accepts(base.copy(journeyDate = "2026-12-26"), day))
        assertFalse(TripFilter.Completed.accepts(base.copy(cancelledAt = "2026-12-24"), day))

        assertTrue(TripFilter.Failed.accepts(base.copy(status = "PAYMENT_FAILED"), day))
        assertTrue(TripFilter.Failed.accepts(base.copy(status = "BOOKING_FAILED"), day))
        assertTrue(TripFilter.Failed.accepts(base.copy(status = "HOLD_EXPIRED"), day))
        assertFalse(TripFilter.Failed.accepts(base.copy(status = "CONFIRMED"), day))
    }

    @Test
    fun offersViewModelOpensDetailSavesStateAndFallsBackGracefullyOnOlderBackend() {
        store.write("tokens", """{"accessToken":"acc","refreshToken":"ref"}""")
        handler = { path, query ->
            when {
                path.endsWith("/offers") && query?.contains("q=RIDE") == true ->
                    200 to
                        """{"data":[{"code":"RIDE10","title":"10% off","subtitle":"Min ₹150","discountBadge":"10% OFF","type":"PERCENTAGE","termsAndConditions":["Valid on buses"],"value":10}],"meta":{"pagination":{"hasNextPage":false}}}"""
                path.endsWith("/offers") ->
                    200 to
                        """{"data":[{"code":"TEST25","title":"Save ₹25","subtitle":"Min ₹100","discountBadge":"₹25 OFF","type":"FLAT","termsAndConditions":["Flat ₹25 off"],"value":25}],"meta":{"pagination":{"hasNextPage":false}}}"""
                path.endsWith("/offers/my-savings") ->
                    404 to """{"success":false,"error":{"message":"Not implemented"}}"""
                path.endsWith("/offers/TEST25") ->
                    200 to
                        """{"success":true,"data":{"code":"TEST25","title":"Save ₹25","subtitle":"Min ₹100","discountBadge":"₹25 OFF","type":"FLAT","termsAndConditions":["Line 1","Line 2"],"value":25,"minOrderValue":100}}"""
                else -> 404 to """{"success":false}"""
            }
        }

        val repo = Repository(store, baseUrl)
        val saved = SavedStateHandle()
        val vm = OffersViewModel(repo, saved)

        waitUntil { !vm.state.value.loading && vm.state.value.items.size == 1 }
        assertEquals("TEST25", vm.state.value.items.single().code)

        // Graceful 404 fallback on /offers/my-savings
        vm.loadSummary(signedIn = true)
        waitUntil { !vm.hubState.value.summaryLoading }
        assertEquals(0.0, vm.hubState.value.summary.totalCouponSavings, 0.01)

        // Search query propagation
        vm.setQuery("RIDE")
        waitUntil { !vm.state.value.loading && vm.state.value.items.firstOrNull()?.code == "RIDE10" }

        // Open detail persists code in SavedStateHandle & loads detail terms
        vm.openOffer("test25")
        assertEquals("TEST25", saved.get<String>("offerCode"))
        waitUntil { !vm.detailState.value.loading && vm.detailState.value.offer?.termsAndConditions?.size == 2 }
        vm.closeOffer()
        assertNull(saved.get<String>("offerCode"))
    }

    @Test
    fun repositoryHistoryFallsBackWhenOlderServerRejectsFailedFilter() {
        store.write("tokens", """{"accessToken":"acc","refreshToken":"ref"}""")
        handler = { path, query ->
            when {
                path.endsWith("/bookings/my-bookings") && query?.contains("filter=FAILED") == true ->
                    400 to """{"success":false,"error":{"message":"Invalid filter"}}"""
                path.endsWith("/bookings/my-bookings") && query?.contains("filter=PAST_TRIPS") == true ->
                    200 to
                        """{"success":true,"data":{"items":[
                            {"id":"bk-ok","bookingNumber":"AIB-1","status":"CONFIRMED","fromCityName":"A","toCityName":"B","journeyDate":"2026-12-20","operatorName":"Op","totalFare":200,"pickupLocation":"P","dropoffLocation":"D","pickupTime":"10:00","dropoffTime":"16:00"},
                            {"id":"bk-fail","bookingNumber":"AIB-2","status":"PAYMENT_FAILED","fromCityName":"A","toCityName":"B","journeyDate":"2026-12-21","operatorName":"Op","totalFare":200,"pickupLocation":"P","dropoffLocation":"D","pickupTime":"10:00","dropoffTime":"16:00","couponCode":"RIDE10"}
                        ],"nextCursor":null}}"""
                else -> 404 to "{}"
            }
        }

        val repo = Repository(store, baseUrl)
        val vm = TravelViewModel(repo, SavedStateHandle())
        waitUntil { !vm.state.value.initializing && !vm.state.value.busy }

        vm.history(filter = TripFilter.Failed)
        waitUntil { !vm.state.value.tripsLoading && vm.state.value.trips.size == 1 }
        assertEquals("bk-fail", vm.state.value.trips.single().id)
        assertEquals("RIDE10", vm.state.value.trips.single().couponCode)
    }
}
