package com.clutterfree.weather.weather

object AppConfig {
    const val EXTENDED_VISIBLE_DAYS = 3
    const val EXTENDED_DAY_MIN = 1
    const val EXTENDED_DAY_MAX = 7
    const val RADAR_MILES = 50
    const val HOURLY_VISIBLE_HOURS = 6
    const val TODAY_GRAPH_HOURS = 12
    const val TODAY_GRAPH_LEAD_HOURS = 1L
    const val TODAY_AXIS_STEP_HOURS = 3
    const val EXTENDED_FORECAST_URL =
        "https://weather.devocosm.com/extended.json"
    const val PRIVACY_URL = "https://weather.devocosm.com/privacy.html"
    const val LAUNCH_REFRESH_MINUTES = 15L
    /** Days after the first open before Play may show the in-app review card. */
    const val REVIEW_FIRST_DAYS = 7L
    /** Days after that card before a second one, when the store listing has not been opened. */
    const val REVIEW_LATER_DAYS = 30L
    const val REVIEW_PROMPT_LIMIT = 2
    /** How often the open app advances the interpolated current temperature. */
    const val TEMPERATURE_STEP_MINUTES = 5L
    /** Shortest reliable background redraw. WorkManager periodic work cannot be shorter. */
    const val WIDGET_REDRAW_MINUTES = 15L
    const val WIDGET_REFRESH_MINUTES = 30L
    const val WIDGET_SEEK_ATTEMPTS = 10
    const val WIDGET_SEEK_SECONDS = 30L
    const val WIDGET_HOUR_COUNT = 2
    const val OPEN_REFRESH_MINUTES = 30L
    const val FAST_REFRESH_MINUTES = 10L
    const val PLACE_SUGGESTIONS = 8
    /** A fix farther than this from every bundled city is outside the country. */
    const val US_NEAREST_MILES = 200.0
    const val DETAIL_COLUMNS = 2
    const val NOON_HOUR = 12
    const val EXTENDED_GRID_DEGREES = 0.25
    const val EXTENDED_MATCH_DEGREES = 0.5
    const val TWILIGHT_HOURS = 1L
    /** Font scale where overlaid labels give way to a stacked layout. 1.3 is the system's Large setting. */
    const val LARGE_FONT_SCALE = 1.3f
    const val AXIS_LABEL_EM = 4
    const val TODAY_ICON_WEIGHT = 0.36f
    const val TODAY_GRAPH_WEIGHT = 0.64f
    const val TODAY_TEMPERATURE_WEIGHT = 1.2f
    const val TODAY_HIGH_LOW_WEIGHT = 1f
    const val DEFAULT_TEMPERATURE_CELSIUS = 15.0
    const val TEMPERATURE_WINDOW_FAHRENHEIT = 50.0
    const val TEMPERATURE_PAD_FAHRENHEIT = 2.0
    const val WIND_SCALE_MPH = 40.0
    const val WIND_PAD_MPH = 2.0
    const val WINDY_MPH = 18.0
    const val PERCENT_SCALE = 100.0
    const val TEMPERATURE_GRADIENT_STEPS = 32
    const val NIGHT_BAND_ALPHA = 0.08f
    const val DAY_TINT_ALPHA = 0.06f
    const val PAST_OVERLAY_ALPHA = 0.38f
    const val ICON_DARKEN_ALPHA = 0.18f
    const val HOUR_PANEL_ALPHA = 0.07f
    const val GRIDLINE_ALPHA = 0.22f
    const val GRIDLINE_PERCENT = 50.0
    const val TIP_BACKGROUND_ALPHA = 0.85f
    const val WIDE_MAIN_FRACTION = 0.55f
    const val VERTICAL_HOURLY_PLOT_FRACTION = 0.9f
    const val VERTICAL_EXTENDED_PLOT_FRACTION = 0.7f
    const val RADAR_FRAMES = 6
    const val RADAR_FRAME_STEP_MINUTES = 10L
    const val RADAR_FRAME_MILLIS = 600L
    const val RADAR_LOOP_HOLD_MILLIS = 1_500L
    const val RADAR_REFRESH_MINUTES = 5L
    const val RADAR_MIN_ZOOM = 4.0
    const val RADAR_MAX_ZOOM = 11.0
    const val RADAR_MIN_TILE_ZOOM = 3
    const val RADAR_MAX_TILE_ZOOM = 10
    const val RADAR_TILE_ZOOM_DROP = 1
    const val RADAR_TILE_PX = 256
    const val RADAR_TILE_CACHE = 256
    const val RADAR_MAX_LABELS = 40
    const val RADAR_TILE_REQUESTS = 4
    const val RADAR_LABEL_HALO_PX = 4f
    const val RADAR_ALPHA = 0.75f
    const val RADAR_TAB_ALPHA = 0.92f
    const val RADAR_STATE_ALPHA = 0.7f
    const val RADAR_COUNTY_ALPHA = 0.25f
    val RADAR_MILES_CHOICES = listOf(25, 50, 100, 200)
    const val MOON_BADGE_FRACTION = 0.324f
    const val WIND_BADGE_FRACTION = 0.40f
    const val ICON_CANVAS_PX = 160f
    const val TEMPERATURE_FLOOR_F = 0.0
    const val TEMPERATURE_FREEZING_F = 32.0
    const val TEMPERATURE_COOL_F = 55.0
    const val TEMPERATURE_MILD_F = 75.0
    const val TEMPERATURE_HOT_F = 95.0
    const val TEMPERATURE_EXTREME_F = 115.0
}
