package com.clutterfree.weather.weather

import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Play does not report whether a review was submitted, or whether the card appeared.
 * [openedStore] is the only signal that the user chose the store listing.
 * The timed card is offered at most twice: a week after first open, then a month after that offer.
 */
data class ReviewRecord(
    val firstOpenAt: Instant,
    val promptsShown: Int = 0,
    val lastPromptAt: Instant? = null,
    val openedStore: Boolean = false,
)

fun reviewPromptDue(record: ReviewRecord, now: Instant): Boolean {
    if (record.openedStore || record.promptsShown >= AppConfig.REVIEW_PROMPT_LIMIT) return false
    val anchor = if (record.promptsShown == 0) {
        record.firstOpenAt
    } else {
        record.lastPromptAt ?: return false
    }
    val waitDays = if (record.promptsShown == 0) AppConfig.REVIEW_FIRST_DAYS else AppConfig.REVIEW_LATER_DAYS
    return !now.isBefore(anchor.plus(waitDays, ChronoUnit.DAYS))
}
