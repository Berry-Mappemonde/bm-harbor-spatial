package org.berrymappemonde.harborspatial.spatial

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.hypot
import org.berrymappemonde.harborspatial.data.LoadedBundle
import org.berrymappemonde.harborspatial.geo.P2
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.geo.View
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.ChartPalette
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Status

/** Which scale a map layer belongs to; hidden layers are disabled while the view is elsewhere. */
enum class Layer { ALWAYS, HARBOUR_AJACCIO, HARBOUR_MARIGOT, BORDER_MARIGOT }

private class Segment(val a: P2, val b: P2, val widthM: Float, val liftM: Float, val layer: Layer, val entity: Entity)

private class Marker(val m: P2, val entity: Entity, val escaleId: String, val beacon: Boolean)

/**
 * Procedural ECS content of the chart table. Lines are thin unit boxes re-placed each frame in table metres, so their
 * width stays constant while zooming and they are clipped to the table edges (no clipping planes needed).
 */
class SceneEntities(private val layout: SceneLayout, private val data: LoadedBundle) {
    val root = Entity()
    private val table = Entity()
    private val unitBox: MeshResource = MeshResource.createBox(Vector3(1f, 1f, 1f))
    private val materials = HashMap<Long, UnlitMaterial>()
    private val segments = ArrayList<Segment>()
    private val markers = ArrayList<Marker>()
    private val beaconByEntity = HashMap<Entity, String>()

    /** Parent a SpatialView attachment to the table so it rides the lectern tilt (table-local x east, y normal, -z north). */
    fun attachOnTable(entity: Entity) { table.addChild(entity) }

    fun escaleFor(hit: Entity?): String? {
        var e = hit
        while (e != null) {
            beaconByEntity[e]?.let { return it }
            e = e.getParent()
        }
        return null
    }

