package com.clutterfree.weather.weather

import org.shredzone.commons.suncalc.MoonIllumination
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

data class ParsedIcon(
    val night: Boolean,
    val condition: String,
    val windy: Boolean,
)

data class SunTimes(
    val sunrise: Instant,
    val sunset: Instant,
)

enum class SeasonMarker {
    SPRING_EQUINOX,
    SUMMER_SOLSTICE,
    FALL_EQUINOX,
    WINTER_SOLSTICE,
}

enum class MoonPhase {
    NEW,
    WAXING_CRESCENT,
    FIRST_QUARTER,
    WAXING_GIBBOUS,
    FULL,
    WANING_GIBBOUS,
    LAST_QUARTER,
    WANING_CRESCENT,
}

/** Day icon 0 is new and 15 is full. The name is separate from this index. */
fun moonIconName(index: Int): String = "ic_moon_day_${index.coerceIn(0, MOON_ICON_COUNT - 1).toString().padStart(2, '0')}"

data class CivilDay(
    val date: LocalDate,
    val highCelsius: Double?,
    val lowCelsius: Double?,
    val humidityPercent: Double?,
    val daytime: ForecastPeriod?,
    val nighttime: ForecastPeriod?,
    val extended: Boolean = false,
    val precipitationMillimeters: Double? = null,
)

data class ExtendedDay(
    val date: LocalDate,
    val highFahrenheit: Int,
    val lowFahrenheit: Int,
    val precipHundredths: Int,
    val humidityPercent: Int,
    val windMph: Int,
    val windFromDegrees: Int,
    val condition: String,
)

fun parseIconUrl(url: String?): ParsedIcon {
    if (url.isNullOrBlank()) return ParsedIcon(night = false, condition = "skc", windy = false)
    val path = url.substringBefore("?").substringAfter("://").substringAfter("/")
    val parts = path.split("/").filter { it.isNotEmpty() }
    val icons = parts.indexOf("icons")
    val body = if (icons >= 0) parts.drop(icons + 1) else parts
    val timeIndex = body.indexOfFirst { it == "day" || it == "night" }
    val night = timeIndex >= 0 && body[timeIndex] == "night"
    val raw = if (timeIndex >= 0 && timeIndex + 1 < body.size) body[timeIndex + 1] else "skc"
    val code = raw.substringBefore(",")
    return ParsedIcon(
        night = night,
        condition = code.removePrefix("wind_"),
        windy = code == "blizzard" || code.startsWith("wind_"),
    )
}

/** Keeps the condition and swaps the day or night token. */
fun withDaylight(url: String?, night: Boolean): String? {
    if (url.isNullOrBlank()) return url
    val token = if (night) "night" else "day"
    val path = url.substringBefore("?")
    val query = url.substringAfter("?", "").let { if (url.contains("?")) "?$it" else "" }
    val segments = path.split("/").toMutableList()
    val index = segments.indexOfFirst { it == "day" || it == "night" }
    if (index < 0 || segments[index] == token) return url
    segments[index] = token
    return segments.joinToString("/") + query
}

/** True before sunrise and from sunset on. Null when the sun does not rise and set. */
fun isNight(time: Instant, latitude: Double, longitude: Double, zone: ZoneId): Boolean? {
    val sun = sunTimes(time.atZone(zone).toLocalDate(), latitude, longitude, zone) ?: return null
    return time.isBefore(sun.sunrise) || !time.isBefore(sun.sunset)
}

/** The next sunrise or sunset after [time], looking through tomorrow morning. */
fun nextDaylightChange(time: Instant, latitude: Double, longitude: Double, zone: ZoneId): Instant? {
    val date = time.atZone(zone).toLocalDate()
    val today = sunTimes(date, latitude, longitude, zone) ?: return null
    val tomorrow = sunTimes(date.plusDays(1), latitude, longitude, zone)
    return listOfNotNull(today.sunrise, today.sunset, tomorrow?.sunrise)
        .filter { it.isAfter(time) }
        .minOrNull()
}

fun iconCandidates(icon: ParsedIcon, twilight: Boolean = false): List<String> {
    val resolved = resolvedCondition(icon.condition)
    val conditions = listOf(icon.condition, resolved).distinct()
    val times = if (icon.night) listOf("night", "day") else listOf("day")
    return buildList {
        if (twilight && !icon.night) {
            for (condition in conditions) {
                add("ic_wx_twilight_$condition")
            }
        }
        for (time in times) {
            for (condition in conditions) {
                add("ic_wx_${time}_$condition")
            }
        }
        add("ic_wx_day_skc")
    }.distinct()
}

