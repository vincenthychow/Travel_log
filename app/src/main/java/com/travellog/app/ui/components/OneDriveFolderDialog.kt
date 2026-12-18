package com.travellog.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.travellog.app.data.remote.OneDriveGraphClient
import com.travellog.app.data.remote.OneDriveItem
import com.travellog.app.ui.theme.LocalTravelPalette

private data class FolderNode(val id: String, val name: String)

@Composable
fun OneDriveFolderDialog(
    client: OneDriveGraphClient,
    onSelectFolder: (folderId: String, displayPath: String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    val stack = remember { mutableStateListOf(FolderNode("root", "OneDrive")) }
    var folders by remember { mutableStateOf<List<OneDriveItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val currentFolder = stack.last()

    LaunchedEffect(currentFolder.id) {
        loading = true
        errorMsg = null
        runCatching {
            client.listChildren(currentFolder.id, foldersOnly = true)
        }.onSuccess {
            folders = it
        }.onFailure {
            errorMsg = it.message ?: "Unable to load OneDrive folders."
        }
        loading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = p.paperCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (stack.size > 1) {
                        IconButton(onClick = { stack.removeAt(stack.lastIndex) }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Up")
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Choose OneDrive Folder",
                            style = MaterialTheme.typography.titleLarge,
                            color = p.inkPrimary
                        )
                        Text(
                            text = stack.joinToString(" / ") { it.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = p.hairline)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 340.dp)
                ) {
                    when {
                        loading -> {
                            CircularProgressIndicator(
                                color = p.terracotta,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        errorMsg != null -> {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.error,
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            )
                        }
                        folders.isEmpty() -> {
                            Text(
                                text = "No subfolders here. You can select this folder.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.inkMuted,
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            )
                        }
                        else -> {
                            LazyColumn {
                                items(folders, key = { it.id }) { folder ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                stack.add(FolderNode(folder.id, folder.name))
                                            }
                                            .padding(vertical = 12.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = p.olive
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = folder.name,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            color = p.inkPrimary
                                        )
                                    }
                                    HorizontalDivider(color = p.hairline.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = p.inkMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSelectFolder(
                                currentFolder.id,
                                stack.joinToString(" / ") { it.name }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Select This Folder", color = Color.White)
                    }
                }
            }
        }
    }
}
