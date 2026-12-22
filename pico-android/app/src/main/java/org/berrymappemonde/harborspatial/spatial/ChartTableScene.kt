package org.berrymappemonde.harborspatial.spatial

import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.metersToDp
import org.berrymappemonde.harborspatial.data.LoadedBundle
import org.berrymappemonde.harborspatial.domain.ReviewNotes
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.geo.View
import org.berrymappemonde.harborspatial.ui.SafetyBanner
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

private const val TAG = "HarborSpatial"
private val LABEL_IDS = listOf("label_ajaccio", "label_marigot", "label_gap", "label_border", "panel_detail", "guide", "banner")

/** Chart canvas on an easel in a volumetric container: corridor, beacons, animated corridor -> harbour zoom, one merged 3D detail panel in front at eye height. */
@Composable
fun ChartTableScene(data: LoadedBundle, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val layout = remember(data) { SceneLayout(data.bundle) }
    val scene = remember(data) { SceneEntities(layout, data) }
    var target by remember { mutableStateOf<String?>(null) } // null = overview (corridor scale)
    var settled by remember { mutableStateOf<String?>("overview") }
    var view by remember { mutableStateOf(layout.overview) }
    val progress = remember { Animatable(1f) }
    val attached = remember { HashMap<String, Entity>() }
    var notes by remember(data) { mutableStateOf(ReviewNotes()) }

    // Runtime dp<->metre ratio, logged once for the emulator check (README "dp <-> metre verification").
    val oneMetreDp = 1.0f.metersToDp
    LaunchedEffect(Unit) { Log.i(TAG, "1.0f.metersToDp = $oneMetreDp") }
    // Explicit world size (1.20 × 0.80 m) at the window density (1:1 texture, entity scale 1.0), so hit-testing lines up with the pixels.
    // Type scaled by the PANEL_TEXT_SCALE token (3.25, i.e. 1.3x the previous 2.5) so the copy stays readable above the canvas.
    val baseDensity = LocalDensity.current
    val panelDensity = Density(baseDensity.density, baseDensity.fontScale * Dimensions.Easel.PANEL_TEXT_SCALE)
    val evidenceSize = with(baseDensity) {
        IntSize(
            (Dimensions.Easel.PANEL_WIDTH_M * oneMetreDp.value).dp.roundToPx(),
            (Dimensions.Easel.PANEL_HEIGHT_M * oneMetreDp.value).dp.roundToPx(),
        )
    }

    LaunchedEffect(target) {
        val to = target?.let { layout.views.getValue(it) } ?: layout.overview
        val from = view
        // On launch the chart is already at overview. Keep its labels available immediately.
        if (from == to) {
            settled = target ?: "overview"
            return@LaunchedEffect
        }
        settled = null
        val farJump = from.s > layout.overview.s * 3 && to.s > layout.overview.s * 3 && to != from
        val legs = if (farJump) listOf(from to layout.overview, layout.overview to to) else listOf(from to to)
        val total = if (farJump) Dimensions.Motion.HARBOUR_TO_HARBOUR_MS else Dimensions.Motion.ZOOM_DURATION_MS
        legs.forEachIndexed { i, (a, b) ->
            val ms = if (farJump) (total * if (i == 0) 0.45f else 0.55f) else total
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = ms.toInt(), easing = LinearEasing)) {
                view = Projection.tweenView(a, b, Projection.easeInOutCubic(value.toDouble()))
            }
        }
        view = to
        settled = target ?: "overview"
    }

    val settledEscale = data.bundle.escales.firstOrNull { it.id == settled }
    Box(modifier) {
        SpatialView(
            modifier = Modifier.pointerInput(Unit) {
                // Native PICO OS 6 pointer / gaze-pinch tap on the beacons' collision shapes. No fake ray or controller.
                detectSpatialTapGesture(context = context, targetedToEntity = TargetEntity.any()) { tap ->
                    scene.escaleFor(tap.targetEntity)?.let { target = it }
                }
            },
            initial = { content, attachments ->
                scene.build()
                content.addEntity(scene.root)
                for (id in LABEL_IDS) attachments.entity(id)?.let { entity ->
                    if (id.startsWith("label_")) scene.attachOnTable(entity) else content.addEntity(entity)
                    attached[id] = entity
                }
                scene.apply(layout.overview)
            },
            update = { _, _ ->
                scene.apply(view) // `view` is Compose state read here, so SpatialView re-invokes update on every animation frame.
                placeAttachments(attached, layout, data, view, settled)
            },
            attachments = {
                for (e in data.bundle.escales) {
                    AttachmentPanel(id = "label_${e.id}") { BeaconLabel(e, data.evaluations.getValue(e.id)) { target = e.id } }
                }
                AttachmentPanel(id = "label_gap") { settledEscale?.let { GapLabel(data.evaluations.getValue(it.id)) } }
                AttachmentPanel(id = "label_border") { if (settled == "marigot") BorderLabel(data.bundle.zoneBorders.first().label) }
                AttachmentPanel(id = "panel_detail", size = evidenceSize) {
                    CompositionLocalProvider(LocalDensity provides panelDensity) {
                        settledEscale?.let {
                            DetailPanel(
                                it, data.evaluations.getValue(it.id), data.bundle,
                                notes = notes, updateNotes = { next -> notes = next },
                                onSelect = { id -> target = id }, onBack = { target = null },
                            )
                        }
                    }
                }
                AttachmentPanel(id = "guide") {
                    ChartGuide(settled == "overview", data.bundle.escales.firstOrNull { it.id == target }?.name)
                }
                AttachmentPanel(id = "banner") { SafetyBanner(spatial = true) }
            },
        )
    }
}

