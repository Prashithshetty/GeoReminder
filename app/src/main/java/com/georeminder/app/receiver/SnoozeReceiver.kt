package com.georeminder.app.receiver

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.georeminder.app.data.repository.ReminderRepository
import com.georeminder.app.service.GeofenceLocationService

class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment ?: return
        val reminder = ReminderRepository.getInstance(context).reminders.value
            .find { it.id == id && it.isEnabled } ?: return // deleted or disarmed: stay quiet
        GeofenceLocationService.dispatchTrigger(context, reminder, 0f)
    }

    companion object {
        // Data URI makes each reminder's PendingIntent unique (extras are ignored when matching)
        fun pendingIntent(context: Context, reminderId: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, SnoozeReceiver::class.java).setData(Uri.parse("georeminder://snooze/$reminderId")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
