package org.berrymappemonde.harborspatial

import kotlinx.serialization.json.Json
import kotlin.random.Random
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.spatial.*
import org.junit.Assert.*
import org.junit.Test

class LabCaseTest {
    private fun asset(name: String) = requireNotNull(javaClass.classLoader!!.getResource(name)).readText()
    private val chart = BundleParser.parse(asset("harbor_spatial_bundle.json"))
    private val cases = Json.decodeFromString<List<LabCase>>(asset("cases.json"))
    private val words = Json.decodeFromString<Map<String,LabText>>(asset("words.json"))
    private val ajaccio = chart.bundle.escales.first { it.id == "ajaccio" }
    private val marigot = chart.bundle.escales.first { it.id == "marigot" }

    @Test fun curriculumFitsTheEvaluatorAndLocalisationCatalogues() {
        assertEquals(cases.size,cases.map { it.id }.toSet().size)
        cases.forEach { item ->
            assertTrue(item.title.fr.isNotBlank() && item.brief.en.isNotBlank())
            labOptions.forEach { (field, values) ->
                assertTrue(item.changes.option(field) in values)
                values.forEach { assertTrue(words.containsKey(it)) }
            }
            chart.bundle.escales.forEach { port ->
                val attempt = experiment(chart.bundle,port,item.changes)
                assertEquals(chart.evaluations[port.id],attempt.chart)
                assertEquals(attempt.result.reasons.toSet(),(attempt.added+attempt.retained).toSet())
            }
        }
    }

    @Test fun changingOneInputNeverFixesUnrelatedFlags() {
        val near = experiment(chart.bundle,marigot,LabChanges(distance="zero"))
        assertEquals(listOf(ReasonCode.GAP_OVER_LIMIT),near.cleared)
        assertEquals(listOf(ReasonCode.ZONE_MISMATCH),near.retained)
        val both = experiment(chart.bundle,marigot,LabChanges(distance="zero",zone="match"))
        assertEquals(Verdict.READY,both.result.verdict)
        assertEquals(Verdict.BLOCKED,both.chart.verdict)
    }

    @Test fun alternateIsNeverSubstitutedForPrimaryOutsideTheExperiment() {
        val alt = experiment(chart.bundle,ajaccio,LabChanges(record="alternate"))
        assertEquals(ajaccio.hiddenRecords.first().id,alt.selected?.id)
        assertTrue(ReasonCode.NOT_VALIDATED in alt.result.reasons)
        val absent = experiment(chart.bundle,marigot,LabChanges(record="alternate"))
        assertEquals(listOf(ReasonCode.NO_OFFICIAL_RECORD),absent.result.reasons)
        assertEquals(Verdict.READY,chart.evaluations[ajaccio.id]?.verdict)
    }

    @Test fun controlsWrapAtBothEnds() {
        labOptions.forEach { (key,values) ->
            var change = LabChanges()
            repeat(values.size) { change = change.cycle(key) }
            assertEquals(LabChanges(),change)
            assertEquals(LabChanges(),change.cycle(key,-1).cycle(key,1))
        }
    }

    @Test fun assessmentPrioritisesMissesAndAvoidsUnavailableAlternatives() {
        val missed = cases.first { it.group=="combined" && it.changes.record!="alternate" }
        val selected = assessmentDeck(cases,false,setOf(missed.id),Random(12))
        assertEquals(5,selected.size)
        assertEquals(4,selected.distinctBy { it.group }.size)
        assertTrue(missed in selected)
        assertFalse(selected.any { it.changes.record=="alternate" })
    }

    @Test fun relativePositionsUseTrueDistanceAndHandleCoincidence() {
        val record = requireNotNull(marigot.primaryRecord)
        val delta = relativePosition(marigot,record)
        assertEquals(12.9,delta.distanceKm,0.06)
        assertEquals(delta.distanceKm,kotlin.math.hypot(delta.eastKm,delta.northKm),0.000001)
        val same = relativePosition(marigot,record.copy(lon=marigot.routeStop.lon,lat=marigot.routeStop.lat))
        assertNull(same.bearingDeg)
        assertTrue(sharedCitations(ajaccio).values.any { it==2 })
    }
}
