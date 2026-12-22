package org.berrymappemonde.harborspatial.underwater

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Underwater hologram on the chart table (brief P1).
 * Pilot foot is the target simulation margin under the keel (2.1 m, the value Clément set for the simulation).
 * It is a target, not a measured clearance, so it is drawn in a neutral colour, never in Status.READY.
 * Draft 1.65 m and LOA 13.9 m are EXAMPLE VALUES for a generic 46 ft cruising catamaran (the same figures as
 * godot/scripts/boat_spec.gd in Berry-Mappemonde/bm-sail-immersive). They are not the expedition boat, no
 * source is cited for them in this repository (see DATA_SOURCES.md), and the readout labels them as examples.
 * The offline chart bundle has no depth sounder and no rode channel, so those channels ship as ABSENT
 * ("No depth data (offline bundle)"), not as a fault. "Sensor dropout" is kept for a sensor that exists and
 * stops giving a usable value. Neither state invents a depth or a swinging radius.
 */

const val PILOT_FOOT_M = 2.1
const val EXAMPLE_DRAFT_M = 1.65
const val EXAMPLE_LOA_M = 13.9

/** Hologram thickness of the water column (draft + pilot foot), in table metres. Not 1:1 with the water. */
const val COLUMN_M = 0.22

/** Diagram ring on the table. Not a room-scale swinging radius. Metres, when known, stay in the label. */
const val RING_SYMBOL_M = 0.09
/** North-west of the chart centre, inside the table and clear of the near lip. South is positive. */
const val INSET_X_M = -0.42
const val INSET_SOUTH_M = 0.12

/** LIVE: a usable value; DROPOUT: a sensor exists but its value is missing or unusable; ABSENT: no sensor. */
enum class SensorState { LIVE, DROPOUT, ABSENT }

data class AnchorSwing(
    val loaM: Double,
    val rodeM: Double?,
    /** LOA + rode when the rode is a finite length >= 0. Null on sensor dropout. */
    val radiusM: Double?,
    val state: SensorState,
)

data class DepthReading(val soundingM: Double?, val state: SensorState)

data class UnderwaterFrame(
    val pilotFootM: Double,
    val draftM: Double,
    val loaM: Double,
    val depth: DepthReading,
    val swing: AnchorSwing,
)

data class UnderwaterCopy(
    val title: String,
    val pilotFoot: String,
    val draft: String,
    val loa: String,
    /** Says that draft and LOA are generic example values, not the expedition boat. */
    val exampleNote: String,
    val depth: String,
    val swingName: String,
    val swing: String,
)

data class Diagram(
    val keelDepthM: Double,
    val pilotFootEndDepthM: Double,
    val ringRadiusM: Double,
    val ringDropout: Boolean,
)

private fun finiteLength(value: Double?): Boolean = value != null && !value.isNaN() && value != Double.POSITIVE_INFINITY && value != Double.NEGATIVE_INFINITY && value >= 0.0

/** Swinging circle: LOA plus the rode. No rode channel is ABSENT; a bad rode value is DROPOUT. No radius either way. */
fun anchorSwing(loaM: Double, rodeM: Double?, sensorPresent: Boolean = true): AnchorSwing {
    if (!sensorPresent) return AnchorSwing(loaM, null, null, SensorState.ABSENT)
    if (!(loaM > 0.0) || loaM.isNaN() || !finiteLength(rodeM)) {
        return AnchorSwing(loaM, null, null, SensorState.DROPOUT)
    }
    return AnchorSwing(loaM, rodeM, loaM + rodeM!!, SensorState.LIVE)
}

fun depthReading(soundingM: Double?, sensorPresent: Boolean = true): DepthReading {
    if (!sensorPresent) return DepthReading(null, SensorState.ABSENT)
    if (!finiteLength(soundingM)) return DepthReading(null, SensorState.DROPOUT)
    return DepthReading(soundingM, SensorState.LIVE)
}

fun frameFor(
    soundingM: Double?,
    rodeM: Double?,
    depthSensor: Boolean = true,
    rodeSensor: Boolean = true,
): UnderwaterFrame = UnderwaterFrame(
    pilotFootM = PILOT_FOOT_M,
    draftM = EXAMPLE_DRAFT_M,
    loaM = EXAMPLE_LOA_M,
    depth = depthReading(soundingM, depthSensor),
    swing = anchorSwing(EXAMPLE_LOA_M, rodeM, rodeSensor),
)

