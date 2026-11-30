package com.georeminder.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.georeminder.app.service.GeofenceLocationService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action
        if (a == Intent.ACTION_BOOT_COMPLETED || a == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Android 14+ crashes a background-started location FGS without "Allow all the time"
            if (GeofenceLocationService.hasBackgroundLocation(context)) GeofenceLocationService.start(context)
        }
    }
}