fun resolvedCondition(condition: String): String {
    CONDITION_ALIASES[condition]?.let { return it }
    if (condition == "rain_showers") return condition
    val head = condition.substringBefore("_")
    if (head != condition && head in PRECIP_HEADS) return head
    return condition
}

fun sunTimes(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): SunTimes? {
    val rise = sunEventHours(date, latitude, longitude, rising = true) ?: return null
    val set = sunEventHours(date, latitude, longitude, rising = false) ?: return null
    if (rise.isNaN() || set.isNaN()) return null
    val sunrise = utToInstant(date, rise)
    var sunset = utToInstant(date, set)
    if (!sunrise.isBefore(sunset)) sunset = sunset.plus(Duration.ofDays(1))
    if (!sunrise.isBefore(sunset)) return null
    return SunTimes(sunrise, sunset)
}

/**
 * True in the daylight hour after sunrise and the daylight hour before sunset.
 * A missing twilight picture falls back to the day icon. Night still starts at sunset and ends at sunrise.
 */
fun isTwilight(time: Instant, latitude: Double, longitude: Double, zone: ZoneId): Boolean {
    val sun = sunTimes(time.atZone(zone).toLocalDate(), latitude, longitude, zone) ?: return false
    return twilightDaylight(time, sun)
}

/** Daylight shoulder of [sun]. False at night, including the sunrise and sunset instants' night side. */
fun twilightDaylight(time: Instant, sun: SunTimes): Boolean {
    if (time.isBefore(sun.sunrise) || !time.isBefore(sun.sunset)) return false
    val window = Duration.ofHours(AppConfig.TWILIGHT_HOURS)
    val morning = time.isBefore(sun.sunrise.plus(window))
    val evening = !time.isBefore(sun.sunset.minus(window))
    return morning || evening
}

fun iconDarken(time: Instant, sun: SunTimes): Boolean {
    val morning = !time.isBefore(sun.sunrise.minus(Duration.ofHours(AppConfig.TWILIGHT_HOURS))) &&
        time.isBefore(sun.sunrise)
    val evening = time.isAfter(sun.sunset) &&
        !time.isAfter(sun.sunset.plus(Duration.ofHours(AppConfig.TWILIGHT_HOURS)))
    return morning || evening
}

fun moonIconIndex(time: Instant): Int {
    val index = (moonCycle(time) * MOON_ICON_COUNT).roundToInt()
    return Math.floorMod(index, MOON_ICON_COUNT)
}

fun moonPhase(time: Instant): MoonPhase {
    val cycle = moonCycle(time)
    return when {
        cycle < NEW_MOON_LIMIT || cycle >= NEW_MOON_RETURN -> MoonPhase.NEW
        cycle < FIRST_QUARTER_START -> MoonPhase.WAXING_CRESCENT
        cycle < WAXING_GIBBOUS_START -> MoonPhase.FIRST_QUARTER
        cycle < FULL_MOON_START -> MoonPhase.WAXING_GIBBOUS
        cycle < WANING_GIBBOUS_START -> MoonPhase.FULL
        cycle < LAST_QUARTER_START -> MoonPhase.WANING_GIBBOUS
        cycle < WANING_CRESCENT_START -> MoonPhase.LAST_QUARTER
        else -> MoonPhase.WANING_CRESCENT
    }
}

/**
 * The equinox or solstice whose instant falls on [date] in [zone].
 * Times are the Meeus polynomials for years 1000 through 3000, shifted from
 * terrestrial time to UTC. A minute or two of error does not change the civil date.
 */
fun seasonMarker(date: LocalDate, zone: ZoneId): SeasonMarker? {
    return SeasonMarker.entries.firstOrNull { marker ->
        seasonInstant(marker, date.year).atZone(zone).toLocalDate() == date
    }
}

