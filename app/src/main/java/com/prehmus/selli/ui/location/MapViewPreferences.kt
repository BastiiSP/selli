package com.prehmus.selli.ui.location

import android.content.Context
import android.content.SharedPreferences
import com.prehmus.selli.domain.location.MapOrientationMode

/** Ablage für Ausrichtungsmodus und freie Ausrichtung; austauschbar, damit der Halter ohne Gerät testbar bleibt. */
interface MapViewStore {
    var showPlaces: Boolean
    val orientation: MapOrientationMode
    val freeBearing: Float
    fun save(orientation: MapOrientationMode, freeBearing: Float)
}

/**
 * Gerätelokale Kartenvorlieben: gewählter Ausrichtungsmodus und die zuletzt im freien Modus
 * gewählte Ausrichtung. Wie `LayoutPreferences` bewusst eine kleine SharedPreferences-Ablage im
 * UI-Layer; unbekannte oder fehlende Werte fallen auf „frei, Norden oben“ zurück.
 */
class MapViewPreferences(private val prefs: SharedPreferences) : MapViewStore {
    override var showPlaces: Boolean
        get() = prefs.getBoolean("show_places", true)
        set(value) { prefs.edit().putBoolean("show_places", value).apply() }

    override val orientation: MapOrientationMode
        get() = runCatching { MapOrientationMode.valueOf(prefs.getString(KEY_ORIENTATION, null).orEmpty()) }
            .getOrDefault(MapOrientationMode.FREE)

    override val freeBearing: Float
        get() = prefs.getFloat(KEY_FREE_BEARING, 0f).takeIf { it.isFinite() }?.mod(360f) ?: 0f

    override fun save(orientation: MapOrientationMode, freeBearing: Float) {
        prefs.edit()
            .putString(KEY_ORIENTATION, orientation.name)
            .putFloat(KEY_FREE_BEARING, freeBearing)
            .apply()
    }

    companion object {
        private const val KEY_ORIENTATION = "orientation"
        private const val KEY_FREE_BEARING = "free_bearing"

        fun from(context: Context) = MapViewPreferences(
            context.applicationContext.getSharedPreferences("selli_map_view", Context.MODE_PRIVATE),
        )
    }
}