    private fun material(argb: Long): UnlitMaterial = materials.getOrPut(argb) {
        val a = ((argb shr 24) and 0xFF) / 255f
        UnlitMaterial.create(if (a < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f, 1f))
            setOpacity(a)
        }
    }

    private fun box(argb: Long, size: Vector3, mesh: MeshResource = unitBox): Entity = Entity().apply {
        components.set(ModelComponent(mesh, material(argb)))
        transform().setScaleVector(size)
    }

    // Every Entity gets a TransformComponent on creation (Entity docs); it is mutated in place, as in the WelcomeSpace sample.
    private fun Entity.transform(): TransformComponent = components.get<TransformComponent>()!!

    private fun line(coords: List<List<Double>>, argb: Long, widthM: Float, liftM: Float, layer: Layer) {
        val pts = coords.map { Projection.merc(it[0], it[1]) }
        for (i in 0 until pts.size - 1) addSegment(pts[i], pts[i + 1], argb, widthM, liftM, layer)
    }

    private fun addSegment(a: P2, b: P2, argb: Long, widthM: Float, liftM: Float, layer: Layer) {
        val e = box(argb, Vector3(1f, LINE_THICKNESS_M, widthM))
        table.addChild(e)
        segments += Segment(a, b, widthM, liftM, layer, e)
    }

    private fun ring(lon: Double, lat: Double, radiusM: Double, argb: Long, widthM: Float, layer: Layer) {
        val c = Projection.merc(lon, lat)
        val r = Projection.metresToMerc(radiusM, lat)
        val pts = (0..48).map { i -> val t = i / 48.0 * 2 * Math.PI; P2(c.x + r * kotlin.math.cos(t), c.y + r * kotlin.math.sin(t)) }
        for (i in 0 until 48) addSegment(pts[i], pts[i + 1], argb, widthM, 0.004f, layer)
    }

    fun build() {
        val b = data.bundle
        val t = Dimensions.Table
        val base = layout.tableToWorld(0.0, 0.0)
        table.transform().setPosition(Vector3(base.x.toFloat(), base.y.toFloat(), base.z.toFloat()))
        // EulerAngles are degrees (pitch about X); right-handed, -z away from the user: +pitch raises the far (north) edge.
        // Easel: 80 deg from horizontal, so the canvas is near-vertical, leans back a little and faces the user.
        table.transform().setEulerAngles(EulerAngles(Dimensions.Easel.TILT_DEG, 0f, 0f))
        root.addChild(table)
        table.addChild(box(ChartPalette.BEZEL, Vector3(t.WIDTH_M + 2 * t.BEZEL_M, t.THICKNESS_M, t.DEPTH_M + 2 * t.BEZEL_M)).also {
            it.transform().setPosition(Vector3(0f, -t.THICKNESS_M / 2, 0f))
        })
        table.addChild(box(ChartPalette.ABYSS, Vector3(t.WIDTH_M, 0.002f, t.DEPTH_M)).also { it.transform().setPosition(Vector3(0f, 0.001f, 0f)) })
        // Easel ledge under the canvas' lower edge (no CollisionComponent, so it never takes part in hit-testing).
        val e = Dimensions.Easel
        table.addChild(box(ChartPalette.BEZEL, Vector3(t.WIDTH_M + 2 * t.BEZEL_M, e.LEDGE_DEPTH_M, e.LEDGE_THICKNESS_M)).also {
            it.transform().setPosition(Vector3(0f, e.LEDGE_DEPTH_M / 2 - t.THICKNESS_M, t.DEPTH_M / 2 + t.BEZEL_M + e.LEDGE_THICKNESS_M / 2))
        })

        for (z in b.zones) {
            val argb = if (z.sovereign == "United Kingdom") ChartPalette.ZONE_UK else ChartPalette.ZONE_FR
            val opaque = argb or 0xFF000000
            z.polygons.flatten().forEach { line(it, opaque, 0.003f, 0.002f, Layer.ALWAYS) }
        }
        for (leg in b.corridor.legs) {
            line(leg.coordinates, ChartPalette.GLOW_CYAN, 0.016f, 0.0025f, Layer.ALWAYS)
            line(leg.coordinates, ChartPalette.SKY, 0.006f, 0.0035f, Layer.ALWAYS)
        }
        b.zoneBorders.filter { it.escaleId == "marigot" }.flatMap { it.lines }.filter { it.mrgid == 8412 }.forEach {
            line(it.coordinates, ChartPalette.BORDER_HIGHLIGHT, 0.010f, 0.0045f, Layer.BORDER_MARIGOT)
        }
        for (e in b.escales) {
            val layer = if (e.id == "ajaccio") Layer.HARBOUR_AJACCIO else Layer.HARBOUR_MARIGOT
            val verdict = data.evaluations.getValue(e.id).verdict
            val statusArgb = when (verdict.name) { "READY" -> Status.READY; "BLOCKED" -> Status.BLOCKED; else -> Status.NEEDS_REVIEW }
            val rec = e.primaryRecord
            if (rec != null) {
                // The tall overview beacon disappears at harbour scale. Keep the planned
                // stop visible as a blue sphere, distinct from the white record cube.
                val stop = box(ChartPalette.SKY_STRONG, Vector3(1f, 1f, 1f), MeshResource.createSphere(0.012f))
                table.addChild(stop)
                markers += Marker(Projection.merc(e.routeStop.lon, e.routeStop.lat), stop, e.id, false)
                val sig = e.uncertaintyProfile.sigmaXyM
                ring(rec.lon, rec.lat, sig.typical, ChartPalette.GLOW_AMBER or 0xFF000000, 0.004f, layer)
                ring(rec.lon, rec.lat, sig.max, ChartPalette.GLOW_AMBER, 0.003f, layer)
                addSegment(Projection.merc(e.routeStop.lon, e.routeStop.lat), Projection.merc(rec.lon, rec.lat), statusArgb, 0.008f, 0.006f, layer)
                markers += Marker(Projection.merc(rec.lon, rec.lat), box(0xFFFFFFFF, Vector3(0.018f, 0.018f, 0.018f)).also { table.addChild(it) }, e.id, false)
            }
            markers += Marker(Projection.merc(e.routeStop.lon, e.routeStop.lat), beacon(e.id, statusArgb), e.id, true)
        }
    }

    /** Status-coded beacon (pillar + head) with native PICO input: InteractableComponent + CollisionComponent, plus the official HoverEffectComponent (visual hover cue for gaze / pointer, no sound). */
    private fun beacon(id: String, argb: Long): Entity {
        val bt = Dimensions.Beacon
        val beacon = Entity()
        beacon.addChild(box(argb, Vector3(bt.RADIUS_M, bt.HEIGHT_M, bt.RADIUS_M)).also { it.transform().setPosition(Vector3(0f, bt.HEIGHT_M / 2, 0f)) })
        val head = MeshResource.createSphere(bt.RADIUS_M * 1.25f)
        beacon.addChild(box(argb, Vector3(1f, 1f, 1f), head).also { it.transform().setPosition(Vector3(0f, bt.HEIGHT_M, 0f)) })
        val hit = bt.HIT_RADIUS_M * 2
        val shape = ShapeResource.createBox(Vector3(hit, bt.HEIGHT_M + hit, hit)) // same call as the WelcomeSpace sample
        beacon.components.set(InteractableComponent())
        beacon.components.set(CollisionComponent(collisionShape = listOf(shape), physicsMaterial = PhysicsMaterialResource()))
        beacon.components.set(HoverEffectComponent()) // needs InteractableComponent + CollisionComponent, set above
        table.addChild(beacon)
        beaconByEntity[beacon] = id
        return beacon
    }

    private fun visible(layer: Layer, h: Map<String, Double>): Boolean = when (layer) {
        Layer.ALWAYS -> true
        Layer.HARBOUR_AJACCIO -> h.getValue("ajaccio") > 0.3
        Layer.HARBOUR_MARIGOT, Layer.BORDER_MARIGOT -> h.getValue("marigot") > 0.3
    }

    /** Re-places every segment and marker for the current view (called on each animation frame). */
    fun apply(v: View) {
        val hw = layout.w / 2
        val hd = layout.d / 2
        val h = layout.views.mapValues { (_, target) -> harbourness(v, target, layout.overview) }
        for (s in segments) {
            val clipped = if (visible(s.layer, h)) Projection.clip(Projection.toLocal(v, s.a), Projection.toLocal(v, s.b), hw, hd) else null
            if (clipped == null) {
                s.entity.enabled = false
                continue
            }
            val (a, b) = clipped
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len < 1e-5) {
                s.entity.enabled = false
                continue
            }
            s.entity.enabled = true
            s.entity.transform().apply {
                // table frame: x east, y normal, -z north
                setPosition(Vector3(((a.x + b.x) / 2).toFloat(), s.liftM, (-(a.y + b.y) / 2).toFloat()))
                setEulerAngles(EulerAngles(0f, Math.toDegrees(atan2(b.y - a.y, b.x - a.x)).toFloat(), 0f))
                setScaleVector(Vector3(len.toFloat(), LINE_THICKNESS_M, s.widthM))
            }
        }
        for (m in markers) {
            val p = Projection.toLocal(v, m.m)
            val inside = kotlin.math.abs(p.x) <= hw - 0.01 && kotlin.math.abs(p.y) <= hd - 0.01
            val shown = if (m.beacon) v.s < layout.overview.s * 40 else h.getValue(m.escaleId) > 0.3
            m.entity.enabled = inside && shown
            m.entity.transform().setPosition(Vector3(p.x.toFloat(), if (m.beacon) 0.002f else 0.012f, (-p.y).toFloat()))
        }
    }

    companion object {
        const val LINE_THICKNESS_M = 0.002f

        fun harbourness(v: View, target: View, overview: View): Double {
            if (v.s <= overview.s) return 0.0
            val lo = kotlin.math.ln(target.s / 10)
            val hi = kotlin.math.ln(target.s / 1.6)
            val t = ((kotlin.math.ln(v.s) - lo) / (hi - lo)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }
    }
}