private fun seasonInstant(marker: SeasonMarker, year: Int): Instant {
    val millennium = (year - SEASON_EPOCH_YEAR) / SEASON_MILLENNIUM
    val y2 = millennium * millennium
    val y3 = y2 * millennium
    val y4 = y3 * millennium
    val (base, linear, square, cubic, quartic) = when (marker) {
        SeasonMarker.SPRING_EQUINOX -> seasonTerms(2451623.80984, 365242.37404, 0.05169, -0.00411, -0.00057)
        SeasonMarker.SUMMER_SOLSTICE -> seasonTerms(2451716.56767, 365241.62603, 0.00325, 0.00888, -0.00030)
        SeasonMarker.FALL_EQUINOX -> seasonTerms(2451810.21715, 365242.01767, -0.11575, 0.00337, 0.00078)
        SeasonMarker.WINTER_SOLSTICE -> seasonTerms(2451900.05952, 365242.74049, -0.06223, -0.00823, 0.00032)
    }
    val terrestrial = base + linear * millennium + square * y2 + cubic * y3 + quartic * y4
    val years = year - SEASON_EPOCH_YEAR.toDouble()
    val deltaTSeconds = 62.92 + 0.32217 * years + 0.005589 * years * years
    val julianUtc = terrestrial - deltaTSeconds / SECONDS_PER_DAY
    val unixSeconds = (julianUtc - UNIX_JULIAN_DAY) * SECONDS_PER_DAY
    return Instant.ofEpochMilli(unixSeconds.roundToLong() * MILLIS_PER_SECOND)
}

private data class SeasonTerms(
    val base: Double,
    val linear: Double,
    val square: Double,
    val cubic: Double,
    val quartic: Double,
)

private fun seasonTerms(
    base: Double,
    linear: Double,
    square: Double,
    cubic: Double,
    quartic: Double,
) = SeasonTerms(base, linear, square, cubic, quartic)

/** Fraction of the lunation from the geometric phase. 0 is new and 0.5 is full. */
private fun moonCycle(time: Instant): Double {
    val phase = MoonIllumination.compute()
        .on(time.atZone(ZoneOffset.UTC))
        .execute()
        .phase
    val cycle = (phase + 180.0) / 360.0
    return cycle - floor(cycle)
}

fun civilDays(
    dayNight: List<ForecastPeriod>,
    hourly: List<ForecastPeriod>,
    zone: ZoneId,
    now: Instant,
): List<CivilDay> {
    val dates = dayNight.map { it.start.atZone(zone).toLocalDate() }.distinct()
    return dates.map { date ->
        val periods = dayNight.filter { it.start.atZone(zone).toLocalDate() == date }
        val daytime = periods.firstOrNull { it.isDaytime }
        val nighttime = periods.firstOrNull { !it.isDaytime }
        CivilDay(
            date = date,
            highCelsius = daytime?.temperatureCelsius ?: remainingDayHighCelsius(hourly, date, zone, now),
            lowCelsius = nighttime?.temperatureCelsius,
            humidityPercent = humidityNearNoon(hourly, date, zone),
            daytime = daytime,
            nighttime = nighttime,
        )
    }
}

fun ForecastPeriod.narrative(): String? =
    detailedForecast?.takeIf { it.isNotBlank() } ?: shortForecast?.takeIf { it.isNotBlank() }

private val COMPASS_POINTS = listOf(
    "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
    "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
)

fun compassPoint(degrees: Double): String {
    val step = Measures.DEGREES_PER_CIRCLE / COMPASS_POINTS.size
    val normalized = ((degrees % Measures.DEGREES_PER_CIRCLE) + Measures.DEGREES_PER_CIRCLE) % Measures.DEGREES_PER_CIRCLE
    return COMPASS_POINTS[((normalized + step / 2) / step).toInt() % COMPASS_POINTS.size]
}

fun CivilDay.verboseForecast(): String =
    listOfNotNull(daytime?.narrative(), nighttime?.narrative()).joinToString("\n\n")

/** Keeps a National Weather Service day when both sources have that date. */
fun mergeExtendedDays(service: List<CivilDay>, extended: List<CivilDay>): List<CivilDay> {
    val covered = service.map { it.date }.toSet()
    return (service + extended.filter { it.date !in covered }).sortedBy { it.date }
}

