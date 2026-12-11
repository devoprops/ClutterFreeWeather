package com.clutterfree.weather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.clutterfree.weather.data.NwsWeatherRepository
import com.clutterfree.weather.ui.home.HomeScreen
import com.clutterfree.weather.ui.theme.ClutterFreeWeatherTheme
import com.clutterfree.weather.ui.theme.Dimens
import com.clutterfree.weather.weather.ThemeMode
import com.clutterfree.weather.weather.reviewPromptDue
import com.devoprop.clutterfreeweather.R
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import java.time.Instant

class MainActivity : ComponentActivity() {
    private val repository by lazy { NwsWeatherRepository(filesDir) }
    private val appUpdateManager by lazy { AppUpdateManagerFactory.create(this) }
    private val flexibleUpdate = AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
    private val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { }
    private val installListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            runOnUiThread { updateReady = true }
        }
    }
    private var updateReady by mutableStateOf(false)
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var dynamicColor by mutableStateOf(true)
    private var reviewRequestOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val stored = repository.homeSettings()
        themeMode = stored.themeMode
        dynamicColor = stored.dynamicColor
        appUpdateManager.registerListener(installListener)
        setContent {
            ClutterFreeWeatherTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        repository = repository,
                        initialSettings = stored,
                        onTheme = { mode, wallpaper ->
                            themeMode = mode
                            dynamicColor = wallpaper
                        },
                    )
                    if (updateReady) {
                        Snackbar(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(Dimens.screenPadding)
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                            action = {
                                TextButton(onClick = { appUpdateManager.completeUpdate() }) {
                                    Text(stringResource(R.string.update_restart))
                                }
                            },
                        ) {
                            Text(stringResource(R.string.update_downloaded))
                        }
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            startFlexibleUpdate()
        }
    }

    override fun onResume() {
        super.onResume()
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                updateReady = true
            }
        }
        maybeAskForReview()
    }

    override fun onDestroy() {
        appUpdateManager.unregisterListener(installListener)
        super.onDestroy()
    }

    private fun maybeAskForReview() {
        if (reviewRequestOpen || isFinishing) return
        val now = Instant.now()
        val record = repository.ensureReviewRecord(now)
        if (!reviewPromptDue(record, now)) return
        reviewRequestOpen = true
        val manager = ReviewManagerFactory.create(this)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (isFinishing || !task.isSuccessful || !repository.recordReviewPrompt(Instant.now())) {
                reviewRequestOpen = false
                return@addOnCompleteListener
            }
            manager.launchReviewFlow(this, task.result).addOnCompleteListener {
                reviewRequestOpen = false
            }
        }
    }

    private fun startFlexibleUpdate() {
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            val available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
            if (available) {
                appUpdateManager.startUpdateFlowForResult(info, updateLauncher, flexibleUpdate)
            }
        }
    }
}
