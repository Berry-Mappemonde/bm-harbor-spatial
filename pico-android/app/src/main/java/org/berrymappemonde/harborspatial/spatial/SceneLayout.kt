package org.berrymappemonde.harborspatial.spatial

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.geo.P2
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.geo.View
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

/** World point in the volume's content space: metres, x right, y up, z toward the user. */
data class V3(val x: Double, val y: Double, val z: Double)

/**
 * Pure placement maths (no PICO import, unit-tested). All inputs are token metres.
 * The volume centre is assumed at eye height, `ASSUMED_VOLUME_DISTANCE_M` in front of the user, so the canvas centre sits
 * at (Easel.CENTER_HEIGHT_M - eye_height_m) and (volume distance - Table.DISTANCE_M) relative to it, i.e. canvas centre z = ASSUMED_VOLUME_DISTANCE_M - Table.DISTANCE_M.
 * Calibrated on the PICO OS 6 emulator (PICO Emulator 6.3.0, PICO OS 0.11.53, Spatial SDK 6.3.4, 2026-12-06): `1.0f.metersToDp = 1250.0.dp`;
 * ASSUMED_VOLUME_DISTANCE_M = 1.1 kept (no change needed).
 *
 * The map is a canvas on an easel: `Dimensions.Easel.TILT_DEG` (80°) from horizontal, so it is near-vertical, leans back a little
 * and faces the user. Its centre is at `Easel.CENTER_HEIGHT_M` (1.30 m: between chest and eye height for the 1.52 m eye height token),
 * so for a straight-ahead gaze at 1.1 m the canvas spans about 0.8 m to 1.8 m (about -34° to +16° of gaze elevation).
 * ONE detail panel per port sits just above the canvas, centred horizontally (no side offset, no yaw), facing the user.
 * Its bottom edge is `Easel.PANEL_GAP_ABOVE_CANVAS_M` (0.05 m) above the canvas bezel top, so it does not overlap the map.
 * Because it sits above eye height it is pitched down (`PANEL_PITCH_DEG`, 34°) so the face looks toward the eye.
 * Size `PANEL_WIDTH_M` x `PANEL_HEIGHT_M` (1.20 x 0.80 m), centre about 0.84 m from the eye (`PANEL_FORWARD_M` 0.26 m).
 * The canvas stays at 1.30 m: lowering it would push the banner outside the ~2.16 m PICO volume (the volume is centred on the eye)
 * and would not reduce the neck angle. The 1:1 texture (explicit size in metres at window density, scale 1.0) is unchanged; hit-testing relies on it.
 * Beacons, route and surface labels are children of the canvas transform.
 */
class SceneLayout(bundle: Bundle) {
    val w = Dimensions.Table.WIDTH_M.toDouble()
    val d = Dimensions.Table.DEPTH_M.toDouble()
    val tiltDeg = Dimensions.Easel.TILT_DEG.toDouble()
    val tilt = Math.toRadians(tiltDeg)
    val tableCenter = V3(
        0.0,
        (Dimensions.Easel.CENTER_HEIGHT_M - Dimensions.Camera.EYE_HEIGHT_M).toDouble(),
        ASSUMED_VOLUME_DISTANCE_M - Dimensions.Table.DISTANCE_M,
    )
    val overview: View = Projection.viewFromBbox(bundle.corridor.overviewView.bbox, w, d)
    val views: Map<String, View> = bundle.escales.associate { it.id to Projection.viewFromBbox(it.harbourView.bbox, w, d, SHIFT_NEAR) }
    val beaconTopM = (Dimensions.Beacon.HEIGHT_M + Dimensions.Beacon.RADIUS_M * 1.25f).toDouble()

    /** Canvas frame (x east, y up the canvas, h along the normal) to volume space. Top edge (+y) is raised and leans back. */
    fun tableToWorld(x: Double, y: Double, h: Double = 0.0): V3 = V3(
        tableCenter.x + x,
        tableCenter.y + y * sin(tilt) + h * cos(tilt),
        tableCenter.z - y * cos(tilt) + h * sin(tilt),
    )

    /** Unit normal of the canvas face (towards the user: +z). */
    fun canvasNormal(): V3 = V3(0.0, cos(tilt), sin(tilt))

    // Just above the bezel, clear of the route and safety banner.
    val guideCentre = tableToWorld(0.0, d / 2 + Dimensions.Table.BEZEL_M).let {
        V3(it.x, it.y + 0.12, it.z + 0.16)
    }