fun ExtendedDay.toCivilDay(zone: ZoneId): CivilDay {
    val noon = date.atTime(AppConfig.NOON_HOUR, 0).atZone(zone).toInstant()
    val high = fahrenheitToCelsius(highFahrenheit.toDouble())
    val low = fahrenheitToCelsius(lowFahrenheit.toDouble())
    val period = ForecastPeriod(
        start = noon,
        end = noon.plus(Duration.ofHours(1)),
        isDaytime = true,
        temperatureCelsius = high,
        windSpeedMetersPerSecond = windMph / Measures.MPH_PER_METER_PER_SECOND,
        windSpeedHighMetersPerSecond = null,
        windDirection = compassPoint(windFromDegrees.toDouble()),
        shortForecast = null,
        precipitationProbabilityPercent = null,
        iconUrl = "https://api.weather.gov/icons/land/day/$condition",
        relativeHumidityPercent = humidityPercent.toDouble(),
    )
    return CivilDay(
        date = date,
        highCelsius = high,
        lowCelsius = low,
        humidityPercent = humidityPercent.toDouble(),
        daytime = period,
        nighttime = null,
        extended = true,
        precipitationMillimeters = precipHundredths / 100.0 * Measures.MILLIMETERS_PER_INCH,
    )
}

private fun fahrenheitToCelsius(fahrenheit: Double): Double =
    (fahrenheit - Measures.FAHRENHEIT_OFFSET) / Measures.FAHRENHEIT_PER_CELSIUS

fun needsFastRefresh(snapshot: WeatherSnapshot, now: Instant): Boolean {
    if (snapshot.observation?.severeSpeci == true) return true
    return snapshot.alerts.any { alert ->
        val severity = alert.severity?.lowercase()
        val severe = severity == "severe" || severity == "extreme"
        severe && (alert.onset == null || !now.isBefore(alert.onset)) && (alert.ends == null || now.isBefore(alert.ends))
    }
}

/**
 * Current temperature from the station report toward the hourly forecast.
 * Before the report, and after the last forecast hour, the nearer sample is kept.
 */
fun currentTemperatureCelsius(
    observedAt: Instant?,
    observedCelsius: Double?,
    hourly: List<ForecastPeriod>,
    now: Instant,
): Double? {
    val reportedAt = observedAt
    val reported = observedCelsius
    if (reported == null || reportedAt == null) {
        return reported ?: hourly.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }?.temperatureCelsius
    }
    if (!now.isAfter(reportedAt)) return reported
    val upcoming = hourly
        .mapNotNull { period -> period.temperatureCelsius?.let { period.start to it } }
        .filter { it.first.isAfter(reportedAt) }
        .sortedBy { it.first }
    if (upcoming.isEmpty()) return reported
    val next = upcoming.firstOrNull { it.first.isAfter(now) }
    val previous = upcoming.lastOrNull { !it.first.isAfter(now) }
    if (next == null) return previous?.second ?: reported
    val start = previous?.first ?: reportedAt
    val startTemperature = previous?.second ?: reported
    val span = Duration.between(start, next.first).toMillis().coerceAtLeast(1)
    val into = Duration.between(start, now).toMillis().coerceIn(0, span)
    return startTemperature + into.toDouble() / span * (next.second - startTemperature)
}

/** How long to wait before the next refresh so the report does not sit past the open interval. */
fun refreshWait(fetchedAt: Instant?, fast: Boolean, now: Instant): Duration {
    val minutes = if (fast) AppConfig.FAST_REFRESH_MINUTES else AppConfig.OPEN_REFRESH_MINUTES
    val interval = Duration.ofMinutes(minutes)
    if (fetchedAt == null) return interval
    val age = Duration.between(fetchedAt, now).coerceAtLeast(Duration.ZERO)
    return (interval.minus(age)).coerceAtLeast(Duration.ZERO)
}

/** Corner mark for an alert that is in effect. Statements and outlooks are left out. */
enum class AlertMark {
    ADVISORY,
    WATCH,
    WARNING,
    TORNADO,
}

/**
 * Highest alert still on the active list. A watch counts as soon as it is issued, even when the
 * hazardous event's onset is later. A tornado emergency outranks every other warning.
 */
fun alertMark(alerts: List<WeatherAlert>, now: Instant): AlertMark? {
    return alerts.mapNotNull { alert ->
        if (!alertInEffect(alert, now)) null else classifyAlert(alert)
    }.maxByOrNull { it.rank }
}

private fun alertInEffect(alert: WeatherAlert, now: Instant): Boolean {
    return alert.ends == null || now.isBefore(alert.ends)
}

private fun classifyAlert(alert: WeatherAlert): AlertMark? {
    val event = alert.event?.trim()?.lowercase() ?: return null
    if (event == "tornado warning" && mentionsTornadoEmergency(alert)) return AlertMark.TORNADO
    return when {
        event.endsWith("warning") -> AlertMark.WARNING
        event.endsWith("watch") -> AlertMark.WATCH
        event.endsWith("advisory") -> AlertMark.ADVISORY
        else -> null
    }
}

