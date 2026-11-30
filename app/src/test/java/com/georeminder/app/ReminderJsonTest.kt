package com.georeminder.app

import com.georeminder.app.data.model.ReminderItem
import com.georeminder.app.data.model.TriggerType
import com.georeminder.app.data.repository.ReminderRepository.Companion.parseReminders
import com.georeminder.app.data.repository.ReminderRepository.Companion.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderJsonTest {

    private val item = ReminderItem(
        id = "a", title = "T", notes = "n", locationName = "L", latitude = 1.5, longitude = -2.5,
        radiusMeters = 100f, triggerType = TriggerType.ALARM, ringtoneUri = "content://x", createdAt = 42L
    )

    @Test
    fun roundTrip() {
        val list = listOf(item, item.copy(id = "b", isTriggered = true))
        assertEquals(list, parseReminders(toJson(list)))
    }

    @Test
    fun brokenRowIsSkippedAndTheRestKept() {
        val good = toJson(listOf(item)).trim('[', ']')
        val bad = """{"id":"x","title":"t","locationName":"l","longitude":1,"radiusMeters":5,"triggerType":"ALARM"}"""
        assertEquals(listOf(item), parseReminders("[$good,$bad]"))
    }

    @Test
    fun unknownTriggerTypeFallsBackToNotification() {
        val json = toJson(listOf(item)).replace("\"ALARM\"", "\"GEOFENCE_V2\"")
        assertEquals(TriggerType.NOTIFICATION, parseReminders(json)!!.single().triggerType)
    }

    @Test
    fun unreadableJsonReturnsNull() {
        assertNull(parseReminders("not json"))
    }
}
