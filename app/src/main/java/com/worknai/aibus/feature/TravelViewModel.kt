package com.worknai.aibus.feature

import androidx.lifecycle.*
import com.worknai.aibus.BuildConfig
import com.worknai.aibus.data.Repository
import com.worknai.aibus.data.SupportRequest
import com.worknai.aibus.domain.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import retrofit2.HttpException

enum class Page(val title: String) {
    Home("AiBus"),
    Origin("From"),
    Destination("To"),
    Results("Buses"),
    Seats("Select Seats"),
    Points("Select boarding & dropping points"),
    Passengers("Passenger Information"),
    Review("Payment Options"),
    Trips("Bookings"),
    Offers("Offers"),
    OffersCatalog("Offers"),
    OfferDetail("Offers"),
    PickOffer("Choose offer"),
    Ticket("Ticket details"),
    Personal("Personal information"),
    Directory("Saved passengers"),
    Account("My account"),
    Wallet("AiBus wallet"),
    Help("Help");

    companion object {
        fun fromRoute(route: String?): Page = entries.firstOrNull { it.name == route } ?: Home
    }
}

data class Rider(val name: String = "", val age: String = "", val gender: String = "") {
    val validName
        get() =
            name.trim().let { value ->
                value.length in 2..100 &&
                    value.count(Char::isLetter) >= 2 &&
                    value.matches(Regex("""\p{L}[\p{L}\p{M} .'’\-]*"""))
            }

    fun valid(seat: Seat) =
        validName &&
            age.toIntOrNull() in 1..120 &&
            gender in listOf("M", "F") &&
            (seat.restriction.isEmpty() || gender == seat.restriction)
}

data class State(
    val from: City? = null,
    val to: City? = null,
    val date: LocalDate = today(),
    val busy: Boolean = false,
    val initializing: Boolean = false,
    val writing: Boolean = false,
    val message: String? = null,
    val recent: List<Route> = emptyList(),
    val cities: List<City> = emptyList(),
    val buses: List<Bus> = emptyList(),
    val bus: Bus? = null,
    val chart: Chart? = null,
    val selected: List<Seat> = emptyList(),
    val pickup: Pickup? = null,
    val drop: Drop? = null,
    val riders: Map<String, Rider> = emptyMap(),
    val rememberContact: Boolean = false,
    val refreshingTrips: Boolean = false,
    val phone: String = "",
    val email: String = "",
    val wallet: Boolean = false,
    val women: Boolean = false,
    val coupon: String = "",
    val hold: Hold? = null,
    val signed: Boolean = false,
    val requests: List<SupportRequest> = emptyList(),
    val thread: SupportRequest? = null,
    val receipt: String? = null,
    val otpPhone: String? = null,
    val otpRetryAt: Long = 0L,
    val testCode: String? = null,
    val balance: String? = null,
    val walletInfo: WalletInfo? = null,
    val walletLoading: Boolean = false,
    val trips: List<Trip> = emptyList(),
    val tripsLoading: Boolean = false,
    val tripsQuery: String = "",
    val cursor: String? = null,
    val trip: Trip? = null,
    val quote: Quote? = null,
    val uncertain: Boolean = false,
    val resumableId: String? = null,
    val cached: Boolean = false,
    val personal: JsonObject? = null,
    val formVersion: Int = 0,
    val directoryLoaded: Boolean = false,
    val savedRiders: List<SavedPassenger> = emptyList(),
    val filter: TripFilter = TripFilter.All,
    val historyCached: Boolean = false,
    val discount: Discount? = null,
    val preferredCode: String = "",
    val hasGst: Boolean = false,
    val gstNumber: String = "",
    val gstCompany: String = "",
    val paymentOptions: PaymentOptionsResult? = null,
    val upiQr: ActiveUpiQrState? = null,
) {
    val walletBalanceNumeric: Double
        get() = walletInfo?.walletBalance ?: balance?.toDoubleOrNull() ?: 0.0

    val fareBreakdown: FareBreakdown
        get() = computeFareBreakdown(selected, hold, discount, wallet, walletBalanceNumeric)

    val validRoute
        get() =
            from != null &&
                to != null &&
                from.providerCityId != to.providerCityId &&
                date >= today()

    val route
        get() = Route(requireNotNull(from), requireNotNull(to), date.toString())

    val validForm
        get() =
            selected.isNotEmpty() &&
                selected.all { riders[it.seat_no]?.valid(it) == true } &&
                phone.matches(Regex("[6-9][0-9]{9}")) &&
                email.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))

    fun reservation(): Reservation {
        require(validForm)
        val passengers =
            selected.map { seat ->
                val r = riders.getValue(seat.seat_no)
                Passenger(
                    seat.seat_no,
                    seat.seat_type,
                    seat.total_fare,
                    r.name.trim(),
                    r.age.toInt(),
                    r.gender,
                    bus!!.IsAC,
                )
            }
        return Reservation(
            route,
            bus!!,
            pickup!!,
            drop!!,
            selected,
            Contact(passengers.first().name, email, phone),
            passengers,
            wallet,
            coupon.trim(),
        )
    }
}

sealed interface Effect {
    data class Open(val page: Page, val reset: Boolean = false) : Effect

    data class Pay(
        val options: Payment,
        val method: PaymentMethodRequest = PaymentMethodRequest.AllCashfreeCheckout,
    ) : Effect
}

