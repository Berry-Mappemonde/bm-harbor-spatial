package org.berrymappemonde.harborspatial

import java.util.Locale
import org.berrymappemonde.harborspatial.spatial.localizedGap
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayLocaleTest {
    @Test
    fun frenchUsesDecimalCommasWithoutRoundingAgain() {
        assertEquals("0,8", localizedGap("0.8", Locale.FRANCE))
        assertEquals("12,9", localizedGap("12.9", Locale.FRANCE))
        assertEquals("1,0", localizedGap("1.0", Locale.FRANCE))
        assertEquals("12.9", localizedGap("12.9", Locale.UK))
    }
}
