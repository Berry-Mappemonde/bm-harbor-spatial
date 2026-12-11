package org.berrymappemonde.harborspatial.spatial

import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.serialization.Serializable
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.data.OfficialRecord
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.EvaluatorInput
import org.berrymappemonde.harborspatial.domain.HarborEvaluator

@Serializable
internal data class LabText(val en: String, val fr: String) {
    fun local(locale: Locale) = if (locale.language == "fr") fr else en
}

@Serializable
internal data class LabCase(
    val id: String,
    val group: String,
    val title: LabText,
    val brief: LabText,
    val changes: LabChanges,
)

@Serializable
internal data class LabChanges(
    val record: String = "primary",
    val distance: String = "original",
    val zone: String = "original",
    val age: String = "original",
    val validation: String = "original",
)

internal val labOptions = linkedMapOf(
    "record" to listOf("primary", "alternate", "none"),
    "distance" to listOf("original", "zero", "review_below", "review", "block", "block_above"),
    "zone" to listOf("original", "match", "different", "unknown"),
    "age" to listOf("original", "today", "review_before", "review", "block", "expired", "future", "invalid"),
    "validation" to listOf("original", "yes", "no"),
)

internal fun LabChanges.option(field: String): String = when (field) {
    "record" -> record
    "distance" -> distance
    "zone" -> zone
    "age" -> age
    "validation" -> validation
    else -> error("Unknown lab field")
}

internal fun LabChanges.cycle(field: String, direction: Int = 1): LabChanges {
    val options = labOptions.getValue(field)
    val value = options[Math.floorMod(options.indexOf(option(field)) + direction, options.size)]
    return when (field) {
        "record" -> copy(record = value)
        "distance" -> copy(distance = value)
        "zone" -> copy(zone = value)
        "age" -> copy(age = value)
        else -> copy(validation = value)
    }
}

internal data class LabResult(
    val chart: Evaluation,
    val result: Evaluation,
    val input: EvaluatorInput,
    val selected: OfficialRecord?,
) {
    val added get() = result.reasons.filterNot { it in chart.reasons }
    val cleared get() = chart.reasons.filterNot { it in result.reasons }
    val retained get() = result.reasons.filter { it in chart.reasons }
}

internal fun experiment(bundle: Bundle, port: Escale, changes: LabChanges): LabResult {
    val chart = HarborEvaluator.evaluate(BundleParser.inputFromEscale(bundle, port))
    val selected = when (changes.record) {
        "none" -> null
        "alternate" -> port.hiddenRecords.firstOrNull()
        else -> port.primaryRecord
    }
    val base = BundleParser.inputFromEscale(bundle, port.copy(primaryRecord = selected))
    val rules = base.thresholds
    val record = base.primaryRecord
    val gap = when (changes.distance) {
        "zero" -> 0.0
        "review_below" -> maxOf(0.0, rules.reviewGapKm - 0.01)
        "review" -> rules.reviewGapKm
        "block" -> rules.blockGapKm
        "block_above" -> rules.blockGapKm + 0.01
        else -> null
    }
    val age: Long? = when (changes.age) {
        "today" -> 0L
        "future" -> -1L
        "review_before" -> ceil(rules.reviewAgeDays).toLong() - 1
        "review" -> ceil(rules.reviewAgeDays).toLong()
        "block" -> floor(rules.blockAgeDays).toLong()
        "expired" -> floor(rules.blockAgeDays).toLong() + 1
        else -> null
    }
    val stamp = when {
        changes.age == "invalid" -> ""
        age != null -> LocalDate.parse(base.referenceDate).minusDays(age).toString() + "T00:00:00Z"
        else -> record?.extractedAt.orEmpty()
    }
    val stopZone = when (changes.zone) {
        "unknown" -> null
        "match" -> record?.mrgid
        "different" -> if (record?.mrgid == 1) 2 else 1
        else -> base.stopZoneMrgid
    }
    val input = base.copy(
        stopZoneMrgid = stopZone,
        gapKm = gap,
        primaryRecord = record?.copy(
            extractedAt = stamp,
            validated = when (changes.validation) {
                "yes" -> true
                "no" -> false
                else -> record.validated
            },
        ),
    )
    return LabResult(chart, HarborEvaluator.evaluate(input), input, selected)
}