private fun extractServerErrorMessage(e: HttpException): String? =
    runCatching {
            val raw = e.response()?.errorBody()?.string() ?: return@runCatching null
            val obj = Json.parseToJsonElement(raw).jsonObject
            val err = obj["error"]?.jsonObject ?: obj
            err["message"]?.jsonPrimitive?.contentOrNull?.takeIf {
                it.isNotBlank() && it.length <= 200
            }
        }
        .getOrNull()

fun errorText(e: Exception, write: Boolean): String =
    when {
        write && e is HttpException && e.code() == 408 ->
            "Outcome pending. Check your bookings before trying again."
        e is HttpException && e.code() == 429 ->
            extractServerErrorMessage(e) ?: "Too many requests. Wait a minute before trying again."
        e is HttpException && e.code() == 401 ->
            extractServerErrorMessage(e) ?: "Sign in again or check your credentials."
        e is HttpException && e.code() in 400..499 ->
            extractServerErrorMessage(e)
                ?: when (e.code()) {
                    409 -> "Availability changed. Check your bookings and refresh the seat map."
                    404 -> "We couldn’t find that record. Check the route or account."
                    else -> "Request declined. Check your details and availability."
                }
        write -> "Outcome pending. Check your bookings before trying again."
        e is IOException -> "Can’t reach AiBus. Check your connection and retry."
        e is HttpException && e.code() in 500..599 ->
            extractServerErrorMessage(e) ?: "Couldn’t load this information. Please try again."
        else -> "Couldn’t load this information. Please try again."
    }

