package com.clutterfree.weather.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import com.devoprop.clutterfreeweather.R
import com.clutterfree.weather.ui.theme.Dimens
import com.clutterfree.weather.ui.theme.WeatherColors
import com.clutterfree.weather.weather.AlertMark
import com.clutterfree.weather.weather.WeatherAlert
import com.clutterfree.weather.weather.alertMark
import com.clutterfree.weather.weather.rankedAlerts
import java.time.Instant

@Composable
fun AlertBanner(alerts: List<WeatherAlert>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ranked = rankedAlerts(alerts)
    val top = ranked.firstOrNull() ?: return
    val paint = alertPaint(top)
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = alertCardColors(paint),
        border = paint?.let { BorderStroke(Dimens.emphasisBorder, it.outline) },
    ) {
        Column(Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.cardPadding)) {
            Text(
                text = top.headline ?: top.event ?: stringResource(R.string.weather_alert),
                style = MaterialTheme.typography.titleMedium,
            )
            if (ranked.size > 1) {
                Text(
                    text = stringResource(R.string.alert_count, ranked.size),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
fun AlertList(
    alerts: List<WeatherAlert>,
    expandedId: String?,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ranked = rankedAlerts(alerts)
    val oneOpen = expandedId != null && ranked.any { it.id == expandedId }
    Column(modifier) {
        BackButton(onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (oneOpen) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
        ) {
            ranked.forEach { alert ->
                val expanded = alert.id == expandedId
                key(alert.id) {
                    AlertSummary(
                        alert = alert,
                        expanded = expanded,
                        share = !oneOpen,
                        onClick = { onSelect(alert.id) },
                        modifier = if (oneOpen) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertSummary(
    alert: WeatherAlert,
    expanded: Boolean,
    share: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val paint = alertPaint(alert)
    val title = alert.headline ?: alert.event ?: stringResource(R.string.weather_alert)
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = alertCardColors(paint),
        border = paint?.let { BorderStroke(Dimens.emphasisBorder, it.outline) },
    ) {
        if (expanded) {
            SelectionContainer {
                Column(
                    Modifier.padding(Dimens.screenPadding),
                    verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap),
                ) {
                    Text(text = title, style = MaterialTheme.typography.titleLarge)
                    alert.description?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    alert.instruction?.takeIf { it.isNotBlank() }?.let { instruction ->
                        Text(text = stringResource(R.string.alert_instruction), style = MaterialTheme.typography.titleMedium)
                        Text(instruction)
                    }
                }
            }
        } else {
            CompressedAlert(title, alert.description, alert.instruction, share)
        }
    }
}

@Composable
private fun CompressedAlert(title: String, description: String?, instruction: String?, fill: Boolean) {
    val titleStyle = MaterialTheme.typography.titleMedium
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val more = !instruction.isNullOrBlank()
    if (!fill) {
        Column(Modifier.padding(Dimens.screenPadding)) {
            Text(text = title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = titleStyle)
            if (!description.isNullOrBlank() || more) {
                Text(text = stringResource(R.string.alert_more), style = bodyStyle)
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val titleLine = textLine(titleStyle, density, Dimens.touchTarget / 2)
        val bodyLine = textLine(bodyStyle, density, Dimens.cardPadding)
        val bodyLines = ((maxHeight - Dimens.screenPadding * 2 - titleLine * 2) / bodyLine).toInt().coerceAtLeast(0)
        Column(Modifier.padding(Dimens.screenPadding)) {
            Text(text = title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = titleStyle)
            when {
                !description.isNullOrBlank() && bodyLines > 0 -> Text(
                    text = description,
                    maxLines = bodyLines,
                    overflow = TextOverflow.Ellipsis,
                    style = bodyStyle,
                )
                !description.isNullOrBlank() || more -> Text(
                    text = stringResource(R.string.alert_more),
                    style = bodyStyle,
                )
            }
        }
    }
}

private fun textLine(style: TextStyle, density: androidx.compose.ui.unit.Density, fallback: Dp): Dp {
    if (!style.lineHeight.isSpecified) return fallback
    return with(density) { style.lineHeight.toDp() }
}

@Composable
fun AlertDetail(alert: WeatherAlert, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        BackButton(onBack)
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
                Text(
                    text = alert.headline ?: alert.event ?: stringResource(R.string.weather_alert),
                    style = MaterialTheme.typography.titleLarge,
                )
                alert.description?.takeIf { it.isNotBlank() }?.let { Text(it) }
                alert.instruction?.takeIf { it.isNotBlank() }?.let { instruction ->
                    Text(text = stringResource(R.string.alert_instruction), style = MaterialTheme.typography.titleMedium)
                    Text(instruction)
                }
            }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = Dimens.touchTarget)) {
        Text(stringResource(R.string.back))
    }
}

private data class AlertPaint(val outline: Color, val fill: Color)

@Composable
private fun alertCardColors(paint: AlertPaint?) = if (paint == null) {
    CardDefaults.cardColors()
} else {
    CardDefaults.cardColors(containerColor = paint.fill, contentColor = Color.Black)
}

private fun alertPaint(alert: WeatherAlert): AlertPaint? {
    return when (alertMark(listOf(alert), Instant.now())) {
        AlertMark.ADVISORY -> AlertPaint(WeatherColors.alertAdvisory, Color.White)
        AlertMark.WATCH -> AlertPaint(WeatherColors.alertWatch, Color.White)
        AlertMark.WARNING -> AlertPaint(WeatherColors.alertWarning, Color.White)
        AlertMark.TORNADO -> AlertPaint(WeatherColors.alertWarning, WeatherColors.alertTornadoFill)
        null -> null
    }
}
