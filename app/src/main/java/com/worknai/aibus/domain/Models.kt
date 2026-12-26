package com.worknai.aibus.domain

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

fun today(): LocalDate = LocalDate.now(ZoneId.of("Asia/Kolkata"))

@Serializable data class City(val providerCityId: Int, val name: String, val State: String = "")

@Serializable
data class Route(val from: City, val to: City, val date: String) {
    val title
        get() = "${from.name} → ${to.name}"
}

@Serializable
data class Bus(
    val RouteBusId: Int,
    val CompanyName: String,
    val BusTypeName: String,
    val TripId: String,
    val DepartureTime: String,
    val ArrivalTime: String,
    val Duration: String = "",
    val AvailableSeats: Int,
    val TotalFare: Double,
    val BaseFare: Double = 0.0,
    val ServiceTax: Double = 0.0,
    val TotalSeats: Int = 0,
    val IsGPS: Boolean = false,
    val IsPremium: Boolean = false,
    val NonRefundable: Boolean = false,
    val MTicket: Boolean = false,
    val HasDiscount: Boolean = false,
    val DiscountPct: Double? = null,
    val DiscountAmt: Double? = null,
    val Amenities: List<String> = emptyList(),
    val UniqFares: List<Double> = emptyList(),
    val BoardingPoints: List<Pickup> = emptyList(),
    val DroppingPoints: List<Drop> = emptyList(),
    val CancellationPolicy: JsonElement? = null,
    val IsAC: Boolean = false,
    val IsSleeper: Boolean = false,
    val IsBookingOpen: Boolean = true,
    val Rating: JsonElement? = null,
) {
    val displayFare: Double
        get() = BaseFare.takeIf { it > 0.0 } ?: TotalFare

    val taxAmount: Double
        get() = ServiceTax.takeIf { it > 0.0 } ?: (TotalFare - displayFare).coerceAtLeast(0.0)

    val ratingScore: Double?
        get() = (Rating as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 && it <= 5 }

    val ratingLabel: String?
        get() = ratingScore?.let { "★  " + String.format(java.util.Locale.ROOT, "%.1f", it) }
}

@Serializable data class Results(val results: List<Bus>)

@Serializable
data class Seat(
    val seat_no: String,
    val seat_type: Int,
    val seat_status: Int,
    val row: Int,
    val column: Int,
    val deck: Int,
    val width: Int = 1,
    val length: Int = 1,
    val total_fare: Double = 0.0,
    val base_fare: Double = 0.0,
) {
    val restriction
        get() =
            when (seat_status) {
                2 -> "M"
                3 -> "F"
                else -> ""
            }

    val available
        get() = seat_status in 1..3 && total_fare > 0

    val isSleeper
        get() = seat_type == 2 || length > 1

    val isBookedMale
        get() = seat_status == -2

    val isBookedFemale
        get() = seat_status == -3

    val displayBaseFare: Double
        get() = base_fare.takeIf { it > 0.0 } ?: total_fare

    val seatTax: Double
        get() = (total_fare - displayBaseFare).coerceAtLeast(0.0)
}

@Serializable
data class Pickup(
    val PickupCode: String,
    val PickupName: String,
    val PickupTime: String,
    val Address: String = "",
    val Landmark: String? = null,
    val Contact: String? = null,
)

@Serializable
data class Drop(
    val DropoffCode: String,
    val DropoffName: String,
    val DropoffTime: String,
    val Address: String = "",
    val Landmark: String? = null,
    val Contact: String? = null,
)

@Serializable
data class Chart(
    val Layout: List<Seat>,
    val BoardingPoints: List<Pickup>,
    val DroppingPoints: List<Drop>,
    val MaxAllowedSeats: Int = 6,
    val TotalSeats: Int = 0,
    val UniqFares: List<Double> = emptyList(),
    val NonRefundable: Boolean = false,
    val SuretyScore: Double? = null,
    val CancellationPolicy: JsonElement? = null,
) {
    val baseFareTiers: List<Double>
        get() =
            Layout.filter { it.available }
                .map { it.displayBaseFare }
                .distinct()
                .sorted()
                .ifEmpty { UniqFares.distinct().sorted() }
}

