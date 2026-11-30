package com.georeminder.app.ui.screens

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.georeminder.app.service.GeofenceLocationService
import com.georeminder.app.ui.theme.AccentTeal
import com.georeminder.app.ui.theme.BorderSubtle
import com.georeminder.app.ui.theme.PrimaryCharcoal
import com.georeminder.app.ui.theme.RuleDividers
import com.georeminder.app.ui.theme.StatusPositive
import com.georeminder.app.ui.theme.SurfaceWhite
import com.georeminder.app.ui.theme.TextMuted

@Composable
fun EngineScreen(
    context: Context = LocalContext.current
) {
    // re-read every status when returning from Settings
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }

    val isIgnoringBattery = remember(tick) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    val fineGranted = remember(tick) { ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED }
    val locationOk = remember(tick) { GeofenceLocationService.hasLocationPermission(context) }
    val backgroundOk = remember(tick) { GeofenceLocationService.hasBackgroundLocation(context) }
    val notificationsOk = remember(tick) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val fullScreenOk = remember(tick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    }
    val serviceRunning = remember(tick) { GeofenceLocationService.isRunning }
    val appUri = Uri.parse("package:${context.packageName}")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "Geofence Engine Diagnostics",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryCharcoal
            )
            Text(
                text = "Android background location services and power management status.",
                fontSize = 12.sp,
                color = TextMuted
            )
        }

        // Engine Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceWhite)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatusRow(Icons.Default.LocationOn, "Foreground Location Service", "Continuous geofence monitoring", serviceRunning, "ACTIVE", "STOPPED")
            HorizontalDivider(color = RuleDividers, thickness = 1.dp)
            StatusRow(
                Icons.Default.LocationOn, "Location Access",
                if (locationOk && !fineGranted) "Only large radii work" else "Needed to detect arrival",
                fineGranted, "PRECISE", if (locationOk) "APPROXIMATE" else "OFF"
            )
            HorizontalDivider(color = RuleDividers, thickness = 1.dp)
            StatusRow(Icons.Default.LocationOn, "Background Location", "Needed with the screen off", backgroundOk, "ALWAYS", "WHILE IN USE")
            HorizontalDivider(color = RuleDividers, thickness = 1.dp)
            StatusRow(Icons.Default.Notifications, "Notifications", "Shows reminders and alarms", notificationsOk, "ON", "OFF")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HorizontalDivider(color = RuleDividers, thickness = 1.dp)
                StatusRow(Icons.Default.Notifications, "Full-Screen Alarm", "Lets alarms wake the screen", fullScreenOk, "ALLOWED", "BLOCKED")
            }
            HorizontalDivider(color = RuleDividers, thickness = 1.dp)
            StatusRow(Icons.Default.BatteryAlert, "Battery Doze Exemption", "Prevents Android OS from freezing triggers", isIgnoringBattery, "EXEMPTED", "OPTIMIZED")

            if (!locationOk || !backgroundOk || !notificationsOk) {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)) },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Open App Settings", color = PrimaryCharcoal, fontSize = 12.sp) }
            }
            if (!fullScreenOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri)) },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Allow Full-Screen Alarms", color = PrimaryCharcoal, fontSize = 12.sp) }
            }

            if (!isIgnoringBattery && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Request Battery Exemption", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        // OpenStreetMap Engine Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceWhite)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("OpenStreetMap Tile Engine", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PrimaryCharcoal)
            Text(
                "Standard Mapnik OSM tile server (tile.openstreetmap.org). Fully open-source with zero Google Maps API keys required.",
                fontSize = 12.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    GeofenceLocationService.start(context)
                },
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Restart",
                    tint = PrimaryCharcoal,
                    modifier = Modifier.size(16.dp)
                )
                Text("Restart Geofence Service", color = PrimaryCharcoal, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: String, subtitle: String, ok: Boolean, okLabel: String, badLabel: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = AccentTeal, modifier = Modifier.size(20.dp))
            Column {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PrimaryCharcoal)
                Text(subtitle, fontSize = 11.sp, color = TextMuted)
            }
        }
        Box(
            modifier = Modifier
                .background(if (ok) Color(0xFFDCFAE5) else Color(0xFFFFEBEB), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                if (ok) okLabel else badLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (ok) StatusPositive else Color(0xFFC4242A)
            )
        }
    }
}
