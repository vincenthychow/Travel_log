package com.travellog.app.ui.media

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.travellog.app.data.repository.DayMediaItem
import com.travellog.app.domain.RouteClusterer
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.components.openExternalUrl
import java.io.File

@Composable
fun MediaViewerDialog(
    items: List<DayMediaItem>,
    initialIndex: Int,
    currentDayThumbnailUri: String? = null,
    onSetAsDayThumbnail: ((String) -> Unit)? = null,
    onDeleteImported: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = items[page]
                if (item.isVideo) {
                    VideoPlayerPage(
                        contentUri = item.contentUri,
                        isCurrentPage = pagerState.currentPage == page
                    )
                } else {
                    ZoomableImagePage(contentUri = item.contentUri, displayName = item.displayName)
                }
            }

            // Top overlay bar
            val currentItem = items.getOrNull(pagerState.currentPage)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }
                    if (currentItem != null) {
                        Column {
                            Text(
                                text = "${TimezoneClock.formatMediumDate(currentItem.localDate)} · ${currentItem.localTime}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "${pagerState.currentPage + 1} of ${items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                if (currentItem != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onSetAsDayThumbnail != null && !currentItem.isVideo) {
                            val isCurrentCover = currentItem.contentUri == currentDayThumbnailUri
                            TextButton(
                                onClick = { onSetAsDayThumbnail(currentItem.contentUri) }
                            ) {
                                Icon(
                                    imageVector = if (isCurrentCover) Icons.Outlined.Check else Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = if (isCurrentCover) Color(0xFFD4A765) else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isCurrentCover) "Cover" else "Set Cover",
                                    color = if (isCurrentCover) Color(0xFFD4A765) else Color.White
                                )
                            }
                        }
                        if (currentItem.isImported && currentItem.importedId != null && onDeleteImported != null) {
                            IconButton(onClick = { pendingDeleteId = currentItem.importedId }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete imported media",
                                    tint = Color.White
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                runCatching {
                                    val mime = if (currentItem.isVideo) "video/*" else "image/*"
                                    val rawUri = Uri.parse(currentItem.contentUri)
                                    val viewUri = if (rawUri.scheme == "file" && rawUri.path != null) {
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            File(rawUri.path!!)
                                        )
                                    } else {
                                        rawUri
                                    }
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(viewUri, mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Gallery", color = Color.White)
                        }
                    }
                }
            }

            // Bottom location strip if geotagged
            if (currentItem != null && currentItem.hasLocation) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = Color(0xFFD87255),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = String.format("%.5f, %.5f", currentItem.latitude, currentItem.longitude),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                    TextButton(
                        onClick = {
                            openExternalUrl(
                                context,
                                RouteClusterer.googleMapsPinUrl(currentItem.latitude!!, currentItem.longitude!!)
                            )
                        }
                    ) {
                        Text("Open in Google Maps", color = Color(0xFFD4A765))
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = Color(0xFFD4A765),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDeleteId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Remove Imported Item?") },
            text = {
                Text("This deletes the imported copy stored inside Travel Log. Your original file outside the app is not affected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteImported?.invoke(idToDelete)
                        if (items.size <= 1) onDismiss()
                    }
                ) {
                    Text("Delete", color = Color(0xFFB33A2B))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ZoomableImagePage(contentUri: String, displayName: String) {
    var scale by remember(contentUri) { mutableFloatStateOf(1f) }
    var offset by remember(contentUri) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(contentUri) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = newScale
                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = Uri.parse(contentUri),
            contentDescription = displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@Composable
private fun VideoPlayerPage(contentUri: String, isCurrentPage: Boolean) {
    val context = LocalContext.current
    val player = remember(contentUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(contentUri)))
            prepare()
        }
    }

    DisposableEffect(isCurrentPage) {
        if (!isCurrentPage && player.isPlaying) {
            player.pause()
        }
        onDispose { }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
