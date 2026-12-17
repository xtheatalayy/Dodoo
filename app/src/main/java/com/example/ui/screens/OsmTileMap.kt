package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.ui.components.PartnerAvatar
import com.example.ui.theme.MapControlDarkBg
import com.example.ui.theme.MapControlDarkFg
import com.example.ui.theme.MapControlLightBg
import com.example.ui.theme.MapControlLightFg
import com.example.ui.theme.MapPinBlue
import com.example.ui.theme.MapPinWhite
import com.example.ui.theme.MapRouteBlue
import com.example.ui.theme.MapShadowTint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlin.math.PI

/**
 * High-definition native Compose interactive slippy-tile map modeled after Google Maps.
 * Uses oversampled logical tile scaling for Retina sharpness, cached parent-tile underlays
 * to eliminate zoom flashes, focal-point pinch zoom, double-tap zoom, animated camera moves,
 * four HD layers (Standard, Satellite Hybrid with roads/labels, Terrain, Dark), dynamic metric
 * scale bar, teardrop avatar pins, and a live double-stroked distance arc.
 */
@Composable
fun OsmTileMap(
    pins: List<MapPinData>,
    modifier: Modifier = Modifier,
    distanceLabel: String? = null,
    controlsBottomPadding: Dp = 0.dp,
    controlsTopPadding: Dp = 56.dp,
    cornerRadius: Dp = 0.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tileImageLoader = remember(context) { HdMapTileLoader.get(context) }

    var layerStyleName by rememberSaveable { mutableStateOf(MapLayerStyle.STANDARD.name) }
    val layerStyle = MapLayerStyle.entries.firstOrNull { it.name == layerStyleName } ?: MapLayerStyle.STANDARD
    var showLayerPicker by remember { mutableStateOf(false) }

    // Default camera centered on Istanbul until a real GPS pin arrives
    var centerLat by rememberSaveable { mutableDoubleStateOf(41.0082) }
    var centerLon by rememberSaveable { mutableDoubleStateOf(28.9784) }
    var zoom by rememberSaveable { mutableFloatStateOf(13.5f) }
    var autoCenteredOnce by rememberSaveable { mutableStateOf(false) }
    var cameraAnimJob by remember { mutableStateOf<Job?>(null) }

    val latestLat by rememberUpdatedState(centerLat)
    val latestLon by rememberUpdatedState(centerLon)
    val latestZoom by rememberUpdatedState(zoom)

    fun animateCameraTo(targetLat: Double, targetLon: Double, targetZoom: Float) {
        cameraAnimJob?.cancel()
        val startLat = latestLat
        val startLon = latestLon
        val startZoom = latestZoom
        val clampedZoom = targetZoom.coerceIn(MAP_MIN_ZOOM, MAP_MAX_ZOOM)
        val clampedLat = targetLat.coerceIn(-80.0, 80.0)
        cameraAnimJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            ) { t, _ ->
                centerLat = startLat + (clampedLat - startLat) * t
                centerLon = startLon + (targetLon - startLon) * t
                zoom = startZoom + (clampedZoom - startZoom) * t
            }
        }
    }

    val pulse by rememberInfiniteTransition(label = "hd_pin_radar").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_200, easing = LinearEasing), RepeatMode.Restart),
        label = "radar_phase",
    )

    val animatedBottomPad by animateDpAsState(
        targetValue = controlsBottomPadding,
        animationSpec = tween(220),
        label = "map_controls_bottom",
    )

    val controlBg = if (layerStyle == MapLayerStyle.DARK) MapControlDarkBg else MapControlLightBg
    val controlFg = if (layerStyle == MapLayerStyle.DARK) MapControlDarkFg else MapControlLightFg
    val controlBorder = controlFg.copy(alpha = if (layerStyle == MapLayerStyle.DARK) 0.16f else 0.10f)
    val shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RoundedCornerShape(0.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(layerStyle.fallbackColor),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val renderedTilePx = with(density) { HD_LOGICAL_TILE_DP.dp.toPx() }
        val tileDrawScale = (renderedTilePx / TILE_WORLD_PX).toFloat()

        fun fitPins(targetPins: List<MapPinData>, animateMove: Boolean) {
            if (targetPins.isEmpty()) return
            val targetLat: Double
            val targetLon: Double
            val targetZoom: Float
            if (targetPins.size == 1) {
                targetLat = targetPins[0].latitude
                targetLon = targetPins[0].longitude
                targetZoom = 16.5f
            } else {
                val minLat = targetPins.minOf { it.latitude }
                val maxLat = targetPins.maxOf { it.latitude }
                val minLon = targetPins.minOf { it.longitude }
                val maxLon = targetPins.maxOf { it.longitude }
                targetLat = (minLat + maxLat) / 2.0
                targetLon = (minLon + maxLon) / 2.0
                val lonSpanFrac = (abs(maxLon - minLon) / 360.0).coerceAtLeast(0.00001)
                fun mercY(lat: Double): Double {
                    val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
                    return (1.0 - ln(tan(r) + 1.0 / kotlin.math.cos(r)) / PI) / 2.0
                }
                val latSpanFrac = abs(mercY(minLat) - mercY(maxLat)).coerceAtLeast(0.00001)
                val availW = (widthPx - with(density) { 120.dp.toPx() }).coerceAtLeast(120f)
                val availH = (heightPx - with(density) { (controlsTopPadding + animatedBottomPad + 140.dp).toPx() }).coerceAtLeast(120f)
                val zoomX = log2(availW / (renderedTilePx * lonSpanFrac))
                val zoomY = log2(availH / (renderedTilePx * latSpanFrac))
                targetZoom = minOf(zoomX, zoomY).toFloat().coerceIn(3.5f, 17.0f)
            }
            if (animateMove) {
                animateCameraTo(targetLat, targetLon, targetZoom)
            } else {
                centerLat = targetLat
                centerLon = targetLon
                zoom = targetZoom
            }
        }

        LaunchedEffect(pins.size) {
            if (pins.isNotEmpty() && !autoCenteredOnce) {
                fitPins(pins, animateMove = true)
                autoCenteredOnce = true
            }
        }

        val tileZ = floor(zoom).toInt().coerceIn(2, layerStyle.maxTileZoom)
        val gestureModifier = Modifier
            .fillMaxSize()
            .pointerInput(widthPx, heightPx, tileDrawScale) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    cameraAnimJob?.cancel()
                    if (showLayerPicker) showLayerPicker = false
                    val oldZoom = latestZoom
                    val newZoom = (oldZoom + log2(zoomChange.coerceIn(0.5f, 2.0f)))
                        .coerceIn(MAP_MIN_ZOOM, MAP_MAX_ZOOM)
                    val dx = centroid.x - widthPx / 2f
                    val dy = centroid.y - heightPx / 2f
                    val focalWx = lonToWorldX(latestLon, oldZoom) + dx / tileDrawScale
                    val focalWy = latToWorldY(latestLat, oldZoom) + dy / tileDrawScale
                    val factor = 2.0.pow((newZoom - oldZoom).toDouble())
                    val nextWx = focalWx * factor - (dx + pan.x) / tileDrawScale
                    val nextWy = focalWy * factor - (dy + pan.y) / tileDrawScale
                    zoom = newZoom
                    centerLon = worldXToLon(nextWx, newZoom)
                    centerLat = worldYToLat(nextWy, newZoom)
                }
            }
            .pointerInput(widthPx, heightPx, tileDrawScale) {
                detectTapGestures(
                    onTap = { if (showLayerPicker) showLayerPicker = false },
                    onDoubleTap = { tap ->
                        if (showLayerPicker) showLayerPicker = false
                        val oldZoom = latestZoom
                        val newZoom = (oldZoom + 1.5f).coerceAtMost(MAP_MAX_ZOOM)
                        val dx = tap.x - widthPx / 2f
                        val dy = tap.y - heightPx / 2f
                        val focalWx = lonToWorldX(latestLon, oldZoom) + dx / tileDrawScale
                        val focalWy = latToWorldY(latestLat, oldZoom) + dy / tileDrawScale
                        val factor = 2.0.pow((newZoom - oldZoom).toDouble())
                        val nextLat = worldYToLat(focalWy * factor - dy / tileDrawScale, newZoom)
                        val nextLon = worldXToLon(focalWx * factor - dx / tileDrawScale, newZoom)
                        animateCameraTo(nextLat, nextLon, newZoom)
                    },
                )
            }

        Box(modifier = gestureModifier) {
            // Subtle crisp loading grid underneath tiles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 40.dp.toPx()
                val lineColor = (if (layerStyle.isDarkSurface) MapPinWhite else MapShadowTint).copy(alpha = 0.06f)
                var x = 0f
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
            }

            // 1. Cached parent-zoom underlayer (zero extra network calls, prevents blank flashes while zooming)
            if (tileZ > 2) {
                TileGridLayer(
                    tileZ = tileZ - 1,
                    cameraZoom = zoom,
                    centerLat = centerLat,
                    centerLon = centerLon,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    renderedTilePx = renderedTilePx,
                    cacheOnly = true,
                    layerKey = "${layerStyle.key}_parent",
                    cacheKeyPrefix = "${layerStyle.key}_base",
                    imageLoader = tileImageLoader,
                    maxHalfX = 3,
                    maxHalfY = 4,
                    urlForTile = { z, x, y -> layerStyle.baseTileUrl(z, x, y) },
                )
            }

            // 2. Active HD base tile layer
            TileGridLayer(
                tileZ = tileZ,
                cameraZoom = zoom,
                centerLat = centerLat,
                centerLon = centerLon,
                widthPx = widthPx,
                heightPx = heightPx,
                renderedTilePx = renderedTilePx,
                cacheOnly = false,
                layerKey = "${layerStyle.key}_base",
                cacheKeyPrefix = "${layerStyle.key}_base",
                imageLoader = tileImageLoader,
                maxHalfX = 4,
                maxHalfY = 6,
                urlForTile = { z, x, y -> layerStyle.baseTileUrl(z, x, y) },
            )

            // 3. Optional hybrid reference overlays (roads + place labels on Satellite, labels on Dark)
            if (layerStyle.maxOverlayZoom > 0) {
                val overlayZ = tileZ.coerceIn(2, layerStyle.maxOverlayZoom)
                val sampleOverlays = layerStyle.overlayTileUrls(overlayZ, 0, 0)
                sampleOverlays.indices.forEach { overlayIdx ->
                    TileGridLayer(
                        tileZ = overlayZ,
                        cameraZoom = zoom,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        renderedTilePx = renderedTilePx,
                        cacheOnly = false,
                        layerKey = "${layerStyle.key}_ov_$overlayIdx",
                        cacheKeyPrefix = "${layerStyle.key}_ov_$overlayIdx",
                        imageLoader = tileImageLoader,
                        maxHalfX = 4,
                        maxHalfY = 6,
                        urlForTile = { z, x, y -> layerStyle.overlayTileUrls(z, x, y)[overlayIdx] },
                    )
                }
            }

            fun project(lat: Double, lon: Double): Offset {
                val wx = lonToWorldX(lon, zoom)
                val wy = latToWorldY(lat, zoom)
                val cwx = lonToWorldX(centerLon, zoom)
                val cwy = latToWorldY(centerLat, zoom)
                return Offset(
                    x = widthPx / 2f + ((wx - cwx) * tileDrawScale).toFloat(),
                    y = heightPx / 2f + ((wy - cwy) * tileDrawScale).toFloat(),
                )
            }

            val arcMidpoint: Offset? = if (pins.size == 2) {
                val p1 = project(pins[0].latitude, pins[0].longitude)
                val p2 = project(pins[1].latitude, pins[1].longitude)
                val lift = with(density) { 64.dp.toPx() }
                val ctrl = Offset((p1.x + p2.x) / 2f, minOf(p1.y, p2.y) - lift)
                Offset(
                    x = 0.25f * p1.x + 0.5f * ctrl.x + 0.25f * p2.x,
                    y = 0.25f * p1.y + 0.5f * ctrl.y + 0.25f * p2.y,
                )
            } else {
                null
            }

            // 4. Overlay canvas: accuracy halos, pulsing GPS beacons, and double-stroked distance arc
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (pins.size == 2) {
                    val p1 = project(pins[0].latitude, pins[0].longitude)
                    val p2 = project(pins[1].latitude, pins[1].longitude)
                    val ctrl = Offset((p1.x + p2.x) / 2f, minOf(p1.y, p2.y) - 64.dp.toPx())
                    val arc = Path().apply {
                        moveTo(p1.x, p1.y)
                        quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    }
                    val haloColor = if (layerStyle.isDarkSurface) MapShadowTint.copy(alpha = 0.7f) else MapPinWhite.copy(alpha = 0.9f)
                    drawPath(
                        path = arc,
                        color = haloColor,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = arc,
                        color = MapRouteBlue,
                        style = Stroke(
                            width = 3.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), -pulse * 60f),
                        ),
                    )
                }

                pins.forEach { pin ->
                    val pos = project(pin.latitude, pin.longitude)
                    val mpp = metersPerPixel(pin.latitude, zoom, tileDrawScale).coerceAtLeast(0.01)
                    val accRadius = (pin.accuracyMeters / mpp).toFloat().coerceIn(18.dp.toPx(), 130.dp.toPx())
                    drawCircle(
                        color = pin.ringColor.copy(alpha = 0.16f),
                        radius = accRadius,
                        center = pos,
                    )
                    drawCircle(
                        color = pin.ringColor.copy(alpha = 0.34f),
                        radius = accRadius,
                        center = pos,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    val pulseR = 10.dp.toPx() + pulse * 34.dp.toPx()
                    drawCircle(
                        color = pin.ringColor.copy(alpha = (1f - pulse) * 0.65f),
                        radius = pulseR,
                        center = pos,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    // Exact GPS coordinate anchor dot under the teardrop tip
                    drawCircle(color = MapPinWhite, radius = 6.dp.toPx(), center = pos)
                    drawCircle(color = pin.ringColor, radius = 4.dp.toPx(), center = pos)
                }
            }

            // Midpoint distance badge on the connecting arc
            if (arcMidpoint != null && !distanceLabel.isNullOrBlank()) {
                val pillHalfW = with(density) { 46.dp.toPx() }
                val pillHalfH = with(density) { 14.dp.toPx() }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = controlBg,
                    border = BorderStroke(1.dp, MapRouteBlue.copy(alpha = 0.65f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (arcMidpoint.x - pillHalfW).roundToInt(),
                                (arcMidpoint.y - pillHalfH).roundToInt(),
                            )
                        },
                ) {
                    Text(
                        text = distanceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = controlFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // 5. Google Maps-style teardrop avatar pins anchored precisely at the GPS tip
            pins.forEach { pin ->
                val pos = project(pin.latitude, pin.longitude)
                val pinWidthDp = 116.dp
                val halfW = with(density) { (pinWidthDp / 2f).toPx() }
                val tipY = with(density) { 58.dp.toPx() }
                TeardropAvatarPin(
                    pin = pin,
                    labelBg = controlBg,
                    labelFg = controlFg,
                    modifier = Modifier
                        .width(pinWidthDp)
                        .offset {
                            IntOffset((pos.x - halfW).roundToInt(), (pos.y - tipY).roundToInt())
                        },
                )
            }
        }

        // Top-right floating Layers FAB (Google Maps style) + popover layer picker
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = controlsTopPadding, end = 12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = controlBg,
                border = BorderStroke(1.dp, if (showLayerPicker) MapPinBlue else controlBorder),
                shadowElevation = 6.dp,
            ) {
                IconButton(
                    onClick = { showLayerPicker = !showLayerPicker },
                    modifier = Modifier.testTag("map_layers_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = stringResource(R.string.location_layers_cd),
                        tint = if (showLayerPicker) MapPinBlue else controlFg,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = showLayerPicker,
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.92f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.92f),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                MapLayerPickerCard(
                    selected = layerStyle,
                    containerBg = controlBg,
                    containerFg = controlFg,
                    borderColor = controlBorder,
                    onSelect = { chosen ->
                        layerStyleName = chosen.name
                        showLayerPicker = false
                    },
                )
            }
        }

        // Bottom-right floating Zoom pill + My Location + Fit Both buttons
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = animatedBottomPad + 12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = controlBg,
                border = BorderStroke(1.dp, controlBorder),
                shadowElevation = 6.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { animateCameraTo(centerLat, centerLon, zoom + 1f) },
                        modifier = Modifier.testTag("map_zoom_in"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.location_zoom_in),
                            tint = controlFg,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    HorizontalDivider(
                        color = controlBorder,
                        modifier = Modifier.width(28.dp),
                    )
                    IconButton(
                        onClick = { animateCameraTo(centerLat, centerLon, zoom - 1f) },
                        modifier = Modifier.testTag("map_zoom_out"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.location_zoom_out),
                            tint = controlFg,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            val myPin = pins.firstOrNull { it.isMe }
            if (myPin != null) {
                Surface(
                    shape = CircleShape,
                    color = controlBg,
                    border = BorderStroke(1.dp, controlBorder),
                    shadowElevation = 6.dp,
                ) {
                    IconButton(
                        onClick = { animateCameraTo(myPin.latitude, myPin.longitude, 17f) },
                        modifier = Modifier.testTag("map_center_me"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.location_center_me),
                            tint = MapPinBlue,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            if (pins.size == 2) {
                Surface(
                    shape = CircleShape,
                    color = controlBg,
                    border = BorderStroke(1.dp, controlBorder),
                    shadowElevation = 6.dp,
                ) {
                    IconButton(
                        onClick = { fitPins(pins, animateMove = true) },
                        modifier = Modifier.testTag("map_center_both"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = stringResource(R.string.location_center_both),
                            tint = controlFg,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        // Bottom-left dynamic metric scale bar + HD attribution pill
        val scaleBar = computeScaleBar(
            latitude = centerLat,
            zoom = zoom,
            tileDrawScale = tileDrawScale,
            maxWidthPx = with(density) { 96.dp.toPx() },
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = animatedBottomPad + 12.dp),
        ) {
            ScaleBarOverlay(
                spec = scaleBar,
                isDarkMap = layerStyle.isDarkSurface,
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = controlBg.copy(alpha = 0.86f),
                border = BorderStroke(0.5.dp, controlBorder),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.location_hd_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MapPinBlue,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(
                            if (layerStyle.isSatellite) R.string.location_attribution_satellite
                            else R.string.location_attribution_street,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = controlFg.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TileGridLayer(
    tileZ: Int,
    cameraZoom: Float,
    centerLat: Double,
    centerLon: Double,
    widthPx: Float,
    heightPx: Float,
    renderedTilePx: Float,
    cacheOnly: Boolean,
    layerKey: String,
    cacheKeyPrefix: String,
    imageLoader: ImageLoader,
    maxHalfX: Int,
    maxHalfY: Int,
    urlForTile: (z: Int, x: Int, y: Int) -> String,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val zoomScale = 2.0.pow((cameraZoom - tileZ).toDouble()).toFloat()
    val actualTilePx = renderedTilePx * zoomScale
    val actualTileDp = with(density) { actualTilePx.toDp() }
    val numTiles = 1 shl tileZ

    val centerTileX = lonToWorldX(centerLon, tileZ.toFloat()) / TILE_WORLD_PX
    val centerTileY = latToWorldY(centerLat, tileZ.toFloat()) / TILE_WORLD_PX

    val halfX = if (actualTilePx > 0f) ((widthPx / (2f * actualTilePx)).toInt() + 1).coerceAtMost(maxHalfX) else 1
    val halfY = if (actualTilePx > 0f) ((heightPx / (2f * actualTilePx)).toInt() + 1).coerceAtMost(maxHalfY) else 1
    val baseTx = floor(centerTileX).toInt()
    val baseTy = floor(centerTileY).toInt()

    for (ty in (baseTy - halfY)..(baseTy + halfY)) {
        if (ty < 0 || ty >= numTiles) continue
        for (tx in (baseTx - halfX)..(baseTx + halfX)) {
            val wrappedX = ((tx % numTiles) + numTiles) % numTiles
            val leftPx = widthPx / 2f + ((tx - centerTileX) * actualTilePx).toFloat()
            val topPx = heightPx / 2f + ((ty - centerTileY) * actualTilePx).toFloat()
            val cacheKey = "$cacheKeyPrefix-$tileZ-$wrappedX-$ty"
            key("$layerKey/$tileZ/$wrappedX/$ty/$tx") {
                val request = remember(cacheKey, cacheOnly) {
                    ImageRequest.Builder(context)
                        .data(urlForTile(tileZ, wrappedX, ty))
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .networkCachePolicy(if (cacheOnly) CachePolicy.DISABLED else CachePolicy.ENABLED)
                        .crossfade(if (cacheOnly) 0 else 120)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                        .size(actualTileDp + 0.75.dp),
                )
            }
        }
    }
}

@Composable
private fun TeardropAvatarPin(
    pin: MapPinData,
    labelBg: Color,
    labelFg: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.size(width = 56.dp, height = 60.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val headCy = 25.dp.toPx()
                val headR = 24.dp.toPx()
                val tipY = 58.dp.toPx()
                // Soft shadow ellipse below tip
                drawOval(
                    color = MapShadowTint.copy(alpha = 0.24f),
                    topLeft = Offset(cx - 10.dp.toPx(), tipY - 2.dp.toPx()),
                    size = Size(20.dp.toPx(), 6.dp.toPx()),
                )
                // White teardrop silhouette
                val outerPin = Path().apply {
                    moveTo(cx, tipY)
                    cubicTo(
                        cx - 10.dp.toPx(), tipY - 12.dp.toPx(),
                        cx - headR, headCy + 12.dp.toPx(),
                        cx - headR, headCy,
                    )
                    cubicTo(
                        cx - headR, headCy - headR,
                        cx + headR, headCy - headR,
                        cx + headR, headCy,
                    )
                    cubicTo(
                        cx + headR, headCy + 12.dp.toPx(),
                        cx + 10.dp.toPx(), tipY - 12.dp.toPx(),
                        cx, tipY,
                    )
                    close()
                }
                drawPath(path = outerPin, color = pin.ringColor)
                drawPath(
                    path = outerPin,
                    color = MapPinWhite,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            PartnerAvatar(
                avatarChoice = pin.avatar,
                size = 38.dp,
                borderColor = MapPinWhite,
                borderWidth = 1.5.dp,
                contentDescription = pin.label,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = labelBg.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, pin.ringColor.copy(alpha = 0.75f)),
            shadowElevation = 3.dp,
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Text(
                text = pin.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = labelFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun MapLayerPickerCard(
    selected: MapLayerStyle,
    containerBg: Color,
    containerFg: Color,
    borderColor: Color,
    onSelect: (MapLayerStyle) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 10.dp,
        modifier = Modifier.testTag("map_layer_picker_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.location_layers_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = containerFg,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MapLayerOption(
                    style = MapLayerStyle.STANDARD,
                    label = stringResource(R.string.location_layer_standard),
                    icon = Icons.Rounded.Map,
                    selected = selected == MapLayerStyle.STANDARD,
                    labelColor = containerFg,
                    onClick = { onSelect(MapLayerStyle.STANDARD) },
                )
                MapLayerOption(
                    style = MapLayerStyle.SATELLITE,
                    label = stringResource(R.string.location_layer_satellite),
                    icon = Icons.Rounded.SatelliteAlt,
                    selected = selected == MapLayerStyle.SATELLITE,
                    labelColor = containerFg,
                    onClick = { onSelect(MapLayerStyle.SATELLITE) },
                )
                MapLayerOption(
                    style = MapLayerStyle.TERRAIN,
                    label = stringResource(R.string.location_layer_terrain),
                    icon = Icons.Rounded.Terrain,
                    selected = selected == MapLayerStyle.TERRAIN,
                    labelColor = containerFg,
                    onClick = { onSelect(MapLayerStyle.TERRAIN) },
                )
                MapLayerOption(
                    style = MapLayerStyle.DARK,
                    label = stringResource(R.string.location_layer_dark),
                    icon = Icons.Rounded.DarkMode,
                    selected = selected == MapLayerStyle.DARK,
                    labelColor = containerFg,
                    onClick = { onSelect(MapLayerStyle.DARK) },
                )
            }
        }
    }
}

@Composable
private fun MapLayerOption(
    style: MapLayerStyle,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    labelColor: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(62.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("map_layer_${style.key}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(style.previewColor)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MapPinBlue else labelColor.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (style.isDarkSurface) MapPinWhite else MapControlLightFg,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MapPinBlue else labelColor.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScaleBarOverlay(
    spec: ScaleBarSpec,
    isDarkMap: Boolean,
) {
    val density = LocalDensity.current
    val widthDp = with(density) { spec.widthPx.toDp() }
    val fg = if (isDarkMap) MapPinWhite else MapControlLightFg
    val halo = if (isDarkMap) MapShadowTint.copy(alpha = 0.7f) else MapPinWhite.copy(alpha = 0.85f)

    Column(horizontalAlignment = Alignment.Start) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = halo,
        ) {
            Text(
                text = spec.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Canvas(
            modifier = Modifier
                .width(widthDp)
                .height(6.dp),
        ) {
            val stroke = 2.dp.toPx()
            drawLine(halo, Offset(0f, 0f), Offset(0f, size.height), stroke + 2f)
            drawLine(halo, Offset(size.width, 0f), Offset(size.width, size.height), stroke + 2f)
            drawLine(halo, Offset(0f, size.height), Offset(size.width, size.height), stroke + 2f)
            drawLine(fg, Offset(0f, 0f), Offset(0f, size.height), stroke)
            drawLine(fg, Offset(size.width, 0f), Offset(size.width, size.height), stroke)
            drawLine(fg, Offset(0f, size.height), Offset(size.width, size.height), stroke)
        }
    }
}
