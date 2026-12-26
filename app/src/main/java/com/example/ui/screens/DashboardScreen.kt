package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CatalogItemEntity
import com.example.data.PersianFormatters
import com.example.ui.MainUiState
import com.example.ui.TypeFilter
import com.example.ui.components.ItemThumbnail
import com.example.ui.components.QuantityStepper
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PersianTeal
import com.example.ui.theme.PersianTealDark

@Composable
fun DashboardScreen(
    state: MainUiState,
    onManualRefresh: () -> Unit,
    onFullArchiveSync: () -> Unit,
    onCancelSync: () -> Unit,
    onImportCatalogClick: () -> Unit,
    onOpenCatalogFilter: (TypeFilter) -> Unit,
    onOpenItemDetail: (String) -> Unit,
    onIncreaseQty: (CatalogItemEntity) -> Unit,
    onDecreaseQty: (CatalogItemEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stats = state.stats
    val heroPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_collection)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Warm Editorial Hero Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                color = PersianTealDark,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.6f),
                ) {
                    AsyncImage(
                        model = R.drawable.img_hero_collection,
                        contentDescription = stringResource(R.string.app_subtitle),
                        placeholder = heroPreview,
                        error = painterResource(R.drawable.img_hero_collection),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Strong scrim on the right (RTL start) for crisp white Persian text
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        PersianTealDark.copy(alpha = 0.25f),
                                        PersianTealDark.copy(alpha = 0.78f),
                                        PersianTealDark.copy(alpha = 0.94f),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "مرجع کاتالوگ: iranantiq.com",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFF5E6C4),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ساده، آفلاین و همیشه در دسترس برای نگهداری فهرست سکه و اسکناس‌های شما",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                        )
                    }
                }
            }
        }

        // Primary Valuation Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = PersianTeal,
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stat_value),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = PersianFormatters.formatToman(stats.totalEstimatedValueToman),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFF8E6BE),
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "بر اساس آخرین قیمت‌های معتبر کش محلی (${PersianFormatters.toPersianDigits(stats.distinctOwnedCount)} مدل مختلف)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color(0xFFF5D88B),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }

        // Total Coins & Banknotes Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryMetricCard(
                    label = stringResource(R.string.stat_coins),
                    value = "${PersianFormatters.toPersianDigits(stats.totalCoins)} عدد",
                    icon = Icons.Filled.MonetizationOn,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onOpenCatalogFilter(TypeFilter.COIN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("metric_coins_card"),
                )
                SummaryMetricCard(
                    label = stringResource(R.string.stat_banknotes),
                    value = "${PersianFormatters.toPersianDigits(stats.totalBanknotes)} برگ",
                    icon = Icons.Filled.Payments,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = { onOpenCatalogFilter(TypeFilter.BANKNOTE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("metric_banknotes_card"),
                )
            }
        }

        // Needs Review Banner
        if (stats.reviewItemsCount > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenCatalogFilter(TypeFilter.REVIEW) }
                        .testTag("review_alert_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits(stats.reviewItemsCount)} مورد نیازمند بررسی",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = if (stats.ownedReviewCount > 0) {
                                    "شامل ${PersianFormatters.toPersianDigits(stats.ownedReviewCount)} مورد از داشته‌های شما — هیچ موردی حذف نشده و آخرین قیمت معتبر حفظ شده است."
                                } else {
                                    "آخرین قیمت معتبر این موارد حفظ شده است. برای مشاهده لمس کنید."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }

        // Sync Status & Manual Refresh Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضعیت بروزرسانی قیمت‌ها",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "آخرین بررسی: ${PersianFormatters.toPersianDigits(stats.lastSyncLabel)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (state.isSyncing && state.syncProgressText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.syncProgressText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else if (stats.lastSyncSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (stats.lastSyncHadError) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stats.lastSyncSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Button(
                        onClick = onManualRefresh,
                        enabled = !state.isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("manual_refresh_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(stringResource(R.string.sync_in_progress))
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("بروزرسانی سریع قیمت‌ها (موارد جدید)")
                        }
                    }

                    if (state.isSyncing) {
                        OutlinedButton(
                            onClick = onCancelSync,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_sync_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("توقف دریافت (ذخیره موارد تا این لحظه)")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onFullArchiveSync,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("full_archive_sync_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("دریافت کامل همه سکه‌ها و اسکناس‌ها (موجود و ناموجود)")
                        }
                    }

                    OutlinedButton(
                        onClick = onImportCatalogClick,
                        enabled = !state.isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_import_json_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_catalog))
                    }
                }
            }
        }

        // Owned Collection Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (state.ownedPreviewItems.isEmpty()) "شروع ثبت مجموعه" else "داشته‌های ارزشمند من",
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedButton(
                    onClick = {
                        onOpenCatalogFilter(
                            if (state.ownedPreviewItems.isEmpty()) TypeFilter.ALL else TypeFilter.OWNED
                        )
                    },
                    modifier = Modifier.testTag("view_all_catalog_button"),
                ) {
                    Text(if (state.ownedPreviewItems.isEmpty()) "مشاهده فهرست" else "مشاهده همه")
                }
            }
        }

        if (state.ownedPreviewItems.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CollectionsBookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            text = "هنوز سکه یا اسکناسی در مجموعه ثبت نکرده‌اید",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "وارد بخش «فهرست» شوید و روی دکمه بزرگ + کنار هر سکه یا اسکناس بزنید. تعدادها به‌صورت خودکار ذخیره می‌شوند.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { onOpenCatalogFilter(TypeFilter.ALL) },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("empty_start_catalog_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Text("رفتن به فهرست ایران آنتیک")
                        }
                    }
                }
            }
        } else {
            items(state.ownedPreviewItems, key = { it.id }) { item ->
                DashboardOwnedItemRow(
                    item = item,
                    onClick = { onOpenItemDetail(item.id) },
                    onIncrease = { onIncreaseQty(item) },
                    onDecrease = { onDecreaseQty(item) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun SummaryMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = contentColor,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DashboardOwnedItemRow(
    item: CatalogItemEntity,
    onClick: () -> Unit,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ItemThumbnail(
                    thumbnailKey = item.thumbnailKey,
                    thumbnailUrl = item.thumbnailUrl,
                    contentDescription = item.title,
                    size = 64.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = PersianFormatters.formatToman(item.effectivePriceToman),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(status = item.statusEnum)
                QuantityStepper(
                    itemId = "dash_${item.id}",
                    count = item.ownedCount,
                    onIncrease = onIncrease,
                    onDecrease = onDecrease,
                    compact = true,
                )
            }
        }
    }
}
