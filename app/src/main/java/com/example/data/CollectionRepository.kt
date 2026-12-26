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

    private val prefs by lazy {
        context.getSharedPreferences("ganjineh_sync_prefs", Context.MODE_PRIVATE)
    }

    fun shouldAutoSyncNow(): Boolean {
        val lastSuccessMs = prefs.getLong(KEY_LAST_LIVE_SYNC_MS, 0L)
        if (lastSuccessMs == 0L) return true
        val twelveHoursMs = 12L * 60L * 60L * 1000L
        return (System.currentTimeMillis() - lastSuccessMs) >= twelveHoursMs
    }

    suspend fun runManualPriceRefresh(
        maxPagesPerCategory: Int = 3,
        isFullArchive: Boolean = false,
        isAutoLaunch: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (String) -> Unit = {},
    ): SyncResultSummary = withContext(Dispatchers.IO) {
        val nowFull = PersianFormatters.nowJalaliDateTime()
        val nowDate = PersianFormatters.nowJalaliDateOnly()
        val existingById = dao.getAllItemsOnce().associateBy { it.id }.toMutableMap()
        val isFirstLiveSync = prefs.getLong(KEY_LAST_LIVE_SYNC_MS, 0L) == 0L
        val seenIds = mutableSetOf<String>()

        var updated = 0
        var unchanged = 0
        var unavailable = 0

        val crawl = syncClient.fetchFullLiveCatalog(
            maxPagesPerCategory = maxPagesPerCategory,
            isFullArchive = isFullArchive,
            isCancelled = isCancelled,
            onProgress = onProgress,
            onPageBatch = { batch ->
                val toUpsert = mutableListOf<CatalogItemEntity>()
                for (incoming in batch) {
                    if (!seenIds.add(incoming.id)) continue
                    val prev = existingById[incoming.id]
                    val entity = mergeScrapedItem(prev, incoming, nowFull, nowDate)
                    when {
                        entity.needsReview -> unavailable++
                        prev == null || entity.latestPriceToman != prev.latestPriceToman || entity.title != prev.title -> updated++
                        else -> unchanged++
                    }
                    existingById[incoming.id] = entity
                    toUpsert.add(entity)
                }
                if (toUpsert.isNotEmpty()) {
                    dao.upsertItems(toUpsert)
                }
            },
        )

        if (crawl.items.isEmpty() && !crawl.wasCancelled) {
            val errDetail = crawl.firstError.ifBlank { "ارتباط با سایت برقرار نشد" }
            val msg = "دریافت مستقیم از iranantiq.com انجام نشد ($errDetail). اطلاعات آفلاین شما دست‌نخورده است."
            dao.insertSyncLog(
                SyncLogEntity(
                    timestampLabel = nowFull,
                    sourceMode = "LIVE_CHECK",
                    updatedCount = 0,
                    unchangedCount = 0,
                    unavailableCount = 0,
                    errorCount = crawl.errorCount.coerceAtLeast(1),
                    summaryMessage = msg,
                )
            )
            return@withContext SyncResultSummary(
                success = false,
                updatedCount = 0,
                unchangedCount = 0,
                unavailableCount = 0,
                errorCount = crawl.errorCount.coerceAtLeast(1),
                messageFa = msg,
            )
        }

        // Remove unowned offline starter placeholders once real live data is fetched.
        val starterToRemove = mutableListOf<String>()
        val missingToFlag = mutableListOf<CatalogItemEntity>()

        for ((id, prev) in existingById) {
            if (id in seenIds) continue
            val isRealTrackedId = prev.id.matches(Regex("^(coin|note)_\\d+$"))
            if (isFirstLiveSync && !isRealTrackedId && prev.ownedCount == 0 && prev.personalNote.isBlank()) {
                starterToRemove.add(id)
            } else if (crawl.completedAllPages) {
                // Only flag missing items when ALL pages were completely checked (never during quick/cancelled syncs!)
                unavailable++
                missingToFlag.add(
                    prev.copy(
                        lastValidPriceToman = prev.effectivePriceToman,
                        syncStatus = ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW.wireValue,
                        reviewReason = "در آرشیو فعلی سایت یافت نشد یا تغییر نام داده است؛ موجودی و آخرین قیمت معتبر حفظ شد.",
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                )
            }
        }

        if (starterToRemove.isNotEmpty()) {
            dao.deleteItemsByIds(starterToRemove)
        }
        if (missingToFlag.isNotEmpty()) {
            dao.upsertItems(missingToFlag)
        }
        if (!crawl.wasCancelled) {
            prefs.edit().putLong(KEY_LAST_LIVE_SYNC_MS, System.currentTimeMillis()).apply()
        }

        val modeLabel = when {
            crawl.wasCancelled -> "دریافت متوقف شد"
            isFullArchive -> "دریافت کامل آرشیو iranantiq.com"
            isAutoLaunch -> "بروزرسانی خودکار از iranantiq.com"
            else -> "بروزرسانی سریع از iranantiq.com"
        }
        val unavailPart = if (unavailable > 0) "، ${PersianFormatters.toPersianDigits(unavailable)} ناموجود/نیازمند بررسی" else ""
        val errPart = if (crawl.errorCount > 0) " • ${PersianFormatters.toPersianDigits(crawl.errorCount)} خطای صفحه" else ""
        val message = "$modeLabel: ${PersianFormatters.toPersianDigits(seenIds.size)} مورد ذخیره شد " +
            "(${PersianFormatters.toPersianDigits(updated)} جدید/بروزرسانی، ${PersianFormatters.toPersianDigits(unchanged)} بدون تغییر$unavailPart)$errPart."

        dao.insertSyncLog(
            SyncLogEntity(
                timestampLabel = nowFull,
                sourceMode = "LIVE_CHECK",
                updatedCount = updated,
                unchangedCount = unchanged,
                unavailableCount = unavailable,
                errorCount = crawl.errorCount,
                summaryMessage = message,
            )
        )

        SyncResultSummary(
            success = true,
            updatedCount = updated,
            unchangedCount = unchanged,
            unavailableCount = unavailable,
            errorCount = crawl.errorCount,
            messageFa = message,
        )
    }

    suspend fun searchSiteArchive(query: String): SyncResultSummary = withContext(Dispatchers.IO) {
        val result = syncClient.searchArchiveOnSite(query, maxPages = 5)
        val nowFull = PersianFormatters.nowJalaliDateTime()
        val nowDate = PersianFormatters.nowJalaliDateOnly()

        if (result.items.isEmpty()) {
            val msg = if (result.errorCount > 0) {
                "جستجوی آنلاین انجام نشد (${result.firstError})."
            } else {
                "سکه یا اسکناسی با عبارت «$query» در سایت ایران آنتیک پیدا نشد."
            }
            return@withContext SyncResultSummary(result.errorCount == 0, 0, 0, 0, result.errorCount, msg)
        }

        val existingById = dao.getAllItemsOnce().associateBy { it.id }
        val toUpsert = result.items.map { incoming ->
            mergeScrapedItem(existingById[incoming.id], incoming, nowFull, nowDate)
        }
        dao.upsertItems(toUpsert)

        val msg = "${PersianFormatters.toPersianDigits(toUpsert.size)} سکه و اسکناس مرتبط از آرشیو iranantiq.com (موجود و ناموجود) پیدا و به فهرست اضافه شد."
        SyncResultSummary(true, toUpsert.size, 0, toUpsert.count { it.needsReview }, result.errorCount, msg)
    }

    private fun mergeScrapedItem(
        prev: CatalogItemEntity?,
        incoming: ScrapedCatalogItem,
        nowFull: String,
        nowDate: String,
    ): CatalogItemEntity {
        if (prev == null) {
            return CatalogItemEntity(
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
                lastUpdated = nowFull,
                syncStatus = incoming.syncStatus.wireValue,
                priceHistoryJson = CatalogJsonCodec.appendHistoryPoint("[]", nowDate, incoming.latestPriceToman),
                ownedCount = 0,
                personalNote = "",
                reviewReason = incoming.reviewReason,
            )
        }
        val effectivePrice = if (incoming.latestPriceToman > 0L) incoming.latestPriceToman else prev.effectivePriceToman
        val changed = effectivePrice != prev.latestPriceToman || prev.title != incoming.title
        val nextStatus = when {
            incoming.syncStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW || incoming.latestPriceToman == 0L ->
                ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW
            changed -> ItemSyncStatus.UPDATED
            else -> ItemSyncStatus.UNCHANGED
        }
        return prev.copy(
            title = incoming.title,
            type = incoming.type.wireValue,
            era = incoming.era,
            year = incoming.year,
            signatureOrModel = incoming.signatureOrModel,
            thumbnailKey = incoming.thumbnailKey,
            thumbnailUrl = incoming.thumbnailUrl.ifBlank { prev.thumbnailUrl },
            sourceUrl = incoming.sourceUrl,
            latestPriceToman = effectivePrice,
            lastValidPriceToman = if (nextStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW) prev.effectivePriceToman else effectivePrice,
            lastUpdated = nowFull,
            syncStatus = nextStatus.wireValue,
            priceHistoryJson = CatalogJsonCodec.appendHistoryPoint(prev.priceHistoryJson, nowDate, effectivePrice),
            reviewReason = if (nextStatus == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW) {
                incoming.reviewReason.ifBlank { "در سایت ناموجود است؛ آخرین قیمت معتبر حفظ شد." }
            } else {
                ""
            },
            updatedAtEpochMs = System.currentTimeMillis(),
        )
    }

    companion object {
        private const val KEY_LAST_LIVE_SYNC_MS = "last_live_sync_epoch_ms"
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
