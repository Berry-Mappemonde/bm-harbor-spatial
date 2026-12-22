package org.berrymappemonde.harborspatial

import java.time.LocalDate
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.domain.AgeBoundary
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.ReviewCheck
import org.berrymappemonde.harborspatial.domain.ReviewKey
import org.berrymappemonde.harborspatial.domain.ReviewNotes
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.domain.reviewPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPlanTest {
    private val raw = requireNotNull(javaClass.classLoader?.getResource("harbor_spatial_bundle.json")).readText()
    private val loaded = BundleParser.parse(raw)
    private val bundle = loaded.bundle
    private val reference = LocalDate.parse(bundle.referenceDate)
    private fun input(id: String) = BundleParser.inputFromEscale(bundle, bundle.escales.first { it.id == id })

    @Test
    fun boundariesUseSourceDayRatherThanTheBundleDate() {
        val plan = reviewPlan(input("ajaccio"), reference)
        val (review, expiry) = plan.events
        assertEquals(AgeBoundary.REVIEW, review.kind)
        assertEquals("2027-02-22", review.date.toString())
        assertEquals(179L, review.before.ageDays)
        assertEquals(Verdict.READY, review.before.verdict)
        assertEquals(180L, review.after.ageDays)
        assertEquals(Verdict.NEEDS_REVIEW, review.after.verdict)
        assertEquals(AgeBoundary.EXPIRY, expiry.kind)
        assertEquals("2027-08-27", expiry.date.toString())
        assertEquals(365L, expiry.before.ageDays)
        assertEquals(Verdict.NEEDS_REVIEW, expiry.before.verdict)
        assertEquals(366L, expiry.after.ageDays)
        assertEquals(Verdict.BLOCKED, expiry.after.verdict)
    }

    @Test
    fun refreshOnlyChangesAgeAndLeavesTheChartAlone() {
        val plan = reviewPlan(input("ajaccio"), reference.plusDays(365))
        val refreshed = requireNotNull(plan.refreshed)
        assertEquals(0L, refreshed.ageDays)
        assertEquals(Verdict.READY, refreshed.verdict)
        assertEquals(listOf(ReasonCode.SOURCE_EXPIRED), plan.removedByRefresh)
        assertEquals(plan.selected.gapKm, refreshed.gapKm)
        assertEquals(plan.selected.zoneMatch, refreshed.zoneMatch)
        assertEquals(loaded.evaluations.getValue("ajaccio"), plan.original)
        assertEquals(102L, plan.original.ageDays)
    }

    @Test
    fun refreshCannotResolveSpatialBlockers() {
        val plan = reviewPlan(input("marigot"), reference.plusDays(90))
        val fresh = requireNotNull(plan.refreshed)
        assertEquals(Verdict.BLOCKED, fresh.verdict)
        assertEquals(listOf(ReasonCode.ZONE_MISMATCH, ReasonCode.GAP_OVER_LIMIT), fresh.reasons)
        assertEquals(listOf(ReasonCode.SOURCE_AGING), plan.addedSinceReference)
        assertEquals(listOf(ReviewCheck.CHECK_ZONE, ReviewCheck.CHECK_POSITION, ReviewCheck.CHECK_SOURCE), plan.checks)
        assertTrue(plan.events.all { it.before.verdict == it.after.verdict })
    }

    @Test
    fun noSpeculativeDateForMissingOrInvalidEvidence() {
        val base = input("ajaccio")
        val missing = reviewPlan(base.copy(primaryRecord = null), reference)
        assertEquals(listOf(ReviewCheck.FIND_RECORD), missing.checks)
        assertNull(missing.refreshed)
        assertTrue(missing.events.isEmpty())
        for (timestamp in listOf("bad date", "2027-01-01T00:00:00Z")) {
            val record = requireNotNull(base.primaryRecord).copy(extractedAt = timestamp)
            val plan = reviewPlan(base.copy(primaryRecord = record), reference.plusDays(365))
            assertTrue(plan.events.isEmpty())
            assertNull(plan.refreshed)
            assertTrue(ReviewCheck.CHECK_DATE in plan.checks)
        }
    }

    @Test
    fun configuredThresholdsUtcAndValidationSurviveSimulation() {
        val base = input("ajaccio")
        val record = requireNotNull(base.primaryRecord).copy(
            extractedAt = "2026-12-06T00:30:00+02:00", validated = false,
        )
        val thresholds = base.thresholds.copy(reviewAgeDays = 2.0, blockAgeDays = 4.0)
        val plan = reviewPlan(base.copy(primaryRecord = record, thresholds = thresholds), reference.plusDays(5))
        assertEquals(reference.plusDays(1), plan.events.first().date)
        assertEquals(reference.plusDays(4), plan.events.last().date)
        assertEquals(listOf(ReasonCode.NOT_VALIDATED), plan.refreshed?.reasons)
        assertTrue(ReviewCheck.VERIFY_VALIDATION in plan.checks)
    }

    @Test
    fun progressIsScopedToPortAndScenario() {
        val first = ReviewKey("ajaccio", reference)
        val second = ReviewKey("marigot", reference)
        val later = first.copy(date = reference.plusDays(90))
        val notes = ReviewNotes().toggle(first, ReviewCheck.CHECK_SOURCE)
        assertTrue(notes[second].isEmpty())
        assertTrue(notes[later].isEmpty())
        val both = notes.toggle(second, ReviewCheck.CHECK_ZONE)
        assertEquals(notes, both.clear(second))
        assertEquals(ReviewNotes(), notes.toggle(first, ReviewCheck.CHECK_SOURCE))
    }
}
