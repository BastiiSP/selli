package com.prehmus.selli.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.LifecycleResumeEffect

/** true, wenn Animationen systemweit ausgeschaltet sind (Animatorskala 0) oder in der Vorschau. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return true
    val resolver = LocalContext.current.contentResolver
    val key = Settings.Global.ANIMATOR_DURATION_SCALE
    fun disabled() = Settings.Global.getFloat(resolver, key, 1f) <= 0f

    var reduced by remember(resolver) { mutableStateOf(disabled()) }
    LifecycleResumeEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = disabled()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
        reduced = disabled()
        onPauseOrDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
