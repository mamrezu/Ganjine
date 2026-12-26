package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PersianFormatters
import com.example.ui.MainUiState

data class ScraperFileItem(
    val fileName: String,
    val titleFa: String,
    val mimeType: String,
)

private val scraperFiles = listOf(
    ScraperFileItem("scraper.py", "اسکریپت اصلی پایتون (دریافت قیمت و تاریخچه)", "text/x-python"),
    ScraperFileItem("requirements.txt", "لیست کتابخانه‌های مورد نیاز پایتون", "text/plain"),
    ScraperFileItem("run_daily.bat", "فایل اجرای آسان با دو بار کلیک در ویندوز", "text/plain"),
    ScraperFileItem("run_daily.ps1", "اسکریپت PowerShell اجرای روزانه و ساخت venv", "text/plain"),
    ScraperFileItem("task_scheduler.xml", "فایل زمان‌بندی خودکار Task Scheduler ویندوز", "application/xml"),
    ScraperFileItem("README_WINDOWS.md", "راهنمای کامل نصب قدم‌به‌قدم در ویندوز", "text/markdown"),
)

@Composable
fun ToolsScreen(
    state: MainUiState,
    onExportBackupJson: () -> Unit,
    onExportExcelCsv: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onImportDailyCatalog: () -> Unit,
    onLoadScraperFile: (String) -> String,
    onSaveScraperFile: (fileName: String, mimeType: String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var expandedFile by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Backup & Export Section
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "پشتیبان‌گیری و خروجی اطلاعات",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "برای اطمینان از اینکه لیست مجموعه و یادداشت‌های شما هیچ‌وقت گم نشوند، هر از گاهی یک نسخه پشتیبان ذخیره کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onExportBackupJson,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("export_backup_json_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.backup_export_json))
                    }

                    OutlinedButton(
                        onClick = onExportExcelCsv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("export_excel_csv_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.backup_export_csv))
                    }

                    OutlinedButton(
                        onClick = onRestoreBackupJson,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("restore_backup_json_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.backup_restore_json))
                    }
                }
            }
        }

        // Daily Catalog JSON Import Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "وارد کردن قیمت‌های روزانه (catalog.json)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "فایل catalog.json خروجی اسکرپر ویندوز را انتخاب کنید. اگر موردی در سایت حذف یا تغییر نام داده باشد، موجودی شما حذف نمی‌شود و به عنوان «نیازمند بررسی» علامت‌گذاری می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Button(
                        onClick = onImportDailyCatalog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("tools_import_catalog_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_catalog))
                    }
                }
            }
        }

        // Windows Daily Scraper Deliverable Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = stringResource(R.string.scraper_section_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Text(
                        text = "بسته کامل و آماده اجرای روزانه روی کامپیوتر ویندوز (بدون نیاز به سرور دائم). می‌توانید هر فایل را اینجا مشاهده، کپی یا ذخیره کنید:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Quick Persian steps
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("۱. پایتون ۳.۱۰ یا بالاتر را روی ویندوز نصب کنید (تیک Add to PATH فعال باشد).", style = MaterialTheme.typography.bodySmall)
                            Text("۲. همه فایل‌های زیر را در یک پوشه مثلاً C:\\IranAntiqueScraper قرار دهید.", style = MaterialTheme.typography.bodySmall)
                            Text("۳. روی run_daily.bat دو بار کلیک کنید تا محیط مجازی (venv) ساخته شود و catalog.json تولید شود.", style = MaterialTheme.typography.bodySmall)
                            Text("۴. برای اجرای خودکار روزانه، فایل task_scheduler.xml را در Windows Task Scheduler وارد (Import) کنید.", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // Each deliverable file with preview/copy/save
                    scraperFiles.forEach { fileItem ->
                        val isOpen = expandedFile == fileItem.fileName
                        val content = remember(isOpen, fileItem.fileName) {
                            if (isOpen) onLoadScraperFile(fileItem.fileName) else ""
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column {
                                            Text(
                                                text = fileItem.fileName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = fileItem.titleFa,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            expandedFile = if (isOpen) null else fileItem.fileName
                                        },
                                        modifier = Modifier.testTag("toggle_scraper_${fileItem.fileName}"),
                                    ) {
                                        Text(if (isOpen) "بستن" else "مشاهده")
                                        Icon(
                                            if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val text = onLoadScraperFile(fileItem.fileName)
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText(fileItem.fileName, text))
                                            onNotify("محتوای ${fileItem.fileName} کپی شد.")
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("کپی متن")
                                    }
                                    OutlinedButton(
                                        onClick = { onSaveScraperFile(fileItem.fileName, fileItem.mimeType) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ذخیره فایل")
                                    }
                                }

                                AnimatedVisibility(visible = isOpen && content.isNotBlank()) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        // Show code snippets LTR for readability
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = content.take(3500) +
                                                    if (content.length > 3500) "\n\n... (برای فایل کامل روی «ذخیره فایل» یا «کپی متن» بزنید)" else "",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                modifier = Modifier
                                                    .padding(10.dp)
                                                    .horizontalScroll(rememberScrollState()),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sync History Logs
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("گزارش آخرین بررسی‌ها", style = MaterialTheme.typography.titleLarge)
            }
        }

        if (state.syncLogs.isEmpty()) {
            item {
                Text(
                    text = "هنوز گزارشی ثبت نشده است.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.syncLogs.take(10), key = { it.logId }) { log ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = when (log.sourceMode) {
                                    "LIVE_CHECK" -> "بررسی آنلاین"
                                    "JSON_IMPORT" -> "ورود catalog.json"
                                    "BACKUP_RESTORE" -> "بازیابی پشتیبان"
                                    else -> "کش محلی اولیه"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = PersianFormatters.toPersianDigits(log.timestampLabel),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = log.summaryMessage,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