private fun Entity.place(p: V3, show: Boolean, pitchDeg: Double = 0.0, scale: Double = 1.0, yawDeg: Double = 0.0) {
    components.get<TransformComponent>()?.apply {
        setPosition(Vector3(p.x.toFloat(), p.y.toFloat(), p.z.toFloat()))
        setEulerAngles(EulerAngles(pitchDeg.toFloat(), yawDeg.toFloat(), 0f)) // +pitch turns the face downward, toward the eye
        setScaleVector(Vector3(scale.toFloat(), scale.toFloat(), scale.toFloat()))
    }
    enabled = show
}

/** Table-local metres: x east, y north on the surface, h along the normal (matches SceneEntities.apply). */
private fun Entity.placeOnTable(x: Double, y: Double, h: Double, show: Boolean) {
    components.get<TransformComponent>()?.setPosition(Vector3(x.toFloat(), h.toFloat(), (-y).toFloat()))
    enabled = show
}

private fun placeAttachments(a: Map<String, Entity>, layout: SceneLayout, data: LoadedBundle, v: View, settled: String?) {
    val atOverview = settled == "overview"
    // The guide and evidence panel share the space above the chart.
    a["guide"]?.place(layout.guideCentre, atOverview || settled == null, pitchDeg = 20.0)
    for (e in data.bundle.escales) {
        val p = layout.local(v, e.routeStop.lon, e.routeStop.lat)
        a["label_${e.id}"]?.placeOnTable(p.x, p.y, layout.beaconTopM + 0.05, atOverview)
    }
    val esc = data.bundle.escales.firstOrNull { it.id == settled }
    val rec = esc?.primaryRecord
    if (esc != null && rec != null) {
        val s = layout.local(v, esc.routeStop.lon, esc.routeStop.lat)
        val r = layout.local(v, rec.lon, rec.lat)
        a["label_gap"]?.placeOnTable((s.x + r.x) / 2 - 0.12, (s.y + r.y) / 2, 0.03, true)
        val border = data.bundle.zoneBorders.firstOrNull { it.escaleId == esc.id }
        val sm = Projection.merc(esc.routeStop.lon, esc.routeStop.lat)
        val rm = Projection.merc(rec.lon, rec.lat)
        val crossing = border?.lines?.filter { it.mrgid == 8412 }?.firstNotNullOfOrNull { line ->
            line.coordinates.map { Projection.merc(it[0], it[1]) }.zipWithNext().firstNotNullOfOrNull { (c, d) -> Projection.segmentIntersection(sm, rm, c, d) }
        }
        crossing?.let { Projection.toLocal(v, it) }?.let { a["label_border"]?.placeOnTable(it.x + 0.16, it.y, 0.03, true) }
            ?: a["label_border"]?.placeOnTable(0.0, 0.0, 0.0, false)
    } else {
        listOf("label_gap", "label_border").forEach { a[it]?.placeOnTable(0.0, 0.0, 0.0, false) }
    }
    // A missing record still needs its diagnosis and a way back to overview.
    val pp = layout.panel
    a["panel_detail"]?.place(pp.centre, esc != null, pp.pitchDeg, pp.scale, pp.yawDeg)
    a["banner"]?.place(layout.tableToWorld(0.0, -layout.d / 2, 0.0).let { V3(it.x, it.y - SceneLayout.BANNER_DROP_M, it.z + 0.05) }, true)
}