private fun mentionsTornadoEmergency(alert: WeatherAlert): Boolean {
    val text = listOfNotNull(alert.headline, alert.description).joinToString("\n")
    return text.contains("tornado emergency", ignoreCase = true)
}

private val AlertMark.rank: Int
    get() = when (this) {
        AlertMark.ADVISORY -> 0
        AlertMark.WATCH -> 1
        AlertMark.WARNING -> 2
        AlertMark.TORNADO -> 3
    }

fun rankedAlerts(alerts: List<WeatherAlert>): List<WeatherAlert> =
    alerts.sortedWith(
        compareBy<WeatherAlert> { alert ->
            val mark = classifyAlert(alert)
            if (mark == null) Int.MAX_VALUE else -mark.rank
        }.thenBy { alert ->
            val rank = SEVERITY_RANK.indexOf(alert.severity?.lowercase())
            if (rank < 0) SEVERITY_RANK.size else rank
        }.thenByDescending { it.onset ?: Instant.EPOCH },
    )

fun interpolate(samples: List<Pair<Double, Double>>, at: Double): Double? {
    if (samples.isEmpty()) return null
    val sorted = samples.sortedBy { it.first }
    if (at <= sorted.first().first) return sorted.first().second
    if (at >= sorted.last().first) return sorted.last().second
    val upperIndex = sorted.indexOfFirst { it.first >= at }
    val upper = sorted[upperIndex]
    val lower = sorted[upperIndex - 1]
    val span = upper.first - lower.first
    if (span == 0.0) return upper.second
    val portion = (at - lower.first) / span
    return lower.second + portion * (upper.second - lower.second)
}

fun periodIndexAt(periods: List<ForecastPeriod>, time: Instant): Double {
    if (periods.isEmpty()) return 0.0
    if (!time.isAfter(periods.first().start)) return 0.0
    val last = periods.last()
    if (!time.isBefore(last.end)) return periods.size.toDouble()
    val index = periods.indexOfLast { !it.start.isAfter(time) }.coerceAtLeast(0)
    val period = periods[index]
    val span = Duration.between(period.start, period.end).toMillis().coerceAtLeast(1)
    val into = Duration.between(period.start, time).toMillis().coerceIn(0, span)
    return index + into.toDouble() / span
}

fun nightIndexBands(
    periods: List<ForecastPeriod>,
    zone: ZoneId,
    latitude: Double,
    longitude: Double,
): List<ClosedFloatingPointRange<Double>> {
    if (periods.isEmpty()) return emptyList()
    val startDate = periods.first().start.atZone(zone).toLocalDate()
    val endDate = periods.last().end.atZone(zone).toLocalDate()
    val ranges = mutableListOf<ClosedFloatingPointRange<Double>>()
    var date = startDate
    while (!date.isAfter(endDate)) {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        val sun = sunTimes(date, latitude, longitude, zone)
        if (sun == null) {
            addBand(ranges, periodIndexAt(periods, dayStart), periodIndexAt(periods, dayEnd))
        } else {
            addBand(ranges, periodIndexAt(periods, dayStart), periodIndexAt(periods, sun.sunrise))
            addBand(ranges, periodIndexAt(periods, sun.sunset), periodIndexAt(periods, dayEnd))
        }
        date = date.plusDays(1)
    }
    return ranges
}

/** Warmest hour still on [date]. The daytime period drops off once it ends, and this stands in for that high. */
private fun remainingDayHighCelsius(
    hourly: List<ForecastPeriod>,
    date: LocalDate,
    zone: ZoneId,
    now: Instant,
): Double? {
    return hourly.mapNotNull { period ->
        val temperature = period.temperatureCelsius ?: return@mapNotNull null
        val sameDay = period.start.atZone(zone).toLocalDate() == date
        if (sameDay && period.end.isAfter(now)) temperature else null
    }.maxOrNull()
}

private fun humidityNearNoon(
    hourly: List<ForecastPeriod>,
    date: LocalDate,
    zone: ZoneId,
): Double? {
    val noon = date.atTime(AppConfig.NOON_HOUR, 0).atZone(zone).toInstant()
    return hourly
        .asSequence()
        .filter { it.relativeHumidityPercent != null && it.start.atZone(zone).toLocalDate() == date }
        .minByOrNull { kotlin.math.abs(Duration.between(it.start, noon).seconds) }
        ?.relativeHumidityPercent
}

