package com.travellog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.ui.theme.LocalTravelPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryPickerSheet(
    allCountries: List<CountryEntity>,
    selectedCodes: List<String>,
    maxSelections: Int = 10,
    onToggleCountry: (CountryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(allCountries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allCountries
        else allCountries.filter {
            it.name.lowercase().contains(q) ||
                it.code.lowercase().contains(q) ||
                it.currencyCode.lowercase().contains(q) ||
                it.currencyName.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.paperCard,
        contentColor = p.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Select Destinations",
                        style = MaterialTheme.typography.headlineSmall,
                        color = p.inkPrimary
                    )
                    Text(
                        text = "${selectedCodes.size} / $maxSelections countries/regions selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selectedCodes.size >= maxSelections) p.terracotta else p.inkMuted
                    )
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Done", color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search country/region (e.g. Japan, Switzerland)") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.terracotta,
                    unfocusedBorderColor = p.hairline,
                    focusedContainerColor = p.paperInset,
                    unfocusedContainerColor = p.paperInset
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filtered, key = { it.code }) { country ->
                    val isSelected = country.code in selectedCodes
                    val canSelect = isSelected || selectedCodes.size < maxSelections
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canSelect) { onToggleCountry(country) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = country.flagEmoji, fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = country.name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = if (canSelect) p.inkPrimary else p.inkMuted.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) p.terracotta else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (isSelected) p.terracotta else p.hairline,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = p.hairline.copy(alpha = 0.6f))
                }
            }
        }
    }
}