    /**
     * The merged detail panel in volume space. +pitch turns the face downward toward the eye (the bottom edge leans
     * slightly back, the top edge slightly forward). Yaw is kept at 0: the panel is centred and faces the user.
     * Extents are the true pitched corners, which the volume must enclose.
     */
    data class PanelPlacement(
        val centre: V3, val pitchDeg: Double, val yawDeg: Double, val widthM: Double, val heightM: Double, val textScale: Double,
        val bottomY: Double, val topY: Double, val bottomZ: Double, val topZ: Double,
        val minX: Double, val maxX: Double, val maxAbsZ: Double, val scale: Double,
    ) {
        val readingDistanceM: Double get() = ASSUMED_VOLUME_DISTANCE_M - centre.z
    }

    val panel: PanelPlacement = run {
        val e = Dimensions.Easel
        val bezel = Dimensions.Table.BEZEL_M.toDouble()
        // Canvas bezel top: just above this, plus PANEL_GAP_ABOVE_CANVAS_M, sits the panel's bottom edge (no overlap).
        val canvasTop = tableToWorld(0.0, d / 2 + bezel, 0.0)
        val pitchDeg = e.PANEL_PITCH_DEG.toDouble()
        val pitch = Math.toRadians(pitchDeg)
        val hw = e.PANEL_WIDTH_M / 2.0
        val hh = e.PANEL_HEIGHT_M / 2.0
        // Local (0, +-hh) after +pitch (rotation about +x): y' = y cos, z' = y sin.
        val dyTop = hh * cos(pitch)
        val dzTop = hh * sin(pitch)
        val dyBot = -hh * cos(pitch)
        val dzBot = -hh * sin(pitch)
        val cy = canvasTop.y + e.PANEL_GAP_ABOVE_CANVAS_M - dyBot
        val cz = e.PANEL_FORWARD_M.toDouble()
        val c = V3(e.PANEL_CENTER_X_M.toDouble(), cy, cz)
        val bottomY = c.y + dyBot
        val topY = c.y + dyTop
        val bottomZ = c.z + dzBot
        val topZ = c.z + dzTop
        PanelPlacement(
            c, pitchDeg, 0.0, e.PANEL_WIDTH_M.toDouble(), e.PANEL_HEIGHT_M.toDouble(), e.PANEL_TEXT_SCALE.toDouble(),
            bottomY, topY, bottomZ, topZ, c.x - hw, c.x + hw, max(abs(bottomZ), abs(topZ)), 1.0 / e.PANEL_PIXEL_SCALE,
        )
    }

    /** Volume size (metres) enclosing the canvas, ledge, panels and banner, centred on the volume origin. */
    fun volumeSizeM(): V3 {
        val bezel = Dimensions.Table.BEZEL_M
        val ledge = Dimensions.Easel.LEDGE_DEPTH_M.toDouble()
        val thick = Dimensions.Table.THICKNESS_M.toDouble()
        // Corners of the canvas box (bezel included) from its back (h = -thickness) to the front of the ledge (h = +ledge depth).
        val ys = listOf(-d / 2 - bezel, d / 2 + bezel)
        val hs = listOf(-thick, ledge)
        val corners = ys.flatMap { y -> hs.map { h -> tableToWorld(0.0, y, h) } }
        val nearEdge = tableToWorld(0.0, -d / 2 - bezel, -thick)
        val bottom = nearEdge.y - BANNER_DROP_M - 0.1
        val halfH = max(abs(bottom), abs(panel.topY)) + 0.05
        val halfW = max(w / 2 + bezel, max(abs(panel.minX), abs(panel.maxX))) + 0.05
        val halfD = max(corners.maxOf { abs(it.z) }, panel.maxAbsZ) + 0.15
        return V3(2 * halfW, 2 * halfH, 2 * halfD)
    }

    fun local(v: View, lon: Double, lat: Double): P2 = Projection.toLocal(v, Projection.merc(lon, lat))

    companion object {
        const val ASSUMED_VOLUME_DISTANCE_M = 1.1
        const val SHIFT_NEAR = 0.06
        const val HALO_THICKNESS_M = 0.006
        const val MARKER_TOP_M = 0.03
        const val BANNER_DROP_M = 0.12
    }
}
