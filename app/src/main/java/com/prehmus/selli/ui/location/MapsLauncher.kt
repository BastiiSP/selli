package com.prehmus.selli.ui.location

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Erst Maps, sonst den System-Handler für denselben HTTPS-Link (z. B. Browser). */
internal fun openMaps(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    fun launch(packageName: String?): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(packageName))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
    return launch("com.google.android.apps.maps") || launch(null)
}
