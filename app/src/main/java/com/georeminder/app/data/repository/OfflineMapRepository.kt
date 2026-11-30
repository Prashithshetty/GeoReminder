package com.georeminder.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.georeminder.app.data.model.OfflineRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

class OfflineMapRepository(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("geo_offline_prefs", Context.MODE_PRIVATE)
    // created lazily so the tile cache path is already set by Application.onCreate
    private val tileWriter by lazy { SqlTileWriter() }
    private val _regions = MutableStateFlow<List<OfflineRegion>>(emptyList())
    val regions: StateFlow<List<OfflineRegion>> = _regions.asStateFlow()

    init {
        loadRegions()
        _regions.value = _regions.value.filterNot { it.id == "reg-1" || it.id == "reg-2" } // v1.0.0 demo seed
    }

    private fun loadRegions() {
        val jsonString = prefs.getString("regions_key", null) ?: return
        try {
            val array = JSONArray(jsonString)
            val list = mutableListOf<OfflineRegion>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    OfflineRegion(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        minZoom = obj.getInt("minZoom"),
                        maxZoom = obj.getInt("maxZoom"),
                        tileCount = obj.getInt("tileCount"),
                        sizeMb = obj.getDouble("sizeMb"),
                        downloadedAt = obj.getString("downloadedAt")
                    )
                )
            }
            _regions.value = list
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun persist() {
        val array = JSONArray()
        for (reg in _regions.value) {
            array.put(JSONObject().apply {
                put("id", reg.id)
                put("name", reg.name)
                put("minZoom", reg.minZoom)
                put("maxZoom", reg.maxZoom)
                put("tileCount", reg.tileCount)
                put("sizeMb", reg.sizeMb)
                put("downloadedAt", reg.downloadedAt)
            })
        }
        prefs.edit().putString("regions_key", array.toString()).apply()
    }

    fun addRegion(region: OfflineRegion) {
        synchronized(this) {
            _regions.update { listOf(region) + it }
            persist()
        }
    }

    // Removes the list entry only; tiles stay in the shared cache
    fun deleteRegion(id: String) {
        synchronized(this) {
            _regions.update { list -> list.filter { it.id != id } }
            persist()
        }
    }

    fun clearCache() {
        tileWriter.purgeCache()
        synchronized(this) {
            _regions.value = emptyList()
            persist()
        }
    }

    fun cachedTileCount(): Long = tileWriter.getRowCount(TileSourceFactory.MAPNIK.name())

    fun cacheFileMb(): Double = tileWriter.size / 1_048_576.0

    // shortcut: MAPNIK is FLAG_NO_BULK (OSM tile policy); move to a tile server that allows offline use before wider distribution
    suspend fun downloadRegionTiles(
        name: String,
        centerLat: Double = 40.7829,
        centerLng: Double = -73.9654,
        minZoom: Int = 12,
        maxZoom: Int = 16,
        onProgress: (Float, String) -> Unit
    ): OfflineRegion = withContext(Dispatchers.IO) {
        val coords = buildList {
        for (z in minZoom..maxZoom) {
            val n = 1 shl z
            val cx = floor((centerLng + 180.0) / 360.0 * n).toInt()
            val latRad = centerLat * PI / 180.0
            val cy = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
            // Dynamically scale radius so zoom 16 has dense street coverage around the area
            val span = (z - 11).coerceIn(1, 4)
            for (dx in -span..span) {
                for (dy in -span..span) {
                    add(Triple(z, (cx + dx).coerceIn(0, n - 1), (cy + dy).coerceIn(0, n - 1)))
                }
            }
        }
        }.distinct()

        var downloadedBytes = 0L
        var saved = 0
        var lastError = ""
        coords.forEachIndexed { idx, (z, x, y) ->
            ensureActive() // stop when the Offline tab leaves composition
            onProgress((idx + 1).toFloat() / coords.size, "Caching zoom level $z (${idx + 1}/${coords.size})...")
            val index = MapTileIndex.getTileIndex(z, x, y)
            if (tileWriter.exists(TileSourceFactory.MAPNIK, index)) { saved++; return@forEachIndexed }
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "GeoReminder-App/1.0 (Android osmdroid; ${context.packageName})")
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                if (conn.responseCode == 200) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    tileWriter.saveFile(TileSourceFactory.MAPNIK, index, bytes.inputStream(), null) // returns false even on success in 6.1.18
                    if (tileWriter.exists(TileSourceFactory.MAPNIK, index)) { saved++; downloadedBytes += bytes.size }
                } else lastError = "HTTP ${conn.responseCode}"
            } catch (e: IOException) {
                lastError = e.message ?: "network error"
            } finally {
                conn?.disconnect()
            }
        }
        if (saved == 0) throw IOException("No tiles saved ($lastError)")

        val sizeMb = downloadedBytes / (1024.0 * 1024.0)
        val region = OfflineRegion(
            id = "reg-${System.currentTimeMillis()}",
            name = name.ifBlank { "Custom Offline Sector" },
            minZoom = minZoom,
            maxZoom = maxZoom,
            tileCount = saved,
            sizeMb = String.format(Locale.US, "%.1f", sizeMb).toDouble(),
            downloadedAt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())
        )
        addRegion(region)
        region
    }

    companion object {
        @Volatile
        private var instance: OfflineMapRepository? = null

        fun getInstance(context: Context): OfflineMapRepository {
            return instance ?: synchronized(this) {
                instance ?: OfflineMapRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