@HiltViewModel
class TravelViewModel
@Inject
constructor(private val repo: Repository, private val saved: SavedStateHandle) : ViewModel() {
    private val current =
        MutableStateFlow(
            State(
                date =
                    saved
                        .get<String>("date")
                        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?.coerceAtLeast(today()) ?: today(),
                otpPhone = saved.get<String>("otpPhone"),
                otpRetryAt = saved.get<Long>("otpRetryAt") ?: 0L,
                initializing = true,
            )
        )
    val state = current.asStateFlow()
    private val events = Channel<Effect>(Channel.BUFFERED)
    val effects = events.receiveAsFlow()
    val theme = repo.theme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "System")
    private var work: Job? = null
    private var historyJob: Job? = null
    @Volatile private var historyGeneration: Long = 0L
    private var initJob: Job
    private val s
        get() = current.value

    private fun change(block: State.() -> State) = current.update(block)

    private fun runTask(
        write: Boolean = false,
        trackOutcome: Boolean = write,
        block: suspend () -> Unit,
    ) {
        if (s.writing) return
        work?.cancel()
        change { copy(busy = true, writing = write, message = null) }
        work =
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    block()
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    ensureActive()
                    if (s.signed && !repo.signedIn) change { State(recent = recent) }
                    val ambiguous =
                        trackOutcome && (e !is HttpException || e.code() >= 500 || e.code() == 408)
                    change {
                        copy(
                            message = if (write && !trackOutcome && e is IOException) "Could not verify your hold. Retry with the same seat and passenger details." else errorText(e, write),
                            uncertain = uncertain || ambiguous,
                            signed = repo.signedIn,
                        )
                    }
                } finally {
                    if (isActive) change { copy(busy = false, writing = false) }
                }
            }
    }

    init {
        initJob =
            viewModelScope.launch(Dispatchers.IO) {
                change { copy(busy = true) }
                try {
                    try {
                        repo.init()
                    } finally {
                        change { copy(initializing = false, signed = repo.signedIn) }
                    }
                    val recent = repo.recent()
                    change { copy(signed = repo.signedIn, recent = recent) }
                    val id = repo.recover()
                    if (id == null && repo.hasUnresolvedCheckout())
                        change { copy(uncertain = true) }
                    if (id != null) {
                        changeTrip(repo.trip(id))
                        open(Page.Ticket, true)
                    }
                } catch (_: Exception) {
                    change {
                        copy(
                            initializing = false,
                            signed = repo.signedIn,
                            uncertain = repo.hasUnresolvedCheckout(),
                        )
                    }
                } finally {
                    change { copy(busy = false) }
                }
            }
    }

    private fun open(p: Page, reset: Boolean = false) {
        events.trySend(Effect.Open(p, reset))
    }

    fun leave(clearCheckout: Boolean = false) {
        if (!s.writing) {
            work?.cancel()
            if (clearCheckout) held = null
            change {
                if (clearCheckout)
                    copy(
                        busy = false,
                        message = null,
                        quote = null,
                        hold = null,
                        selected = emptyList(),
                        riders = emptyMap(),
                        discount = null,
                    )
                else copy(busy = false, message = null, quote = null)
            }
        }
    }

    fun restoreRoute(route: String?) {
        val page = Page.fromRoute(route)
        when (page) {
            Page.Origin,
            Page.Destination -> if (s.cities.isEmpty()) cities("")
            Page.Personal -> if (s.signed && s.personal == null) profile()
            Page.Directory -> if (s.signed && !s.directoryLoaded) directory()
            Page.Trips -> if (s.trips.isEmpty()) history()
            Page.Ticket -> if (s.trip == null) details()
            else -> Unit
        }
    }

    fun go(p: Page) {
        if (s.writing) return
        leave()
        open(p)
        when (p) {
            Page.Destination,
            Page.Origin -> cities("")
            Page.Personal,
            Page.Account -> if (s.signed) profile()
            Page.Wallet -> if (s.signed) loadWallet()
            Page.Trips -> history()
            Page.Help -> if (s.trips.isEmpty()) history()
            Page.Directory,
            Page.Passengers -> runTask {
                if (p == Page.Passengers && s.phone.isEmpty() && s.email.isEmpty()) {
                    val savedContact = repo.savedContact()
                    currentCoroutineContext().ensureActive()
                    if (savedContact != null) change {
                        if (phone.isEmpty() && email.isEmpty())
                            copy(phone = savedContact.phone, email = savedContact.email, rememberContact = true)
                        else this
                    }
                }
                if (s.signed) {
                    val riders = repo.passengers()
                    currentCoroutineContext().ensureActive()
                    change { copy(savedRiders = riders, directoryLoaded = true) }
                }
            }
            else -> Unit
        }
    }

    suspend fun retryInterruptedCheckout() =
        withContext(Dispatchers.IO) {
            initJob.join()
            var attempt = 0
            while (isActive && s.uncertain && repo.hasUnresolvedCheckout()) {
                delay(if (attempt++ < 4) 3000L else 30000L)
                if (s.busy) continue
                try {
                    val id = repo.recover()
                    if (id != null) {
                        val latest = repo.trip(id)
                        ensureActive()
                        if (s.busy || !s.uncertain) return@withContext
                        changeTrip(latest)
                        change { copy(uncertain = false, message = null, hold = null) }
                        held = null
                        open(Page.Ticket, true)
                        return@withContext
                    }
                    if (!repo.hasUnresolvedCheckout())
                        change {
                            copy(uncertain = false, message = "Hold expired. Please search again.")
                        }
                } catch (_: Exception) {
                    ensureActive()
                }
            }
        }

    fun reconcile() = runTask {
        val id = repo.recover() ?: s.trip?.takeIf { s.hold == null }?.id
        if (id != null) {
            changeTrip(repo.trip(id))
            change { copy(uncertain = false) }
            open(Page.Ticket, true)
        } else {
            change {
                copy(
                    message =
                        "No linked booking yet. Allow the hold to expire before searching again."
                )
            }
        }
    }

    fun clear() = change { copy(message = null, quote = null) }

    fun mode(value: String) {
        viewModelScope.launch { repo.theme(value) }
    }

    fun cities(q: String, force: Boolean = false) = runTask {
        currentCoroutineContext().ensureActive()
        change { copy(cities = emptyList()) }
        if (q.isNotBlank()) delay(280)
        val list = repo.cities(q.trim(), force)
        currentCoroutineContext().ensureActive()
        change { copy(cities = list) }
    }

    fun choose(city: City, origin: Boolean) {
        leave()
        change { if (origin) copy(from = city) else copy(to = city) }
    }

    fun women(enabled: Boolean) = change { copy(women = enabled) }

    fun swap() = change { copy(from = to, to = from) }

    fun date(d: LocalDate) {
        saved["date"] = d.toString()
        change { copy(date = d) }
    }

    fun use(r: Route) {
        change { copy(from = r.from, to = r.to) }
    }

    fun search(navigate: Boolean = true) {
        if (!s.validRoute) return
        val r = s.route
        change { copy(buses = emptyList()) }
        if (navigate) open(Page.Results)
        runTask {
            val list = repo.search(r)
            val recent = repo.recent()
            currentCoroutineContext().ensureActive()
            change { copy(buses = list, recent = recent) }
        }
    }

    fun chart(b: Bus, navigate: Boolean = true) {
        val r = s.route
        change {
            copy(
                bus = b,
                chart = null,
                selected = emptyList(),
                pickup = null,
                drop = null,
                riders = emptyMap(),
                hold = null,
                coupon = preferredCode,
                discount = null,
                wallet = false,
            )
        }
        if (navigate) open(Page.Seats)
        runTask {
            val chart = repo.chart(r, b)
            currentCoroutineContext().ensureActive()
            change { if (bus == b) copy(chart = chart) else this }
        }
    }

    fun toggle(seat: Seat) = change {
        when {
            !seat.available -> this
            seat in selected -> copy(selected = selected - seat, discount = null)
            selected.size >= minOf(6, chart?.MaxAllowedSeats ?: 6) ->
                copy(message = "Seat limit reached for this bus.")
            else ->
                copy(
                    selected = selected + seat,
                    discount = null,
                    riders =
                        riders +
                            (seat.seat_no to
                                (riders[seat.seat_no]
                                    ?: Rider(
                                        gender =
                                            if (women && seat.restriction.isEmpty()) "F"
                                            else seat.restriction
                                    ))),
                )
        }
    }

    fun board(p: Pickup) = change { copy(pickup = p) }

    fun drop(d: Drop) = change { copy(drop = d) }

    fun rider(seat: Seat, r: Rider) = change { copy(riders = riders + (seat.seat_no to r)) }

    fun rememberContact(enabled: Boolean) {
        val account = s.signed
        change { copy(rememberContact = enabled) }
        if (!enabled) viewModelScope.launch(Dispatchers.IO) { repo.saveContact(null, account) }
    }

    fun contact(email: String = s.email, phone: String = s.phone) = change {
        copy(email = email.trim(), phone = phone)
    }

    fun setGst(enabled: Boolean, number: String = s.gstNumber, company: String = s.gstCompany) =
        change {
            copy(
                hasGst = enabled,
                gstNumber = number.uppercase().take(15),
                gstCompany = company.take(100),
            )
        }

    suspend fun loadPaymentOptions(amount: Double) {
        change { copy(paymentOptions = null) }
        if (amount < 1.0) return
        try {
            delay(250)
            val options = repo.paymentOptions(amount)
            currentCoroutineContext().ensureActive()
            if (options.environment == BuildConfig.CASHFREE_ENV && options.gateway == "CASHFREE")
                change { copy(paymentOptions = options) }
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            // The SDK still offers hosted checkout when discovery is unavailable.
        }
    }

    fun options(wallet: Boolean = s.wallet, coupon: String = s.coupon) = change {
        copy(
            wallet = wallet,
            coupon = coupon,
            discount = if (coupon == this.coupon) discount else null,
            preferredCode = if (coupon.isBlank()) "" else preferredCode,
        )
    }

    fun prefer(code: String) {
        change { copy(preferredCode = code, coupon = code, discount = null) }
        leave()
        open(Page.Home, reset = true)
    }

    fun applyOfferAndSearch(route: Route, code: String? = null) {
        saved["date"] = route.date
        change {
            copy(
                from = route.from,
                to = route.to,
                date = runCatching { LocalDate.parse(route.date) }.getOrDefault(date),
                preferredCode = code ?: preferredCode,
                coupon = code ?: coupon,
                discount = null,
            )
        }
        search(navigate = true)
    }

    fun bookDealBus(route: Route, bus: Bus, code: String? = null) {
        saved["date"] = route.date
        change {
            copy(
                from = route.from,
                to = route.to,
                date = runCatching { LocalDate.parse(route.date) }.getOrDefault(date),
                preferredCode = code ?: preferredCode,
            )
        }
        chart(bus, navigate = true)
    }

    fun applyOffer(code: String = s.coupon) {
        options(coupon = code)
        val snapshot = s
        val bus = snapshot.bus ?: return
        val fare =
            snapshot.hold?.totalFare
                ?: snapshot.selected.sumOf { it.total_fare.toBigDecimal() }.toDouble()
        runTask {
            try {
                val result = repo.validate(code, fare, snapshot.route, bus)
                currentCoroutineContext().ensureActive()
                change {
                    if (coupon == code && selected == snapshot.selected) copy(discount = result)
                    else this
                }
            } catch (e: HttpException) {
                if (e.code() !in listOf(400, 403, 404, 422)) throw e
                change {
                    copy(
                        message =
                            "Code unavailable for this fare or account. Check the offer terms or remove the code.",
                        discount = null,
                    )
                }
            }
        }
    }

    fun rebook(t: Trip) {
        val origin = t.fromCityId ?: return
        val destination = t.toCityId ?: return
        change { copy(from = City(origin, t.fromCityName), to = City(destination, t.toCityName)) }
        date(today())
        go(Page.Home)
    }

    private var held: Reservation? = null

    private var holdAttempt: Pair<HoldRequest, String>? = null

    fun reserve() {
        if (s.writing || s.uncertain || s.busy)
            return
        val r = s.reservation()
        val request = r.hold()
        val key =
            holdAttempt?.takeIf { it.first == request }?.second
                ?: java.util.UUID.randomUUID().toString()
        holdAttempt = request to key
        runTask(true, trackOutcome = false) {
            val h = repo.hold(r, key)
            holdAttempt = null
            held = r
            if (s.rememberContact) repo.saveContact(r.contact, s.signed)
            change {
                copy(hold = h, discount = discount?.takeIf { it.originalFare == h.totalFare })
            }
            open(Page.Review)
            if (s.signed && s.walletInfo == null) loadWallet()
            if (s.coupon.isNotBlank() && s.discount == null) {
                applyOffer(s.coupon)
            }
        }
    }

    fun checkout(method: PaymentMethodRequest = PaymentMethodRequest.AllCashfreeCheckout) {
        if (s.uncertain || s.writing) return
        if (s.busy || (s.coupon.isNotEmpty() && s.discount == null)) return
        val r = held?.copy(coupon = s.coupon, useWallet = s.wallet) ?: return
        val h = s.hold ?: return
        runTask(true) {
            val result =
                try {
                    repo.checkout(r, h, s.discount?.finalPayableAmount ?: h.totalFare)
                } catch (e: HttpException) {
                    if (r.coupon.isBlank() || e.code() !in listOf(400, 404, 409, 422)) throw e
                    change {
                        copy(
                            discount = null,
                            message =
                                "Checkout declined. Recheck your fare and offer before continuing.",
                        )
                    }
                    return@runTask
                }
            held = null
            historyJob?.cancel()
            historyGeneration++
            change {
                copy(
                    trip = result.booking,
                    resumableId =
                        result.booking.id.takeIf {
                            result.paymentIntent != null && result.booking.status == "PAYMENT_PENDING"
                        },
                    paymentOptions = null,
                    preferredCode = "",
                    coupon = "",
                    discount = null,
                    cached = false,
                    hold = null,
                    riders = emptyMap(),
                    phone = "",
                    email = "",
                    selected = emptyList(),
                    trips = emptyList(),
                )
            }
            open(Page.Ticket, true)
            if (result.booking.status == "PAYMENT_PENDING")
                result.paymentIntent?.let { events.send(Effect.Pay(it, method)) }
        }
    }

    fun startHeldPayment(method: PaymentMethodRequest = PaymentMethodRequest.AllCashfreeCheckout) {
        val current = s.trip ?: return
        if (s.busy || s.cached || current.status != "HELD" || current.payments.isNotEmpty()) return
        runTask(write = true) {
            val fresh = repo.trip(current.id)
            changeTrip(fresh)
            if (fresh.status != "HELD" || fresh.payments.isNotEmpty()) return@runTask
            val order = repo.startHeldPayment(fresh)
            val updated = repo.trip(current.id)
            changeTrip(updated)
            if (updated.status == "PAYMENT_PENDING") {
                order.validateFor(updated, BuildConfig.CASHFREE_ENV)
                events.send(Effect.Pay(order, method))
            }
        }
    }

    fun qrLoadingStarted(bookingId: String, orderId: String, amount: Double) {
        change {
            copy(
                upiQr =
                    ActiveUpiQrState(
                        bookingId = bookingId,
                        orderId = orderId,
                        amount = amount,
                        loading = true,
                    )
            )
        }
    }

    fun onQrReady(orderId: String, base64Qr: String) {
        val targetBookingId = s.upiQr?.bookingId ?: s.trip?.id ?: return
        val amount =
            s.upiQr?.amount
                ?: s.trip?.totalFare?.content?.toDoubleOrNull()?.let {
                    it - (s.trip?.walletAmount?.content?.toDoubleOrNull() ?: 0.0)
                }
                ?: return
        change {
            copy(
                upiQr =
                    ActiveUpiQrState(
                        bookingId = targetBookingId,
                        orderId = orderId,
                        amount = amount,
                        qrData = base64Qr,
                        loading = false,
                        error = null,
                    )
            )
        }
    }

    fun qrFetchFailed(orderId: String, errorMessage: String? = null, errorCode: String? = null) {
        val targetBookingId = s.upiQr?.bookingId ?: s.trip?.id ?: return
        val amount = s.upiQr?.amount ?: s.trip?.totalFare?.content?.toDoubleOrNull() ?: 0.0
        val cleanMsg =
            when {
                errorMessage?.contains("trusted source", ignoreCase = true) == true ||
                    errorMessage?.contains("play store", ignoreCase = true) == true ->
                    "Cashfree requires Play Store verification for SDK QR. Use Cashfree Checkout or server QR retry."
                !errorMessage.isNullOrBlank() && errorMessage.length <= 160 -> errorMessage.trim()
                !errorCode.isNullOrBlank() -> "UPI QR unavailable ($errorCode). Try Cashfree Checkout."
                else -> "Could not load UPI QR code. Try Cashfree Checkout."
            }
        change {
            copy(
                upiQr =
                    ActiveUpiQrState(
                        bookingId = targetBookingId,
                        orderId = orderId,
                        amount = amount,
                        loading = false,
                        error = cleanMsg,
                    )
            )
        }
    }

    fun fetchBackendQr(bookingId: String, payload: Payment) {
        val initialAmount = payload.amount ?: 0.0
        qrLoadingStarted(bookingId, payload.gatewayOrderId, initialAmount)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = repo.createDynamicQr(bookingId, payload.merchantTxnId, payload.gatewayOrderId)
                change {
                    if (upiQr?.orderId != payload.gatewayOrderId) this
                    else
                        copy(
                            upiQr =
                                ActiveUpiQrState(
                                    bookingId = bookingId,
                                    orderId = res.gatewayOrderId,
                                    amount = res.amount,
                                    qrData = res.qrCode,
                                    expiresAt = res.expiresAt,
                                    loading = false,
                                )
                        )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                qrFetchFailed(payload.gatewayOrderId, errorText(e, true))
            }
        }
    }

    fun dismissQr() {
        val active = s.upiQr ?: return
        change { copy(upiQr = null) }
        viewModelScope.launch(Dispatchers.IO) {
        try {
            repo.verify(active.bookingId)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            // Best-effort verify before fetching fresh booking state on sheet dismiss.
        }
        val latest = runCatching { repo.trip(active.bookingId) }.getOrNull() ?: return@launch
            if (s.trip?.id == active.bookingId) changeTrip(latest)
        }
    }

    fun verifyQrNow() {
        val active = s.upiQr ?: return
        runTask(write = true) {
            repo.verify(active.bookingId)
            val latest = repo.trip(active.bookingId)
            changeTrip(latest)
            if (latest.status == "PAYMENT_PENDING") {
                change {
                    copy(
                        message = "Waiting for UPI confirmation. If you already paid, check again in a moment."
                    )
                }
            }
        }
    }

    fun resumePayment(method: PaymentMethodRequest = PaymentMethodRequest.AllCashfreeCheckout) =
        runTask(write = true) {
            val p = repo.pending()?.takeIf { it.bookingId == s.trip?.id } ?: return@runTask
            repo.verify(p.bookingId)
            val latest = repo.trip(p.bookingId)
            changeTrip(latest)
            if (latest.status == "PAYMENT_PENDING" && s.resumableId == latest.id) {
                try {
                    val order = repo.resume(p)
                    order.validateFor(latest, BuildConfig.CASHFREE_ENV)
                    events.send(Effect.Pay(order, method))
                } catch (e: HttpException) {
                    if (e.code() == 409 && method == PaymentMethodRequest.UpiQrCode) {
                        val qr = repo.createDynamicQr(p.bookingId, p.merchantTxnId, p.orderId)
                        change {
                            copy(
                                upiQr =
                                    ActiveUpiQrState(
                                        bookingId = p.bookingId,
                                        orderId = qr.gatewayOrderId,
                                        amount = qr.amount,
                                        qrData = qr.qrCode,
                                        expiresAt = qr.expiresAt,
                                        loading = false,
                                    )
                            )
                        }
                    } else {
                        throw e
                    }
                }
            }
        }

    // Refresh only unresolved rows. Keep the cursor and scroll position on paginated history.
    suspend fun watchHistory() =
        withContext(Dispatchers.IO) {
            var cursor = 0
            while (isActive) {
                delay(8000 + kotlin.random.Random.nextLong(2000))
                if (s.busy || s.tripsLoading || s.refreshingTrips || historyJob?.isActive == true) continue
                val unresolved = s.trips.filter { it.needsUpdates }
                if (unresolved.isEmpty()) return@withContext
                val row = unresolved[cursor++ % unresolved.size]
                val gen = historyGeneration
                try {
                    val latest = repo.trip(row.id)
                    ensureActive()
                    if (gen != historyGeneration) continue
                    change {
                        if (busy || refreshingTrips || trips.none { it.id == row.id }) this
                        else
                            copy(
                                trips =
                                    trips
                                        .map { if (it.id == row.id) latest else it }
                                        .filter { filter.accepts(it) }
                            )
                    }
                } catch (_: Exception) {
                    ensureActive()
                }
            }
        }

    suspend fun watchTicket(initial: Trip) =
        withContext(Dispatchers.IO) {
            val signals = Channel<Unit>(Channel.CONFLATED)
            val stream =
                if (initial.awaitingOperator || initial.status == "PAYMENT_PENDING")
                    repo.listen(initial.id, initial.status) { signals.trySend(Unit) }
                else null
            try {
                var attempt = 0
                while (isActive && s.trip == initial && (initial.needsUpdates || s.uncertain)) {
                    val interval =
                        when (attempt) {
                            0 -> 800L
                            in 1..4 -> 2500L
                            in 5..9 -> 6000L
                            else -> 30000L
                        }
                    withTimeoutOrNull(interval + kotlin.random.Random.nextLong(350)) {
                        signals.receive()
                    }
                    if (s.busy || s.quote != null || s.trip?.id != initial.id) continue
                    try {
                        if (
                            (attempt < 6 || attempt % 3 == 0) &&
                                s.trip?.status == "PAYMENT_PENDING"
                        ) {
                            try {
                                repo.verify(initial.id)
                            } catch (_: Exception) {
                                ensureActive()
                            }
                        }
                        val latest = repo.trip(initial.id)
                        val result =
                            if (latest.status == "CONFIRMED" && latest.missingCodes) {
                                try {
                                    repo.ticket(initial.id)
                                } catch (_: Exception) {
                                    ensureActive()
                                    latest
                                }
                            } else latest
                        ensureActive()
                        if (!s.busy && s.trip == initial && s.quote == null) {
                            changeTrip(result)
                            if (!result.needsUpdates) change { copy(message = null) }
                        }
                    } catch (_: Exception) {
                        ensureActive()
                        if (attempt == 4 && !s.busy && s.trip == initial)
                            change {
                                copy(message = "Connection interrupted. Retrying booking updates…")
                            }
                    }
                    attempt++
                }
            } finally {
                stream?.cancel()
                signals.close()
            }
        }

    fun paymentLaunchFailed(orderId: String, reason: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            initJob.join()
            val pending = repo.pending()?.takeIf { it.orderId == orderId } ?: return@launch
            val id = pending.bookingId
            val detail =
                reason?.trim()?.takeIf { it.isNotBlank() && it.length <= 160 }
                    ?: "Could not open Cashfree checkout. Tap Resume original payment to try again."
            val latest = runCatching { repo.trip(id) }.getOrNull()
            ensureActive()
            if (s.trip?.id != id) return@launch
            if (latest != null) changeTrip(latest)
            change { if (trip?.status == "PAYMENT_PENDING") copy(message = detail) else this }
        }
    }

    private val handlingCallback = java.util.concurrent.atomic.AtomicBoolean()

    fun paymentResult(
        orderId: String?,
        interrupted: Boolean,
        errorMessage: String? = null,
        errorCode: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            initJob.join()
            val cleanOrder = PaymentReturn.sanitizeOrderId(orderId) ?: return@launch
            val pending =
                repo.pending()?.takeIf { it.orderId == cleanOrder }
                    ?: return@launch
            if (!handlingCallback.compareAndSet(false, true)) return@launch
            try {
                reconcileCallback(pending.bookingId, interrupted, errorMessage, errorCode)
            } finally {
                handlingCallback.set(false)
            }
        }
    }

    private suspend fun reconcileCallback(
        id: String, interrupted: Boolean, errorMessage: String?, errorCode: String?,
    ) {
        var waited = 0
        while (s.writing && waited < 20) {
            delay(100)
            waited++
        }
        if (s.writing || repo.pending()?.bookingId != id) return
        change { copy(busy = true, writing = true, message = null) }
        try {
            // SDK callbacks are hints. Only the server can decide whether money moved.
            try {
                repo.verify(id)
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
            }
            val latest = repo.trip(id)
            if (s.trip == null || s.trip?.id == id) changeTrip(latest)
            if ((s.trip == null || s.trip?.id == id) &&
                latest.status == "PAYMENT_PENDING" &&
                interrupted
            ) {
                val userDropped =
                    errorCode.equals("payment_aborted", ignoreCase = true) ||
                        errorCode.equals("action_cancelled", ignoreCase = true) ||
                        errorMessage?.contains("abort", ignoreCase = true) == true ||
                        errorMessage?.contains("cancel", ignoreCase = true) == true
                val untrustedInstallSource =
                    errorMessage?.contains("trusted source", ignoreCase = true) == true ||
                        errorMessage?.contains("whitelisted app store", ignoreCase = true) == true ||
                        errorMessage?.contains("play store", ignoreCase = true) == true
                val hint =
                    when {
                        userDropped -> "Checkout closed before completion. Tap Resume original payment or check status."
                        untrustedInstallSource ->
                            "Cashfree could not verify this installation. Update AiBus through Google Play and check payment status."
                        errorCode.equals("payment_failed", ignoreCase = true) ->
                            "Payment attempt failed. Check status before retrying the original order."
                        else -> "Checkout interrupted. Tap Resume original payment or check status."
                    }
                change { copy(message = hint) }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            change {
                copy(message = errorText(e, true), uncertain = true, signed = repo.signedIn)
            }
        } finally {
            change { copy(busy = false, writing = false, refreshingTrips = false) }
        }
    }

    suspend fun refreshBalance() =
        withContext(Dispatchers.IO) {
            if (!s.signed) return@withContext
            try {
                val value = repo.profile()["walletBalance"]?.jsonPrimitive?.contentOrNull
                ensureActive()
                change { if (signed) copy(balance = value) else this }
            } catch (_: Exception) {
                ensureActive()
                change { copy(balance = null) }
            }
        }

    private suspend fun loadProfile() {
        val data = repo.profile()
        change {
            copy(personal = data, balance = data["walletBalance"]?.jsonPrimitive?.contentOrNull)
        }
    }

    private fun accountWrite(block: suspend () -> Unit) {
        if (!s.signed || s.busy) return
        runTask(true) {
            try {
                block()
                change { copy(formVersion = formVersion + 1) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                change {
                    copy(
                        message =
                            when {
                                e is HttpException && e.code() in listOf(400, 422) ->
                                    "Check the name, date and contact details."
                                e is HttpException && e.code() == 401 -> "Please sign in again."
                                else ->
                                    "Could not verify the change. Refresh your account before retrying."
                            }
                    )
                }
            }
        }
    }

    fun updatePersonal(data: JsonObject) = accountWrite {
        val updated = repo.updateProfile(data)
        change { copy(personal = updated) }
    }

    fun writePassenger(id: String?, data: JsonObject, key: String) = accountWrite {
        val updated = repo.writePassenger(id, data, key)
        change {
            copy(
                savedRiders =
                    if (id == null) (savedRiders + updated).distinctBy { it.id }
                    else savedRiders.map { if (it.id == id) updated else it }
            )
        }
    }

    fun removePassenger(id: String) = accountWrite {
        repo.removePassenger(id)
        change { copy(savedRiders = savedRiders.filterNot { it.id == id }) }
    }

    suspend fun fetchPdf(id: String, file: java.io.File) {
        check(s.trip?.id == id && !s.cached)
        repo.pdf(id, file)
    }

    fun directory() = runTask {
        val items = repo.passengers()
        change { copy(savedRiders = items, directoryLoaded = true) }
    }

    private val passengerKeys = java.util.concurrent.ConcurrentHashMap<Rider, String>()

    fun save(r: Rider) = runTask {
        val key = passengerKeys.getOrPut(r) { java.util.UUID.randomUUID().toString() }
        val rider = repo.savePassenger(r.name.trim(), r.gender, r.age.toInt(), key)
        change { copy(savedRiders = (savedRiders + rider).distinctBy { it.id }) }
    }

    fun profile() = runTask { loadProfile() }

    fun loadWallet() {
        if (!s.signed) return
        viewModelScope.launch(Dispatchers.IO) {
            change { copy(walletLoading = true, message = null) }
            try {
                val info = repo.wallet()
                ensureActive()
                change {
                    copy(
                        walletInfo = info,
                        balance = java.math.BigDecimal.valueOf(info.walletBalance)
                            .stripTrailingZeros()
                            .toPlainString(),
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                ensureActive()
                change { copy(message = errorText(e, false)) }
            } finally {
                change { copy(walletLoading = false) }
            }
        }
    }

    fun send(phone: String, appHash: String? = null) = runTask {
        val result = repo.send(phone, appHash)
        val cooldown = result["resendCooldownSeconds"]?.jsonPrimitive?.intOrNull ?: 30
        val retryAt = android.os.SystemClock.elapsedRealtime() + cooldown.coerceIn(0, 3600) * 1000L
        saved["otpRetryAt"] = retryAt
        saved["otpPhone"] = phone
        change {
            copy(
                otpPhone = phone,
                otpRetryAt = retryAt,
                testCode =
                    if (BuildConfig.DEBUG) result["debugOtp"]?.jsonPrimitive?.contentOrNull
                    else null,
            )
        }
    }

    fun editPhone() {
        saved.remove<Long>("otpRetryAt")
        saved.remove<String>("otpPhone")
        change { copy(otpPhone = null, otpRetryAt = 0L, testCode = null, message = null) }
    }

    fun login(id: String, secret: String, otp: Boolean) = runTask {
        repo.login(id, secret, otp)
        historyJob?.cancel()
        historyGeneration++
        saved.remove<Long>("otpRetryAt")
        saved.remove<String>("otpPhone")
        change {
            copy(
                signed = true,
                phone = "", email = "", rememberContact = false,
                otpPhone = null,
                otpRetryAt = 0L,
                testCode = null,
                trips = emptyList(),
                trip = null,
            )
        }
        loadProfile()
    }

    fun logout() = runTask {
        historyJob?.cancel()
        historyGeneration++
        holdAttempt = null
        passengerKeys.clear()
        held = null
        try {
            repo.logout()
        } finally {
            change { State(recent = recent) }
        }
    }

    fun refreshTrips() {
        history(more = false, filter = s.filter, refreshing = true, query = s.tripsQuery)
    }

    fun searchTrips(query: String) {
        val cleaned = query.take(80)
        if (cleaned == s.tripsQuery) return
        history(more = false, filter = s.filter, refreshing = false, query = cleaned)
    }

    fun history(
        more: Boolean = false,
        filter: TripFilter = s.filter,
        refreshing: Boolean = false,
        query: String = s.tripsQuery,
    ) {
        if (s.writing) return
        if (more && (historyJob?.isActive == true || s.cursor == null)) return
        if (!more) {
            historyJob?.cancel()
        }
        val reqGen = ++historyGeneration
        val pageCursor = if (more) s.cursor else null
        change {
            copy(
                tripsLoading = true,
                refreshingTrips = refreshing,
                tripsQuery = query,
                message = null,
            )
        }
        historyJob =
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    if (!more && query.isBlank() && (filter != s.filter || s.trips.isEmpty())) {
                        val cached = repo.cachedTrips().filter { filter.accepts(it) }
                        ensureActive()
                        if (reqGen == historyGeneration) {
                            change {
                                copy(
                                    trips = cached,
                                    filter = filter,
                                    historyCached = cached.isNotEmpty(),
                                    cursor = null,
                                )
                            }
                        }
                    } else if (!more) {
                        change { copy(filter = filter, cursor = null) }
                    }
                    val result = repo.history(pageCursor, filter, query)
                    ensureActive()
                    if (reqGen == historyGeneration) {
                        change {
                            copy(
                                trips =
                                    if (more) (trips + result.items).distinctBy { it.id }
                                    else result.items,
                                cursor = result.nextCursor,
                                historyCached = false,
                                message = null,
                            )
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    ensureActive()
                    if (s.signed && !repo.signedIn) {
                        change { State(recent = recent) }
                    } else if (reqGen == historyGeneration) {
                        change {
                            copy(
                                message = errorText(e, false),
                                signed = repo.signedIn,
                            )
                        }
                    }
                } finally {
                    if (reqGen == historyGeneration) {
                        change { copy(tripsLoading = false, refreshingTrips = false) }
                    }
                }
            }
    }

    private fun changeTrip(item: Trip, live: Boolean = true) {
        val resumable = if (live && item.status == "PAYMENT_PENDING") {
            repo.pending()?.takeIf { pending ->
                pending.bookingId == item.id && item.payments.any {
                    it.status == "PENDING" && it.gateway == "CASHFREE" &&
                        it.merchantTxnId == pending.merchantTxnId && it.gatewayOrderId == pending.orderId
                }
            }?.bookingId
        } else null
        change {
            copy(
                trip = item,
                resumableId = resumable,
                cached = !live,
                quote = null,
                upiQr =
                    if (item.status == "PAYMENT_PENDING" && upiQr?.bookingId == item.id) upiQr
                    else null,
                uncertain =
                    if (
                        resumable != null || item.status in
                            listOf(
                                "CONFIRMED",
                                "CANCELLED",
                                "REFUNDED",
                                "HOLD_EXPIRED",
                                "BOOKING_FAILED",
                                "PAYMENT_FAILED",
                            )
                    )
                        false
                    else uncertain,
                trips =
                    trips.map { if (it.id == item.id) item else it }.filter { filter.accepts(it) },
            )
        }
    }

    fun requests() = runTask {
        val rows = repo.requests()
        change { copy(requests = rows, thread = null, receipt = null) }
    }

    fun request(id: String) = runTask {
        val detail = repo.request(id)
        change { copy(thread = detail, receipt = null) }
    }

    fun closeRequest() = change { copy(thread = null, receipt = null) }

    fun contactSupport(category: String, description: String, email: String) {
        if (s.busy) return
        val detail = s.thread
        runTask(write = true, trackOutcome = false) {
            try {
                if (detail == null) {
                    val created = repo.createRequest(category, description, email)
                    change { copy(receipt = created.ticketNumber,
                        requests = if (signed) listOf(created) + requests else emptyList()) }
                } else {
                    val reply = repo.reply(detail.id, description)
                    change { copy(thread = detail.copy(replies = detail.replies + reply, status = "OPEN")) }
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                change { copy(message = if (e is IOException)
                    "Delivery is uncertain. Check your requests before sending again."
                    else errorText(e, false), signed = repo.signedIn) }
            }
        }
    }

    fun lookup(number: String, contact: String = "") = runTask {
        val result = repo.lookup(number.trim(), contact.trim())
        currentCoroutineContext().ensureActive()
        changeTrip(result)
        open(Page.Ticket)
    }

    fun details(item: Trip? = null) {
        if (item != null) {
            changeTrip(item, false)
            open(Page.Ticket)
        }
        runTask {
            val id = s.trip?.id ?: repo.recover() ?: return@runTask
            if (repo.pending()?.bookingId == id) {
                try {
                    repo.verify(id)
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                }
            }
            val fresh = repo.trip(id)
            currentCoroutineContext().ensureActive()
            changeTrip(fresh)
            if (fresh.missingCodes &&
                fresh.status in
                    listOf("CONFIRMED", "CANCELLED", "REFUNDED", "CANCELLATION_REQUESTED")
            ) {
                try {
                    changeTrip(repo.ticket(id))
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    if (fresh.providerTicketNo == null)
                        change {
                            copy(message = "Ticket details are pending. Checking automatically…")
                        }
                }
            }
        }
    }

    fun quote() {
        val id = s.trip?.id ?: return
        runTask {
            val q = repo.quote(id)
            change { copy(quote = q) }
        }
    }

    fun cancel(refundToWallet: Boolean = false) {
        if (s.quote?.IsCancellable != true || s.uncertain) return
        val id = s.trip?.id ?: return
        clear()
        runTask(true) {
            repo.cancel(id, refundToWallet = refundToWallet)
            changeTrip(repo.trip(id))
        }
    }
}
