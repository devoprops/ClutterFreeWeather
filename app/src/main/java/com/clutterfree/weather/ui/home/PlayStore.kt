package com.clutterfree.weather.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

internal fun openPlayStoreListing(context: Context) {
    val listing = Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
    val playStore = Intent(Intent.ACTION_VIEW, listing).setPackage("com.android.vending")
    try {
        context.startActivity(playStore)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, listing))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
