package com.travellog.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.travellog.app.domain.RouteClusterer
import com.travellog.app.domain.RouteStop
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.theme.LocalTravelPalette
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.max
import kotlin.math.min

@Composable
fun EditorialRouteMapCard(
    title: String,
    subtitle: String,
    stops: List<RouteStop>,
    dayLabelMap: Map<String, Int> = emptyMap(), // localDate -> Day N (for Trip Map)
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val p = LocalTravelPalette.current
    var selectedStop by remember(stops) { mutableStateOf<RouteStop?>(stops.firstOrNull()) }
    var fullScreen by remember { mutableStateOf(false) }

    if (stops.isEmpty()) return

    BoardingPassCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = p.inkPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                }
                IconButton(onClick = { fullScreen = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Fullscreen,
                        contentDescription = "Expand Map",
                        tint = p.inkPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
            ) {
                OsmRouteMapView(
                    stops = stops,
                    dayLabelMap = dayLabelMap,
                    isDark = p.isDark,
                    accentColorArgb = p.terracotta.toArgb(),
                    secondaryColorArgb = p.hibiscus.toArgb(),
                    tertiaryColorArgb = p.brass.toArgb(),
                    onStopSelected = { selectedStop = it }
                )
            }

            selectedStop?.let { stop ->
                Spacer(modifier = Modifier.height(10.dp))
                StopPreviewStrip(
                    stop = stop,
                    dayNumber = dayLabelMap[stop.localDate],
                    onOpenPinInMaps = {
                        openExternalUrl(context, RouteClusterer.googleMapsPinUrl(stop.latitude, stop.longitude))
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        RouteClusterer.googleMapsRouteUrl(stops)?.let { url ->
                            openExternalUrl(context, url)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Map,
                        contentDescription = null,
                        tint = p.terracotta,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (stops.size > 1) "Open Route in Google Maps" else "Open in Google Maps",
                        color = p.terracotta,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (fullScreen) {
        Dialog(
            onDismissRequest = { fullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = p.paperBase
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleLarge, color = p.inkPrimary)
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.inkMuted)
                        }
                        IconButton(onClick = { fullScreen = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = p.inkPrimary)
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        OsmRouteMapView(
                            stops = stops,
                            dayLabelMap = dayLabelMap,
                            isDark = p.isDark,
                            accentColorArgb = p.terracotta.toArgb(),
                            secondaryColorArgb = p.hibiscus.toArgb(),
                            tertiaryColorArgb = p.brass.toArgb(),
                            onStopSelected = { selectedStop = it }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.paperCard)
                            .padding(16.dp)
                    ) {
                        selectedStop?.let { stop ->
                            StopPreviewStrip(
                                stop = stop,
                                dayNumber = dayLabelMap[stop.localDate],
                                onOpenPinInMaps = {
                                    openExternalUrl(context, RouteClusterer.googleMapsPinUrl(stop.latitude, stop.longitude))
                                }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Button(
                            onClick = {
                                RouteClusterer.googleMapsRouteUrl(stops)?.let { url ->
                                    openExternalUrl(context, url)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (stops.size > 1) "Open Full Route in Google Maps" else "Open Location in Google Maps",
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopPreviewStrip(
    stop: RouteStop,
    dayNumber: Int?,
    onOpenPinInMaps: () -> Unit
) {
    val p = LocalTravelPalette.current
    val firstMedia = stop.items.firstOrNull()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.paperInset)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (firstMedia != null) {
            AsyncImage(
                model = Uri.parse(firstMedia.contentUri),
                contentDescription = firstMedia.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            val dayPrefix = if (dayNumber != null) "Day $dayNumber · ${TimezoneClock.formatStampDate(stop.localDate)} · " else ""
            val timeRange = if (stop.startTime == stop.endTime) stop.startTime else "${stop.startTime}–${stop.endTime}"
            Text(
                text = "${dayPrefix}Stop #${stop.index} · $timeRange",
                style = MaterialTheme.typography.titleSmall,
                color = p.inkPrimary
            )
            Text(
                text = "${stop.items.size} item(s) · ${String.format("%.4f, %.4f", stop.latitude, stop.longitude)}",
                style = MaterialTheme.typography.labelSmall,
                color = p.inkMuted
            )
        }
        IconButton(onClick = onOpenPinInMaps) {
            Icon(
                imageVector = Icons.Outlined.OpenInNew,
                contentDescription = "Open stop in Google Maps",
                tint = p.terracotta,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun OsmRouteMapView(
    stops: List<RouteStop>,
    dayLabelMap: Map<String, Int>,
    isDark: Boolean,
    accentColorArgb: Int,
    secondaryColorArgb: Int,
    tertiaryColorArgb: Int,
    onStopSelected: (RouteStop) -> Unit
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
        update = { mv ->
            val tileSource = object : OnlineTileSourceBase(
                if (isDark) "CartoDark" else "CartoVoyager",
                0, 19, 256, ".png",
                arrayOf(
                    if (isDark) "https://a.basemaps.cartocdn.com/dark_all/"
                    else "https://a.basemaps.cartocdn.com/rastertiles/voyager/"
                )
            ) {
                override fun getTileURLString(pMapTileIndex: Long): String =
                    baseUrl + MapTileIndex.getZoom(pMapTileIndex) + "/" +
                        MapTileIndex.getX(pMapTileIndex) + "/" +
                        MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
            }
            mv.setTileSource(tileSource)
            mv.overlays.clear()

            val points = stops.map { GeoPoint(it.latitude, it.longitude) }
            if (points.size > 1) {
                val line = Polyline().apply {
                    setPoints(points)
                    outlinePaint.color = accentColorArgb
                    outlinePaint.strokeWidth = 8f
                }
                mv.overlays.add(line)
            }

            stops.forEach { stop ->
                val dayNum = dayLabelMap[stop.localDate]
                val badgeText = if (dayNum != null) "D$dayNum" else "${stop.index}"
                val pinColor = when {
                    dayNum != null -> when (dayNum % 3) {
                        1 -> accentColorArgb
                        2 -> secondaryColorArgb
                        else -> tertiaryColorArgb
                    }
                    else -> when (stop.index % 3) {
                        1 -> accentColorArgb
                        2 -> secondaryColorArgb
                        else -> tertiaryColorArgb
                    }
                }
                val marker = Marker(mv).apply {
                    position = GeoPoint(stop.latitude, stop.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createEditorialPinDrawable(context, badgeText, pinColor)
                    title = "Stop ${stop.index}"
                    setOnMarkerClickListener { _, _ ->
                        onStopSelected(stop)
                        true
                    }
                }
                mv.overlays.add(marker)
            }

            mv.post {
                if (points.size == 1) {
                    mv.controller.setZoom(15.5)
                    mv.controller.setCenter(points.first())
                } else if (points.size > 1) {
                    var north = -90.0
                    var south = 90.0
                    var east = -180.0
                    var west = 180.0
                    for (pt in points) {
                        north = max(north, pt.latitude)
                        south = min(south, pt.latitude)
                        east = max(east, pt.longitude)
                        west = min(west, pt.longitude)
                    }
                    val latPad = max((north - south) * 0.25, 0.004)
                    val lonPad = max((east - west) * 0.25, 0.004)
                    val box = BoundingBox(north + latPad, east + lonPad, south - latPad, west - lonPad)
                    mv.zoomToBoundingBox(box, false)
                }
                mv.invalidate()
            }
        }
    )
}

private fun createEditorialPinDrawable(
    context: Context,
    label: String,
    fillColorArgb: Int
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (32f * density).toInt()
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val r = sizePx / 2f - 2f * density

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColorArgb
        style = Paint.Style.FILL
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = (if (label.length >= 3) 10f else 12f) * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    canvas.drawCircle(cx, cy, r + 1.8f * density, borderPaint)
    canvas.drawCircle(cx, cy, r, fillPaint)
    val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, cy - yOffset, textPaint)
    return BitmapDrawable(context.resources, bmp)
}
