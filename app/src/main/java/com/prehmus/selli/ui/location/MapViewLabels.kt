package com.prehmus.selli.ui.location

import com.prehmus.selli.domain.location.FollowSignal
import com.prehmus.selli.domain.location.MapOrientationMode
import com.prehmus.selli.domain.location.MapViewNotice
import com.prehmus.selli.domain.model.Person

/* Reine Textbausteine der Kartenbedienung — ohne Compose, damit sie ohne Gerät prüfbar bleiben. */

/** Kurzer Text im Kompass-Knopf. */
fun MapOrientationMode.shortLabel(): String = when (this) {
    MapOrientationMode.FREE -> "Frei"
    MapOrientationMode.NORTH_UP -> "Norden"
    MapOrientationMode.HEADING_UP -> "Richtung"
}

fun MapOrientationMode.title(): String = when (this) {
    MapOrientationMode.FREE -> "Frei drehen"
    MapOrientationMode.NORTH_UP -> "Norden oben"
    MapOrientationMode.HEADING_UP -> "Bewegungsrichtung oben"
}

/** Erklärung im Auswahlmenü; [headingKnown] sagt, ob für die Bezugsperson schon eine Richtung vorliegt. */
fun MapOrientationMode.description(headingKnown: Boolean): String = when (this) {
    MapOrientationMode.FREE -> "Per Geste beliebig ausrichten."
    MapOrientationMode.NORTH_UP -> "Die Karte bleibt nach Norden ausgerichtet."
    MapOrientationMode.HEADING_UP ->
        if (headingKnown) {
            "Die Karte dreht sich in Bewegungsrichtung."
        } else {
            "Norden oben, bis eine Bewegung erkannt wird."
        }
}

/** Ansage für Screenreader am Kompass-Knopf. */
fun MapOrientationMode.controlDescription(): String =
    "Kartenausrichtung: ${title()}. Tippen zum Ändern."

/** Hinweis nach einer Karten-Aktion; [subject] ist die Person, um die es geht. */
fun MapViewNotice.message(ownPerson: Person, subject: Person?): String = when (this) {
    MapViewNotice.OWN_POSITION_UNKNOWN -> "Deine Position ist noch nicht bekannt."
    MapViewNotice.PARTNER_POSITION_UNKNOWN ->
        "Von ${ownPerson.partner().displayName()} ist noch keine Position bekannt."
    MapViewNotice.FOLLOW_NOT_AVAILABLE ->
        "${(subject ?: ownPerson.partner()).displayName()} teilt gerade nicht live — Folgen ist nicht möglich."
    MapViewNotice.FOLLOW_ENDED ->
        "Live-Freigabe von ${(subject ?: ownPerson.partner()).displayName()} beendet — Folgen beendet."
}

/** Statuszeile des Folgemodus. */
fun followStatusText(person: Person, paused: Boolean, signal: FollowSignal): String = when {
    paused -> "Folgen pausiert — ${person.displayName()}"
    signal == FollowSignal.STALE -> "Folgt ${person.displayName()} — Signal veraltet, Karte bleibt stehen"
    else -> "Folgt ${person.displayName()}"
}
