package space.altavox.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationAccuracyEngineTest {
    @Test
    fun parsesValidCoordinatesAndRejectsMissingOrOutOfRangeValues() {
        val valid = LocationAccuracyEngine.parseCoordinatePair("-6.7924", "39.2083").getOrThrow()
        assertEquals(-6.7924, valid!!.latitude, 0.000001)
        assertEquals(39.2083, valid.longitude, 0.000001)

        assertTrue(LocationAccuracyEngine.parseCoordinatePair("", "").getOrThrow() == null)
        assertTrue(LocationAccuracyEngine.parseCoordinatePair("91", "39").isFailure)
        assertTrue(LocationAccuracyEngine.parseCoordinatePair("-6", "181").isFailure)
        assertTrue(LocationAccuracyEngine.parseCoordinatePair("-6", "").isFailure)
    }

    @Test
    fun calculatesSamePlaceAndLongDistancePredictably() {
        val dar = LocationAccuracyEngine.Coordinates(-6.7924, 39.2083)
        val same = LocationAccuracyEngine.Coordinates(-6.7924, 39.2083)
        val arusha = LocationAccuracyEngine.Coordinates(-3.3869, 36.6830)

        assertEquals(0.0, LocationAccuracyEngine.distanceMeters(dar, same), 0.001)
        assertTrue(LocationAccuracyEngine.distanceMeters(dar, arusha) in 480_000.0..600_000.0)
    }
}
