package com.worknai.aibus

import com.worknai.aibus.domain.*
import com.worknai.aibus.ui.rupees
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ModulesTest {
    private val morning =
        Bus(
            1,
            "Blue",
            "AC",
            "A",
            "2026-12-18 05:59:00",
            "2026-12-18 16:00:00",
            "10h 01m",
            3,
            555.0,
            IsAC = true,
            IsSleeper = true,
            BoardingPoints = listOf(Pickup("1", "East", "05:59")),
        )
    private val evening =
        Bus(
            2,
            "Green",
            "Non AC",
            "B",
            "2026-12-18 18:00:00",
            "2026-12-19 03:30:00",
            "9h 30m",
            0,
            410.0,
            IsBookingOpen = false,
        )
    private val fleet = listOf(morning, evening)

    @Test
    fun onlyShowRatingsWithinFivePointScale() {
        assertNull(morning.ratingLabel)
        assertNull(morning.copy(Rating = kotlinx.serialization.json.JsonPrimitive(94)).ratingLabel)
        assertEquals("★  4.5", morning.copy(Rating = kotlinx.serialization.json.JsonPrimitive("4.5")).ratingLabel)
    }

    @Test
    fun groupsCombineAcrossCriteria() {
        assertEquals(
            listOf(morning),
            fleet.matching(listOf("AC", "Board:East", "Operator:Blue", "Available"), "Departure"),
        )
        assertEquals(fleet, fleet.matching(listOf("AC", "Non-AC"), "Departure"))
        assertTrue(fleet.matching(listOf("Non-AC", "Available"), "Departure").isEmpty())
    }

    @Test
    fun timeBoundaries() {
        assertEquals(
            listOf(evening),
            fleet.matching(listOf("Depart:After 6 PM", "Arrive:Before 6 AM"), "Departure"),
        )
        assertEquals(listOf(morning), fleet.matching(listOf("Depart:Before 6 AM"), "Departure"))
    }

    @Test
    fun sortingIncludesOvernightArrival() {
        assertEquals(evening, fleet.matching(emptyList(), "Shortest duration").first())
        assertEquals(evening, fleet.matching(emptyList(), "Lowest fare").first())
        assertEquals(morning, fleet.matching(emptyList(), "Earliest arrival").first())
    }

    @Test
    fun ageUsesJourneyDate() {
        val person =
            SavedPassenger(
                id = "abc",
                name = "Test",
                dateOfBirth = "1995-12-20T00:00:00.000Z",
                gender = "F",
            )
        assertEquals(30, person.ageAt(LocalDate.parse("2026-12-19")))
        assertEquals(31, person.ageAt(LocalDate.parse("2026-12-20")))
    }

    @Test
    fun keywordAndAmenityFiltersMatchAccurately() {
        val rich = morning.copy(Amenities = listOf("Charging Point", "Water Bottle", "Blanket"))
        val plain = evening.copy(Amenities = listOf("Reading Light"))
        val list = listOf(rich, plain)

        assertEquals(listOf(rich), list.matching(listOf("Amenity:Blanket"), "Departure", ""))
        assertEquals(listOf(rich), list.matching(emptyList(), "Departure", "east"))
        assertEquals(listOf(rich), list.matching(emptyList(), "Departure", "water bottle"))
        assertTrue(list.matching(listOf("Amenity:Blanket"), "Departure", "green").isEmpty())
    }

    @Test
    fun seatHelperSemanticsAndRupeeFormatting() {
        val sleeper = Seat("U1", seat_type = 2, seat_status = 1, row = 0, column = 0, deck = 2, length = 2, total_fare = 1200.0)
        val soldFemale = Seat("L2", seat_type = 1, seat_status = -3, row = 0, column = 1, deck = 1, total_fare = 500.0)
        val soldMale = Seat("L3", seat_type = 1, seat_status = -2, row = 0, column = 2, deck = 1, total_fare = 500.0)

        assertTrue(sleeper.isSleeper)
        assertTrue(sleeper.available)
        assertFalse(soldFemale.isSleeper)
        assertFalse(soldFemale.available)
        assertTrue(soldFemale.isBookedFemale)
        assertTrue(soldMale.isBookedMale)
        assertEquals("₹210", 210.0.rupees())
        assertEquals("₹1,200", 1200.0.rupees())
        assertEquals("₹185.5", 185.5.rupees())

        val taxBus = morning.copy(BaseFare = 1791.0, ServiceTax = 89.55, TotalFare = 1880.55)
        assertEquals(1791.0, taxBus.displayFare, 0.01)
        assertEquals(89.55, taxBus.taxAmount, 0.01)

        val taxSeat = Seat("25", 2, 1, 0, 0, 1, length = 2, total_fare = 2300.55, base_fare = 2191.0)
        assertEquals(2191.0, taxSeat.displayBaseFare, 0.01)
        val chart = Chart(listOf(taxSeat), emptyList(), emptyList(), UniqFares = listOf(2300.55))
        assertEquals(listOf(2191.0), chart.baseFareTiers)
    }
}
