package org.berrymappemonde.harborspatial.domain

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

/** A review concerns the quality of a record, never the navigability of a port. */
internal enum class ReviewCheck {
    FIND_RECORD, CHECK_DATE, CHECK_ZONE, CHECK_POSITION, VERIFY_VALIDATION, CHECK_SOURCE,
}

internal enum class AgeBoundary { REVIEW, EXPIRY }

internal data class AgeEvent(
    val kind: AgeBoundary,
    val date: LocalDate,
    val before: Evaluation,
    val after: Evaluation,
)

internal data class ReviewPlan(
    val date: LocalDate,
    val original: Evaluation,
    val selected: Evaluation,
    val events: List<AgeEvent>,
    val refreshed: Evaluation?,
    val checks: List<ReviewCheck>,
) {
    val removedByRefresh: List<ReasonCode>
        get() = refreshed?.let { selected.reasons - it.reasons.toSet() }.orEmpty()

    val addedSinceReference: List<ReasonCode>
        get() = selected.reasons - original.reasons.toSet()
}

private fun reviewChecks(result: Evaluation): List<ReviewCheck> {
    val reasons = result.reasons
    if (ReasonCode.NO_OFFICIAL_RECORD in reasons) return listOf(ReviewCheck.FIND_RECORD)
    return buildList {
        if (ReasonCode.SOURCE_DATE_INVALID in reasons) add(ReviewCheck.CHECK_DATE)
        if (ReasonCode.ZONE_MISMATCH in reasons) add(ReviewCheck.CHECK_ZONE)
        if (ReasonCode.GAP_OVER_LIMIT in reasons || ReasonCode.GAP_REVIEW in reasons) {
            add(ReviewCheck.CHECK_POSITION)
        }
        if (ReasonCode.NOT_VALIDATED in reasons) add(ReviewCheck.VERIFY_VALIDATION)
        add(ReviewCheck.CHECK_SOURCE)
    }
}

/**
 * Use UTC age from the evaluator rather than the local day of the timestamp.
 * A source enters review at the lower limit and expires strictly AFTER the upper limit.
 * Keep events even when another reason already blocks the record.
 */
private fun ageEvents(input: EvaluatorInput, age: Long): List<AgeEvent> {
    val extractedDay = LocalDate.parse(input.referenceDate).minusDays(age)
    val review = ceil(input.thresholds.reviewAgeDays).toLong()
    val expiry = floor(input.thresholds.blockAgeDays).toLong() + 1
    fun event(kind: AgeBoundary, days: Long): AgeEvent {
        val date = extractedDay.plusDays(days)
        return AgeEvent(
            kind, date,
            HarborEvaluator.evaluate(input.copy(referenceDate = date.minusDays(1).toString())),
            HarborEvaluator.evaluate(input.copy(referenceDate = date.toString())),
        )
    }
    return listOf(event(AgeBoundary.REVIEW, review), event(AgeBoundary.EXPIRY, expiry))
}

internal fun reviewPlan(input: EvaluatorInput, date: LocalDate): ReviewPlan {
    val original = HarborEvaluator.evaluate(input)
    val snapshot = input.copy(referenceDate = date.toString())
    val current = HarborEvaluator.evaluate(snapshot)
    val age = original.ageDays
    val record = input.primaryRecord
    // A later simulation must not silently repair an invalid or future extraction date.
    val reliable = age != null && age >= 0 && (current.ageDays ?: -1L) >= 0
    val events = if (reliable && age != null) ageEvents(input, age) else emptyList()
    val fresh = if (reliable && record != null) {
        val rechecked = record.copy(extractedAt = date.toString() + "T00:00:00Z")
        HarborEvaluator.evaluate(snapshot.copy(primaryRecord = rechecked))
    } else null
    val checks = reviewChecks(if (reliable) current else original)
    return ReviewPlan(date, original, current, events, fresh, checks)
}

/** Session annotations are separate from the immutable bundle and its evaluations. */
internal data class ReviewKey(val port: String, val date: LocalDate)

internal data class ReviewNotes(
    private val marks: Map<ReviewKey, Set<ReviewCheck>> = emptyMap(),
) {
    operator fun get(key: ReviewKey): Set<ReviewCheck> = marks[key].orEmpty()

    fun toggle(key: ReviewKey, check: ReviewCheck): ReviewNotes {
        val old = this[key]
        val next = if (check in old) old - check else old + check
        return if (next.isEmpty()) clear(key) else ReviewNotes(marks + (key to next))
    }

    fun clear(key: ReviewKey) = ReviewNotes(marks - key)
}
