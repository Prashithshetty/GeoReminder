package com.georeminder.app.data.repository

import android.app.AlarmManager
import android.content.Context
import android.content.SharedPreferences
import com.georeminder.app.data.model.ReminderItem
import com.georeminder.app.data.model.TriggerType
import com.georeminder.app.receiver.SnoozeReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ReminderRepository(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("geo_reminders_prefs", Context.MODE_PRIVATE)
    private val _reminders = MutableStateFlow<List<ReminderItem>>(emptyList())
    val reminders: StateFlow<List<ReminderItem>> = _reminders.asStateFlow()

    init { loadReminders() }

    private fun loadReminders() {
        val json = prefs.getString("reminders_key", null) ?: return
        val list = parseReminders(json)
        if (list == null) {
            // keep the unreadable original; the next persist() would overwrite it
            prefs.edit().putString("reminders_corrupt_backup", json).apply()
            return
        }
        _reminders.value = list.filterNot { it.id in DEMO_IDS }
    }

    private fun persist(snapshot: List<ReminderItem>) {
        prefs.edit().putString("reminders_key", toJson(snapshot)).apply()
    }

    private fun cancelSnooze(id: String) =
        context.getSystemService(AlarmManager::class.java).cancel(SnoozeReceiver.pendingIntent(context, id))

    fun addReminder(item: ReminderItem) = update { listOf(item) + it }

    fun removeReminder(id: String) {
        cancelSnooze(id)
        update { list -> list.filter { it.id != id } }
    }

    fun toggleReminder(id: String, enabled: Boolean) {
        if (!enabled) cancelSnooze(id)
        update { list -> list.map { if (it.id == id) it.copy(isEnabled = enabled) else it } }
    }

    fun markTriggered(id: String, triggered: Boolean) =
        update { list -> list.map { if (it.id == id) it.copy(isTriggered = triggered) else it } }

    // Atomic update; apply() writes in the background and is flushed on process exit
    private fun update(transform: (List<ReminderItem>) -> List<ReminderItem>) {
        synchronized(this) {
            _reminders.update(transform)
            persist(_reminders.value)
        }
    }

    companion object {
        private val DEMO_IDS = setOf("rem-1", "rem-2", "rem-3") // demo seed shipped in v1.0.0

        @Volatile
        private var instance: ReminderRepository? = null

        fun getInstance(context: Context): ReminderRepository {
            return instance ?: synchronized(this) {
                instance ?: ReminderRepository(context.applicationContext).also { instance = it }
            }
        }

        internal fun parseReminders(json: String): List<ReminderItem>? {
            val array = try { JSONArray(json) } catch (e: JSONException) { return null }
            return (0 until array.length()).mapNotNull { i ->
                try {
                    val obj = array.getJSONObject(i)
                    ReminderItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        notes = obj.optString("notes", ""),
                        locationName = obj.getString("locationName"),
                        latitude = obj.getDouble("latitude"),
                        longitude = obj.getDouble("longitude"),
                        radiusMeters = obj.getDouble("radiusMeters").toFloat(),
                        triggerType = TriggerType.entries.firstOrNull { it.name == obj.optString("triggerType") } ?: TriggerType.NOTIFICATION,
                        isEnabled = obj.optBoolean("isEnabled", true),
                        isTriggered = obj.optBoolean("isTriggered", false),
                        ringtoneUri = obj.optString("ringtoneUri", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                } catch (e: JSONException) {
                    null // skip the broken row, keep the rest
                }
            }
        }

        internal fun toJson(items: List<ReminderItem>): String {
            val array = JSONArray()
            for (item in items) {
                array.put(JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("notes", item.notes)
                    put("locationName", item.locationName)
                    put("latitude", item.latitude)
                    put("longitude", item.longitude)
                    put("radiusMeters", item.radiusMeters.toDouble())
                    put("triggerType", item.triggerType.name)
                    put("isEnabled", item.isEnabled)
                    put("isTriggered", item.isTriggered)
                    put("ringtoneUri", item.ringtoneUri)
                    put("createdAt", item.createdAt)
                })
            }
            return array.toString()
        }
    }
}
