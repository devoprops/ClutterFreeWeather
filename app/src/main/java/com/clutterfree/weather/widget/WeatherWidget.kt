package com.clutterfree.weather.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.currentState
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.material3.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.unit.ColorProvider
import com.devoprop.clutterfreeweather.R
import com.clutterfree.weather.MainActivity
import com.clutterfree.weather.data.WeatherStore
import com.clutterfree.weather.ui.DateFormats
import com.clutterfree.weather.ui.conditionString
import com.clutterfree.weather.ui.theme.Dimens
import com.clutterfree.weather.ui.theme.WeatherColors
import com.clutterfree.weather.ui.theme.appColorSchemes
import com.clutterfree.weather.weather.ThemeMode
import com.clutterfree.weather.weather.AlertMark
import com.clutterfree.weather.weather.AppConfig
import com.clutterfree.weather.weather.DisplayUnits
import com.clutterfree.weather.weather.Measures
import com.clutterfree.weather.weather.UnitFormatter
import com.clutterfree.weather.weather.WidgetModel
import com.clutterfree.weather.weather.iconCandidates
import com.clutterfree.weather.weather.isNight
import com.clutterfree.weather.weather.isTwilight
import com.clutterfree.weather.weather.moonIconIndex
import com.clutterfree.weather.weather.moonIconName
import com.clutterfree.weather.weather.parseIconUrl
import com.clutterfree.weather.weather.widgetModel
import com.clutterfree.weather.weather.withDaylight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

private val widgetReloadKey = longPreferencesKey("widget_reload")

private object WidgetReload {
    val generation = MutableStateFlow(0)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    fun poke() {
        generation.update { it + 1 }
    }
}

class WeatherWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            WidgetTheme {
                WidgetFace(currentFace())
            }
        }
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = WeatherWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        widgetPlaced(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefresh.schedule(context)
    }

    override fun onDisabled(context: Context) {
        widgetRemoved(context)
        super.onDisabled(context)
    }
}

class CurrentWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            WidgetTheme {
                CurrentFace(currentFace())
            }
        }
    }
}

class CurrentWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = CurrentWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        widgetPlaced(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefresh.schedule(context)
    }

    override fun onDisabled(context: Context) {
        widgetRemoved(context)
        super.onDisabled(context)
    }
}

fun updateWeatherWidgets(context: Context) {
    WidgetReload.poke()
    val appContext = context.applicationContext
    WidgetReload.scope.launch {
        val widgets = listOf(WeatherWidget() to WeatherWidget::class.java, CurrentWidget() to CurrentWidget::class.java)
        repeat(8) { attempt ->
            val stamp = System.nanoTime()
            var found = false
            widgets.forEach { (widget, type) ->
                GlanceAppWidgetManager(appContext).getGlanceIds(type).forEach { id ->
                    found = true
                    updateAppWidgetState(appContext, id) { prefs ->
                        prefs[widgetReloadKey] = stamp
                    }
                    widget.update(appContext, id)
                }
            }
            if (found || attempt == 7) return@launch
            delay(250)
        }
    }
    val manager = AppWidgetManager.getInstance(appContext)
    listOf(WeatherWidgetReceiver::class.java, CurrentWidgetReceiver::class.java).forEach { type ->
        val component = ComponentName(context, type)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return@forEach
        context.sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
                this.component = component
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            },
        )
    }
}

fun widgetsPlaced(context: Context): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    return listOf(WeatherWidgetReceiver::class.java, CurrentWidgetReceiver::class.java).any { type ->
        manager.getAppWidgetIds(ComponentName(context, type)).isNotEmpty()
    }
}

private fun widgetPlaced(context: Context) {
    WidgetRefresh.schedule(context)
    WidgetRefresh.runNow(context)
    WidgetRefresh.startSeek(context)
}

@Composable
private fun WidgetTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val home = WeatherStore(context.filesDir).readHome()
    val (light, dark) = appColorSchemes(context, home.dynamicColor)
    val colors = when (home.themeMode) {
        ThemeMode.SYSTEM -> ColorProviders(light, dark)
        ThemeMode.LIGHT -> ColorProviders(light)
        ThemeMode.DARK -> ColorProviders(dark)
    }
    GlanceTheme(colors = colors, content = content)
}

private fun widgetRemoved(context: Context) {
    if (!widgetsPlaced(context)) WidgetRefresh.cancel(context)
}

class WidgetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!widgetsPlaced(context)) return
        WidgetRefresh.schedule(context)
        WidgetRefresh.runNow(context)
        WidgetRefresh.startSeek(context)
    }
}

@Composable
private fun currentFace(): WidgetFaceState {
    val reload by WidgetReload.generation.collectAsState()
    val stamped = currentState(widgetReloadKey)
    if (reload < 0 || stamped == Long.MIN_VALUE) return readWidget(LocalContext.current)
    return readWidget(LocalContext.current)
}

private data class WidgetFaceState(
    val model: WidgetModel?,
    val placeName: String?,
    val units: DisplayUnits,
)

private fun readWidget(context: Context): WidgetFaceState {
    val store = WeatherStore(context.filesDir)
    val place = store.readPlace()
    val snapshot = store.readSnapshot()
    val model = if (place != null && snapshot != null) widgetModel(place, snapshot, Instant.now()) else null
    return WidgetFaceState(model = model, placeName = place?.displayName, units = store.readUnits())
}

@Composable
private fun WidgetShell(alert: AlertMark?, content: @Composable () -> Unit) {
    Box(
        GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(Dimens.dayCorner)
            .clickable(
                actionStartActivity(
                    Intent(LocalContext.current, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                ),
            )
            .padding(Dimens.cardPadding),
    ) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            content()
        }
        if (alert != null) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Image(
                    provider = ImageProvider(alertDrawable(alert)),
                    contentDescription = LocalContext.current.getString(alertDescription(alert)),
                    modifier = GlanceModifier.size(Dimens.widgetAlertIcon),
                )
            }
        }
    }
}

private fun alertDrawable(mark: AlertMark) = when (mark) {
    AlertMark.ADVISORY -> R.drawable.ic_alert_advisory
    AlertMark.WATCH -> R.drawable.ic_alert_watch
    AlertMark.WARNING -> R.drawable.ic_alert_warning
    AlertMark.TORNADO -> R.drawable.ic_alert_tornado_warning
}

private fun alertDescription(mark: AlertMark) = when (mark) {
    AlertMark.ADVISORY -> R.string.alert_mark_advisory
    AlertMark.WATCH -> R.string.alert_mark_watch
    AlertMark.WARNING -> R.string.alert_mark_warning
    AlertMark.TORNADO -> R.string.alert_mark_tornado
}

private fun placeNameInset(alert: AlertMark?): GlanceModifier {
    return if (alert == null) GlanceModifier else GlanceModifier.padding(end = Dimens.widgetAlertIcon)
}

@Composable
private fun WidgetFace(state: WidgetFaceState) {
    val model = state.model
    val wide = LocalSize.current.width >= Dimens.widgetSideBySide
    WidgetShell(model?.alert) {
        when {
            model != null && wide -> Row(
                GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
            ) {
                CurrentHeadline(model, state.units, GlanceModifier.defaultWeight().fillMaxHeight())
                Spacer(GlanceModifier.width(Dimens.cardGap))
                Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                    HourRow(
                        model,
                        state.units,
                        GlanceModifier.fillMaxWidth().padding(
                            end = if (model.alert == null) Dimens.zero else Dimens.widgetAlertIcon,
                        ),
                    )
                    Spacer(GlanceModifier.height(Dimens.cardGap))
                    DetailPane(model, state.units, GlanceModifier.defaultWeight().fillMaxWidth(), stacked = true)
                }
            }
            model != null -> Column(GlanceModifier.fillMaxSize()) {
                CurrentHeadline(model, state.units, GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(Dimens.cardGap))
                HourRow(model, state.units, GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(Dimens.cardGap))
                DetailPane(model, state.units, GlanceModifier.fillMaxWidth(), stacked = true)
            }
            else -> Text(
                text = androidx.glance.LocalContext.current.getString(
                    if (state.placeName == null) R.string.widget_empty else R.string.widget_updating,
                ),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
        }
    }
}