@Serializable
data class Passenger(
    val seatNo: String,
    val seatTypeId: Int,
    val fare: Double,
    val name: String,
    val age: Int,
    val gender: String,
    val isAcSeat: Boolean,
)

@Serializable
data class Contact(
    val customerName: String,
    val email: String,
    val phone: String,
    val mobile: String = phone,
)

@Serializable
data class HoldRequest(
    val fromCityId: Int,
    val toCityId: Int,
    val journeyDate: String,
    val busId: Int,
    val pickupId: String,
    val dropoffId: String,
    val contactInfo: Contact,
    val passengers: List<Passenger>,
)

@Serializable data class Hold(val id: String, val totalFare: Double, val expiresAt: String)

@Serializable
data class Reservation(
    val route: Route,
    val bus: Bus,
    val pickup: Pickup,
    val drop: Drop,
    val seats: List<Seat>,
    val contact: Contact,
    val passengers: List<Passenger>,
    val useWallet: Boolean,
    val coupon: String,
) {
    fun hold() =
        HoldRequest(
            route.from.providerCityId,
            route.to.providerCityId,
            route.date,
            bus.RouteBusId,
            pickup.PickupCode,
            drop.DropoffCode,
            contact,
            passengers,
        )

    fun checkout(h: Hold, expectedPayable: Double = h.totalFare) = buildJsonObject {
        put("expectedPayable", expectedPayable)
        put("holdId", h.id)
        put("fromCityId", route.from.providerCityId)
        put("toCityId", route.to.providerCityId)
        put("fromCityName", route.from.name)
        put("toCityName", route.to.name)
        put("journeyDate", route.date)
        put("busId", bus.RouteBusId)
        put("tripId", bus.TripId)
        put("operatorName", bus.CompanyName)
        put("busType", bus.BusTypeName)
        put("pickupCode", pickup.PickupCode)
        put("pickupLocation", pickup.PickupName)
        put("pickupTime", pickup.PickupTime)
        put("dropoffCode", drop.DropoffCode)
        put("dropoffLocation", drop.DropoffName)
        put("dropoffTime", drop.DropoffTime)
        put("totalFare", h.totalFare)
        put("baseFare", seats.sumOf { it.base_fare })
        put("contactName", contact.customerName)
        put("contactEmail", contact.email)
        put("contactPhone", contact.phone)
        put("passengers", Json.encodeToJsonElement(passengers))
        put("useWallet", useWallet)
        if (coupon.isNotBlank()) put("couponCode", coupon)
        put("gateway", "CASHFREE")
    }
}

@Serializable data class Tokens(val accessToken: String, val refreshToken: String)

@Serializable data class Login(val tokens: Tokens)

@Serializable
data class Refund(
    val status: String,
    val amount: JsonPrimitive,
    val destination: String? = null,
    val id: String = "",
    val gatewayRefundId: String? = null,
    val createdAt: String? = null,
    val completedAt: String? = null,
)

@Serializable
data class CancellationSummary(
    val id: String = "",
    val status: String = "",
    val seatNos: List<String> = emptyList(),
    val refundAmount: JsonPrimitive? = null,
    val chargeAmt: JsonPrimitive? = null,
    val createdAt: String? = null,
)

@Serializable data class BookedSeat(val seatNo: String)

@Serializable
data class OrderSummary(
    val gateway: String,
    val status: String,
    val merchantTxnId: String = "",
    val gatewayOrderId: String? = null,
)

