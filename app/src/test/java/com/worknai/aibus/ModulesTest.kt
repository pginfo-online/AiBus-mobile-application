package com.worknai.aibus

import com.worknai.aibus.domain.*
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
}
