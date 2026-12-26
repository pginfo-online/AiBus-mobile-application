package com.worknai.aibus.domain

private fun String.minutes(): Int {
    val time = substringAfter('T', this).substringAfter(' ').take(5)
    return (time.substringBefore(':').toIntOrNull() ?: 0) * 60 +
        (time.substringAfter(':').toIntOrNull() ?: 0)
}

private val durationPattern = Regex("""(\d+)h\s*(\d+)m""")

private fun Bus.durationMinutes(): Int {
    val parsed = durationPattern.find(Duration)
    return if (parsed != null) parsed.groupValues[1].toInt() * 60 + parsed.groupValues[2].toInt()
    else (ArrivalTime.minutes() - DepartureTime.minutes() + 1440) % 1440
}

val sortModes =
    listOf("Departure", "Lowest fare", "Shortest duration", "Earliest arrival", "Most seats")
val timeBands = listOf("Before 6 AM", "6 AM – noon", "Noon – 6 PM", "After 6 PM")
val busFeatures =
    listOf(
        "AC",
        "Non-AC",
        "Sleeper",
        "Seater",
        "Available",
        "GPS",
        "Premium",
        "M-ticket",
        "Refundable",
    )

fun List<Bus>.matching(filters: List<String>, sort: String): List<Bus> =
    matching(filters, sort, "")

fun List<Bus>.matching(filters: List<String>, sort: String, query: String): List<Bus> {
    val chosen = filters.toSet()
    val needle = query.trim().lowercase()
    fun options(prefix: String) = chosen.filter { it.startsWith(prefix) }
        .mapTo(mutableSetOf()) { it.removePrefix(prefix) }
    val operators = options("Operator:")
    val boards = options("Board:")
    val drops = options("Drop:")
    val amenities = options("Amenity:")
    val departures = options("Depart:")
    val arrivals = options("Arrive:")
    val anyClimate = "AC" !in chosen && "Non-AC" !in chosen
    val anySeating = "Sleeper" !in chosen && "Seater" !in chosen
    return filter { b ->
            val climate = if (b.IsAC) "AC" else "Non-AC"
            val seating = if (b.IsSleeper) "Sleeper" else "Seater"
            val matchesQuery =
                needle.isEmpty() ||
                    b.CompanyName.lowercase().contains(needle) ||
                    b.BusTypeName.lowercase().contains(needle) ||
                    b.BoardingPoints.any { it.PickupName.lowercase().contains(needle) } ||
                    b.DroppingPoints.any { it.DropoffName.lowercase().contains(needle) } ||
                    b.Amenities.any { it.lowercase().contains(needle) }
            matchesQuery &&
                (anyClimate || climate in chosen) &&
                (anySeating || seating in chosen) &&
                ("Available" !in chosen || b.IsBookingOpen && b.AvailableSeats > 0) &&
                ("GPS" !in chosen || b.IsGPS) &&
                ("Premium" !in chosen || b.IsPremium) &&
                ("M-ticket" !in chosen || b.MTicket) &&
                ("Refundable" !in chosen || !b.NonRefundable) &&
                (operators.isEmpty() || b.CompanyName in operators) &&
                (boards.isEmpty() || b.BoardingPoints.any { it.PickupName in boards }) &&
                (drops.isEmpty() || b.DroppingPoints.any { it.DropoffName in drops }) &&
                (amenities.isEmpty() || amenities.all { req -> b.Amenities.any { it.equals(req, ignoreCase = true) } }) &&
                (departures.isEmpty() || timeBands[(b.DepartureTime.minutes() / 360).coerceIn(0, 3)] in departures) &&
                (arrivals.isEmpty() || timeBands[(b.ArrivalTime.minutes() / 360).coerceIn(0, 3)] in arrivals)
        }
        .let { rows ->
            when (sort) {
                "Lowest fare" -> rows.sortedBy { it.displayFare }
                "Shortest duration" -> rows.sortedBy { it.durationMinutes() }
                "Earliest arrival" -> rows.sortedBy { it.ArrivalTime }
                "Most seats" -> rows.sortedByDescending { it.AvailableSeats }
                else -> rows.sortedBy { it.DepartureTime }
            }
        }
}
