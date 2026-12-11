package com.clutterfree.weather.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

class ForecastMathTest {
    @Test
    fun iconUrlUsesTheFirstConditionAndDropsTheRainChance() {
        val dual = parseIconUrl("https://api.weather.gov/icons/land/day/sct/rain?size=medium")
        val chance = parseIconUrl("https://api.weather.gov/icons/land/night/tsra,40?size=medium")
        val wind = parseIconUrl("https://api.weather.gov/icons/land/day/wind_bkn?size=medium")

        assertEquals(ParsedIcon(night = false, condition = "sct", windy = false), dual)
        assertEquals(ParsedIcon(night = true, condition = "tsra", windy = false), chance)
        assertEquals(ParsedIcon(night = false, condition = "bkn", windy = true), wind)
        assertEquals(ParsedIcon(night = false, condition = "skc", windy = false), parseIconUrl(null))
    }

    @Test
    fun nightCandidatesFallBackToTheDayFileThenClear() {
        assertEquals(
            listOf(
                "ic_wx_night_rain_snow",
                "ic_wx_night_rain",
                "ic_wx_day_rain_snow",
                "ic_wx_day_rain",
                "ic_wx_day_skc",
            ),
            iconCandidates(ParsedIcon(night = true, condition = "rain_snow", windy = false)),
        )
    }

    @Test
    fun chicagoSolsticeIsWithinAFewMinutesOfTheAlmanac() {
        val zone = ZoneId.of("America/Chicago")
        val sun = sunTimes(LocalDate.of(2026, 6, 21), 41.85, -87.65, zone)!!
        val rise = sun.sunrise.atZone(zone)
        val set = sun.sunset.atZone(zone)

        assertEquals(21, rise.dayOfMonth)
        assertEquals(5, rise.hour)
        assertTrue(abs(rise.minute - 15) <= 8)
        assertEquals(21, set.dayOfMonth)
        assertEquals(20, set.hour)
        assertTrue(abs(set.minute - 29) <= 8)
    }

    @Test
    fun daylightSwapKeepsTheConditionAndQuery() {
        val day = "https://api.weather.gov/icons/land/day/wind_bkn?size=medium"
        assertEquals("https://api.weather.gov/icons/land/night/wind_bkn?size=medium", withDaylight(day, night = true))
        assertEquals(day, withDaylight(day, night = false))
        assertNull(withDaylight(null, night = true))
    }

    @Test
    fun nightRunsUntilSunriseAndFromSunset() {
        val zone = ZoneId.of("America/Chicago")
        val latitude = 41.85
        val longitude = -87.65
        val sun = sunTimes(LocalDate.of(2026, 6, 21), latitude, longitude, zone)!!

        assertEquals(false, isNight(sun.sunrise, latitude, longitude, zone))
        assertEquals(true, isNight(sun.sunrise.minusSeconds(1), latitude, longitude, zone))
        assertEquals(false, isNight(sun.sunset.minusSeconds(1), latitude, longitude, zone))
        assertEquals(true, isNight(sun.sunset, latitude, longitude, zone))
        assertEquals(sun.sunset, nextDaylightChange(sun.sunrise, latitude, longitude, zone))
        val nextMorning = sunTimes(LocalDate.of(2026, 6, 22), latitude, longitude, zone)!!.sunrise
        assertEquals(nextMorning, nextDaylightChange(sun.sunset, latitude, longitude, zone))
    }

    @Test
    fun twilightIsTheDaylightHourAfterSunriseAndBeforeSunset() {
        val sunrise = Instant.parse("2026-06-21T10:15:00Z")
        val sunset = Instant.parse("2026-06-22T01:29:00Z")
        val sun = SunTimes(sunrise, sunset)
        val partly = ParsedIcon(night = false, condition = "sct", windy = false)

        assertTrue(twilightDaylight(sunrise, sun))
        assertTrue(twilightDaylight(sunrise.plus(Duration.ofMinutes(30)), sun))
        assertFalse(twilightDaylight(sunrise.plus(Duration.ofHours(1)), sun))
        assertFalse(twilightDaylight(sunrise.minus(Duration.ofMinutes(30)), sun))
        assertTrue(twilightDaylight(sunset.minus(Duration.ofMinutes(30)), sun))
        assertTrue(twilightDaylight(sunset.minus(Duration.ofHours(1)), sun))
        assertFalse(twilightDaylight(sunset, sun))
        assertFalse(twilightDaylight(sunset.plus(Duration.ofMinutes(30)), sun))
        assertEquals(
            listOf("ic_wx_twilight_sct", "ic_wx_day_sct", "ic_wx_day_skc"),
            iconCandidates(partly, twilight = true),
        )
        assertEquals(
            listOf("ic_wx_day_sct", "ic_wx_day_skc"),
            iconCandidates(partly),
        )
        assertEquals(
            listOf("ic_wx_night_sct", "ic_wx_day_sct", "ic_wx_day_skc"),
            iconCandidates(partly.copy(night = true), twilight = true),
        )
    }

