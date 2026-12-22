package org.berrymappemonde.harborspatial.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.berrymappemonde.harborspatial.domain.EvaluatorInput
import org.berrymappemonde.harborspatial.domain.EvaluatorRecord
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.HarborEvaluator
import org.berrymappemonde.harborspatial.domain.LonLat
import org.berrymappemonde.harborspatial.domain.Thresholds

// Subset of shared/harbor_spatial_bundle.json (schema bm-harbor-spatial/bundle@1) used by the app.

const val BUNDLE_SCHEMA = "bm-harbor-spatial/bundle@1"

@Serializable
data class Zone(
    val mrgid: Int,
    val name: String,
    val geoname: String,
    val iso2: String,
    val sovereign: String,
    @SerialName("match_method") val matchMethod: String? = null,
)

@Serializable
data class OfficialRecord(
    val id: String,
    val name: String,
    val city: String? = null,
    @SerialName("zone_name") val zoneName: String? = null,
    val lon: Double,
    val lat: Double,
    val validated: Boolean,
    val mrgid: Int,
    @SerialName("source_urls") val sourceUrls: List<String> = emptyList(),
    @SerialName("extracted_at") val extractedAt: String,
    val zone: Zone? = null,
    @SerialName("hidden_reason") val hiddenReason: String? = null,
)

@Serializable
data class SigmaRange(val min: Double, val max: Double, val typical: Double)

@Serializable
data class S57(val catzoc: String, val quapos: Int)

@Serializable
data class NavimapProfile(val label: String, @SerialName("sigma_xy_m") val sigmaXyM: SigmaRange, val s57: S57)

@Serializable
data class NavimapProfiles(val disclaimer: String, val profiles: Map<String, NavimapProfile>)

@Serializable
data class UncertaintyProfile(val id: String, @SerialName("sigma_xy_m") val sigmaXyM: SigmaRange)

@Serializable
data class RouteStop(val name: String, val lon: Double, val lat: Double)

@Serializable
data class ViewBox(val bbox: List<Double>)

@Serializable
data class Escale(
    val id: String,
    val name: String,
    @SerialName("route_stop") val routeStop: RouteStop,
    @SerialName("stop_zone") val stopZone: Zone? = null,
    @SerialName("primary_record") val primaryRecord: OfficialRecord? = null,
    @SerialName("hidden_records") val hiddenRecords: List<OfficialRecord>,
    @SerialName("uncertainty_profile") val uncertaintyProfile: UncertaintyProfile,
    @SerialName("harbour_view") val harbourView: ViewBox,
)

@Serializable
data class CorridorLeg(val from: String, val to: String, val coordinates: List<List<Double>>)

@Serializable
data class Corridor(val legs: List<CorridorLeg>, @SerialName("overview_view") val overviewView: ViewBox)

@Serializable
data class ZoneOutline(val mrgid: Int, val sovereign: String, val polygons: List<List<List<List<Double>>>>)

@Serializable
data class BorderLine(val mrgid: Int, val coordinates: List<List<Double>>)

@Serializable
data class ZoneBorder(val id: String, @SerialName("escale_id") val escaleId: String, val label: String, val lines: List<BorderLine>)

@Serializable
data class Bundle(
    val schema: String,
    @SerialName("bundle_version") val bundleVersion: String,
    @SerialName("reference_date") val referenceDate: String,
    val thresholds: Thresholds,
    val corridor: Corridor,
    val zones: List<ZoneOutline>,
    @SerialName("zone_borders") val zoneBorders: List<ZoneBorder>,
    @SerialName("navimap_profiles") val navimapProfiles: NavimapProfiles,
    @SerialName("safety_banner") val safetyBanner: String,
    val escales: List<Escale>,
)

class BundleException(message: String) : Exception(message)

data class LoadedBundle(val raw: String, val bundle: Bundle, val evaluations: Map<String, Evaluation>)

object BundleParser {
    val json = Json { ignoreUnknownKeys = true }

    /** Same checks as parseBundle() in the workbench; throws BundleException. */
    fun parse(raw: String?): LoadedBundle {
        if (raw.isNullOrEmpty()) throw BundleException("Bundle file is missing.")
        val schema = try {
            json.parseToJsonElement(raw).let { (it as? kotlinx.serialization.json.JsonObject)?.get("schema")?.toString()?.trim('"') }
        } catch (e: Exception) {
            throw BundleException("Bundle is not valid JSON.")
        }
        if (schema != BUNDLE_SCHEMA) throw BundleException("Unsupported bundle schema \"$schema\" (expected \"$BUNDLE_SCHEMA\").")
        val bundle = try {
            json.decodeFromString(Bundle.serializer(), raw)
        } catch (e: Exception) {
            throw BundleException("Bundle content is incomplete: ${e.message}")
        }
        if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(bundle.referenceDate)) throw BundleException("Bundle reference_date is malformed.")
        if (runCatching { java.time.LocalDate.parse(bundle.referenceDate) }.isFailure) {
            throw BundleException("Bundle reference_date is not a calendar date.")
        }
        if (bundle.escales.map { it.id }.sorted() != listOf("ajaccio", "marigot")) {
            throw BundleException("Bundle must contain exactly the escales ajaccio and marigot.")
        }
        if (bundle.escales.any { it.harbourView.bbox.size != 4 }) throw BundleException("Escale harbour view missing.")
        if (bundle.corridor.legs.isEmpty()) throw BundleException("Bundle corridor is missing.")
        return LoadedBundle(raw, bundle, bundle.escales.associate { it.id to HarborEvaluator.evaluate(inputFromEscale(bundle, it)) })
    }

    fun inputFromEscale(bundle: Bundle, e: Escale): EvaluatorInput = EvaluatorInput(
        referenceDate = bundle.referenceDate,
        thresholds = bundle.thresholds,
        routeStop = LonLat(e.routeStop.lon, e.routeStop.lat),
        stopZoneMrgid = e.stopZone?.mrgid,
        primaryRecord = e.primaryRecord?.let { EvaluatorRecord(it.lon, it.lat, it.validated, it.mrgid, it.extractedAt) },
    )
}
