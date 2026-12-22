package org.berrymappemonde.harborspatial.underwater

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnderwaterViewTest {
    @Test
    fun pilotFootIs2_1MetresAsTheTargetSimulationMargin() {
        val frame = shippedFrame()
        assertEquals(2.1, frame.pilotFootM, 0.0)
        assertEquals(PILOT_FOOT_M, frame.pilotFootM, 0.0)
        assertEquals("Pilot foot 2.1 m (target simulation margin)", underwaterCopy(frame, "en").pilotFoot)
        assertEquals("Pied de pilote 2,1 m (marge cible de simulation)", underwaterCopy(frame, "fr").pilotFoot)
        assertEquals("Draft 1.65 m", underwaterCopy(frame, "en").draft)
        assertEquals("Tirant d'eau 1,65 m", underwaterCopy(frame, "fr").draft)
    }

    @Test
    fun draftAndLoaAreLabelledAsGenericExampleValues() {
        val frame = shippedFrame()
        assertEquals(EXAMPLE_DRAFT_M, frame.draftM, 0.0)
        assertEquals(EXAMPLE_LOA_M, frame.loaM, 0.0)
        val en = underwaterCopy(frame, "en")
        val fr = underwaterCopy(frame, "fr")
        assertEquals("LOA 13.9 m", en.loa)
        assertEquals("Longueur 13,9 m", fr.loa)
        assertEquals("Example values: generic 46 ft catamaran, not the expedition boat", en.exampleNote)
        assertEquals("Valeurs d'exemple : catamaran générique de 46 pieds, pas le bateau de l'expédition", fr.exampleNote)
    }

    @Test
    fun offlineBundleShowsNoDepthDataNotASensorFault() {
        val frame = shippedFrame()
        assertEquals(SensorState.ABSENT, frame.depth.state)
        assertEquals(SensorState.ABSENT, frame.swing.state)
        assertNull(frame.depth.soundingM)
        assertNull(frame.swing.radiusM)
        assertNull(frame.swing.rodeM)
        val en = underwaterCopy(frame, "en")
        val fr = underwaterCopy(frame, "fr")
        assertEquals("AnchorSwing", en.swingName)
        assertEquals("AnchorSwing", fr.swingName)
        assertEquals("No depth data (offline bundle)", en.depth)
        assertEquals("Sonde absente (données hors ligne)", fr.depth)
        assertEquals("No rode data (offline bundle)", en.swing)
        assertEquals("Longueur de mouillage absente (données hors ligne)", fr.swing)
        for (line in listOf(en.depth, en.swing, fr.depth, fr.swing)) {
            assertFalse(line.any { it.isDigit() })
            assertFalse(line.contains("dropout") || line.contains("Perte de capteur"))
        }
        val drawn = diagram(frame)
        assertFalse(drawn.ringDropout)
        assertEquals(RING_SYMBOL_M, drawn.ringRadiusM, 0.0)
    }

    @Test
    fun swingRadiusIsLoaPlusRodeWhenTheSensorIsLive() {
        val swing = anchorSwing(EXAMPLE_LOA_M, 20.0)
        assertEquals(SensorState.LIVE, swing.state)
        assertEquals(EXAMPLE_LOA_M + 20.0, swing.radiusM!!, 1e-9)
        val copy = underwaterCopy(frameFor(8.0, 20.0), "en")
        assertEquals("Swing circle 33.9 m", copy.swing)
        assertEquals("Depth 8.0 m", copy.depth)
    }

    @Test
    fun badRodeOrSoundingIsDropoutWithNoInventedNumber() {
        for (rode in listOf(null, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val swing = anchorSwing(EXAMPLE_LOA_M, rode)
            assertEquals(SensorState.DROPOUT, swing.state)
            assertNull(swing.radiusM)
        }
        val frame = frameFor(Double.NaN, -4.0)
        val copy = underwaterCopy(frame, "en")
        assertEquals(SensorState.DROPOUT, frame.depth.state)
        assertNull(frame.depth.soundingM)
        assertEquals("Sensor dropout", copy.depth)
        assertFalse(copy.depth.any { it.isDigit() })
        assertFalse(copy.swing.any { it.isDigit() })
        assertTrue(copy.pilotFoot.contains("2.1"))
    }

    @Test
    fun pilotFootFillsTheColumnUnderThePublishedDraft() {
        val frame = shippedFrame()
        val drawn = diagram(frame)
        val scale = verticalScale()
        assertEquals(EXAMPLE_DRAFT_M * scale, drawn.keelDepthM, 1e-12)
        assertEquals(PILOT_FOOT_M * scale, drawn.pilotFootEndDepthM - drawn.keelDepthM, 1e-12)
        assertEquals(COLUMN_M, drawn.pilotFootEndDepthM, 1e-12)
        assertEquals(EXAMPLE_DRAFT_M, frame.draftM, 0.0)
    }

    @Test
    fun swingRingStaysInsideTheTable() {
        val width = 1.6
        val depth = 1.0
        val inset = insetFromCenter(width, depth)
        assertEquals(INSET_X_M, inset.x, 1e-12)
        assertEquals(INSET_SOUTH_M, inset.south, 1e-12)
        assertTrue(kotlin.math.abs(inset.x) + RING_SYMBOL_M < width / 2)
        assertTrue(kotlin.math.abs(inset.south) + RING_SYMBOL_M < depth / 2)
        val ring = ringSamples(RING_SYMBOL_M, 48)
        assertEquals(49, ring.size)
        assertEquals(RING_SYMBOL_M, ring.first().first, 1e-9)
        assertEquals(ring.first().first, ring.last().first, 1e-9)
        assertEquals(ring.first().second, ring.last().second, 1e-9)
        for ((x, z) in ring) assertEquals(RING_SYMBOL_M, hypot(x, z), 1e-9)
    }

    @Test
    fun rounds1_125MetresHalfUpTo1_13() {
        assertEquals("1.13 m", formatMetres(1.125, "en"))
        assertEquals("1,13 m", formatMetres(1.125, "fr"))
    }
}
