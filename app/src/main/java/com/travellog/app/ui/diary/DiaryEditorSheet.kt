package com.travellog.app.ui.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.DiarySyncStatus
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.theme.FrauncesFamily
import com.travellog.app.ui.theme.LocalTravelPalette

@Composable
fun DiaryEditorDialog(
    link: DiaryLinkEntity,
    initialEditMode: Boolean,
    saving: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    var isEditing by remember { mutableStateOf(initialEditMode) }
    var text by remember(link.id) { mutableStateOf(link.cachedContent.orEmpty()) }
    val hasUnsavedChanges = text != link.cachedContent.orEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = p.paperBase
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close")
                        }
                        Column {
                            Text(
                                text = link.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = p.inkPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = when {
                                    saving -> "Saving..."
                                    hasUnsavedChanges -> "Unsaved edits"
                                    link.syncStatus == DiarySyncStatus.PENDING_UPLOAD -> "Saved offline · Pending OneDrive upload"
                                    else -> "Saved"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = p.olive
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { isEditing = !isEditing }) {
                            Icon(
                                imageVector = if (isEditing) Icons.Outlined.MenuBook else Icons.Outlined.Edit,
                                contentDescription = if (isEditing) "Reading Mode" else "Edit Mode",
                                tint = p.inkPrimary
                            )
                        }
                        if (isEditing || hasUnsavedChanges) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Button(
                                onClick = { onSave(text) },
                                enabled = !saving,
                                colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save", color = Color.White)
                            }
                        }
                    }
                }

                HorizontalDivider(color = p.hairline)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(p.paperCard)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                ) {
                    Text(
                        text = TimezoneClock.formatFullDate(link.localDate),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FrauncesFamily),
                        color = p.terracotta
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    if (isEditing) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = p.inkPrimary,
                                lineHeight = 26.sp
                            ),
                            cursorBrush = SolidColor(p.terracotta),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(520.dp),
                            decorationBox = { innerTextField ->
                                if (text.isEmpty()) {
                                    Text(
                                        text = "Write your memories of the day in Markdown or plain text...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = p.inkMuted.copy(alpha = 0.55f)
                                    )
                                }
                                innerTextField()
                            }
                        )
                    } else {
                        SimpleMarkdownReader(content = text)
                    }
                }
            }
        }
    }
}

@Composable
fun SimpleMarkdownReader(content: String, modifier: Modifier = Modifier) {
    val p = LocalTravelPalette.current
    if (content.isBlank()) {
        Text(
            text = "This diary sheet is empty. Tap the pencil icon to start writing.",
            style = MaterialTheme.typography.bodyMedium,
            color = p.inkMuted,
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.lines().forEach { line ->
            val trimmed = line.trimEnd()
            when {
                trimmed.startsWith("# ") -> Text(
                    text = trimmed.removePrefix("# ").trim(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = p.inkPrimary
                )
                trimmed.startsWith("## ") -> Text(
                    text = trimmed.removePrefix("## ").trim(),
                    style = MaterialTheme.typography.titleLarge,
                    color = p.inkPrimary
                )
                trimmed.startsWith("### ") -> Text(
                    text = trimmed.removePrefix("### ").trim(),
                    style = MaterialTheme.typography.titleMedium,
                    color = p.terracotta
                )
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    Row {
                        Text("•  ", color = p.terracotta, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = parseInlineMarkdown(trimmed.drop(2).trim()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = p.inkPrimary
                        )
                    }
                }
                trimmed.startsWith("> ") -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.paperInset, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = parseInlineMarkdown(trimmed.removePrefix("> ").trim()),
                            style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                            color = p.inkMuted
                        )
                    }
                }
                trimmed.isBlank() -> Spacer(modifier = Modifier.height(4.dp))
                else -> Text(
                    text = parseInlineMarkdown(trimmed),
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.inkPrimary
                )
            }
        }
    }
}

private fun parseInlineMarkdown(text: String) = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (text[i] == '*' && !text.startsWith("**", i)) {
            val end = text.indexOf('*', i + 1)
            if (end != -1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}
