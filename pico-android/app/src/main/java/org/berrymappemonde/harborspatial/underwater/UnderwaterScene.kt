package org.berrymappemonde.harborspatial.underwater

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.metersToDp
import kotlin.math.atan2
import kotlin.math.hypot
import org.berrymappemonde.harborspatial.data.BundleLoadResult
import org.berrymappemonde.harborspatial.data.LocalBundleLoader
import org.berrymappemonde.harborspatial.spatial.SceneLayout
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.ChartPalette
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

/** Second spatial view, own entities, so the chart scene file stays untouched. */
@Composable
fun UnderwaterTable() {
    val context = LocalContext.current
    val result = remember { LocalBundleLoader.load(context) }
    if (result is BundleLoadResult.Ok) UnderwaterScene(SceneLayout(result.data.bundle))
}

@Composable
private fun UnderwaterScene(layout: SceneLayout) {
    val frame = remember { shippedFrame() }
    val lang = LocalConfiguration.current.locales[0].language
    val copy = remember(lang) { underwaterCopy(frame, if (lang == "fr") "fr" else "en") }
    val oneMetreDp = 1.0f.metersToDp
    val density = LocalDensity.current
    val readout = with(density) {
        IntSize(
            (0.34f * oneMetreDp.value).dp.roundToPx(),
            (0.40f * oneMetreDp.value).dp.roundToPx(),
        )
    }
    val entities = remember(layout) { UnderwaterEntities(layout, frame) }
    val attached = remember { HashMap<String, Entity>() }
    SpatialView(
        initial = { content, attachments ->
            entities.build()
            content.addEntity(entities.root)
            attachments.entity("underwater_readout")?.let { entity ->
                entities.attach(entity)
                attached["underwater_readout"] = entity
            }
            entities.placeReadout(attached["underwater_readout"])
        },
        update = { _, _ -> entities.placeReadout(attached["underwater_readout"]) },
        attachments = {
            AttachmentPanel(id = "underwater_readout", size = readout) {
                UnderwaterReadout(copy, frame)
            }
        },
    )
}

private fun toneFor(state: SensorState): Color = when (state) {
    SensorState.DROPOUT -> Harbor.amber
    SensorState.ABSENT -> Harbor.fg3
    SensorState.LIVE -> Harbor.fg
}

@Composable
private fun UnderwaterReadout(copy: UnderwaterCopy, frame: UnderwaterFrame) {
    // Amber only for a sensor that stops; no sensor at all is a neutral state, not a fault.
    val depthColor = toneFor(frame.depth.state)
    val swingColor = toneFor(frame.swing.state)
    Column(Modifier.background(Harbor.panel, RoundedCornerShape(10.dp)).padding(10.dp)) {
        HText(copy.title, Harbor.type.title, Harbor.text)
        // Target margin, not a measurement: neutral text, never the READY green.
        HText(copy.pilotFoot, Harbor.type.body, Harbor.text)
        HText("${copy.draft} · ${copy.loa}", Harbor.type.meta, Harbor.fg3)
        HText(copy.exampleNote, Harbor.type.meta, Harbor.fg3)
        HText(copy.depth, Harbor.type.body, depthColor)
        HText(copy.swingName, Harbor.type.body, Harbor.fg)
        HText(copy.swing, Harbor.type.meta, swingColor)
    }
}

/** Table-local underwater inset: x east, y along the canvas normal, z south (down the easel). */
private class UnderwaterEntities(private val layout: SceneLayout, private val frame: UnderwaterFrame) {
    val root = Entity()
    private val table = Entity()
    private val unitBox: MeshResource = MeshResource.createBox(Vector3(1f, 1f, 1f))
    private val materials = HashMap<Long, UnlitMaterial>()

    fun attach(entity: Entity) { table.addChild(entity) }