    @Test
    fun widgetAlertUsesTheProductNameAndKeepsTheHighestInEffect() {
        val now = Instant.parse("2026-12-04T18:00:00Z")
        val advisory = alert("Wind Advisory")
        val watch = alert("Tornado Watch")
        val warning = alert("Severe Thunderstorm Warning")
        val tornado = alert(
            "Tornado Warning",
            description = "This is a Tornado Emergency for the city.",
        )
        val statement = alert("Special Weather Statement")
        val ended = alert("Winter Storm Warning", ends = now.minusSeconds(1))
        val later = alert("Flood Watch", onset = now.plusSeconds(60))

        assertEquals(AlertMark.ADVISORY, alertMark(listOf(advisory, statement), now))
        assertEquals(AlertMark.WATCH, alertMark(listOf(advisory, watch), now))
        assertEquals(AlertMark.WARNING, alertMark(listOf(watch, warning), now))
        assertEquals(AlertMark.TORNADO, alertMark(listOf(warning, tornado), now))
        assertEquals(AlertMark.WARNING, alertMark(listOf(alert("Tornado Warning")), now))
        assertEquals(AlertMark.ADVISORY, alertMark(listOf(ended, advisory), now))
        assertEquals(AlertMark.WATCH, alertMark(listOf(statement, ended, later), now))
        assertEquals(null, alertMark(listOf(statement, ended), now))
    }

    @Test
    fun morningAndEveningAreTheHourBesideSunriseAndSunset() {
        val sunrise = Instant.parse("2026-06-21T10:15:00Z")
        val sunset = Instant.parse("2026-06-22T01:29:00Z")
        val sun = SunTimes(sunrise, sunset)

        assertTrue(iconDarken(sunrise.minus(Duration.ofMinutes(30)), sun))
        assertFalse(iconDarken(sunrise.plus(Duration.ofMinutes(30)), sun))
        assertTrue(iconDarken(sunset.plus(Duration.ofMinutes(30)), sun))
        assertFalse(iconDarken(sunset.minus(Duration.ofMinutes(30)), sun))
    }

    @Test
    fun seasonMarkerUsesTheCityDateNotTheUtcDate() {
        val chicago = ZoneId.of("America/Chicago")
        val newYork = ZoneId.of("America/New_York")
        val losAngeles = ZoneId.of("America/Los_Angeles")

        assertEquals(SeasonMarker.SPRING_EQUINOX, seasonMarker(LocalDate.of(2026, 3, 20), chicago))
        assertNull(seasonMarker(LocalDate.of(2026, 3, 21), chicago))
        assertEquals(SeasonMarker.SUMMER_SOLSTICE, seasonMarker(LocalDate.of(2025, 6, 20), newYork))
        assertNull(seasonMarker(LocalDate.of(2025, 6, 21), newYork))
        assertEquals(SeasonMarker.FALL_EQUINOX, seasonMarker(LocalDate.of(2026, 9, 22), chicago))
        assertNull(seasonMarker(LocalDate.of(2026, 9, 23), chicago))
        assertEquals(SeasonMarker.WINTER_SOLSTICE, seasonMarker(LocalDate.of(2026, 12, 21), losAngeles))
        assertEquals(SeasonMarker.WINTER_SOLSTICE, seasonMarker(LocalDate.of(2027, 12, 21), newYork))
        assertNull(seasonMarker(LocalDate.of(2027, 12, 22), newYork))
    }

