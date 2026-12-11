package com.clutterfree.weather

import android.app.Application
import android.app.WallpaperManager
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.clutterfree.weather.data.WeatherStore
import com.clutterfree.weather.ui.theme.WallpaperColorsTick
import com.clutterfree.weather.widget.updateWeatherWidgets
import com.clutterfree.weather.widget.widgetsPlaced

class WeatherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                refreshWidgets()
            }

            override fun onLowMemory() = Unit
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WallpaperManager.getInstance(this).addOnColorsChangedListener({ _, _ ->
                if (!WeatherStore(filesDir).readHome().dynamicColor) return@addOnColorsChangedListener
                WallpaperColorsTick.bump()
                refreshWidgets()
            }, Handler(Looper.getMainLooper()))
        }
    }

    private fun refreshWidgets() {
        if (widgetsPlaced(this)) updateWeatherWidgets(this)
    }
}
