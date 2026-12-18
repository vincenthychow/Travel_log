package com.travellog.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ExpenseCategory
import com.travellog.app.ui.theme.CatActivity
import com.travellog.app.ui.theme.CatFood
import com.travellog.app.ui.theme.CatOther
import com.travellog.app.ui.theme.CatShopping
import com.travellog.app.ui.theme.CatStay
import com.travellog.app.ui.theme.CatTransit
import com.travellog.app.ui.theme.LocalTravelPalette

@Composable
fun BoardingPassCard(
    modifier: Modifier = Modifier,
    showTopAccent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalTravelPalette.current
    val shape = RoundedCornerShape(22.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = p.paperCard,
        border = BorderStroke(1.dp, p.hairline),
        shadowElevation = if (p.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showTopAccent) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(p.terracotta)
                )
            }
            content()
        }
    }
}

@Composable
fun PolaroidFrame(
    photoUri: String?,
    fallbackScene: GenericTravelScene,
    rotationDegrees: Float = 0f,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    val p = LocalTravelPalette.current
    val frameColor = if (p.isDark) Color(0xFF2B2735) else Color.White
    Surface(
        modifier = modifier.graphicsLayer { rotationZ = rotationDegrees },
        shape = RoundedCornerShape(10.dp),
        color = frameColor,
        border = BorderStroke(1.dp, p.hairline),
        shadowElevation = if (p.isDark) 2.dp else 5.dp
    ) {
        Column(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
            ) {
                if (!photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(photoUri),
                        contentDescription = "Trip photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    GenericTravelCoverArt(
                        scene = fallbackScene,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PolaroidStack(
    primaryPhotoUri: String?,
    secondaryPhotoUri: String?,
    tripId: Long,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(width = 104.dp, height = 104.dp),
        contentAlignment = Alignment.Center
    ) {
        PolaroidFrame(
            photoUri = secondaryPhotoUri,
            fallbackScene = sceneForTrip(tripId, offset = 3),
            rotationDegrees = 7f,
            modifier = Modifier
                .size(86.dp)
                .offset(x = 8.dp, y = 2.dp)
        )
        PolaroidFrame(
            photoUri = primaryPhotoUri,
            fallbackScene = sceneForTrip(tripId, offset = 0),
            rotationDegrees = -6f,
            modifier = Modifier
                .size(88.dp)
                .offset(x = (-4).dp, y = (-2).dp)
        )
    }
}

@Composable
fun PerforatedDivider(
    modifier: Modifier = Modifier,
    notchColor: Color = LocalTravelPalette.current.paperBase,
    lineColor: Color = LocalTravelPalette.current.hairline
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            val cy = size.height / 2f
            val r = 7.dp.toPx()
            drawLine(
                color = lineColor,
                start = Offset(r, cy),
                end = Offset(size.width - r, cy),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
            drawCircle(color = notchColor, radius = r, center = Offset(0f, cy))
            drawCircle(
                color = lineColor,
                radius = r,
                center = Offset(0f, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(color = notchColor, radius = r, center = Offset(size.width, cy))
            drawCircle(
                color = lineColor,
                radius = r,
                center = Offset(size.width, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
fun PassportStampBadge(
    dayNumber: Int,
    shortDateLabel: String,
    isToday: Boolean = false,
    size: Dp = 62.dp,
    modifier: Modifier = Modifier
) {
    val p = LocalTravelPalette.current
    val stampColor = if (isToday) p.hibiscus else p.terracotta
    val fillColor = if (isToday) p.hibiscusSoft else p.terracottaSoft

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val radius = this.size.minDimension / 2f
            drawCircle(color = fillColor, radius = radius - 1.dp.toPx())
            drawCircle(
                color = stampColor.copy(alpha = 0.75f),
                radius = radius - 1.5.dp.toPx(),
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(
                color = stampColor.copy(alpha = 0.45f),
                radius = radius - 5.dp.toPx(),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                )
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "DAY ${dayNumber.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp
                ),
                color = stampColor
            )
            Text(
                text = shortDateLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = stampColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun CountryStampChip(
    country: CountryEntity,
    onRemove: (() -> Unit)? = null
) {
    val p = LocalTravelPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(p.paperInset)
            .border(1.dp, p.hairline, RoundedCornerShape(50))
            .then(if (onRemove != null) Modifier.clickable(onClick = onRemove) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(text = country.flagEmoji, fontSize = 13.sp)
        Text(
            text = country.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = p.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (onRemove != null) {
            Text(
                text = "×",
                style = MaterialTheme.typography.labelLarge,
                color = p.hibiscus
            )
        }
    }
}

data class CategoryVisual(
    val icon: ImageVector,
    val color: Color,
    val label: String
)

fun categoryVisual(categoryKey: String?): CategoryVisual {
    val cat = runCatching { categoryKey?.let { ExpenseCategory.valueOf(it) } }.getOrNull()
    return when (cat) {
        ExpenseCategory.FOOD -> CategoryVisual(Icons.Outlined.Restaurant, CatFood, cat.label)
        ExpenseCategory.TRANSIT -> CategoryVisual(Icons.Outlined.DirectionsTransit, CatTransit, cat.label)
        ExpenseCategory.STAY -> CategoryVisual(Icons.Outlined.Hotel, CatStay, cat.label)
        ExpenseCategory.ACTIVITY -> CategoryVisual(Icons.Outlined.ConfirmationNumber, CatActivity, cat.label)
        ExpenseCategory.SHOPPING -> CategoryVisual(Icons.Outlined.ShoppingBag, CatShopping, cat.label)
        ExpenseCategory.OTHER -> CategoryVisual(Icons.Outlined.AutoAwesome, CatOther, cat.label)
        null -> CategoryVisual(Icons.Outlined.AutoAwesome, CatOther, "Expense")
    }
}

@Composable
fun CategoryBadgeCircle(
    categoryKey: String?,
    modifier: Modifier = Modifier
) {
    val vis = categoryVisual(categoryKey)
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(vis.color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = vis.icon,
            contentDescription = vis.label,
            tint = vis.color,
            modifier = Modifier.size(18.dp)
        )
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}
