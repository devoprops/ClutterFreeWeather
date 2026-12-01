package com.clutterfree.weather.data

import android.content.Context
import android.telephony.TelephonyManager

/**
 * True when the phone's country is the United States or a US territory.
 * Network country wins, then the SIM, then the region in system settings.
 * An unknown country stays enabled so a phone that reports nothing still works at home.
 */
fun inUnitedStates(context: Context): Boolean {
    val telephony = context.getSystemService(TelephonyManager::class.java)
    return coversUnitedStates(
        networkCountry = telephony?.networkCountryIso,
        simCountry = telephony?.simCountryIso,
        regionCountry = context.resources.configuration.locales[0].country,
    )
}

fun coversUnitedStates(networkCountry: String?, simCountry: String?, regionCountry: String?): Boolean {
    val code = listOf(networkCountry, simCountry, regionCountry)
        .firstOrNull { !it.isNullOrBlank() }
        ?.uppercase()
        ?: return true
    return code in US_COUNTRY_CODES
}

private val US_COUNTRY_CODES = setOf("US", "PR", "GU", "VI", "AS", "MP")
