package com.example.ui.screens

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.AvatarChoice
import com.example.ui.theme.MapCanvasDark
import com.example.ui.theme.MapCanvasLight
import com.example.ui.theme.MapCanvasSatellite
import com.example.ui.theme.MapPreviewDark
import com.example.ui.theme.MapPreviewSatellite
import com.example.ui.theme.MapPreviewStreet
import com.example.ui.theme.MapPreviewTopo
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

@Immutable
data class MapPinData(
    val id: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val avatar: AvatarChoice,
    val ringColor: Color,
    val isMe: Boolean,
)

@Immutable
data class ScaleBarSpec(
    val label: String,
    val widthPx: Float,
)

enum class MapLayerStyle(
    val key: String,
    val maxTileZoom: Int,
    val maxOverlayZoom: Int,
    val isDarkSurface: Boolean,
    val isSatellite: Boolean,
    val fallbackColor: Color,
    val previewColor: Color,
) {
    STANDARD(
        key = "street",
        maxTileZoom = 19,
        maxOverlayZoom = 0,
        isDarkSurface = false,
        isSatellite = false,
        fallbackColor = MapCanvasLight,
        previewColor = MapPreviewStreet,
    ),
    SATELLITE(
        key = "satellite",
        maxTileZoom = 19,
        maxOverlayZoom = 17,
        isDarkSurface = true,
        isSatellite = true,
        fallbackColor = MapCanvasSatellite,
        previewColor = MapPreviewSatellite,
    ),
    TERRAIN(
        key = "terrain",
        maxTileZoom = 19,
        maxOverlayZoom = 0,
        isDarkSurface = false,
        isSatellite = false,
        fallbackColor = MapCanvasLight,
        previewColor = MapPreviewTopo,
    ),
    DARK(
        key = "dark",
        maxTileZoom = 16,
        maxOverlayZoom = 16,
        isDarkSurface = true,
        isSatellite = false,
        fallbackColor = MapCanvasDark,
        previewColor = MapPreviewDark,
    );

    fun baseTileUrl(z: Int, x: Int, y: Int): String = when (this) {
        STANDARD -> "$ESRI_BASE/World_Street_Map/MapServer/tile/$z/$y/$x"
        SATELLITE -> "$ESRI_BASE/World_Imagery/MapServer/tile/$z/$y/$x"
        TERRAIN -> "$ESRI_BASE/World_Topo_Map/MapServer/tile/$z/$y/$x"
        DARK -> "$ESRI_BASE/Canvas/World_Dark_Gray_Base/MapServer/tile/$z/$y/$x"
    }

    fun overlayTileUrls(z: Int, x: Int, y: Int): List<String> = when (this) {
        SATELLITE -> listOf(
            "$ESRI_BASE/Reference/World_Transportation/MapServer/tile/$z/$y/$x",
            "$ESRI_BASE/Reference/World_Boundaries_and_Places/MapServer/tile/$z/$y/$x",
        )
        DARK -> listOf(
            "$ESRI_BASE/Canvas/World_Dark_Gray_Reference/MapServer/tile/$z/$y/$x",
        )
        else -> emptyList()
    }
}

private const val ESRI_BASE = "https://server.arcgisonline.com/ArcGIS/rest/services"

internal const val TILE_WORLD_PX = 256.0
internal const val HD_LOGICAL_TILE_DP = 176f
internal const val MAP_MIN_ZOOM = 2.5f
internal const val MAP_MAX_ZOOM = 19.5f

internal fun lonToWorldX(lon: Double, zoom: Float): Double =
    ((lon + 180.0) / 360.0) * TILE_WORLD_PX * 2.0.pow(zoom.toDouble())

internal fun latToWorldY(lat: Double, zoom: Float): Double {
    val safeLat = lat.coerceIn(-85.0, 85.0)
    val rad = Math.toRadians(safeLat)
    val merc = ln(tan(rad) + 1.0 / cos(rad))
    return ((1.0 - merc / PI) / 2.0) * TILE_WORLD_PX * 2.0.pow(zoom.toDouble())
}

internal fun worldXToLon(worldX: Double, zoom: Float): Double {
    val scale = TILE_WORLD_PX * 2.0.pow(zoom.toDouble())
    val wrapped = ((worldX % scale) + scale) % scale
    return (wrapped / scale) * 360.0 - 180.0
}

internal fun worldYToLat(worldY: Double, zoom: Float): Double {
    val scale = TILE_WORLD_PX * 2.0.pow(zoom.toDouble())
    val n = PI - (2.0 * PI * worldY) / scale
    return Math.toDegrees(atan(sinh(n))).coerceIn(-80.0, 80.0)
}

internal fun metersPerPixel(latitude: Double, zoom: Float, tileDrawScale: Float): Double {
    val safeScale = tileDrawScale.coerceAtLeast(0.5f)
    return (156_543.03392 * cos(Math.toRadians(latitude.coerceIn(-80.0, 80.0)))) /
        (2.0.pow(zoom.toDouble()) * safeScale)
}

private val NiceScaleStepsMeters = doubleArrayOf(
    10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
    1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0,
    100_000.0, 200_000.0, 500_000.0, 1_000_000.0, 2_000_000.0,
)

internal fun computeScaleBar(
    latitude: Double,
    zoom: Float,
    tileDrawScale: Float,
    maxWidthPx: Float,
): ScaleBarSpec {
    val mpp = metersPerPixel(latitude, zoom, tileDrawScale).coerceAtLeast(0.01)
    val maxMeters = maxWidthPx * mpp
    var chosen = NiceScaleStepsMeters.first()
    for (step in NiceScaleStepsMeters) {
        if (step <= maxMeters) chosen = step else break
    }
    val widthPx = (chosen / mpp).toFloat().coerceIn(36f, maxWidthPx)
    val label = if (chosen >= 1_000.0) "${(chosen / 1_000.0).toInt()} km" else "${chosen.toInt()} m"
    return ScaleBarSpec(label = label, widthPx = widthPx)
}

/**
 * Shared disk-cached Coil ImageLoader reused across tab switches so HD map tiles stay instant
 * and avoid recreating OkHttp thread pools.
 */
internal object HdMapTileLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }
    }

    private fun build(appContext: Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "FistigimAndroid/1.0")
                    .build()
                chain.proceed(req)
            }
            .build()
        return ImageLoader.Builder(appContext)
            .okHttpClient(client)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "hd_map_tiles"))
                    .maxSizeBytes(60L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .build()
    }
}