@Serializable
data class Trip(
    val id: String,
    val bookingNumber: String,
    val status: String,
    val fromCityName: String,
    val toCityName: String,
    val journeyDate: String,
    val operatorName: String,
    val totalFare: JsonPrimitive,
    val providerPnrNo: String? = null,
    val providerTicketNo: String? = null,
    val pickupLocation: String,
    val dropoffLocation: String,
    val pickupTime: String,
    val dropoffTime: String,
    val seats: List<BookedSeat> = emptyList(),
    val fromCityId: Int? = null,
    val toCityId: Int? = null,
    val cancelledAt: String? = null,
    val discountAmount: JsonPrimitive? = null,
    val walletAmount: JsonPrimitive? = null,
    val passengers: List<ManifestRider> = emptyList(),
    val busType: String = "",
    val refunds: List<Refund> = emptyList(),
    val payments: List<OrderSummary> = emptyList(),
    val pickupSnapshot: JsonObject? = null,
    val confirmedAt: String? = null,
    val createdAt: String? = null,
    val baseFare: JsonPrimitive? = null,
    val serviceTax: JsonPrimitive? = null,
    val couponCode: String? = null,
    val cancellations: List<CancellationSummary> = emptyList(),
    val cancellationPolicy: JsonElement? = null,
) {
    val title
        get() = "$fromCityName → $toCityName"

    val passengerCount: Int
        get() = passengers.size.takeIf { it > 0 } ?: seats.size.coerceAtLeast(1)

    val isCancelled: Boolean
        get() = cancelledAt != null || status == "CANCELLED"

    val isFailed: Boolean
        get() = !isCancelled && status in setOf("PAYMENT_FAILED", "BOOKING_FAILED", "HOLD_EXPIRED", "REFUNDED")

    fun isCompleted(day: LocalDate = today()): Boolean =
        !isCancelled && status == "CONFIRMED" && journeyDate.take(10) < day.toString()

    fun pickupLocalDateTime(): java.time.LocalDateTime? = parseTripEndpoint(pickupTime, journeyDate)

    fun dropoffLocalDateTime(): java.time.LocalDateTime? {
        val dep = pickupLocalDateTime()
        val parsed = parseTripEndpoint(dropoffTime, journeyDate) ?: return null
        return if (dep != null && dropoffTime.length <= 8 && parsed.isBefore(dep)) {
            parsed.plusDays(1)
        } else parsed
    }

    fun durationLabel(): String? {
        val dep = pickupLocalDateTime() ?: return null
        val arr = dropoffLocalDateTime() ?: return null
        val mins = java.time.Duration.between(dep, arr).toMinutes()
        if (mins <= 0) return null
        return "${mins / 60}h ${mins % 60}m"
    }

    fun pickupEpochMillis(): Long? =
        pickupLocalDateTime()?.atZone(ZoneId.of("Asia/Kolkata"))?.toInstant()?.toEpochMilli()

    fun dropoffEpochMillis(): Long? =
        dropoffLocalDateTime()?.atZone(ZoneId.of("Asia/Kolkata"))?.toInstant()?.toEpochMilli()
}

private fun parseTripEndpoint(raw: String, fallbackDate: String): java.time.LocalDateTime? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.length >= 16) {
        val full =
            runCatching {
                java.time.LocalDateTime.parse(trimmed.take(16).replace(' ', 'T'))
            }.getOrNull()
        if (full != null) return full
    }
    val clock = trimmed.substringAfter('T').substringAfter(' ').take(5)
    val datePart = fallbackDate.take(10)
    return runCatching {
        java.time.LocalDateTime.parse("${datePart}T${clock}")
    }.getOrNull()
}

@Serializable data class History(val items: List<Trip>, val nextCursor: String? = null)

@Serializable
data class WalletTransaction(
    val id: String,
    val type: String,
    val amount: Double,
    val balanceAfter: Double,
    val referenceType: String? = null,
    val referenceId: String? = null,
    val description: String = "",
    val createdAt: String = "",
)

@Serializable
data class WalletInfo(
    val walletBalance: Double = 0.0,
    val transactions: List<WalletTransaction> = emptyList(),
)

@Serializable
data class PaymentOptionChoice(
    val category: String,
    val code: String,
    val displayName: String,
    val nick: String? = null,
    val group: String? = null,
)

@Serializable
data class PaymentOptionsResult(
    val gateway: String = "CASHFREE",
    val environment: String = "sandbox",
    val source: String = "catalog",
    val enabledModes: List<String> = emptyList(),
    val upi: List<PaymentOptionChoice> = emptyList(),
    val cards: List<PaymentOptionChoice> = emptyList(),
    val netbanking: List<PaymentOptionChoice> = emptyList(),
    val wallets: List<PaymentOptionChoice> = emptyList(),
    val payLater: List<PaymentOptionChoice> = emptyList(),
    val emi: List<PaymentOptionChoice> = emptyList(),
)