    fun build() {
        val base = layout.tableToWorld(0.0, 0.0)
        table.transform().setPosition(Vector3(base.x.toFloat(), base.y.toFloat(), base.z.toFloat()))
        table.transform().setEulerAngles(EulerAngles(Dimensions.Easel.TILT_DEG, 0f, 0f))
        root.addChild(table)

        val inset = insetFromCenter(layout.w, layout.d)
        val drawn = diagram(frame)
        val x = inset.x.toFloat()
        val z0 = inset.south.toFloat()
        val keel = drawn.keelDepthM.toFloat()
        val end = drawn.pilotFootEndDepthM.toFloat()
        val water = 0x667DD3FCL
        slab(x + 0.02f, z0 + end / 2f, 0.16f, end, water)
        bar(x + 0.02f, z0, z0 + keel, 0.028f, ChartPalette.BEZEL, 0.008f)
        bar(x + 0.02f, z0 + keel, z0 + end, 0.036f, ChartPalette.MUTED, 0.010f)
        val ringColor = when {
            drawn.ringDropout -> ChartPalette.GLOW_AMBER or 0xFF000000
            frame.swing.state == SensorState.ABSENT -> ChartPalette.MUTED
            else -> ChartPalette.SKY_STRONG
        }
        ring(x, z0, drawn.ringRadiusM.toFloat(), ringColor)
        if (frame.depth.state == SensorState.DROPOUT) {
            val amber = ChartPalette.GLOW_AMBER or 0xFF000000
            for (t in listOf(0.25f, 0.5f, 0.75f)) {
                bar(x + 0.02f, z0 + keel + (end - keel) * t, z0 + keel + (end - keel) * t + 0.004f, 0.12f, amber, 0.012f)
            }
        }
    }

    fun placeReadout(entity: Entity?) {
        if (entity == null) return
        val inset = insetFromCenter(layout.w, layout.d)
        entity.transform().setPosition(Vector3((inset.x + 0.28).toFloat(), 0.02f, inset.south.toFloat()))
        entity.enabled = true
    }

    private fun material(argb: Long): UnlitMaterial = materials.getOrPut(argb) {
        val a = ((argb shr 24) and 0xFF) / 255f
        UnlitMaterial.create(if (a < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f, 1f))
            setOpacity(a)
        }
    }

    private fun Entity.transform(): TransformComponent = components.get<TransformComponent>()!!

    private fun box(argb: Long): Entity = Entity().apply {
        components.set(ModelComponent(unitBox, material(argb)))
    }

    private fun bar(x: Float, z0: Float, z1: Float, width: Float, argb: Long, lift: Float) {
        val e = box(argb)
        e.transform().apply {
            setPosition(Vector3(x, lift, (z0 + z1) / 2f))
            setScaleVector(Vector3(width, 0.004f, kotlin.math.abs(z1 - z0)))
        }
        table.addChild(e)
    }

    private fun slab(x: Float, z: Float, width: Float, depth: Float, argb: Long) {
        val e = box(argb)
        e.transform().apply {
            setPosition(Vector3(x, 0.006f, z))
            setScaleVector(Vector3(width, 0.008f, depth))
        }
        table.addChild(e)
    }

    private fun ring(cx: Float, cz: Float, radius: Float, argb: Long) {
        val pts = ringSamples(radius.toDouble(), 48)
        for (i in 0 until pts.size - 1) {
            val (x1, z1) = pts[i]
            val (x2, z2) = pts[i + 1]
            val len = hypot(x2 - x1, z2 - z1).toFloat()
            if (len < 1e-5f) continue
            val e = box(argb)
            e.transform().apply {
                setPosition(Vector3(cx + ((x1 + x2) / 2).toFloat(), 0.009f, cz + ((z1 + z2) / 2).toFloat()))
                setEulerAngles(EulerAngles(0f, Math.toDegrees(atan2(-(z2 - z1), x2 - x1)).toFloat(), 0f))
                setScaleVector(Vector3(len, 0.003f, 0.004f))
            }
            table.addChild(e)
        }
    }
}
