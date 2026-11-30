package com.georeminder.app

import com.georeminder.app.data.model.ReminderItem
import com.georeminder.app.data.model.TriggerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderItemTest {

    private val nyplReminder = ReminderItem(
        id = "rem-1",
        title = "Return Library Books",
        locationName = "NY Public Library",
        latitude = 40.7532,
        longitude = -73.9822,
        radiusMeters = 150f,
        triggerType = TriggerType.NOTIFICATION
    )

    @Test
    fun exactCoordinateHasZeroDistanceAndIsInsideRadius() {
        assertEquals(0f, nyplReminder.distanceMetersTo(40.7532, -73.9822), 0.1f)
        assertTrue(nyplReminder.isInsideRadius(40.7532, -73.9822))
    }

    @Test
    fun nearbyCoordinateWithin150MetersTriggersGeofence() {
        // ~90 meters north of NYPL
        val dist = nyplReminder.distanceMetersTo(40.7540, -73.9822)
        assertTrue("Expected < 150m, got $dist", dist in 80f..100f)
        assertTrue(nyplReminder.isInsideRadius(40.7540, -73.9822))
    }

    @Test
    fun distantCoordinateOutsideRadiusDoesNotTrigger() {
        // Central Park (~3.4 km away)
        val dist = nyplReminder.distanceMetersTo(40.7829, -73.9654)
        assertTrue("Expected > 3000m, got $dist", dist > 3000f)
        assertFalse(nyplReminder.isInsideRadius(40.7829, -73.9654))
    }

    @Test
    fun evaluateFiresOnEntryAndRearmsOnlyBeyondExitRadius() {
        assertEquals(217.5f, nyplReminder.exitRadiusMeters, 0.01f)
        assertEquals(true, nyplReminder.evaluate(100f, 10f))
        val triggered = nyplReminder.copy(isTriggered = true)
        assertNull(triggered.evaluate(100f, 10f))
        assertNull(triggered.evaluate(200f, 10f)) // inside the buffer
        assertEquals(false, triggered.evaluate(220f, 10f)) // re-arms
    }

    @Test
    fun evaluateIgnoresFixesTooVagueForTheCircle() {
        assertNull(nyplReminder.evaluate(100f, 500f))
    }
}
