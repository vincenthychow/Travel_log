package com.travellog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.travellog.app.data.repository.PlaceNameResolver
import com.travellog.app.domain.RouteStop
import com.travellog.app.domain.RouteTextFormatter
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.theme.LocalTravelPalette

@Composable
fun EditorialRouteCard(
    title: String,
    subtitle: String,
    stops: List<RouteStop>,
    placeNameResolver: PlaceNameResolver,
    dayLabelMap: Map<String, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val p = LocalTravelPalette.current
    if (stops.isEmpty()) return

    var placeNamesByKey by remember(stops) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var resolving by remember(stops) { mutableStateOf(true) }

    LaunchedEffect(stops) {
        resolving = true
        placeNamesByKey = placeNameResolver.resolveStopNames(stops)
        resolving = false
    }

    BoardingPassCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Route,
                    contentDescription = null,
                    tint = p.terracotta,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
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
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (resolving) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.paperInset)
                        .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = p.terracotta,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Finding place names...",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                }
            } else if (dayLabelMap.isEmpty()) {
                val placeNames = RouteTextFormatter.collapseConsecutivePlaces(
                    stops.map { stop ->
                        val key = RouteTextFormatter.coordCacheKey(stop.latitude, stop.longitude)
                        placeNamesByKey[key] ?: RouteTextFormatter.fallbackCoordLabel(stop.latitude, stop.longitude)
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.paperInset)
                        .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    RouteTextLine(placeNames = placeNames)
                }
            } else {
                val groupedByDate = remember(stops) {
                    stops.groupBy { it.localDate }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.paperInset)
                        .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedByDate.entries.forEach { (date, dayStops) ->
                        val dayNum = dayLabelMap[date]
                        val dayBadge = if (dayNum != null) "D$dayNum" else TimezoneClock.formatStampDate(date)
                        val placeNames = RouteTextFormatter.collapseConsecutivePlaces(
                            dayStops.map { stop ->
                                val key = RouteTextFormatter.coordCacheKey(stop.latitude, stop.longitude)
                                placeNamesByKey[key] ?: RouteTextFormatter.fallbackCoordLabel(stop.latitude, stop.longitude)
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.terracottaSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = dayBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = p.terracotta
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            RouteTextLine(
                                placeNames = placeNames,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteTextLine(
    placeNames: List<String>,
    modifier: Modifier = Modifier
) {
    val p = LocalTravelPalette.current
    val annotated = buildAnnotatedString {
        placeNames.forEachIndexed { idx, name ->
            if (idx > 0) {
                withStyle(
                    SpanStyle(
                        color = p.terracotta,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(RouteTextFormatter.ROUTE_ARROW)
                }
            }
            withStyle(
                SpanStyle(
                    color = p.inkPrimary,
                    fontWeight = FontWeight.Medium
                )
            ) {
                append(name)
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier
    )
}