private fun addBand(
    ranges: MutableList<ClosedFloatingPointRange<Double>>,
    start: Double,
    end: Double,
) {
    if (end > start) ranges += start..end
}

private fun sunEventHours(
    date: LocalDate,
    latitude: Double,
    longitude: Double,
    rising: Boolean,
): Double? {
    val zenith = 90.8333
    val month = date.monthValue
    val year = date.year
    val day = date.dayOfMonth
    val n1 = floor(275.0 * month / 9.0)
    val n2 = floor((month + 9) / 12.0)
    val n3 = 1.0 + floor((year - 4.0 * floor(year / 4.0) + 2.0) / 3.0)
    val dayOfYear = n1 - (n2 * n3) + day - 30.0
    val longitudeHour = longitude / 15.0
    val approximate = dayOfYear + ((if (rising) 6.0 else 18.0) - longitudeHour) / 24.0
    val anomaly = (0.9856 * approximate) - 3.289
    val longitudeSun = wrap360(anomaly + (1.916 * sind(anomaly)) + (0.020 * sind(2.0 * anomaly)) + 282.634)
    var rightAscension = atanDegrees(0.91764 * tand(longitudeSun))
    val longitudeQuadrant = floor(longitudeSun / 90.0) * 90.0
    val ascensionQuadrant = floor(rightAscension / 90.0) * 90.0
    rightAscension = (rightAscension + (longitudeQuadrant - ascensionQuadrant)) / 15.0
    val sinDeclination = 0.39782 * sind(longitudeSun)
    val cosDeclination = cosd(asinDegrees(sinDeclination))
    val cosHour = (cosd(zenith) - (sinDeclination * sind(latitude))) / (cosDeclination * cosd(latitude))
    if (cosHour > 1.0 || cosHour < -1.0 || cosHour.isNaN()) return null
    val hourAngle = (if (rising) 360.0 - acosDegrees(cosHour) else acosDegrees(cosHour)) / 15.0
    val localMean = hourAngle + rightAscension - (0.06571 * approximate) - 6.622
    return wrap24(localMean - longitudeHour)
}

private fun utToInstant(date: LocalDate, utHours: Double): Instant {
    val millis = (utHours * Measures.MILLIS_PER_HOUR).roundToLong()
    return date.atStartOfDay().toInstant(ZoneOffset.UTC).plusMillis(millis)
}

private fun sind(degrees: Double): Double = sin(degrees * PI / 180.0)

private fun cosd(degrees: Double): Double = cos(degrees * PI / 180.0)

private fun tand(degrees: Double): Double = tan(degrees * PI / 180.0)

private fun asinDegrees(value: Double): Double = asin(value) * 180.0 / PI

private fun acosDegrees(value: Double): Double = acos(value) * 180.0 / PI

private fun atanDegrees(value: Double): Double = atan(value) * 180.0 / PI

private fun wrap360(value: Double): Double {
    val wrapped = value % 360.0
    return if (wrapped < 0) wrapped + 360.0 else wrapped
}

private fun wrap24(value: Double): Double {
    val wrapped = value % 24.0
    return if (wrapped < 0) wrapped + 24.0 else wrapped
}

private val CONDITION_ALIASES = mapOf(
    "rain_showers_hi" to "rain_showers",
    "tsra_sct" to "tsra",
    "tsra_hi" to "tsra",
    "dust" to "fog",
    "smoke" to "fog",
    "haze" to "fog",
    "hot" to "skc",
    "cold" to "skc",
    "blizzard" to "snow",
)

private val PRECIP_HEADS = setOf("rain", "snow", "sleet", "fzra")

private val SEVERITY_RANK = listOf("extreme", "severe", "moderate", "minor")

private const val SEASON_EPOCH_YEAR = 2000
private const val SEASON_MILLENNIUM = 1000.0
private const val UNIX_JULIAN_DAY = 2440587.5
private const val SECONDS_PER_DAY = 86400.0
private const val MILLIS_PER_SECOND = 1000
private const val MOON_ICON_COUNT = 30
private const val NEW_MOON_LIMIT = 0.017
private const val FIRST_QUARTER_START = 0.233
private const val WAXING_GIBBOUS_START = 0.268
private const val FULL_MOON_START = 0.483
private const val WANING_GIBBOUS_START = 0.518
private const val LAST_QUARTER_START = 0.733
private const val WANING_CRESCENT_START = 0.768
private const val NEW_MOON_RETURN = 0.983