@Composable
private fun CurrentFace(state: WidgetFaceState) {
    val model = state.model
    WidgetShell(model?.alert) {
        if (model == null) {
            Text(
                text = LocalContext.current.getString(
                    if (state.placeName == null) R.string.widget_empty else R.string.widget_updating,
                ),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
        } else {
            CurrentBlock(model, state.units, GlanceModifier.fillMaxSize())
        }
    }
}

@Composable
private fun CurrentHeadline(model: WidgetModel, units: DisplayUnits, modifier: GlanceModifier) {
    val formatter = UnitFormatter(units)
    val missing = LocalContext.current.getString(R.string.missing)
    val now = Instant.now()
    val icon = iconProvider(model.iconUrl, now, model, heroIconSide())
    val temperature = model.temperatureCelsius?.let(formatter::temperatureCompact) ?: missing
    val condition = conditionText(LocalContext.current, daylightUrl(model.iconUrl, now, model))
    Column(modifier) {
        Text(
            text = model.placeName,
            maxLines = 1,
            modifier = placeNameInset(model.alert),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        Spacer(GlanceModifier.height(Dimens.tightGap))
        Box(
            GlanceModifier.fillMaxWidth().defaultWeight(),
            contentAlignment = Alignment.Center,
        ) {
            val context = LocalContext.current
            if (icon != null) {
                Box(GlanceModifier.size(heroIconSide())) {
                    Image(
                        provider = icon,
                        contentDescription = condition,
                        modifier = GlanceModifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    Box(
                        GlanceModifier.fillMaxSize().padding(Dimens.tightGap),
                        contentAlignment = Alignment.BottomEnd,
                    ) {
                        Image(
                            provider = ImageProvider(temperatureImage(context, temperature)),
                            contentDescription = temperature,
                        )
                    }
                }
            } else {
                Text(
                    text = temperature,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(WeatherColors.widgetTemperature),
                        fontSize = Dimens.widgetTemperatureText,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun heroIconSide(): Dp {
    val size = LocalSize.current
    val column = (size.width - Dimens.cardPadding * 2 - Dimens.cardGap) / 2
    val belowHeadline = size.height - Dimens.cardPadding * 2 - Dimens.widgetHeadline
    return minOf(column, belowHeadline).coerceAtLeast(Dimens.widgetCurrentIcon)
}

private fun temperatureImage(context: Context, text: String): Bitmap {
    val metrics = context.resources.displayMetrics
    val textSize = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        Dimens.widgetTemperatureText.value,
        metrics,
    )
    val edge = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        Dimens.widgetTemperatureEdge.value,
        metrics,
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize = textSize
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val width = paint.measureText(text)
    val pad = edge * 2
    val bitmap = Bitmap.createBitmap(
        (width + pad * 2).toInt().coerceAtLeast(1),
        (textSize + pad * 2).toInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    val x = pad
    val y = textSize + pad - paint.descent()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = edge * 2
    paint.color = WeatherColors.widgetTemperatureEdge.toArgb()
    canvas.drawText(text, x, y, paint)
    paint.style = Paint.Style.FILL
    paint.color = WeatherColors.widgetTemperature.toArgb()
    canvas.drawText(text, x, y, paint)
    return bitmap
}

@Composable
private fun DetailPane(
    model: WidgetModel,
    units: DisplayUnits,
    modifier: GlanceModifier,
    stacked: Boolean,
) {
    val context = LocalContext.current
    val formatter = UnitFormatter(units)
    val missing = context.getString(R.string.missing)
    val condition = conditionText(context, daylightUrl(model.iconUrl, Instant.now(), model))
    val high = model.highCelsius?.let(formatter::temperatureCompact) ?: missing
    val low = model.lowCelsius?.let(formatter::temperatureCompact) ?: missing
    val wind = windLine(model, formatter)
    val showRange = model.highCelsius != null || model.lowCelsius != null
    if (condition == null && !showRange && wind == null) return
    val range = if (showRange) context.getString(R.string.high_low, high, low) else null
    val summary = listOfNotNull(condition, range).joinToString("  ")
    Column(
        modifier
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(Dimens.hourCorner)
            .padding(Dimens.hourPanelPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (stacked) {
            condition?.let { line(it, GlanceTheme.colors.onSurface) }
            range?.let { line(it, GlanceTheme.colors.onSurfaceVariant) }
        } else if (summary.isNotEmpty()) {
            line(summary, GlanceTheme.colors.onSurface)
        }
        wind?.let { line(it, GlanceTheme.colors.onSurfaceVariant, maxLines = 2) }
    }
}

@Composable
private fun line(text: String, color: ColorProvider, maxLines: Int = 1) {
    Text(
        text = text,
        maxLines = maxLines,
        style = TextStyle(color = color, fontSize = 13.sp),
    )
}

@Composable
private fun CurrentBlock(model: WidgetModel, units: DisplayUnits, modifier: GlanceModifier) {
    val formatter = UnitFormatter(units)
    val missing = LocalContext.current.getString(R.string.missing)
    val now = Instant.now()
    val icon = iconProvider(model.iconUrl, now, model, Dimens.widgetIcon)
    val temperature = model.temperatureCelsius?.let(formatter::temperatureCompact) ?: missing
    val condition = conditionText(LocalContext.current, daylightUrl(model.iconUrl, now, model))
    Column(modifier) {
        Text(
            text = model.placeName,
            maxLines = 1,
            modifier = placeNameInset(model.alert),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        Spacer(GlanceModifier.height(Dimens.tightGap))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(
                    provider = icon,
                    contentDescription = condition,
                    modifier = GlanceModifier.size(Dimens.widgetIcon),
                )
                Spacer(GlanceModifier.width(Dimens.cardGap))
            }
            Text(
                text = temperature,
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = Dimens.widgetTemperatureText,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Spacer(GlanceModifier.height(Dimens.tightGap))
        DetailPane(model, units, GlanceModifier.defaultWeight().fillMaxWidth(), stacked = false)
    }
}

@Composable
private fun HourRow(model: WidgetModel, units: DisplayUnits, modifier: GlanceModifier) {
    val formatter = UnitFormatter(units)
    val missing = androidx.glance.LocalContext.current.getString(R.string.missing)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        model.hours.forEach { hour ->
            val icon = iconProvider(hour.iconUrl, hour.start, model, Dimens.widgetHourIcon)
            val condition = conditionText(LocalContext.current, daylightUrl(hour.iconUrl, hour.start, model))
            Column(
                GlanceModifier.defaultWeight().padding(horizontal = Dimens.tightGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = hour.start.atZone(model.zone).format(DateFormats.hour()),
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
                if (icon != null) {
                    Image(
                        provider = icon,
                        contentDescription = condition,
                        modifier = GlanceModifier.size(Dimens.widgetHourIcon),
                    )
                }
                Text(
                    text = hour.temperatureCelsius?.let(formatter::temperatureCompact) ?: missing,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

@Composable
private fun windLine(model: WidgetModel, formatter: UnitFormatter): String? {
    val context = LocalContext.current
    val speed = model.windMetersPerSecond ?: return null
    return if (speed < Measures.WIND_DISPLAY_GAP) {
        context.getString(R.string.current_calm)
    } else {
        val reading = listOfNotNull(model.windDirection, formatter.wind(speed)).joinToString(" ")
        context.getString(R.string.current_wind, reading)
    }
}

@Composable
private fun iconProvider(url: String?, at: Instant, model: WidgetModel, size: Dp): ImageProvider? {
    val context = LocalContext.current
    val parsed = parseIconUrl(daylightUrl(url, at, model))
    val twilight = !parsed.night && isTwilight(at, model.latitude, model.longitude, model.zone)
    val weatherId = iconCandidates(parsed, twilight).firstNotNullOfOrNull { name ->
        context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }
    } ?: return null
    if (!parsed.night) return ImageProvider(weatherId)
    val moonId = context.resources.getIdentifier(
        moonIconName(moonIconIndex(at)),
        "drawable",
        context.packageName,
    )
    if (moonId == 0) return ImageProvider(weatherId)
    val side = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        size.value,
        context.resources.displayMetrics,
    ).toInt().coerceAtLeast(1)
    return ImageProvider(weatherWithMoon(context, weatherId, moonId, side))
}

private fun weatherWithMoon(context: Context, weatherId: Int, moonId: Int, side: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val weather = context.getDrawable(weatherId)?.mutate() ?: return bitmap
    weather.setBounds(0, 0, side, side)
    weather.draw(canvas)
    val moon = context.getDrawable(moonId)?.mutate() ?: return bitmap
    val badge = (side * AppConfig.MOON_BADGE_FRACTION).toInt().coerceAtLeast(1)
    moon.setBounds(side - badge, 0, side, badge)
    moon.draw(canvas)
    return bitmap
}

private fun conditionText(context: Context, url: String?): String? {
    if (url.isNullOrBlank()) return null
    val parsed = parseIconUrl(url)
    val name = context.getString(conditionString(parsed.condition))
    return if (parsed.windy) context.getString(R.string.condition_windy, name) else name
}

private fun daylightUrl(url: String?, at: Instant, model: WidgetModel): String? {
    val night = isNight(at, model.latitude, model.longitude, model.zone) ?: return url
    return withDaylight(url, night) ?: url
}
