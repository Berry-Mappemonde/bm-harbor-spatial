package org.berrymappemonde.harborspatial

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.berrymappemonde.harborspatial.data.BundleException
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.domain.EvaluatorInput
import org.berrymappemonde.harborspatial.domain.HarborEvaluator
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.spatial.SceneLayout
import org.berrymappemonde.harborspatial.spatial.comparePorts
import org.berrymappemonde.harborspatial.spatial.formatDate
import org.berrymappemonde.harborspatial.spatial.panelLocale
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun resource(name: String): String =
    requireNotNull(HarborEvaluatorVectorsTest::class.java.classLoader!!.getResource(name)) {
        "$name missing from test resources: run python3 scripts/sync_shared.py"
    }.readText(Charsets.UTF_8)

@Serializable
private data class Expected(
    val verdict: String,
    val reasons: List<String>,
    @SerialName("gap_km_display") val gapKmDisplay: String?,
    @SerialName("age_days") val ageDays: Long?,
    @SerialName("zone_match") val zoneMatch: Boolean?,
)

@Serializable
private data class Vector(val id: String, val input: EvaluatorInput, val expected: Expected)

@Serializable
private data class VectorsFile(val schema: String, val conventions: Map<String, kotlinx.serialization.json.JsonElement>, val vectors: List<Vector>)

class HarborEvaluatorVectorsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = json.decodeFromString(VectorsFile.serializer(), resource("evaluator_test_vectors.json"))

    @Test
    fun reasonOrderMatchesConventions() {
        val order = json.decodeFromJsonElement(ListSerializer(String.serializer()), file.conventions.getValue("reason_order"))
        assertEquals(order, ReasonCode.ORDER.map { it.name })
    }

    @Test
    fun everySharedVectorPasses() {
        assertTrue("no vectors loaded", file.vectors.isNotEmpty())
        val failures = file.vectors.mapNotNull { v ->
            val out = HarborEvaluator.evaluate(v.input)
            val actual = Expected(out.verdict.name, out.reasons.map { it.name }, out.gapKmDisplay, out.ageDays, out.zoneMatch)
            if (actual == v.expected) null else "${v.id}: expected ${v.expected}, got $actual"
        }
        assertTrue("${failures.size}/${file.vectors.size} vectors failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}

class BundleEscalesTest {
    private val loaded = BundleParser.parse(resource("harbor_spatial_bundle.json"))

    @Test
    fun ajaccioIsReady() {
        val ev = loaded.evaluations.getValue("ajaccio")
        assertEquals(Verdict.READY, ev.verdict)
        assertEquals("0.8", ev.gapKmDisplay)
        assertEquals(102L, ev.ageDays)
    }

    @Test
    fun marigotIsBlockedOnZoneAndGap() {
        val ev = loaded.evaluations.getValue("marigot")
        assertEquals(Verdict.BLOCKED, ev.verdict)
        assertEquals(listOf(ReasonCode.ZONE_MISMATCH, ReasonCode.GAP_OVER_LIMIT), ev.reasons)
        assertEquals("12.9", ev.gapKmDisplay)
    }

    @Test
    fun brokenBundlesAreRejected() {
        assertThrows(BundleException::class.java) { BundleParser.parse(null) }
        assertThrows(BundleException::class.java) { BundleParser.parse("{not json") }
        assertThrows(BundleException::class.java) { BundleParser.parse("""{"schema":"bm-harbor-spatial/bundle@0"}""") }
    }

    @Test
    fun canvasIsAnEaselNearVerticalAndFacesTheUser() {
        val layout = SceneLayout(loaded.bundle)
        assertEquals(80.0, layout.tiltDeg, 1e-9)
        assertTrue("easel angle ${layout.tiltDeg} must be 75..80 deg from horizontal", layout.tiltDeg in 75.0..80.0)
        val n = layout.canvasNormal()
        assertEquals(1.0, Math.sqrt(n.x * n.x + n.y * n.y + n.z * n.z), 1e-9)
        assertTrue("canvas normal must point toward the user (+z): ${n.z}", n.z > 0.95)
        assertTrue("canvas leans back, so its normal tilts up, never down: ${n.y}", n.y > 0.0)
        // Top edge is higher than the bottom edge by d * sin(tilt) and leans away from the user.
        val bottom = layout.tableToWorld(0.0, -layout.d / 2)
        val top = layout.tableToWorld(0.0, layout.d / 2)
        assertEquals(layout.d * kotlin.math.sin(layout.tilt), top.y - bottom.y, 1e-9)
        assertTrue("top leans away from the user", top.z < bottom.z)
        // Centre sits between chest and eye height (eye height token 1.52 m) and at the assumed reading distance.
        val c = layout.tableToWorld(0.0, 0.0)
        val centreHeight = c.y + 1.52
        assertEquals(1.30, centreHeight, 1e-6)
        assertTrue("centre height $centreHeight m must be chest-to-eye", centreHeight in 1.2..1.52)
        assertEquals(SceneLayout.ASSUMED_VOLUME_DISTANCE_M - 1.1, c.z, 1e-6)
        // Gaze elevation of the canvas edges from the eye (volume origin is at eye height, 1.1 m away): inside -36..+20 deg.
        val dist = SceneLayout.ASSUMED_VOLUME_DISTANCE_M
        val up = Math.toDegrees(kotlin.math.atan2(top.y, dist - top.z))
        val down = Math.toDegrees(kotlin.math.atan2(bottom.y, dist - bottom.z))
        assertTrue("top edge elevation $up", up in 0.0..20.0)
        assertTrue("bottom edge elevation $down", down in -36.0..0.0)
    }

    @Test
    fun oneMergedDetailPanelSitsJustAboveTheCanvasCentredAndStaysInsideTheVolume() {
        val layout = SceneLayout(loaded.bundle)
        val p = layout.panel
        val bezel = Dimensions.Table.BEZEL_M.toDouble()
        val canvasTop = layout.tableToWorld(0.0, layout.d / 2 + bezel, 0.0)
        val canvasCentre = layout.tableToWorld(0.0, 0.0)
        assertEquals("panel is centred horizontally", 0.0, p.centre.x, 1e-9)
        assertEquals("no yaw: the panel faces the user", 0.0, p.yawDeg, 1e-9)
        assertTrue("panel width ${p.widthM} m is 1.15..1.24 m (room above the canvas)", p.widthM in 1.15..1.24)
        assertTrue("panel pitched down toward the eye (15..35 deg): ${p.pitchDeg}", p.pitchDeg in 15.0..35.0)
        assertEquals("1:1 texture, no entity downscale (hit-testing)", 1.0, p.scale, 1e-9)
        // Bottom edge just above the canvas bezel top, no overlap.
        val yClear = p.bottomY - canvasTop.y
        assertEquals("bottom edge sits the token gap above the canvas bezel", Dimensions.Easel.PANEL_GAP_ABOVE_CANVAS_M.toDouble(), yClear, 1e-6)
        assertTrue("bottom edge does not overlap the canvas in Y (clearance $yClear m)", yClear >= 0.04 - 1e-6)
        assertTrue("bottom edge stays in front of the canvas top in Z (panel z=${p.bottomZ} canvas z=${canvasTop.z})", p.bottomZ > canvasTop.z + 0.05)
        assertTrue("whole panel is above the canvas top", p.bottomY > canvasTop.y)
        val centreHeight = p.centre.y + 1.52
        assertTrue("panel centre $centreHeight m is above the canvas (canvas top ${(canvasTop.y + 1.52)})", centreHeight > canvasTop.y + 1.52)
        assertTrue("reading distance ${p.readingDistanceM} m is close enough to read (0.70..0.90)", p.readingDistanceM in 0.70..0.90)
        val up = Math.toDegrees(kotlin.math.atan2(p.topY, SceneLayout.ASSUMED_VOLUME_DISTANCE_M - p.topZ))
        val down = Math.toDegrees(kotlin.math.atan2(p.bottomY, SceneLayout.ASSUMED_VOLUME_DISTANCE_M - p.bottomZ))
        assertTrue("panel bottom elevation $down is above the canvas and above the horizon", down in 10.0..30.0)
        assertTrue("panel top elevation $up is a look-up, under 65 deg", up in 40.0..65.0)
        val size = layout.volumeSizeM()
        assertTrue("panel inside the volume width", p.maxX <= size.x / 2 && p.minX >= -size.x / 2)
        assertTrue("pitched top inside the volume height (topY=${p.topY}, half=${size.y / 2})", p.topY <= size.y / 2)
        assertTrue("volume depth ${size.z} encloses the panel (|z| ${p.maxAbsZ})", p.maxAbsZ <= size.z / 2)
        val front = layout.tableToWorld(0.0, -layout.d / 2 - 0.04, 0.07)
        assertTrue("volume depth ${size.z} encloses the near/front corner z=${front.z}", front.z < size.z / 2)
        val bottom = layout.tableToWorld(0.0, -layout.d / 2, -0.05)
        assertTrue("banner and ledge inside the volume height", bottom.y - SceneLayout.BANNER_DROP_M >= -size.y / 2)
        assertTrue("volume width ${size.x} within the 2.16 m PICO limit", size.x <= 2.16 + 1e-6)
        assertTrue("volume height ${size.y} within the 2.16 m PICO limit (pitched corners, no clipping)", size.y <= 2.16 + 1e-6)
        assertTrue("volume depth ${size.z} within the 2.16 m PICO limit", size.z <= 2.16 + 1e-6)
        // Canvas itself is unchanged: still at 1.30 m, still in the same gaze band.
        assertEquals(1.30, canvasCentre.y + 1.52, 1e-6)
    }

    @Test
    fun panelTextIsAtLeast1_3TimesLargerThanThePreviousMergedPanel() {
        val previous = 2.5 // previous PANEL_TEXT_SCALE (the first merged panel)
        assertTrue(
            "text scale ${Dimensions.Easel.PANEL_TEXT_SCALE} >= 1.3x the previous $previous",
            Dimensions.Easel.PANEL_TEXT_SCALE / previous >= 1.3 - 1e-6,
        )
        val widthDp = Dimensions.Easel.PANEL_WIDTH_M * 1250
        val bodyDp = HarborTokens.TypeScale.SpatialPx.Body.SIZE * Dimensions.Easel.PANEL_TEXT_SCALE
        val chars = widthDp / (bodyDp * 0.55)
        assertTrue("about $chars characters per body line must be at least 45 (wider panel offsets the larger type)", chars >= 45)
    }

    @Test
    fun harbourViewsAreNoLongerShiftedAndMatchAPlainBboxFit() {
        val layout = SceneLayout(loaded.bundle)
        assertEquals(0.0f, Dimensions.Easel.FOCUS_SHIFT_LEFT_M, 0.0f)
        for (e in loaded.bundle.escales) {
            val plain = Projection.viewFromBbox(e.harbourView.bbox, layout.w, layout.d, SceneLayout.SHIFT_NEAR)
            val view = layout.views.getValue(e.id)
            assertEquals(plain.s, view.s, 1e-9)
            assertEquals(plain.cx, view.cx, 1e-9)
            assertEquals(plain.cy, view.cy, 1e-9)
        }
        assertEquals(Projection.viewFromBbox(loaded.bundle.corridor.overviewView.bbox, layout.w, layout.d), layout.overview)
    }

    @Test
    fun unchangedRecordsAgeIndependentlyOfTheChart() {
        val bundle = loaded.bundle
        val future = comparePorts(bundle, 90)
        assertEquals("2027-03-06", future.date)
        val byId = bundle.escales.map { it.id }.zip(future.results).toMap()
        assertEquals(listOf(ReasonCode.SOURCE_AGING), byId.getValue("ajaccio").reasons)
        assertEquals(Verdict.NEEDS_REVIEW, byId.getValue("ajaccio").verdict)
        assertEquals(Verdict.BLOCKED, byId.getValue("marigot").verdict)
        for ((id, result) in byId) {
            assertEquals(192L, result.ageDays)
            assertEquals(loaded.evaluations.getValue(id).gapKmDisplay, result.gapKmDisplay)
            assertEquals(loaded.evaluations.getValue(id).zoneMatch, result.zoneMatch)
        }
        assertTrue(comparePorts(bundle, 365).results.all { ReasonCode.SOURCE_EXPIRED in it.reasons })
        assertEquals(bundle.escales.map { loaded.evaluations.getValue(it.id) }, comparePorts(bundle, 0).results)
        assertEquals("2026-12-06", bundle.referenceDate)
    }

    @Test
    fun comparisonDoesNotInventMissingEvidence() {
        val bundle = loaded.bundle.copy(escales = loaded.bundle.escales.map { it.copy(primaryRecord = null) })
        for (result in comparePorts(bundle, 365).results) {
            assertEquals(listOf(ReasonCode.NO_OFFICIAL_RECORD), result.reasons)
            assertTrue(result.ageDays == null && result.gapKm == null && result.zoneMatch == null)
        }
        assertThrows(BundleException::class.java) {
            BundleParser.parse(loaded.raw.replace("2026-12-06", "2026-02-30"))
        }
    }

    @Test
    fun overviewGuideClearsTheChartAndFitsInsideTheVolume() {
        val layout = SceneLayout(loaded.bundle)
        val top = layout.tableToWorld(0.0, layout.d / 2 + Dimensions.Table.BEZEL_M)
        val guide = layout.guideCentre
        val volume = layout.volumeSizeM()
        // Allow two lines plus padding at the calibrated 1250 dp/m.
        val halfHeight = (2 * 42 + 32) / 2500.0
        assertTrue(guide.y - halfHeight > top.y)
        assertTrue(guide.y + halfHeight < volume.y / 2)
        assertTrue(kotlin.math.abs(guide.z) + halfHeight < volume.z / 2)
        assertTrue(kotlin.math.abs(guide.x) + 1100 / 2500.0 < volume.x / 2)
    }

    @Test
    fun englishAndFrenchStringsHaveTheSameKeysAndPlaceholders() {
        fun parse(path: String): Map<String, String> {
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(java.io.File(path))
            val out = linkedMapOf<String, String>()
            val strings = doc.getElementsByTagName("string")
            for (i in 0 until strings.length) out["string:" + strings.item(i).attributes.getNamedItem("name").nodeValue] = strings.item(i).textContent
            val plurals = doc.getElementsByTagName("plurals")
            for (i in 0 until plurals.length) {
                val n = plurals.item(i)
                val items = n.childNodes
                for (j in 0 until items.length) {
                    val it = items.item(j)
                    if (it.nodeName == "item") out["plurals:" + n.attributes.getNamedItem("name").nodeValue + ":" + it.attributes.getNamedItem("quantity").nodeValue] = it.textContent
                }
            }
            return out
        }
        val en = parse("src/main/res/values/strings.xml")
        val fr = parse("src/main/res/values-fr/strings.xml")
        assertEquals("same keys", en.keys, fr.keys)
        val ph = Regex("%\\d+\\$[sd]")
        for ((k, v) in en) assertEquals("placeholders of $k", ph.findAll(v).map { it.value }.sorted().toList(), ph.findAll(fr.getValue(k)).map { it.value }.sorted().toList())
        for ((k, v) in fr) assertTrue("FR string $k must not be empty", v.isNotBlank())
        // One EN string per reason code, per verdict, with the evaluator wording unchanged.
        val reasonKeys = ReasonCode.entries.map { "string:reason_" + it.name.lowercase() }
        assertTrue("every ReasonCode has a string", en.keys.containsAll(reasonKeys))
        for (r in ReasonCode.entries) assertEquals("EN wording of $r equals the evaluator label", r.label, en.getValue("string:reason_" + r.name.lowercase()))
        for (v in listOf("ready", "needs_review", "blocked")) assertTrue(en.containsKey("string:verdict_$v"))
    }

    @Test
    fun englishSafetyNoticeMatchesBundleBanner() {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(java.io.File("src/main/res/values/strings.xml"))
        val strings = doc.getElementsByTagName("string")
        var notice: String? = null
        for (i in 0 until strings.length) {
            if (strings.item(i).attributes.getNamedItem("name").nodeValue == "safety_notice") {
                notice = strings.item(i).textContent
                break
            }
        }
        assertEquals(loaded.bundle.safetyBanner, notice)
    }

    @Test
    fun biPortRecordsAttributionIsTheAssociationOnly() {
        // sources[] is carried in the shipped JSON (the Bundle model ignores unknown keys); check the raw asset.
        val root = kotlinx.serialization.json.Json.parseToJsonElement(loaded.raw) as kotlinx.serialization.json.JsonObject
        val sources = root.getValue("sources") as kotlinx.serialization.json.JsonArray
        val attributions = sources.map { (it as kotlinx.serialization.json.JsonObject) }
        val bi = attributions.first { it.getValue("id").toString().trim('"') == "bi-port-records" }
        assertEquals("Association Berry-Mappemonde", bi.getValue("attribution").toString().trim('"'))
        for (src in attributions) {
            val text = src.getValue("attribution").toString()
            assertFalse("source attribution must not contain a personal name: $text", Regex("filisetti|cl[eé]ment", RegexOption.IGNORE_CASE).containsMatchIn(text))
        }
    }

    @Test
    fun frenchDatesFollowTheLocaleAndEnglishKeepsTheUkStyle() {
        assertEquals("26 Aug 2026", formatDate("2026-08-26", panelLocale("en")))
        assertEquals("26 août 2026", formatDate("2026-08-26", panelLocale("fr")).replace("\u00a0", " "))
        assertEquals("not-a-date", formatDate("not-a-date"))
    }
}
