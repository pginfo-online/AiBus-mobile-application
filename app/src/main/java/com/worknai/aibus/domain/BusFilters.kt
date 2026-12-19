package com.worknai.aibus.domain

private fun String.minutes(): Int {
    val time = substringAfter('T', this).substringAfter(' ').take(5)
    return (time.substringBefore(':').toIntOrNull() ?: 0) * 60 +
        (time.substringAfter(':').toIntOrNull() ?: 0)
}

private fun Bus.durationMinutes(): Int {
    val parsed = Regex("""(\d+)h\s*(\d+)m""").find(Duration)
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

fun List<Bus>.matching(filters: List<String>, sort: String): List<Bus> {
    fun inGroup(prefix: String, values: List<String>): Boolean {
        val requested = filters.filter { it.startsWith(prefix) }
        return requested.isEmpty() || values.any { prefix + it in requested }
    }
    return filter { b ->
            val climate = if (b.IsAC) "AC" else "Non-AC"
            val seating = if (b.IsSleeper) "Sleeper" else "Seater"
            (busFeatures.take(2).none { it in filters } || climate in filters) &&
                (busFeatures.slice(2..3).none { it in filters } || seating in filters) &&
                ("Available" !in filters || b.IsBookingOpen && b.AvailableSeats > 0) &&
                ("GPS" !in filters || b.IsGPS) &&
                ("Premium" !in filters || b.IsPremium) &&
                ("M-ticket" !in filters || b.MTicket) &&
                ("Refundable" !in filters || !b.NonRefundable) &&
                inGroup("Operator:", listOf(b.CompanyName)) &&
                inGroup("Board:", b.BoardingPoints.map { it.PickupName }) &&
                inGroup("Drop:", b.DroppingPoints.map { it.DropoffName }) &&
                inGroup(
                    "Depart:",
                    listOf(timeBands[(b.DepartureTime.minutes() / 360).coerceIn(0, 3)]),
                ) &&
                inGroup(
                    "Arrive:",
                    listOf(timeBands[(b.ArrivalTime.minutes() / 360).coerceIn(0, 3)]),
                )
        }
        .let { rows ->
            when (sort) {
                "Lowest fare" -> rows.sortedBy { it.TotalFare }
                "Shortest duration" -> rows.sortedBy { it.durationMinutes() }
                "Earliest arrival" -> rows.sortedBy { it.ArrivalTime }
                "Most seats" -> rows.sortedByDescending { it.AvailableSeats }
                else -> rows.sortedBy { it.DepartureTime }
            }
        }
}