    @Test
    fun moonIconsFollowTheGeometricPhaseAndPrincipalNamesLastOneDay() {
        val zone = ZoneId.of("America/Chicago")
        val newMoon = Instant.parse("2026-11-09T07:02:00Z")
        val firstQuarter = Instant.parse("2026-11-17T11:48:00Z")
        val fullMoon = Instant.parse("2026-11-24T14:53:00Z")
        val lastQuarter = Instant.parse("2026-12-01T06:08:00Z")
        val nextNewMoon = Instant.parse("2026-12-09T00:52:00Z")

        assertEquals("ic_moon_day_00", moonIconName(0))
        assertEquals("ic_moon_day_15", moonIconName(15))
        assertEquals(MoonPhase.NEW, moonPhase(newMoon))
        assertEquals(0, moonIconIndex(newMoon))
        assertEquals(MoonPhase.WAXING_CRESCENT, moonPhase(newMoon.plus(Duration.ofDays(2))))
        assertEquals(MoonPhase.FIRST_QUARTER, moonPhase(firstQuarter))
        assertEquals(MoonPhase.WAXING_GIBBOUS, moonPhase(fullMoon.minus(Duration.ofDays(2))))
        assertEquals(MoonPhase.FULL, moonPhase(fullMoon))
        assertEquals(15, moonIconIndex(fullMoon))
        assertEquals(MoonPhase.WANING_GIBBOUS, moonPhase(fullMoon.plus(Duration.ofDays(2))))
        assertEquals(MoonPhase.LAST_QUARTER, moonPhase(lastQuarter))
        assertEquals(MoonPhase.WANING_CRESCENT, moonPhase(lastQuarter.plus(Duration.ofDays(2))))
        assertEquals(MoonPhase.NEW, moonPhase(nextNewMoon))
        assertEquals(0, moonIconIndex(nextNewMoon))

        assertEquals(MoonPhase.FIRST_QUARTER, moonPhase(noon(LocalDate.of(2026, 11, 17), zone)))
        assertEquals(MoonPhase.FULL, moonPhase(noon(LocalDate.of(2026, 11, 24), zone)))
        assertEquals(MoonPhase.WANING_GIBBOUS, moonPhase(noon(LocalDate.of(2026, 11, 25), zone)))

        var previous = moonIconIndex(newMoon)
        for (hour in 1..29 * 24) {
            val index = moonIconIndex(newMoon.plus(Duration.ofHours(hour.toLong())))
            assertTrue(Math.floorMod(index - previous, 30) <= 1)
            previous = index
        }
    }

    @Test
    fun civilDayPairsTheDaytimeHighWithTheNighttimeLow() {
        val zone = ZoneId.of("America/Chicago")
        val days = civilDays(
            dayNight = listOf(
                period("2026-11-20T12:00:00Z", daytime = true, celsius = 10.0),
                period("2026-11-21T00:00:00Z", daytime = false, celsius = 0.0),
            ),
            hourly = listOf(
                period("2026-11-20T18:00:00Z", daytime = true, celsius = 8.0, humidity = 40.0),
                period("2026-11-20T21:00:00Z", daytime = true, celsius = 9.0, humidity = 80.0),
            ),
            zone = zone,
            now = Instant.parse("2026-11-20T18:00:00Z"),
        )

        val day = days.single()
        assertEquals(LocalDate.of(2026, 11, 20), day.date)
        assertEquals(10.0, day.highCelsius!!, 0.01)
        assertEquals(0.0, day.lowCelsius!!, 0.01)
        assertEquals(40.0, day.humidityPercent!!, 0.01)
        assertTrue(day.verboseForecast().contains("High near 10"))
    }

    @Test
    fun civilDayUsesTheWarmestHourStillLeftWhenTheDaytimePeriodIsGone() {
        val zone = ZoneId.of("America/Chicago")
        val days = civilDays(
            dayNight = listOf(
                period("2026-11-21T00:00:00Z", daytime = false, celsius = 2.0),
            ),
            hourly = listOf(
                period("2026-11-20T22:00:00Z", daytime = true, celsius = 20.0),
                period("2026-11-20T23:00:00Z", daytime = true, celsius = 12.0),
                period("2026-11-21T00:00:00Z", daytime = true, celsius = 14.0),
                period("2026-11-21T01:00:00Z", daytime = true, celsius = 11.0),
                period("2026-11-21T06:00:00Z", daytime = false, celsius = 30.0),
            ),
            zone = zone,
            now = Instant.parse("2026-11-20T23:30:00Z"),
        )

        val day = days.single()
        assertEquals(LocalDate.of(2026, 11, 20), day.date)
        assertEquals(14.0, day.highCelsius!!, 0.01)
        assertEquals(2.0, day.lowCelsius!!, 0.01)
    }

