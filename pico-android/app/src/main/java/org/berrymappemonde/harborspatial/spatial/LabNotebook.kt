package org.berrymappemonde.harborspatial.spatial

import android.content.SharedPreferences
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.*
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.data.OfficialRecord
import org.berrymappemonde.harborspatial.domain.HarborEvaluator
import org.berrymappemonde.harborspatial.domain.LonLat

@Serializable
internal data class LabPin(val id: String, val serial: Int, val changes: LabChanges)

internal class LabShelf(private val prefs: SharedPreferences, private val key: String) {
    fun read(): List<LabPin> = runCatching {
        Json.decodeFromString<List<LabPin>>(prefs.getString(key, "[]") ?: "[]")
            .filter { p -> p.serial > 0 && labOptions.all { (f, opts) -> p.changes.option(f) in opts } }
            .distinctBy { it.id }.take(8)
    }.getOrDefault(emptyList())

    fun pin(changes: LabChanges): Boolean {
        val old = read()
        if (old.any { it.changes == changes }) return true
        if (old.size >= 8) return false
        val next = (old.maxOfOrNull { it.serial } ?: 0) + 1
        store(old + LabPin(UUID.randomUUID().toString(), next, changes))
        return true
    }

    fun remove(id: String) = store(read().filterNot { it.id == id })

    private fun store(pins: List<LabPin>) {
        prefs.edit().putString(key, Json.encodeToString(pins)).apply()
    }
}

internal data class RelativePosition(
    val distanceKm: Double, val bearingDeg: Double?, val eastKm: Double, val northKm: Double,
)

internal fun relativePosition(port: Escale, record: OfficialRecord): RelativePosition {
    val stop = port.routeStop
    val distance = HarborEvaluator.haversineKm(LonLat(stop.lon, stop.lat), LonLat(record.lon, record.lat))
    if (distance < 0.000001) return RelativePosition(distance, null, 0.0, 0.0)
    val a = Math.toRadians(stop.lat)
    val b = Math.toRadians(record.lat)
    val delta = Math.toRadians(record.lon - stop.lon)
    val theta = atan2(sin(delta) * cos(b), cos(a) * sin(b) - sin(a) * cos(b) * cos(delta))
    return RelativePosition(distance, (Math.toDegrees(theta) + 360.0) % 360.0,
        distance * sin(theta), distance * cos(theta))
}

internal fun sharedCitations(port: Escale): Map<String, Int> {
    val counts = linkedMapOf<String, Int>()
    (listOfNotNull(port.primaryRecord) + port.hiddenRecords).forEach { record ->
        record.sourceUrls.filter { it.startsWith("https://") || it.startsWith("http://") }
            .distinct().forEach { url -> counts[url] = (counts[url] ?: 0) + 1 }
    }
    return counts
}
