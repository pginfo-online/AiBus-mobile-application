package com.worknai.aibus

import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.ui.*
import java.net.SocketTimeoutException
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class BookingTest {
    private val seat = Seat("L1", 1, 1, 0, 0, 1, total_fare = 210.0, base_fare = 200.0)
    private val city = City(1, "Madras")

    @Test
    fun routeUsesCityIdsAndIndianCalendar() {
        assertFalse(State(city, city.copy(name = "Chennai")).validRoute)
        assertFalse(State(city, City(2, "Bangalore"), today().minusDays(1)).validRoute)
        assertTrue(State(city, City(2, "Bangalore")).validRoute)
    }

    @Test
    fun passengerRestrictions() {
        val r = Rider("Test", "25", "F")
        assertTrue(r.valid(seat.copy(seat_status = 3)))
        assertFalse(r.valid(seat.copy(seat_status = 2)))
        assertFalse(r.copy(age = "0").valid(seat))
        assertFalse(seat.copy(seat_status = 0).available)
        assertFalse(seat.copy(total_fare = 0.0).available)
    }

    @Test
    fun timeoutDoesNotDeclareFailure() {
        val e = SocketTimeoutException("sensitive")
        assertTrue(errorText(e, true).contains("pending"))
        assertFalse(errorText(e, false).contains("sensitive"))
    }

    @Test
    fun errorTextSurfacesOtpAndSmsErrors() {
        val jsonType = "application/json".toMediaType()
        val otpInvalid =
            HttpException(
                Response.error<String>(
                    401,
                    """{"success":false,"error":{"code":"AUTH_INVALID","message":"Invalid verification code. 4 attempts remaining."}}"""
                        .toResponseBody(jsonType),
                )
            )
        assertEquals("Invalid verification code. 4 attempts remaining.", errorText(otpInvalid, false))

        val smsUnavailable =
            HttpException(
                Response.error<String>(
                    503,
                    """{"success":false,"error":{"code":"SMS_NOT_CONFIGURED","message":"SMS delivery is unavailable"}}"""
                        .toResponseBody(jsonType),
                )
            )
        assertEquals("SMS delivery is unavailable", errorText(smsUnavailable, false))
        assertTrue(errorText(smsUnavailable, true).contains("pending"))
    }

    @Test
    fun checkoutUsesLocalHoldAndProviderFare() {
        val bus = Bus(543, "Operator", "Sleeper", "70734", "13:00", "22:00", "9h", 2, 200.0)
        val state =
            State(
                city,
                City(2, "Bangalore"),
                bus = bus,
                pickup = Pickup("A", "Centre", "13:00"),
                drop = Drop("B", "Station", "22:00"),
                selected = listOf(seat),
                phone = "9999999999",
                email = "test@example.com",
                riders = mapOf("L1" to Rider("Test", "25", "F")),
            )
        val r = state.reservation()
        val request = r.checkout(Hold("local", 211.0, "expiry"))
        assertEquals("local", request.getValue("holdId").jsonPrimitive.content)
        assertEquals(211.0, request.getValue("totalFare").jsonPrimitive.double, 0.0)
        assertEquals("L1", r.hold().passengers.single().seatNo)
        assertEquals("A", r.hold().pickupId)
    }

    @Test
    fun watchPaymentThroughTicketAndRefund() {
        val t =
            Trip(
                "id",
                "number",
                "PAYMENT_PENDING",
                "A",
                "B",
                "2026-12-23",
                "Bus",
                JsonPrimitive(210),
                pickupLocation = "From",
                dropoffLocation = "To",
                pickupTime = "10:00",
                dropoffTime = "12:00",
            )
        listOf(
                "HELD",
                "PAYMENT_PENDING",
                "PAYMENT_SUCCESS",
                "BOOKING_REQUESTED",
                "BOOKING_UNKNOWN",
                "CANCELLATION_REQUESTED",
                "REFUND_PENDING",
                "CONFIRMED",
            )
            .forEach { assertTrue(it, t.copy(status = it).needsUpdates) }
        listOf("PAYMENT_FAILED", "BOOKING_FAILED", "CANCELLED", "REFUNDED", "HOLD_EXPIRED")
            .forEach { assertFalse(it, t.copy(status = it).needsUpdates) }
        assertFalse(
            t.copy(status = "CONFIRMED", providerPnrNo = "p", providerTicketNo = "n").needsUpdates
        )
        val refund = Refund("PROCESSING", JsonPrimitive(210))
        assertTrue(t.copy(status = "CANCELLED", refunds = listOf(refund)).needsUpdates)
        assertFalse(
            t.copy(status = "CANCELLED", refunds = listOf(refund.copy(status = "COMPLETED")))
                .needsUpdates
        )
    }

    @Test
    fun pastExcludesCancelledAndPendingToday() {
        val day = java.time.LocalDate.parse("2026-12-15")
        val t =
            Trip(
                "1",
                "AB",
                "CONFIRMED",
                "A",
                "B",
                "2026-12-14",
                "Operator",
                JsonPrimitive(185),
                pickupLocation = "A",
                dropoffLocation = "B",
                pickupTime = "12:00",
                dropoffTime = "17:00",
            )
        assertTrue(TripFilter.Past.accepts(t, day))
        assertFalse(TripFilter.Past.accepts(t.copy(cancelledAt = "2026-12-13"), day))
        assertTrue(TripFilter.Cancelled.accepts(t.copy(status = "CANCELLED"), day))
        assertTrue(
            TripFilter.Upcoming.accepts(
                t.copy(status = "PAYMENT_PENDING", journeyDate = day.toString()),
                day,
            )
        )
        assertTrue(
            TripFilter.Past.accepts(
                t.copy(status = "HOLD_EXPIRED", journeyDate = day.toString()),
                day,
            )
        )
    }

    @Test
    fun phoneAndOtpNormalizationAndRouteResolution() {
        assertEquals("9876543210", normalizeIndianPhone("+91 98765-43210"))
        assertEquals("9876543210", normalizeIndianPhone("09876543210"))
        assertEquals("9876543210", normalizeIndianPhone("919876543210"))
        assertEquals("482910", normalizeOtp("OTP: 482-910"))
        assertEquals(
            "482910",
            extractOtpFromSms(
                "<#> Dear User, PGInfo login verification code is 482910. Valid for 5 minutes. AbCdEfGhIjK"
            ),
        )
        assertEquals(Page.Home, Page.fromRoute("UnknownRoute"))
        assertEquals(Page.Ticket, Page.fromRoute("Ticket"))
    }
}
