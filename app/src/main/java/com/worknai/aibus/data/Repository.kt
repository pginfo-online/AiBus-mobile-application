package com.worknai.aibus.data

import com.worknai.aibus.BuildConfig
import com.worknai.aibus.domain.*
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Singleton
class Repository
internal constructor(
    private val storage: TravelStore,
    private val baseUrl: String,
) {
    @Inject constructor(storage: Storage) : this(storage, BuildConfig.API)
    val theme = storage.theme

    suspend fun theme(mode: String) = storage.setTheme(mode)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }
    @Volatile private var tokens: Tokens? = null
    val signedIn
        get() = tokens != null

    @Volatile private var generation = 0L
    private val refreshLock = Any()
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .connectionPool(okhttp3.ConnectionPool(5, 3, TimeUnit.SECONDS))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val builder = req.newBuilder().header("X-Request-ID", UUID.randomUUID().toString())
                if (req.url.encodedPath.endsWith("/bookings/checkout-session") ||
                    req.url.encodedPath.contains("/payments/"))
                    builder.header("X-Cashfree-Environment", BuildConfig.CASHFREE_ENV)
                if (!req.url.encodedPath.contains("/auth/"))
                    synchronized(refreshLock) {
                        tokens?.let {
                            builder.tag(SessionGeneration::class.java, SessionGeneration(generation))
                                .header("Authorization", "Bearer " + it.accessToken)
                        }
                    }
                chain.proceed(builder.build())
            }
            .authenticator { _, response ->
                val path = response.request.url.encodedPath
                if (path.contains("/auth/")) return@authenticator null
                val priorCount = generateSequence(response) { it.priorResponse }.count()
                if (priorCount >= 2) return@authenticator null
                val sentAuth = response.request.header("Authorization")
                synchronized(refreshLock) {
                    if (response.request.tag(SessionGeneration::class.java)?.value != generation) return@authenticator null
                    val current = tokens ?: return@authenticator null
                    val currentHeader = "Bearer ${current.accessToken}"
                    if (sentAuth != null && sentAuth != currentHeader) {
                        return@authenticator response.request
                            .newBuilder()
                            .header("Authorization", currentHeader)
                            .build()
                    }
                    val refreshed: Tokens =
                        runCatching {
                                runBlocking {
                                    refreshApi.refresh(mapOf("refreshToken" to current.refreshToken))
                                        .value()
                                }
                            }
                            .onFailure { err ->
                                if (err is HttpException && err.code() in listOf(401, 403)) {
                                    session(null)
                                }
                            }
                            .getOrNull() ?: return@authenticator null
                    session(refreshed)
                    response.request
                        .newBuilder()
                        .header("Authorization", "Bearer ${refreshed.accessToken}")
                        .build()
                }
            }
            .build()
    }
    private data class SessionGeneration(val value: Long)

    // Refresh must have a free dispatcher even if every API call is waiting on a 401.
    private val refreshApi: Api by lazy {
        createApi(client.newBuilder().dispatcher(okhttp3.Dispatcher())
            .authenticator(okhttp3.Authenticator.NONE).build())
    }
    private val api by lazy { createApi(client) }

    private fun createApi(client: OkHttpClient): Api =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(Api::class.java)

    // Events are wake-ups only. Fetch the authorized booking before updating the UI.
    fun listen(id: String, status: String, wake: () -> Unit): okhttp3.Call {
        val request =
            okhttp3.Request.Builder()
                .url(baseUrl + "bookings/$id/events")
                .header("Accept", "text/event-stream")
                .build()
        val call = client.newCall(request)
        call.timeout().timeout(310, TimeUnit.SECONDS)
        call.enqueue(
            object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    try {
                        response.use {
                            if (!it.isSuccessful) return
                            val source = it.body?.source() ?: return
                            while (!call.isCanceled()) {
                                val line = source.readUtf8Line() ?: break
                                if (!line.startsWith("data:")) continue
                                val event =
                                    runCatching {
                                            json
                                                .parseToJsonElement(line.removePrefix("data:"))
                                                .jsonObject
                                        }
                                        .getOrNull() ?: continue
                                if (
                                    event["bookingId"]?.jsonPrimitive?.content == id &&
                                        event["status"]?.jsonPrimitive?.content != status
                                )
                                    wake()
                            }
                        }
                    } catch (_: java.io.IOException) {
                        // Backgrounding, proxy timeout or disconnect. Timed reads remain active.
                    }
                }
            }
        )
        return call
    }

    suspend fun init() {
        storage.cleanTickets()
        tokens =
            storage.read("tokens")?.let { raw ->
                runCatching { json.decodeFromString<Tokens>(raw) }.getOrNull()
            }
        if (!signedIn) {
            // Upgrade guest checkouts written before account and guest keys were separated.
            for ((legacy, scoped) in listOf("checkoutHold" to holdKey, "pending" to pendingKey)) {
                storage.read(legacy)?.let { value ->
                    if (storage.read(scoped) == null) storage.write(scoped, value)
                    storage.write(legacy, null)
                }
            }
        }
    }

    private fun session(t: Tokens?) {
        if (t == null) {
            storage.write("accountContact", null)
            storage.write("accountTrips", null)
            storage.write("pending", null)
            storage.write("checkoutHold", null)
            storage.cleanTickets(all = true)
        }
        storage.write("tokens", t?.let { json.encodeToString(it) })
        tokens = t
    }

    // GET only. Never replay a hold, checkout, verification or cancellation.
    private suspend fun <T> read(request: suspend () -> T): T {
        try {
            return request()
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            if (
                error !is java.io.IOException &&
                    !(error is HttpException && error.code() in 502..504)
            )
                throw error
            if (error is javax.net.ssl.SSLException) throw error
            delay(kotlin.random.Random.nextLong(250, 600))
            return request()
        }
    }

    suspend fun send(phone: String, appHash: String? = null): JsonObject {
        val body = buildMap {
            put("phone", phone)
            if (!appHash.isNullOrBlank()) put("appHash", appHash)
        }
        return api.send(body).value()
    }

    suspend fun login(id: String, secret: String, otp: Boolean) {
        val result =
            if (otp) api.login(mapOf("phone" to id, "otp" to secret))
            else api.password(mapOf("email" to id, "password" to secret))
        val next = result.value().tokens
        synchronized(refreshLock) {
            generation++
            storage.write("accountContact", null)
            storage.write("accountTrips", null)
            session(next)
        }
    }

    suspend fun logout() {
        val previous = synchronized(refreshLock) {
            generation++
            tokens.also { session(null) }
        }
        previous?.let { api.logout(mapOf("refreshToken" to it.refreshToken)) }
    }

    suspend fun offers(
        page: Int = 1,
        type: String? = null,
        q: String? = null,
        sort: String? = null,
    ) = read { api.offers(page, type, q?.trim()?.takeIf { it.isNotEmpty() }, sort) }

    suspend fun offersSummary(): OffersSummary =
        try {
            read { api.offersSummary().value() }
        } catch (e: HttpException) {
            if (e.code() in listOf(401, 404)) OffersSummary() else throw e
        }

    suspend fun offer(code: String) = read { api.offer(code).value() }

    suspend fun validate(code: String, fare: Double, route: Route, bus: Bus): Discount {
        val body = buildJsonObject {
            put("code", code)
            put("totalFare", fare)
            put("operatorName", bus.CompanyName)
            put("busId", bus.RouteBusId)
            put("fromCityId", route.from.providerCityId)
            put("toCityId", route.to.providerCityId)
        }
        return api.validate(body).value().also {
            check(
                it.valid &&
                    it.coupon.code.equals(code, ignoreCase = true) &&
                    kotlin.math.round(it.originalFare * 100) == kotlin.math.round(fare * 100)
            )
        }
    }

    suspend fun updateProfile(data: JsonObject) = api.updateProfile(data).value()

    suspend fun writePassenger(id: String?, body: JsonObject, key: String) =
        if (id == null) api.savePassenger(key, body).value()
        else api.editPassenger(id, body).value()

    suspend fun removePassenger(id: String) {
        check(api.removePassenger(id).value()["id"]?.jsonPrimitive?.content == id)
    }

    suspend fun requests() = read { api.requests().value() }

    suspend fun request(id: String) = read { api.request(id).value() }

    suspend fun reply(id: String, message: String) =
        api.reply(id, mapOf("message" to message.trim())).value()

    suspend fun createRequest(category: String, description: String, email: String) =
        api.createRequest(buildMap {
            put("category", category)
            put("subject", category.lowercase().replaceFirstChar { it.uppercase() } + " enquiry")
            put("description", description.trim())
            if (!signedIn) put("contactEmail", email.trim())
        }).value()

    suspend fun lookup(number: String, contact: String): Trip {
        if (!signedIn) {
            val found = api.lookup(mapOf("identifier" to number, "contact" to contact)).value()
            // Confirm device access before persisting a guest booking reference.
            val current = trip(found.id)
            if (!signedIn) storage.write("guest", json.encodeToString((listOf(current.id) + guestIds()).distinct()))
            return current
        }
        check(signedIn)
        val issued = read { api.byNumber(number).value() }
        check(issued.bookingId == issued.booking.id)
        return issued.booking.copy(
            providerTicketNo = issued.ticketNumber,
            providerPnrNo = issued.pnrNumber,
        )
    }

    suspend fun ticket(id: String): Trip {
        val issued = read { api.ticket(id).value() }
        check(issued.bookingId == id && issued.booking.id == id)
        return issued.booking.copy(
            providerTicketNo = issued.ticketNumber,
            providerPnrNo = issued.pnrNumber,
        )
    }

    suspend fun pdf(id: String, target: java.io.File) =
        withContext(Dispatchers.IO) {
            read { api.pdf(id) }
                .use { body ->
                    require(body.contentType()?.subtype == "pdf")
                    body.byteStream().use { input ->
                        val header = ByteArray(5)
                        java.io.DataInputStream(input).readFully(header)
                        require(header.decodeToString() == "%PDF-")
                        target.outputStream().use { out ->
                            out.write(header)
                            val block = ByteArray(16384)
                            var count = 5
                            while (true) {
                                ensureActive()
                                val n = input.read(block)
                                if (n < 0) break
                                count += n
                                require(count <= 12 * 1024 * 1024)
                                out.write(block, 0, n)
                            }
                            check(
                                body.contentLength() < 0 || body.contentLength() == count.toLong()
                            )
                        }
                    }
                }
        }

    suspend fun passengers() = read { api.passengers().value() }

    suspend fun savePassenger(name: String, gender: String, age: Int, key: String) =
        api.savePassenger(
                key,
                buildJsonObject {
                    put("name", name)
                    put("age", age)
                    put("gender", gender)
                },
            )
            .value()

    suspend fun profile() = read { api.profile().value() }

    suspend fun wallet() = read { api.wallet().value() }

    private val cityCache =
        object : LinkedHashMap<String, Pair<Long, List<City>>>(24, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<Long, List<City>>>?
            ) = size > 24
        }

    suspend fun cities(q: String, force: Boolean = false): List<City> {
        val key = q.lowercase()
        val now = System.nanoTime() / 1_000_000
        synchronized(cityCache) { cityCache[key] }?.let { (time, cities) ->
            if (!force && now - time < 300_000) return cities
        }
        val result = read { api.cities(q).value().distinctBy { it.providerCityId } }
        if (result.isNotEmpty()) synchronized(cityCache) { cityCache[key] = now to result }
        return result
    }

    private val contactKey get() = if (signedIn) "accountContact" else "guestContact"

    fun savedContact(): Contact? = synchronized(refreshLock) {
        storage.read(contactKey)?.let { raw ->
            runCatching { json.decodeFromString<Contact>(raw) }.getOrNull()
        }
    }

    fun saveContact(contact: Contact?, account: Boolean) = synchronized(refreshLock) {
        if (signedIn == account)
            storage.write(contactKey, contact?.let { json.encodeToString(it.copy(customerName = "")) })
    }

    private fun Route.query() =
        mapOf(
            "fromCityId" to from.providerCityId.toString(),
            "toCityId" to to.providerCityId.toString(),
            "journeyDate" to date,
        )

    suspend fun recent() =
        storage.routes.recent().mapNotNull {
            runCatching { json.decodeFromString<Route>(it.route) }.getOrNull()
        }

    suspend fun search(route: Route): List<Bus> {
        val list = read { api.search(route.query()).value().results }
        storage.routes.save(
            Recent(
                "${route.from.providerCityId}/${route.to.providerCityId}",
                json.encodeToString(route),
                System.currentTimeMillis(),
            )
        )
        storage.routes.trim()
        return list.distinctBy { it.RouteBusId to it.TripId }
    }

    suspend fun chart(route: Route, bus: Bus) = read {
        api.chart(bus.RouteBusId, route.query()).value()
    }

    suspend fun hold(r: Reservation, key: String = UUID.randomUUID().toString()): Hold =
        api.hold(key, r.hold()).value()

    private fun guestIds() =
        storage
            .read("guest")
            ?.let { raw -> runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() }
            .orEmpty()

    private val pendingKey
        get() = if (signedIn) "pending" else "guestPending"

    private val holdKey
        get() = if (signedIn) "checkoutHold" else "guestCheckoutHold"

    suspend fun checkout(
        r: Reservation,
        h: Hold,
        expectedPayable: Double,
        key: String = UUID.randomUUID().toString(),
    ): Session {
        storage.write(holdKey, h.id)
        val result =
            try {
                api.checkout(key, r.checkout(h, expectedPayable)).value()
            } catch (e: HttpException) {
                if (e.code() in 400..499 && e.code() != 408) storage.write(holdKey, null)
                throw e
            }
        if (!signedIn)
            storage.write(
                "guest",
                json.encodeToString((listOf(result.booking.id) + guestIds()).distinct()),
            )
        if (result.booking.status == "PAYMENT_PENDING") {
            val intent = checkNotNull(result.paymentIntent)
            intent.validateFor(result.booking, BuildConfig.CASHFREE_ENV)
            rememberOrder(result.booking.id, intent)
        }
        storage.write(holdKey, null)
        return result
    }

    fun hasUnresolvedCheckout() = storage.read(holdKey) != null || pending() != null

    suspend fun recover(): String? {
        val hold = storage.read(holdKey) ?: return pending()?.bookingId
        val data = read { api.held(hold).value() }
        val id = data["bookingId"]?.jsonPrimitive?.contentOrNull
        if (id != null && !signedIn)
            storage.write("guest", json.encodeToString((listOf(id) + guestIds()).distinct()))
        if (id == null && data["status"]?.jsonPrimitive?.content in listOf("EXPIRED", "RELEASED"))
            storage.write(holdKey, null)
        if (id != null) {
            // Preserve the hold across network loss until a booking read has succeeded.
            trip(id)
            storage.write(holdKey, null)
        }
        return id
    }

    fun pending() =
        storage.read(pendingKey)?.let { raw ->
            runCatching { json.decodeFromString<Pending>(raw) }.getOrNull()
        }

    private fun rememberOrder(bookingId: String, intent: Payment) {
        storage.write(
            pendingKey,
            json.encodeToString(Pending(bookingId, intent.merchantTxnId, intent.gatewayOrderId)),
        )
    }

    // A hold can survive a transport error before the gateway order was persisted.
    suspend fun startHeldPayment(booking: Trip): Payment {
        check(booking.status == "HELD" && booking.payments.isEmpty())
        val intent = api.startPayment(
            UUID.randomUUID().toString(),
            mapOf("bookingId" to booking.id, "gateway" to "CASHFREE"),
        ).value()
        intent.validatedSession(BuildConfig.CASHFREE_ENV)
        rememberOrder(booking.id, intent)
        return intent
    }

    suspend fun resume(p: Pending): Payment {
        check(p == pending())
        val intent = api.resume(Verification(p.bookingId, p.merchantTxnId, p.orderId)).value()
        check(
            intent.merchantTxnId == p.merchantTxnId &&
                intent.gatewayOrderId == p.orderId &&
                intent.gateway == "CASHFREE"
        )
        return intent
    }

    suspend fun createDynamicQr(
        bookingId: String,
        merchantTxnId: String,
        gatewayOrderId: String,
    ): DynamicQrResponse {
        val body = buildJsonObject {
            put("kind", "booking")
            put("bookingId", bookingId)
            put("merchantTxnId", merchantTxnId)
            put("gatewayOrderId", gatewayOrderId)
            put("clientDevice", "mobile")
            put("clientOs", "Android")
        }
        return api.createDynamicQr(body).value()
    }

    suspend fun paymentOptions(
        amount: Double?,
        bookingId: String? = null,
    ): PaymentOptionsResult = read {
        api.paymentOptions(amount, bookingId).value()
    }

    suspend fun verify(
        id: String,
        key: String = UUID.randomUUID().toString(),
    ) {
        val p = pending()?.takeIf { it.bookingId == id } ?: return
        api.verify(key, Verification(id, p.merchantTxnId, p.orderId)).value()
    }

    suspend fun trip(id: String): Trip {
        val trip = read { api.trip(id).value() }
        currentCoroutineContext().ensureActive()
        check(trip.id == id)
        // If checkout returned after process death, recover only the exact server order.
        if (trip.status == "PAYMENT_PENDING" && pending() == null) {
            val order =
                trip.payments.singleOrNull { it.gateway == "CASHFREE" && it.status == "PENDING" }
            if (
                order != null &&
                    order.gatewayOrderId == order.merchantTxnId &&
                    PaymentReturn.ORDER_ID_REGEX.matches(order.merchantTxnId)
            ) {
                storage.write(
                    pendingKey,
                    json.encodeToString(Pending(id, order.merchantTxnId, order.gatewayOrderId)),
                )
            }
        }
        if (
            trip.status in
                listOf(
                    "CONFIRMED",
                    "CANCELLED",
                    "REFUNDED",
                    "BOOKING_FAILED",
                    "PAYMENT_FAILED",
                    "HOLD_EXPIRED",
                ) && pending()?.bookingId == id
        )
            storage.write(pendingKey, null)
        cache(listOf(trip) + cachedTrips())
        return trip
    }

    private val tripKey
        get() = if (signedIn) "accountTrips" else "guestTrips"

    fun cachedTrips() =
        storage
            .read(tripKey)
            ?.let { raw -> runCatching { json.decodeFromString<List<Trip>>(raw) }.getOrNull() }
            .orEmpty()

    private fun cache(items: List<Trip>) {
        storage.write(
            tripKey,
            json.encodeToString(
                items.distinctBy { it.id }.take(30).map { it.copy(payments = emptyList()) }
            ),
        )
    }

    suspend fun history(cursor: String?, filter: TripFilter, q: String? = null): History {
        val result = fetchHistory(cursor, filter, q)
        currentCoroutineContext().ensureActive()
        // A complete snapshot replaces only its own section. A page cannot prove absence.
        if (q.isNullOrBlank()) {
            val previous = cachedTrips()
            val retained =
                if (cursor == null && result.nextCursor == null)
                    previous.filterNot { filter.accepts(it) }
                else previous
            cache(result.items + retained)
        }
        return result
    }

    private suspend fun fetchHistory(cursor: String?, filter: TripFilter, q: String? = null): History {
        val cleanQuery = q?.trim()?.takeIf { it.isNotEmpty() }
        if (signedIn) {
            return try {
                read { api.history(cursor, filter.query, q = cleanQuery).value() }
            } catch (e: HttpException) {
                // Fallback gracefully if talking to an older deployment without COMPLETED/FAILED/q params
                if (e.code() == 400 && (filter in listOf(TripFilter.Completed, TripFilter.Failed) || cleanQuery != null)) {
                    val fallbackFilter = if (filter in listOf(TripFilter.Completed, TripFilter.Failed)) TripFilter.Past.query else filter.query
                    val base = read { api.history(cursor, fallbackFilter).value() }
                    base.copy(
                        items =
                            base.items.filter { trip ->
                                filter.accepts(trip) &&
                                    (cleanQuery == null || trip.matchesSearch(cleanQuery))
                            }
                    )
                } else throw e
            }
        }
        val ids = guestIds()
        var next = (cursor?.toIntOrNull() ?: 0).coerceIn(0, ids.size)
        val matches = mutableListOf<Trip>()
        // Fetch small batches in display order. A removed booking must not hide later trips.
        do {
            val page = ids.drop(next).take(10)
            for (batch in page.chunked(3)) {
                val trips = coroutineScope {
                    batch.map { id ->
                        async {
                            try {
                                read { api.trip(id).value() }.also { check(it.id == id) }
                            } catch (e: HttpException) {
                                if (e.code() != 404) throw e
                                null
                            }
                        }
                    }.awaitAll()
                }
                matches +=
                    trips.filterNotNull().filter {
                        filter.accepts(it) && (cleanQuery == null || it.matchesSearch(cleanQuery))
                    }
            }
            next += page.size
        } while (matches.isEmpty() && next < ids.size)
        return History(matches, next.takeIf { it < ids.size }?.toString())
    }

    private fun Trip.matchesSearch(q: String): Boolean =
        bookingNumber.contains(q, ignoreCase = true) ||
            fromCityName.contains(q, ignoreCase = true) ||
            toCityName.contains(q, ignoreCase = true) ||
            operatorName.contains(q, ignoreCase = true) ||
            (providerTicketNo?.contains(q, ignoreCase = true) == true) ||
            (providerPnrNo?.contains(q, ignoreCase = true) == true)

    suspend fun quote(id: String) = read { api.quote(id).value() }

    suspend fun cancel(
        id: String,
        refundToWallet: Boolean = false,
        key: String = UUID.randomUUID().toString(),
    ) = api.cancel(id, key, buildJsonObject { put("refundToWallet", refundToWallet) }).value()
}