/** Shipped chart: the offline bundle has no depth sounder and no rode channel. */
fun shippedFrame(): UnderwaterFrame = frameFor(null, null, depthSensor = false, rodeSensor = false)

fun verticalScale(): Double = COLUMN_M / (EXAMPLE_DRAFT_M + PILOT_FOOT_M)

fun diagram(frame: UnderwaterFrame): Diagram {
    val scale = verticalScale()
    val keelDepthM = frame.draftM * scale
    return Diagram(
        keelDepthM = keelDepthM,
        pilotFootEndDepthM = keelDepthM + frame.pilotFootM * scale,
        ringRadiusM = RING_SYMBOL_M,
        ringDropout = frame.swing.state == SensorState.DROPOUT,
    )
}

/** East offset and south offset from the table centre. South is positive. */
data class Inset(val x: Double, val south: Double)

fun insetFromCenter(widthM: Double, depthM: Double): Inset {
    val x = INSET_X_M.coerceIn(-widthM / 2.0 + RING_SYMBOL_M, widthM / 2.0 - RING_SYMBOL_M)
    val south = INSET_SOUTH_M.coerceIn(-depthM / 2.0 + RING_SYMBOL_M, depthM / 2.0 - RING_SYMBOL_M)
    return Inset(x, south)
}

/**
 * At least one decimal, two when the figure needs it (1.65 stays 1.65, not 1.6).
 * Rounding is half-up to the nearest centimetre, the same rule as the web helper.
 * kotlin.math.round is half-to-even, so 1.125 m would become 1.12 m. Half-up makes it 1.13 m.
 */
fun formatMetres(value: Double, lang: String): String {
    val cents = kotlin.math.floor(value * 100.0 + 0.5).toInt()
    val whole = cents / 100
    val frac = kotlin.math.abs(cents % 100)
    val text = when {
        frac == 0 -> "$whole.0"
        frac % 10 == 0 -> "$whole.${frac / 10}"
        else -> "$whole.${frac.toString().padStart(2, '0')}"
    }
    return (if (lang == "fr") text.replace('.', ',') else text) + " m"
}

fun underwaterCopy(frame: UnderwaterFrame, lang: String): UnderwaterCopy {
    val fr = lang == "fr"
    val dropout = if (fr) "Perte de capteur" else "Sensor dropout"
    val noDepth = if (fr) "Sonde absente (données hors ligne)" else "No depth data (offline bundle)"
    val noRode = if (fr) "Longueur de mouillage absente (données hors ligne)" else "No rode data (offline bundle)"
    val depth = if (frame.depth.state == SensorState.LIVE && frame.depth.soundingM != null) {
        val metres = formatMetres(frame.depth.soundingM, lang)
        if (fr) "Sonde $metres" else "Depth $metres"
    } else if (frame.depth.state == SensorState.ABSENT) noDepth else dropout
    val swing = if (frame.swing.state == SensorState.LIVE && frame.swing.radiusM != null) {
        val metres = formatMetres(frame.swing.radiusM, lang)
        if (fr) "Cercle d'évitage $metres" else "Swing circle $metres"
    } else if (frame.swing.state == SensorState.ABSENT) noRode else dropout
    return UnderwaterCopy(
        title = if (fr) "Vue sous-marine" else "Underwater",
        pilotFoot = if (fr) {
            "Pied de pilote ${formatMetres(frame.pilotFootM, lang)} (marge cible de simulation)"
        } else {
            "Pilot foot ${formatMetres(frame.pilotFootM, lang)} (target simulation margin)"
        },
        draft = if (fr) "Tirant d'eau ${formatMetres(frame.draftM, lang)}" else "Draft ${formatMetres(frame.draftM, lang)}",
        loa = if (fr) "Longueur ${formatMetres(frame.loaM, lang)}" else "LOA ${formatMetres(frame.loaM, lang)}",
        exampleNote = if (fr) {
            "Valeurs d'exemple : catamaran générique de 46 pieds, pas le bateau de l'expédition"
        } else {
            "Example values: generic 46 ft catamaran, not the expedition boat"
        },
        depth = depth,
        swingName = "AnchorSwing",
        swing = swing,
    )
}

fun ringSamples(radiusM: Double, segments: Int = 48): List<Pair<Double, Double>> {
    val pts = ArrayList<Pair<Double, Double>>(segments + 1)
    for (i in 0..segments) {
        val t = i.toDouble() / segments * 2.0 * PI
        pts += cos(t) * radiusM to sin(t) * radiusM
    }
    return pts
}