    @Test
    fun alertsSortBySeverityThenMostRecent() {
        val older = Instant.parse("2026-11-20T12:00:00Z")
        val newer = Instant.parse("2026-11-21T12:00:00Z")
        val ranked = rankedAlerts(
            listOf(
                alert("minor", "Minor", newer),
                alert("old", "Extreme", older),
                alert("new", "Extreme", newer),
                alert("severe", "Severe"),
            ),
        )

        assertEquals(listOf("new", "old", "severe", "minor"), ranked.map { it.id })
    }

    @Test
    fun alertsPutAWarningAheadOfANewerAdvisory() {
        val older = Instant.parse("2026-11-20T12:00:00Z")
        val newer = Instant.parse("2026-11-21T12:00:00Z")
        val ranked = rankedAlerts(
            listOf(
                WeatherAlert("advisory", "Wind Advisory", "Minor", null, newer, null, null, "Stay indoors."),
                WeatherAlert("plain", "Tornado Warning", "Extreme", "Tornado Warning", newer, null, null, "Take cover."),
                WeatherAlert(
                    "emergency",
                    "Tornado Warning",
                    "Extreme",
                    "Tornado Emergency",
                    older,
                    null,
                    null,
                    "This is a tornado emergency.",
                ),
            ),
        )

        assertEquals(listOf("emergency", "plain", "advisory"), ranked.map { it.id })
    }

    @Test
    fun scrubberInterpolatesBetweenHours() {
        assertEquals(65.0, interpolate(listOf(0.0 to 60.0, 2.0 to 70.0), 1.0)!!, 0.01)
        assertNull(interpolate(emptyList(), 1.0))
    }

    @Test
    fun periodIndexFollowsTheHourContainingTheTime() {
        val start = Instant.parse("2026-11-20T15:00:00Z")
        val periods = listOf(
            period("2026-11-20T15:00:00Z", daytime = true, celsius = 1.0),
            period("2026-11-20T16:00:00Z", daytime = true, celsius = 2.0),
        )

        assertEquals(0.0, periodIndexAt(periods, start), 0.01)
        assertEquals(0.5, periodIndexAt(periods, start.plus(Duration.ofMinutes(30))), 0.01)
        assertEquals(1.5, periodIndexAt(periods, start.plus(Duration.ofMinutes(90))), 0.01)
    }

    private fun period(
        start: String,
        daytime: Boolean,
        celsius: Double,
        humidity: Double? = null,
    ) = ForecastPeriod(
        start = Instant.parse(start),
        end = Instant.parse(start).plus(Duration.ofHours(if (daytime && humidity == null && celsius == 10.0) 12 else 1)),
        isDaytime = daytime,
        temperatureCelsius = celsius,
        windSpeedMetersPerSecond = null,
        windSpeedHighMetersPerSecond = null,
        windDirection = null,
        shortForecast = "Clear",
        precipitationProbabilityPercent = null,
        iconUrl = null,
        relativeHumidityPercent = humidity,
        detailedForecast = "High near ${celsius.toInt()}.",
    )

    @Test
    fun currentTemperatureWalksFromTheReportToTheNextHour() {
        val reportedAt = Instant.parse("2026-11-26T16:10:00Z")
        val hourly = listOf(
            period("2026-11-26T17:00:00Z", daytime = true, celsius = 16.0),
            period("2026-11-26T18:00:00Z", daytime = true, celsius = 20.0),
        )

        assertEquals(10.0, currentTemperatureCelsius(reportedAt, 10.0, hourly, reportedAt)!!, 0.01)
        assertEquals(13.0, currentTemperatureCelsius(reportedAt, 10.0, hourly, Instant.parse("2026-11-26T16:35:00Z"))!!, 0.01)
        assertEquals(18.0, currentTemperatureCelsius(reportedAt, 10.0, hourly, Instant.parse("2026-11-26T17:30:00Z"))!!, 0.01)
        assertEquals(20.0, currentTemperatureCelsius(reportedAt, 10.0, hourly, Instant.parse("2026-11-26T19:00:00Z"))!!, 0.01)
        assertEquals(10.0, currentTemperatureCelsius(reportedAt, 10.0, emptyList(), Instant.parse("2026-11-26T18:00:00Z"))!!, 0.01)
    }

