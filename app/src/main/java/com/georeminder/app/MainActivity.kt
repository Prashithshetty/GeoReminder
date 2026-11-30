package com.georeminder.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.georeminder.app.service.GeofenceLocationService
import com.georeminder.app.ui.screens.EngineScreen
import com.georeminder.app.ui.screens.MapScreen
import com.georeminder.app.ui.screens.OfflineScreen
import com.georeminder.app.ui.screens.RemindersScreen
import com.georeminder.app.ui.theme.AccentTeal
import com.georeminder.app.ui.theme.GeoReminderTheme
import com.georeminder.app.ui.theme.GroundLight
import com.georeminder.app.ui.theme.PrimaryCharcoal
import com.georeminder.app.ui.theme.SurfaceWhite
import com.georeminder.app.ui.theme.TextMuted

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (GeofenceLocationService.hasLocationPermission(this)) {
            GeofenceLocationService.start(this)
            requestBackgroundLocationIfNeeded()
        }
    }

    // separate launcher: reusing the shared one would loop forever after a denial
    private val backgroundLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkAndRequestPermissions()

        setContent {
            GeoReminderTheme {
                MainAppScreen()
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val needed = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            GeofenceLocationService.start(this)
            requestBackgroundLocationIfNeeded()
        }
    }

    private fun requestBackgroundLocationIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // Request background location separately as per Android 10+ guidelines
                backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
    }
}

enum class NavigationTab(val title: String, val icon: ImageVector) {
    MAP("Map", Icons.Default.Map),
    REMINDERS("Reminders", Icons.Default.Notifications),
    OFFLINE("Offline", Icons.Default.Download),
    ENGINE("Engine", Icons.Default.Settings)
}

internal fun lastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    return try {
        lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
    } catch (_: SecurityException) { null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen() {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(NavigationTab.MAP) }
    val lastFix = remember { lastKnownLocation(context) }
    var activeLat by remember { mutableStateOf(lastFix?.latitude ?: 40.7829) }
    var activeLng by remember { mutableStateOf(lastFix?.longitude ?: -73.9654) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "GeoReminder",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = PrimaryCharcoal
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceWhite
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceWhite
            ) {
                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AccentTeal,
                    selectedTextColor = AccentTeal,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                    indicatorColor = GroundLight
                )
                NavigationTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) },
                        colors = navColors
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (selectedTab) {
                NavigationTab.MAP -> MapScreen(
                    initialLat = activeLat,
                    initialLng = activeLng,
                    onCoordinatesChanged = { lat, lng ->
                        activeLat = lat
                        activeLng = lng
                    },
                    onReminderSaved = {
                        selectedTab = NavigationTab.REMINDERS
                    }
                )
                NavigationTab.REMINDERS -> RemindersScreen()
                NavigationTab.OFFLINE -> OfflineScreen(
                    centerLat = activeLat,
                    centerLng = activeLng
                )
                NavigationTab.ENGINE -> EngineScreen()
            }
        }
    }
}
