package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CatalogItemEntity
import com.example.data.ItemSyncStatus
import com.example.data.PersianFormatters
import com.example.data.PricePoint
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import java.util.Locale

@Composable
fun ItemThumbnail(
    thumbnailKey: String,
    thumbnailUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    cornerRadius: Dp = 14.dp,
) {
    val fallbackRes = when (thumbnailKey) {
        "coin_gold" -> R.drawable.img_coin_gold
        "banknote" -> R.drawable.img_banknote_vintage
        else -> R.drawable.img_coin_silver
    }
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(fallbackRes)
    } else {
        null
    }
    val model: Any = thumbnailUrl.takeIf { it.startsWith("https://") } ?: fallbackRes

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = painterResource(fallbackRes),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius)),
        )
    }
}

@Composable
fun StatusBadge(
    status: ItemSyncStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon) = when (status) {
        ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Filled.Warning,
        )
        ItemSyncStatus.UPDATED -> Triple(
            SuccessGreenContainer,
            SuccessGreen,
            Icons.Filled.TrendingUp,
        )
        ItemSyncStatus.UNCHANGED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Filled.CheckCircle,
        )
        ItemSyncStatus.AVAILABLE -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Filled.CheckCircle,
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = status.labelFa,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun QuantityStepper(
    itemId: String,
    count: Int,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val buttonSize = if (compact) 48.dp else 56.dp
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp),
        ) {
            // Accessible "+" button (>= 48.dp)
            FilledTonalIconButton(
                onClick = onIncrease,
                modifier = Modifier
                    .size(buttonSize)
                    .testTag("increase_qty_$itemId"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.increase_qty),
                    modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (count > 0) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (count > 0) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.width(if (compact) 54.dp else 72.dp),
            ) {
                Text(
                    text = PersianFormatters.toPersianDigits(count),
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    color = if (count > 0) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = if (compact) 8.dp else 10.dp),
                )
            }

            // Accessible "-" button (>= 48.dp), disabled at 0
            FilledTonalIconButton(
                onClick = onDecrease,
                enabled = count > 0,
                modifier = Modifier
                    .size(buttonSize)
                    .testTag("decrease_qty_$itemId"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.decrease_qty),
                    modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = PersianFormatters.ownershipLabel(count),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
            color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
fun ZeroConfirmDialog(
    item: CatalogItemEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.confirm_zero_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.confirm_zero_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.testTag("confirm_zero_button"),
            ) {
                Text(stringResource(R.string.confirm_yes))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_zero_button"),
            ) {
                Text(stringResource(R.string.confirm_no))
            }
        },
    )
}

@Composable
fun PriceTrendChart(
    points: List<PricePoint>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillTopColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val fillBottomColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.02f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotBgColor = MaterialTheme.colorScheme.surface
    val changePct = PersianFormatters.priceChangePercent(points)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.chart_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (changePct != null) {
                    val isUp = changePct > 0.05
                    val isDown = changePct < -0.05
                    val badgeBg = when {
                        isUp -> SuccessGreenContainer
                        isDown -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val badgeFg = when {
                        isUp -> SuccessGreen
                        isDown -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val icon = when {
                        isUp -> Icons.Filled.TrendingUp
                        isDown -> Icons.Filled.TrendingDown
                        else -> Icons.Filled.TrendingFlat
                    }
                    val sign = if (isUp) "+" else ""
                    val formatted = PersianFormatters.toPersianDigits(
                        String.format(Locale.US, "%s%.1f%%", sign, changePct)
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(16.dp))
                            Text(formatted, style = MaterialTheme.typography.labelMedium, color = badgeFg)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "با انجام بروزرسانی‌های بعدی، نمودار روند قیمت اینجا رسم می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                val minPrice = points.minOf { it.priceToman }
                val maxPrice = points.maxOf { it.priceToman }
                val span = (maxPrice - minPrice).coerceAtLeast(1L).toFloat()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "بیشترین: ${PersianFormatters.formatCompactToman(maxPrice)} تومان",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "کمترین: ${PersianFormatters.formatCompactToman(minPrice)} تومان",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp),
                ) {
                    val padH = 14.dp.toPx()
                    val padV = 14.dp.toPx()
                    val chartW = (size.width - padH * 2).coerceAtLeast(1f)
                    val chartH = (size.height - padV * 2).coerceAtLeast(1f)

                    // Horizontal dashed guides
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    for (i in 0..2) {
                        val y = padV + chartH * (i / 2f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(size.width - padH, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect,
                        )
                    }

                    // Order chronologically left-to-right for visual trend readability
                    val coords = points.mapIndexed { idx, pt ->
                        val x = padH + (idx.toFloat() / (points.size - 1)) * chartW
                        val normY = (pt.priceToman - minPrice).toFloat() / span
                        val y = padV + chartH * (1f - normY)
                        Offset(x, y)
                    }

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, size.height - padV)
                        lineTo(coords.first().x, size.height - padV)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(fillTopColor, fillBottomColor),
                            startY = padV,
                            endY = size.height - padV,
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                    for (pt in coords) {
                        drawCircle(color = dotBgColor, radius = 6.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = PersianFormatters.toPersianDigits(points.last().date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = PersianFormatters.toPersianDigits(points.first().date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