enum class PaymentMethodRequest { AllCashfreeCheckout, UpiIntentChooser, UpiQrCode }

@Serializable
data class DynamicQrResponse(
    val kind: String = "booking",
    val gateway: String = "CASHFREE",
    val bookingId: String? = null,
    val paymentId: String? = null,
    val merchantTxnId: String,
    val gatewayOrderId: String,
    val cfPaymentId: String? = null,
    val qrCode: String,
    val channel: String = "qrcode",
    val paymentUrl: String? = null,
    val amount: Double,
    val currency: String = "INR",
    val expiresAt: String? = null,
)

data class ActiveUpiQrState(
    val bookingId: String,
    val orderId: String,
    val amount: Double,
    val qrData: String? = null,
    val expiresAt: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class FareBreakdown(
    val baseFare: Double,
    val taxAmount: Double,
    val totalBeforeAdjustments: Double,
    val couponDiscount: Double,
    val afterCoupon: Double,
    val walletApplied: Double,
    val finalPayable: Double,
)

fun roundRupees(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

fun computeFareBreakdown(
    selected: List<Seat>,
    hold: Hold?,
    discount: Discount?,
    useWallet: Boolean,
    walletBalance: Double,
): FareBreakdown {
    val seatBase = roundRupees(selected.sumOf { it.displayBaseFare })
    val seatTotal = roundRupees(selected.sumOf { it.total_fare })
    val totalRaw = roundRupees(hold?.totalFare ?: seatTotal)
    val tax = roundRupees((totalRaw - seatBase).coerceAtLeast(0.0))
    val couponDisc = roundRupees(discount?.discountAmount?.coerceAtLeast(0.0) ?: 0.0)
    val afterCoupon = roundRupees(discount?.finalPayableAmount ?: (totalRaw - couponDisc).coerceAtLeast(0.0))
    val walletAmt =
        when {
            !useWallet || walletBalance <= 0.0 -> 0.0
            walletBalance >= afterCoupon -> afterCoupon
            // The server leaves at least INR 1 payable on a split order.
            else -> roundRupees(minOf(walletBalance, (afterCoupon - 1.0).coerceAtLeast(0.0)))
        }
    val payable = roundRupees((afterCoupon - walletAmt).coerceAtLeast(0.0))
    return FareBreakdown(
        baseFare = seatBase,
        taxAmount = tax,
        totalBeforeAdjustments = totalRaw,
        couponDiscount = couponDisc,
        afterCoupon = afterCoupon,
        walletApplied = walletAmt,
        finalPayable = payable,
    )
}

@Serializable
data class Payment(
    val merchantTxnId: String,
    val gatewayOrderId: String,
    val gateway: String,
    val sdkPayload: CashfreeSession,
    val paymentOptions: PaymentOptionsResult? = null,
    val amount: Double? = null,
    val currency: String? = null,
    val expiresAt: String? = null,
) {
    fun validateFor(trip: Trip, expectedEnvironment: String) {
        validatedSession(expectedEnvironment)
        val payable = trip.totalFare.content.toBigDecimal() -
            (trip.walletAmount?.content?.toBigDecimal() ?: java.math.BigDecimal.ZERO)
        require(currency == "INR" && amount != null && amount.toBigDecimal().compareTo(payable) == 0)
        val active = trip.payments.singleOrNull { it.gateway == "CASHFREE" && it.status == "PENDING" }
        require(trip.status == "PAYMENT_PENDING" && active?.merchantTxnId == merchantTxnId &&
            active.gatewayOrderId == gatewayOrderId)
    }

    // Never launch a URL supplied in an API response or expose the SDK token in a URI.
    fun checkoutUrl(api: String, expectedEnvironment: String): String {
        val order = validatedSession(expectedEnvironment).orderId
        require(order.matches(Regex("[A-Za-z0-9_-]{3,45}")))
        require(api.matches(Regex("https://[a-zA-Z0-9.-]+(:[0-9]+)?/api/v1/")) ||
            (expectedEnvironment == "sandbox" && api == "http://127.0.0.1:4187/api/v1/"))
        return api + "payments/checkout/" + order
    }

    fun validatedSession(sandbox: Boolean): CashfreeSession =
        validatedSession(if (sandbox) "sandbox" else "production")

    fun validatedSession(expectedEnvironment: String? = null): CashfreeSession {
        require(gateway == "CASHFREE" && PaymentReturn.ORDER_ID_REGEX.matches(merchantTxnId)) {
            "Unsupported payment gateway or missing transaction ID."
        }
        require(merchantTxnId == gatewayOrderId && gatewayOrderId == sdkPayload.orderId) {
            "Payment order mismatch."
        }
        require(sdkPayload.paymentSessionId.isNotEmpty() && sdkPayload.paymentSessionId.none(Char::isWhitespace)) {
            "Cashfree payment session ID is missing."
        }
        require(sdkPayload.environment in setOf("sandbox", "production")) {
            "Unsupported Cashfree environment."
        }
        val expected = expectedEnvironment?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        require(expected == null || expected in setOf("auto", "sandbox", "production")) {
            "Invalid expected Cashfree environment: $expectedEnvironment"
        }
        if (expected == "sandbox" || expected == "production") {
            require(sdkPayload.environment == expected) {
                "Cashfree environment mismatch: expected $expected, got ${sdkPayload.environment}."
            }
        }
        require(currency == null || currency == "INR")
        require(amount == null || (amount.isFinite() && amount >= 1.0))
        require(expiresAt == null || java.time.Instant.parse(expiresAt).isAfter(java.time.Instant.now())) {
            "The payment window has closed."
        }
        return sdkPayload
    }
}

@Serializable
data class CashfreeSession(
    val orderId: String,
    val paymentSessionId: String,
    val environment: String,
)

@Serializable data class Session(val booking: Trip, val paymentIntent: Payment? = null)

@Serializable
data class Quote(
    val IsCancellable: Boolean,
    val RefundAmount: Double,
    val CancellationCharge: Double = 0.0,
)

@Serializable
data class Pending(val bookingId: String, val merchantTxnId: String, val orderId: String)

@Serializable
data class Verification(
    val bookingId: String,
    val merchantTxnId: String,
    val gatewayOrderId: String,
)

@Serializable
data class OfferRouteRule(val fromCityId: Int, val toCityId: Int)

@Serializable
data class Offer(
    val code: String,
    val title: String,
    val formattedExpiry: String = "",
    val subtitle: String,
    val discountBadge: String,
    val type: String,
    val termsAndConditions: List<String>,
    val id: String = "",
    val category: String = "Bus",
    val value: Double = 0.0,
    val maxDiscount: Double? = null,
    val minOrderValue: Double? = null,
    val usageLimitPerUser: Int? = null,
    val applicableRoutes: List<OfferRouteRule>? = null,
    val applicableOperators: List<String>? = null,
    val isExpiringSoon: Boolean = false,
    val userUsedCount: Int? = null,
    val userRemainingUses: Int? = null,
    val validUntil: String = "",
) {
    fun estimateSavings(fare: Double): Double? {
        if (fare <= 0.0 || value <= 0.0) return null
        if (minOrderValue != null && fare < minOrderValue) return null
        val raw =
            if (type == "PERCENTAGE") {
                val pct = (fare * value) / 100.0
                if (maxDiscount != null) minOf(pct, maxDiscount) else pct
            } else {
                minOf(value, fare)
            }
        val rounded = roundRupees(minOf(raw, fare))
        return if (rounded > 0.0 && roundRupees(fare - rounded) >= 1.0) rounded else null
    }

    fun ineligibilityReason(
        fare: Double,
        route: Route? = null,
        operatorName: String? = null,
    ): String? {
        if (userRemainingUses != null && userRemainingUses <= 0) {
            return "Usage limit reached for your account"
        }
        if (minOrderValue != null && fare < minOrderValue) {
            val diff = roundRupees(minOrderValue - fare)
            return "Add ₹${diff.toBigDecimal().stripTrailingZeros().toPlainString()} more (Min. fare ₹${minOrderValue.toBigDecimal().stripTrailingZeros().toPlainString()})"
        }
        if (!applicableRoutes.isNullOrEmpty() && route != null) {
            val matched =
                applicableRoutes.any {
                    it.fromCityId == route.from.providerCityId &&
                        it.toCityId == route.to.providerCityId
                }
            if (!matched) return "Valid only on selected routes"
        }
        if (!applicableOperators.isNullOrEmpty() && !operatorName.isNullOrBlank()) {
            val matched = applicableOperators.any { it.equals(operatorName.trim(), ignoreCase = true) }
            if (!matched) return "Valid only on selected operators"
        }
        return null
    }
}

@Serializable
data class OffersSummary(
    val totalCouponSavings: Double = 0.0,
    val totalTripsWithSavings: Int = 0,
    val walletBalance: Double = 0.0,
    val usedCouponCodes: List<String> = emptyList(),
)

@Serializable
data class Discount(
    val valid: Boolean,
    val coupon: Offer,
    val originalFare: Double,
    val discountAmount: Double,
    val finalPayableAmount: Double,
)

@Serializable data class OfferPage(val data: List<Offer>, val meta: PageMeta)

@Serializable data class PageMeta(val pagination: Pagination)

@Serializable data class Pagination(val hasNextPage: Boolean)

enum class TripFilter(val label: String, val query: String?) {
    All("All", null),
    Upcoming("Upcoming", "UPCOMING"),
    Past("Past", "PAST_TRIPS"),
    Completed("Completed", "COMPLETED"),
    Cancelled("Cancelled", "CANCELLED"),
    Failed("Failed", "FAILED");

    fun accepts(t: Trip, day: LocalDate = today()): Boolean {
        if (this == All) return true
        val cancelled = t.cancelledAt != null || t.status == "CANCELLED"
        if (cancelled) return this == Cancelled
        val upcoming = t.journeyDate.take(10) >= day.toString() && t.status in active
        return when (this) {
            Upcoming -> upcoming
            Past -> !upcoming
            Completed -> t.status == "CONFIRMED" && t.journeyDate.take(10) < day.toString()
            Failed -> t.status in failedStatuses
            Cancelled -> false
            All -> true
        }
    }

    private companion object {
        val active =
            setOf(
                "HELD",
                "PAYMENT_PENDING",
                "PAYMENT_SUCCESS",
                "BOOKING_REQUESTED",
                "BOOKING_UNKNOWN",
                "CONFIRMED",
                "CANCELLATION_REQUESTED",
            )
        val failedStatuses =
            setOf(
                "PAYMENT_FAILED",
                "BOOKING_FAILED",
                "HOLD_EXPIRED",
                "REFUNDED",
            )
    }
}

@Serializable
data class SavedPassenger(
    val dateOfBirth: String? = null,
    val mobile: String? = null,
    val id: String,
    val name: String,
    val age: Int? = null,
    val gender: String,
)

@Serializable
data class ManifestRider(
    val name: String,
    val seatNo: String,
    val age: Int? = null,
    val gender: String = "",
)

@Serializable
data class IssuedTicket(
    val bookingId: String,
    val ticketNumber: String? = null,
    val pnrNumber: String? = null,
    val booking: Trip,
)

fun SavedPassenger.ageAt(date: LocalDate): Int? =
    dateOfBirth?.let {
        runCatching { java.time.Period.between(LocalDate.parse(it.take(10)), date).years }
            .getOrNull()
    } ?: age

val Trip.awaitingOperator: Boolean
    get() = status in setOf("PAYMENT_SUCCESS", "BOOKING_REQUESTED", "BOOKING_UNKNOWN")

val Trip.missingCodes: Boolean
    get() = providerTicketNo.isNullOrBlank() || providerPnrNo.isNullOrBlank()

val Trip.needsUpdates: Boolean
    get() =
        awaitingOperator ||
            status in
                setOf("PAYMENT_PENDING", "HELD", "CANCELLATION_REQUESTED", "REFUND_PENDING") ||
            (status == "CONFIRMED" &&
                missingCodes) ||
            refunds.any { it.status in setOf("PENDING", "PROCESSING") }
