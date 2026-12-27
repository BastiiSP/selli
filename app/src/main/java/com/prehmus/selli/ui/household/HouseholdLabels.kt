package com.prehmus.selli.ui.household

import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.model.Person
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Reine Beschriftungen für die Haushalt-Ansicht — gerechnet wird ausschließlich auf dem Server. */

internal fun HouseholdPeriod.tabLabel(): String = when (this) {
    HouseholdPeriod.WEEK -> "Woche"
    HouseholdPeriod.MONTH -> "Monat"
    HouseholdPeriod.ALL -> "Gesamt"
}

internal fun HouseholdPeriod.emptyStatsText(): String = when (this) {
    HouseholdPeriod.WEEK -> "Diese Woche wurde noch nichts erledigt."
    HouseholdPeriod.MONTH -> "Diesen Monat wurde noch nichts erledigt."
    HouseholdPeriod.ALL -> "Bisher wurde noch nichts erledigt."
}

internal fun HouseholdPeriod.recentTitle(): String = when (this) {
    HouseholdPeriod.WEEK -> "Erledigt diese Woche"
    HouseholdPeriod.MONTH -> "Erledigt diesen Monat"
    HouseholdPeriod.ALL -> "Zuletzt erledigt"
}

internal fun Person.displayName(): String = when (this) {
    Person.BASTI -> "Basti"
    Person.MELLI -> "Melli"
}

internal fun pointsLabel(points: Number): String = if (points.toLong() == 1L) "1 Punkt" else "$points Punkte"

internal fun countLabel(count: Long): String = if (count == 1L) "1× erledigt" else "$count× erledigt"

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY)
private val dateFormatter = DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMANY)
private val dateWithYearFormatter = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMANY)

/**
 * Die Zeiträume schneidet der Server in Europe/Berlin — Uhrzeit und „Heute/Gestern" folgen
 * derselben Zone, damit ein Gerät in anderer Zeitzone keinen widersprüchlichen Stand zeigt.
 */
internal val HouseholdZone: ZoneId = ZoneId.of("Europe/Berlin")

/** „Heute, 14:32", „Gestern, 09:05", „Mo., 6. Okt., 18:10" oder mit Jahr bei älteren Einträgen. */
internal fun completedAtLabel(
    instant: Instant,
    zone: ZoneId = HouseholdZone,
    today: LocalDate = LocalDate.now(zone),
): String {
    val dateTime = instant.atZone(zone)
    val date = dateTime.toLocalDate()
    val time = timeFormatter.format(dateTime)
    val day = when {
        date == today -> "Heute"
        date == today.minusDays(1) -> "Gestern"
        date.year == today.year -> dateFormatter.format(dateTime)
        else -> dateWithYearFormatter.format(dateTime)
    }
    return "$day, $time"
}