    @Test
    fun fastRefreshStaysOnForASevereSpeciOrAnActiveAlert() {
        val now = Instant.parse("2026-11-24T18:00:00Z")
        assertTrue(needsFastRefresh(report(severeSpeci = true), now))
        assertTrue(needsFastRefresh(report(alert = alert("1", "Severe", now.minusSeconds(60), now.plusSeconds(3600))), now))
        assertFalse(needsFastRefresh(report(alert = alert("1", "Severe", now.minusSeconds(3600), now.minusSeconds(60))), now))
        assertFalse(needsFastRefresh(report(alert = alert("1", "Minor", null, null)), now))
    }

    @Test
    fun refreshWaitIsTheTimeLeftInTheInterval() {
        val now = Instant.parse("2026-11-24T18:00:00Z")
        val fetched = now.minus(Duration.ofMinutes(20))
        assertEquals(Duration.ofMinutes(10), refreshWait(fetched, fast = false, now = now))
        assertEquals(Duration.ZERO, refreshWait(fetched, fast = true, now = now))
        assertEquals(Duration.ofMinutes(30), refreshWait(null, fast = false, now = now))
    }

    @Test
    fun compassPointRoundsToSixteenDirections() {
        assertEquals("N", compassPoint(0.0))
        assertEquals("N", compassPoint(355.0))
        assertEquals("ESE", compassPoint(112.5))
        assertEquals("W", compassPoint(-90.0))
    }

    private fun alert(
        event: String,
        onset: Instant? = null,
        ends: Instant? = null,
        description: String? = null,
    ) = WeatherAlert(
        id = event,
        event = event,
        severity = null,
        headline = null,
        onset = onset,
        ends = ends,
        instruction = null,
        description = description,
    )

    private fun report(severeSpeci: Boolean = false, alert: WeatherAlert? = null) = WeatherSnapshot(
        fetchedAt = Instant.EPOCH,
        observation = Observation(
            observedAt = null,
            stationName = null,
            temperatureCelsius = null,
            dewpointCelsius = null,
            windSpeedMetersPerSecond = null,
            windDirectionDegrees = null,
            windGustMetersPerSecond = null,
            heatIndexCelsius = null,
            windChillCelsius = null,
            relativeHumidityPercent = null,
            textDescription = null,
            iconUrl = null,
            severeSpeci = severeSpeci,
        ),
        hourly = emptyList(),
        dayNight = emptyList(),
        alerts = listOfNotNull(alert),
    )

    @Test
    fun extendedDaysKeepTheServiceDayAndFollowIt() {
        val serviceDate = LocalDate.of(2026, 12, 1)
        val later = LocalDate.of(2026, 12, 8)
        val service = CivilDay(serviceDate, 10.0, 0.0, 40.0, null, null)
        val same = ExtendedDay(serviceDate, 70, 40, 0, 50, 5, 180, "skc").toCivilDay(ZoneOffset.UTC)
        val extra = ExtendedDay(later, 60, 30, 12, 70, 8, 220, "rain").toCivilDay(ZoneOffset.UTC)
        val merged = mergeExtendedDays(listOf(service), listOf(same, extra))

        assertEquals(listOf(serviceDate, later), merged.map { it.date })
        assertFalse(merged[0].extended)
        assertTrue(merged[1].extended)
        assertEquals("https://api.weather.gov/icons/land/day/rain", merged[1].daytime?.iconUrl)
    }

    private fun noon(date: LocalDate, zone: ZoneId): Instant =
        date.atTime(AppConfig.NOON_HOUR, 0).atZone(zone).toInstant()

    private fun alert(id: String, severity: String, onset: Instant? = null, ends: Instant? = null) = WeatherAlert(
        id = id,
        event = severity,
        severity = severity,
        headline = severity,
        onset = onset,
        ends = ends,
        instruction = null,
        description = null,
    )
}
