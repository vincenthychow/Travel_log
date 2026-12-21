package com.travellog.app.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.travellog.app.data.repository.DayMediaItem
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.theme.LocalTravelPalette

@Composable
fun DayThumbnailPickerDialog(
    dayNumber: Int,
    localDate: String,
    currentThumbnailUri: String?,
    initialDayMedia: List<DayMediaItem>,
    hasMediaPermission: Boolean,
    mediaRepository: MediaRepository,
    onSelectThumbnail: (String) -> Unit,
    onResetDefault: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    var cameraOnly by remember(localDate) { mutableStateOf(true) }
    var dayItems by remember(localDate) { mutableStateOf(initialDayMedia) }
    var loading by remember(localDate) { mutableStateOf(false) }

    LaunchedEffect(localDate, cameraOnly, hasMediaPermission) {
        if (!hasMediaPermission) {
            dayItems = initialDayMedia
            return@LaunchedEffect
        }
        if (cameraOnly && initialDayMedia.isNotEmpty() && dayItems === initialDayMedia) {
            return@LaunchedEffect
        }
        loading = true
        dayItems = mediaRepository.getMediaForDay(localDate, cameraOnly = cameraOnly)
        loading = false
    }

    val selectableItems = remember(dayItems) {
        dayItems.filter { !it.isVideo }.ifEmpty { dayItems }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = p.paperCard,
            border = BorderStroke(1.dp, p.hairline)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Choose Day Thumbnail",
                    style = MaterialTheme.typography.titleLarge,
                    color = p.inkPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Day $dayNumber · ${TimezoneClock.formatFullDate(localDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )

                if (hasMediaPermission) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cameraOnly,
                            onClick = { cameraOnly = true },
                            label = { Text("Camera") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.terracottaSoft,
                                selectedLabelColor = p.terracotta
                            )
                        )
                        FilterChip(
                            selected = !cameraOnly,
                            onClick = { cameraOnly = false },
                            label = { Text("All Albums") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.terracottaSoft,
                                selectedLabelColor = p.terracotta
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = p.terracotta)
                        }
                    }

                    selectableItems.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.paperInset)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (cameraOnly) {
                                    "No camera photos found for this day. Try All Albums."
                                } else {
                                    "No photos found for this day."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkMuted
                            )
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(selectableItems, key = { it.contentUri }) { item ->
                                val isSelected = item.contentUri == currentThumbnailUri
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) p.terracotta else p.hairline,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectThumbnail(item.contentUri) }
                                ) {
                                    AsyncImage(
                                        model = Uri.parse(item.contentUri),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(p.terracotta),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Selected thumbnail",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    if (item.isVideo) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(5.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = "Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (onResetDefault != null) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onResetDefault != null) {
                        TextButton(onClick = onResetDefault) {
                            Text("Reset Default", color = p.terracotta)
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = p.inkMuted)
                    }
                }
            }
        }
    }
}
