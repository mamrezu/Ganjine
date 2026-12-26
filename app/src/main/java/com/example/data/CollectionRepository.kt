package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class CollectionRepository(
    private val context: Context,
    private val dao: CatalogDao,
    private val syncClient: PriceSyncClient = PriceSyncClient(),
) {
    val allItemsFlow: Flow<List<CatalogItemEntity>> = dao.observeAllItems()
    val syncLogsFlow: Flow<List<SyncLogEntity>> = dao.observeRecentSyncLogs()

    suspend fun ensureSeededFromAssets() = withContext(Dispatchers.IO) {
        if (dao.getItemCount() > 0) return@withContext
        val raw = context.assets.open("iranantique_catalog.json").bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        val payload = CatalogJsonCodec.parsePayload(raw).getOrNull() ?: return@withContext
        val entities = payload.items.map { item ->
            CatalogItemEntity(
                id = item.id,
                title = item.title,
                type = item.type.wireValue,
                era = item.era,
                year = item.year,
                signatureOrModel = item.signatureOrModel,
                thumbnailKey = item.thumbnailKey,
                thumbnailUrl = item.thumbnailUrl,
                sourceUrl = item.sourceUrl,
                latestPriceToman = item.latestPriceToman,
                lastValidPriceToman = item.latestPriceToman,
                lastUpdated = item.lastUpdated,
                syncStatus = item.syncStatus.wireValue,
                priceHistoryJson = CatalogJsonCodec.encodeHistory(item.priceHistory),
                ownedCount = 0,
                personalNote = "",
                reviewReason = if (item.syncStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW) {
                    "این مورد در آخرین بررسی کاتالوگ پیدا نشد؛ آخرین قیمت معتبر حفظ شده است."
                } else {
                    ""
                },
            )
        }
        dao.upsertItems(entities)
        dao.insertSyncLog(
            SyncLogEntity(
                timestampLabel = PersianFormatters.nowJalaliDateTime(),
                sourceMode = "INITIAL_CACHE",
                updatedCount = 0,
                unchangedCount = entities.count { it.statusEnum != ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW },
                unavailableCount = entities.count { it.statusEnum == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW },
                errorCount = 0,
                summaryMessage = "کش محلی اولیه بارگذاری شد (برای قیمت روز، بروزرسانی دستی یا فایل catalog.json اسکرپر ویندوز را وارد کنید).",
            )
        )
    }

    suspend fun setOwnedCount(itemId: String, newCount: Int) = withContext(Dispatchers.IO) {
        dao.updateOwnedCount(itemId, newCount.coerceAtLeast(0), System.currentTimeMillis())
    }

    suspend fun savePersonalNote(itemId: String, note: String) = withContext(Dispatchers.IO) {
        dao.updatePersonalNote(itemId, note.trim(), System.currentTimeMillis())
    }

    suspend fun runManualPriceRefresh(): SyncResultSummary = withContext(Dispatchers.IO) {
        val currentItems = dao.getAllItemsOnce()
        if (currentItems.isEmpty()) {
            return@withContext SyncResultSummary(
                success = false,
                updatedCount = 0,
                unchangedCount = 0,
                unavailableCount = 0,
                errorCount = 1,
                messageFa = "کاتالوگ محلی خالی است.",
            )
        }

        val nowFull = PersianFormatters.nowJalaliDateTime()
        val nowDate = PersianFormatters.nowJalaliDateOnly()
        var updated = 0
        var unchanged = 0
        var unavailable = 0
        var errors = 0
        var firstErrorMsg = ""

        val nextEntities = currentItems.map { item ->
            when (val outcome = syncClient.checkProductUrl(item.sourceUrl)) {
                is LiveCheckOutcome.PriceFound -> {
                    val newPrice = outcome.priceToman
                    val changed = newPrice != item.latestPriceToman
                    if (changed) updated++ else unchanged++
                    val historyJson = CatalogJsonCodec.appendHistoryPoint(item.priceHistoryJson, nowDate, newPrice)
                    item.copy(
                        latestPriceToman = newPrice,
                        lastValidPriceToman = newPrice,
                        lastUpdated = nowFull,
                        syncStatus = if (changed) ItemSyncStatus.UPDATED.wireValue else ItemSyncStatus.UNCHANGED.wireValue,
                        priceHistoryJson = historyJson,
                        reviewReason = "",
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                }
                is LiveCheckOutcome.MissingOrUnavailable -> {
                    unavailable++
                    // NEVER delete user's holding; preserve last valid price & flag for review
                    item.copy(
                        lastValidPriceToman = item.effectivePriceToman,
                        syncStatus = ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW.wireValue,
                        reviewReason = outcome.reason,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                }
                is LiveCheckOutcome.NetworkError -> {
                    errors++
                    if (firstErrorMsg.isEmpty()) firstErrorMsg = outcome.reason
                    item
                }
            }
        }

        dao.upsertItems(nextEntities)

        val message = when {
            errors == currentItems.size ->
                "اتصال مستقیم به iranantiq.com برقرار نشد ($firstErrorMsg). داده‌های آفلاین شما دست‌نخورده باقی ماند — می‌توانید فایل catalog.json اسکرپر را وارد کنید."
            errors > 0 ->
                "بررسی انجام شد: ${PersianFormatters.toPersianDigits(updated)} بروزرسانی، ${PersianFormatters.toPersianDigits(unchanged)} بدون تغییر، ${PersianFormatters.toPersianDigits(unavailable)} نیازمند بررسی، ${PersianFormatters.toPersianDigits(errors)} خطای اتصال."
            else ->
                "بررسی موفق: ${PersianFormatters.toPersianDigits(updated)} بروزرسانی، ${PersianFormatters.toPersianDigits(unchanged)} بدون تغییر، ${PersianFormatters.toPersianDigits(unavailable)} نیازمند بررسی."
        }

        dao.insertSyncLog(
            SyncLogEntity(
                timestampLabel = nowFull,
                sourceMode = "LIVE_CHECK",
                updatedCount = updated,
                unchangedCount = unchanged,
                unavailableCount = unavailable,
                errorCount = errors,
                summaryMessage = message,
            )
        )

        SyncResultSummary(
            success = errors < currentItems.size,
            updatedCount = updated,
            unchangedCount = unchanged,
            unavailableCount = unavailable,
            errorCount = errors,
            messageFa = message,
        )
    }

    suspend fun importJsonFileContent(rawJson: String): SyncResultSummary = withContext(Dispatchers.IO) {
        val parsed = CatalogJsonCodec.parsePayload(rawJson).getOrElse { ex ->
            val msg = "خطا در خواندن فایل JSON: ${ex.message ?: "ساختار نامعتبر"}"
            dao.insertSyncLog(
                SyncLogEntity(
                    timestampLabel = PersianFormatters.nowJalaliDateTime(),
                    sourceMode = "JSON_IMPORT",
                    updatedCount = 0,
                    unchangedCount = 0,
                    unavailableCount = 0,
                    errorCount = 1,
                    summaryMessage = msg,
                )
            )
            return@withContext SyncResultSummary(false, 0, 0, 0, 1, msg)
        }

        val existingById = dao.getAllItemsOnce().associateBy { it.id }.toMutableMap()
        val nowFull = PersianFormatters.nowJalaliDateTime()
        val nowDate = PersianFormatters.nowJalaliDateOnly()
        val seenIds = mutableSetOf<String>()

        var updated = 0
        var unchanged = 0
        var unavailable = 0
        val merged = mutableListOf<CatalogItemEntity>()

        for (incoming in parsed.items) {
            seenIds.add(incoming.id)
            val prev = existingById[incoming.id]
            if (prev == null) {
                val initHistory = if (incoming.priceHistory.isNotEmpty()) {
                    CatalogJsonCodec.encodeHistory(incoming.priceHistory)
                } else {
                    CatalogJsonCodec.appendHistoryPoint("[]", nowDate, incoming.latestPriceToman)
                }
                merged.add(
                    CatalogItemEntity(
                        id = incoming.id,
                        title = incoming.title,
                        type = incoming.type.wireValue,
                        era = incoming.era,
                        year = incoming.year,
                        signatureOrModel = incoming.signatureOrModel,
                        thumbnailKey = incoming.thumbnailKey,
                        thumbnailUrl = incoming.thumbnailUrl,
                        sourceUrl = incoming.sourceUrl,
                        latestPriceToman = incoming.latestPriceToman,
                        lastValidPriceToman = incoming.latestPriceToman,
                        lastUpdated = incoming.lastUpdated.ifBlank { nowFull },
                        syncStatus = incoming.syncStatus.wireValue,
                        priceHistoryJson = initHistory,
                        ownedCount = if (parsed.isBackup) (incoming.ownedCount ?: 0) else 0,
                        personalNote = if (parsed.isBackup) (incoming.personalNote ?: "") else "",
                        reviewReason = incoming.reviewReason,
                    )
                )
                updated++
            } else {
                val priceToUse = if (incoming.latestPriceToman > 0L) incoming.latestPriceToman else prev.effectivePriceToman
                val changed = priceToUse != prev.latestPriceToman || prev.title != incoming.title
                val nextStatus = when {
                    incoming.syncStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW -> {
                        unavailable++
                        ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW
                    }
                    changed -> {
                        updated++
                        ItemSyncStatus.UPDATED
                    }
                    else -> {
                        unchanged++
                        ItemSyncStatus.UNCHANGED
                    }
                }
                val mergedHistory = if (incoming.priceHistory.isNotEmpty()) {
                    CatalogJsonCodec.mergeHistoryLists(prev.priceHistoryJson, incoming.priceHistory)
                } else {
                    CatalogJsonCodec.appendHistoryPoint(prev.priceHistoryJson, nowDate, priceToUse)
                }
                merged.add(
                    prev.copy(
                        title = incoming.title,
                        type = incoming.type.wireValue,
                        era = incoming.era,
                        year = incoming.year,
                        signatureOrModel = incoming.signatureOrModel,
                        thumbnailKey = incoming.thumbnailKey,
                        thumbnailUrl = incoming.thumbnailUrl.ifBlank { prev.thumbnailUrl },
                        sourceUrl = incoming.sourceUrl.ifBlank { prev.sourceUrl },
                        latestPriceToman = priceToUse,
                        lastValidPriceToman = if (nextStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW) prev.effectivePriceToman else priceToUse,
                        lastUpdated = incoming.lastUpdated.ifBlank { nowFull },
                        syncStatus = nextStatus.wireValue,
                        priceHistoryJson = mergedHistory,
                        // Always preserve user's holdings and notes unless restoring a full backup!
                        ownedCount = if (parsed.isBackup && incoming.ownedCount != null) incoming.ownedCount else prev.ownedCount,
                        personalNote = if (parsed.isBackup && incoming.personalNote != null) incoming.personalNote else prev.personalNote,
                        reviewReason = if (nextStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW) {
                            incoming.reviewReason.ifBlank { "در فایل جدید پیدا نشد یا نام آن تغییر کرده است؛ آخرین قیمت معتبر حفظ شد." }
                        } else {
                            ""
                        },
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                )
            }
        }

        // Preserve any previously known item (especially owned items!) missing from incoming scraper catalog
        if (!parsed.isBackup) {
            for ((id, prev) in existingById) {
                if (id !in seenIds) {
                    unavailable++
                    merged.add(
                        prev.copy(
                            lastValidPriceToman = prev.effectivePriceToman,
                            syncStatus = ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW.wireValue,
                            reviewReason = "این مورد در فایل جدید catalog.json وجود نداشت؛ موجودی و آخرین قیمت معتبر شما حفظ شد.",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    )
                }
            }
        }

        dao.upsertItems(merged)

        val modeLabel = if (parsed.isBackup) "BACKUP_RESTORE" else "JSON_IMPORT"
        val message = if (parsed.isBackup) {
            "پشتیبان با موفقیت بازیابی شد (${PersianFormatters.toPersianDigits(merged.size)} مورد)."
        } else {
            "فایل catalog.json ادغام شد: ${PersianFormatters.toPersianDigits(updated)} بروزرسانی، ${PersianFormatters.toPersianDigits(unchanged)} بدون تغییر، ${PersianFormatters.toPersianDigits(unavailable)} ناموجود/نیازمند بررسی."
        }

        dao.insertSyncLog(
            SyncLogEntity(
                timestampLabel = nowFull,
                sourceMode = modeLabel,
                updatedCount = updated,
                unchangedCount = unchanged,
                unavailableCount = unavailable,
                errorCount = 0,
                summaryMessage = message,
            )
        )

        SyncResultSummary(
            success = true,
            updatedCount = updated,
            unchangedCount = unchanged,
            unavailableCount = unavailable,
            errorCount = 0,
            messageFa = message,
        )
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        CatalogJsonCodec.exportFullBackupJson(dao.getAllItemsOnce(), dao.getSyncLogsOnce())
    }

    suspend fun buildExcelCsv(): String = withContext(Dispatchers.IO) {
        CatalogJsonCodec.exportExcelCsv(dao.getAllItemsOnce())
    }

    fun readBundledScraperAsset(fileName: String): String {
        return runCatching {
            context.assets.open("scraper_windows/$fileName")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrDefault("")
    }
}
