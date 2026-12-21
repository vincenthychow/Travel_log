package com.travellog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.theme.LocalTravelPalette
import java.util.Locale

val LINKABLE_DOCUMENT_MIME_TYPES: Array<String> = arrayOf(
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", // .docx
    "application/msword",                                                    // .doc
    "application/pdf",                                                       // .pdf
    "text/plain",                                                            // .txt
    "text/markdown",                                                         // .md
    "text/x-markdown",                                                       // .md (legacy)
    "application/vnd.google-apps.document"                                   // Google Docs
)

fun friendlyMimeLabel(mimeType: String, isWebUrl: Boolean): String {
    if (isWebUrl) return "Cloud Link"
    val lower = mimeType.lowercase(Locale.US)
    return when {
        lower == "application/vnd.google-apps.document" -> "Google Doc"
        lower.contains("wordprocessingml") -> "Word (.docx)"
        lower.contains("msword") -> "Word (.doc)"
        lower == "application/pdf" -> "PDF"
        lower.contains("markdown") -> "Markdown"
        lower == "text/plain" -> "Text (.txt)"
        else -> "Document"
    }
}

@Composable
fun LinkedDiaryRow(
    link: DiaryLinkEntity,
    showDayScope: Boolean = false,
    onOpen: () -> Unit,
    onUnlink: () -> Unit
) {
    val p = LocalTravelPalette.current
    val subtitle = buildList {
        add(friendlyMimeLabel(link.mimeType, link.isWebUrl))
        if (showDayScope) {
            if (!link.dayDate.isNullOrBlank()) {
                add(TimezoneClock.formatStampDate(link.dayDate))
            } else {
                add("Trip-wide")
            }
        }
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.paperInset)
            .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (link.isWebUrl) p.olive.copy(alpha = 0.14f) else p.terracottaSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (link.isWebUrl) Icons.Outlined.Link else Icons.Outlined.Description,
                contentDescription = null,
                tint = if (link.isWebUrl) p.olive else p.terracotta,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = link.displayName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = p.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = p.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Outlined.OpenInNew,
            contentDescription = "Open link",
            tint = p.inkMuted,
            modifier = Modifier.size(16.dp)
        )
        IconButton(onClick = onUnlink) {
            Icon(
                imageVector = Icons.Outlined.LinkOff,
                contentDescription = "Remove link",
                tint = p.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun LinkWebUrlDialog(
    initialLabel: String = "",
    initialUrl: String = "",
    title: String = "Link Cloud Share URL",
    onDismiss: () -> Unit,
    onSave: (label: String, url: String) -> Unit
) {
    val p = LocalTravelPalette.current
    var label by remember(initialLabel) { mutableStateOf(initialLabel) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a Google Drive, OneDrive, or other web share link to keep it attached to your journal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Custom label (optional)") },
                    placeholder = { Text("e.g. Kyoto Notes (Google Drive)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.terracotta,
                        unfocusedBorderColor = p.hairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        errorMsg = null
                    },
                    label = { Text("Share URL") },
                    placeholder = { Text("https://docs.google.com/...") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.terracotta,
                        unfocusedBorderColor = p.hairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = p.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = url.trim()
                    if (trimmed.isEmpty() || trimmed.contains(' ')) {
                        errorMsg = "Please enter a valid web URL."
                        return@TextButton
                    }
                    onSave(label.trim(), trimmed)
                }
            ) {
                Text("Save Link", color = p.terracotta, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BrokenLinkRelinkDialog(
    link: DiaryLinkEntity,
    reason: String,
    onRelink: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Couldn't Open Linked File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.inkPrimary
                )
                Text(
                    text = "If you moved, renamed, or revoked access to this file, re-link it to restore quick access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onRelink) {
                Text(
                    text = if (link.isWebUrl) "Edit URL" else "Re-link File",
                    color = p.terracotta,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) {
                    Text("Remove", color = p.error)
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
