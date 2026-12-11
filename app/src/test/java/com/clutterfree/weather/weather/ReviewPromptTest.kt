package com.clutterfree.weather.weather

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class ReviewPromptTest {
    private val opened = Instant.parse("2026-12-01T15:00:00Z")

    @Test
    fun firstPromptWaitsAWeek() {
        val record = ReviewRecord(firstOpenAt = opened)
        assertFalse(reviewPromptDue(record, opened.plus(6, ChronoUnit.DAYS)))
        assertTrue(reviewPromptDue(record, opened.plus(7, ChronoUnit.DAYS)))
    }

    @Test
    fun secondPromptWaitsAMonthAfterTheFirstOffer() {
        val offered = opened.plus(7, ChronoUnit.DAYS)
        val record = ReviewRecord(firstOpenAt = opened, promptsShown = 1, lastPromptAt = offered)
        assertFalse(reviewPromptDue(record, offered.plus(29, ChronoUnit.DAYS)))
        assertTrue(reviewPromptDue(record, offered.plus(30, ChronoUnit.DAYS)))
    }

    @Test
    fun aLateReturnGetsOnePromptNotBoth() {
        val record = ReviewRecord(firstOpenAt = opened)
        assertTrue(reviewPromptDue(record, opened.plus(40, ChronoUnit.DAYS)))
        val afterFirst = record.copy(promptsShown = 1, lastPromptAt = opened.plus(40, ChronoUnit.DAYS))
        assertFalse(reviewPromptDue(afterFirst, opened.plus(40, ChronoUnit.DAYS)))
    }

    @Test
    fun storeListingAndASecondOfferBothStopTheCard() {
        val later = opened.plus(60, ChronoUnit.DAYS)
        assertFalse(reviewPromptDue(ReviewRecord(firstOpenAt = opened, openedStore = true), later))
        val twice = ReviewRecord(
            firstOpenAt = opened,
            promptsShown = 2,
            lastPromptAt = opened.plus(37, ChronoUnit.DAYS),
        )
        assertFalse(reviewPromptDue(twice, later))
    }
}
