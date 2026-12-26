package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class IncomingCatalogItem(
    val id: String,
    val title: String,
    val type: ItemType,
    val era: String,
    val year: String,
    val signatureOrModel: String,
    val thumbnailKey: String,
    val thumbnailUrl: String,
    val sourceUrl: String,
    val latestPriceToman: Long,
    val lastUpdated: String,
    val syncStatus: ItemSyncStatus,
    val priceHistory: List<PricePoint>,
    val ownedCount: Int? = null,
    val personalNote: String? = null,
    val reviewReason: String = "",
)

data class ParsedCatalogPayload(
    val sourceSite: String,
    val isBackup: Boolean,
    val items: List<IncomingCatalogItem>,
)

object CatalogJsonCodec {

    private const val MAX_HISTORY_POINTS = 24

    fun parseHistory(json: String): List<PricePoint> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val date = obj.optString("date").trim()
                    val price = obj.optLong("price_toman", obj.optLong("price", 0L))
                    if (date.isNotEmpty() && price > 0L) {
                        add(PricePoint(date = date, priceToman = price))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeHistory(points: List<PricePoint>): String {
        val trimmed = points.takeLast(MAX_HISTORY_POINTS)
        val arr = JSONArray()
        for (p in trimmed) {
            arr.put(
                JSONObject()
                    .put("date", p.date)
                    .put("price_toman", p.priceToman)
            )
        }
        return arr.toString()
    }

    fun appendHistoryPoint(existingJson: String, date: String, priceToman: Long): String {
        if (priceToman <= 0L) return existingJson
        val list = parseHistory(existingJson).toMutableList()
        val last = list.lastOrNull()
        if (last != null && last.date == date) {
            list[list.lastIndex] = PricePoint(date = date, priceToman = priceToman)
        } else {
            list.add(PricePoint(date = date, priceToman = priceToman))
        }
        return encodeHistory(list)
    }

    fun mergeHistoryLists(existingJson: String, incoming: List<PricePoint>): String {
        val byDate = linkedMapOf<String, Long>()
        for (pt in parseHistory(existingJson)) {
            byDate[pt.date] = pt.priceToman
        }
        for (pt in incoming) {
            if (pt.date.isNotBlank() && pt.priceToman > 0L) {
                byDate[pt.date] = pt.priceToman
            }
        }
        return encodeHistory(byDate.entries.map { PricePoint(it.key, it.value) })
    }

    fun parsePayload(rawJson: String): Result<ParsedCatalogPayload> = runCatching {
        val clean = rawJson.removePrefix("\uFEFF").trim()
        require(clean.isNotEmpty()) { "فایل JSON خالی است." }
        val root = JSONObject(clean)
        val sourceSite = root.optString("source_site", "iranantique.com").trim()
        val isBackup = root.optString("format", "").equals("ganjineh_backup_v1", ignoreCase = true)
        val itemsArr = root.optJSONArray("items")
            ?: throw IllegalArgumentException("ساختار فایل نامعتبر است: کلید items پیدا نشد.")

        val parsedItems = buildList {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue

                val typeRaw = obj.optString("type", "COIN")
                val itemType = ItemType.fromWire(typeRaw)
                val era = obj.optString("era", "پهلوی دوم").trim().ifEmpty { "سایر دوره‌ها" }
                val year = obj.optString("year", "").trim()
                val signature = obj.optString("signature_or_model", "").trim()
                val thumbnailUrl = obj.optString("thumbnail_url", "").trim()
                val thumbnailKey = obj.optString(
                    "thumbnail_key",
                    if (itemType == ItemType.BANKNOTE) "banknote"
                    else if (title.contains("طلا") || title.contains("پهلوی")) "coin_gold"
                    else "coin_silver"
                ).trim()
                val sourceUrl = obj.optString("source_url", "https://iranantique.com/").trim()
                val price = obj.optLong("latest_price_toman", obj.optLong("price_toman", 0L))
                val lastUpdated = obj.optString("last_updated", PersianFormatters.nowJalaliDateTime()).trim()
                val status = ItemSyncStatus.fromWire(obj.optString("sync_status", "AVAILABLE"))
                val historyArr = obj.optJSONArray("price_history")
                val history = buildList {
                    if (historyArr != null) {
                        for (h in 0 until historyArr.length()) {
                            val ho = historyArr.optJSONObject(h) ?: continue
                            val hd = ho.optString("date").trim()
                            val hp = ho.optLong("price_toman", ho.optLong("price", 0L))
                            if (hd.isNotEmpty() && hp > 0L) {
                                add(PricePoint(hd, hp))
                            }
                        }
                    }
                }
                val ownedCount = if (obj.has("owned_count")) obj.optInt("owned_count", 0).coerceAtLeast(0) else null
                val personalNote = if (obj.has("personal_note")) obj.optString("personal_note", "") else null
                val reviewReason = obj.optString("review_reason", "")

                add(
                    IncomingCatalogItem(
                        id = id,
                        title = title,
                        type = itemType,
                        era = era,
                        year = year,
                        signatureOrModel = signature,
                        thumbnailKey = thumbnailKey,
                        thumbnailUrl = thumbnailUrl,
                        sourceUrl = sourceUrl,
                        latestPriceToman = price,
                        lastUpdated = lastUpdated,
                        syncStatus = status,
                        priceHistory = history,
                        ownedCount = ownedCount,
                        personalNote = personalNote,
                        reviewReason = reviewReason,
                    )
                )
            }
        }
        require(parsedItems.isNotEmpty()) { "هیچ سکه یا اسکناس معتبری در فایل پیدا نشد." }
        ParsedCatalogPayload(
            sourceSite = sourceSite,
            isBackup = isBackup,
            items = parsedItems,
        )
    }

    fun exportFullBackupJson(items: List<CatalogItemEntity>, logs: List<SyncLogEntity>): String {
        val root = JSONObject()
            .put("format", "ganjineh_backup_v1")
            .put("schema_version", 1)
            .put("source_site", "iranantique.com")
            .put("exported_at", PersianFormatters.nowJalaliDateTime())

        val itemsArray = JSONArray()
        for (item in items) {
            itemsArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("type", item.type)
                    .put("era", item.era)
                    .put("year", item.year)
                    .put("signature_or_model", item.signatureOrModel)
                    .put("thumbnail_key", item.thumbnailKey)
                    .put("thumbnail_url", item.thumbnailUrl)
                    .put("source_url", item.sourceUrl)
                    .put("latest_price_toman", item.latestPriceToman)
                    .put("last_valid_price_toman", item.lastValidPriceToman)
                    .put("last_updated", item.lastUpdated)
                    .put("sync_status", item.syncStatus)
                    .put("owned_count", item.ownedCount)
                    .put("personal_note", item.personalNote)
                    .put("review_reason", item.reviewReason)
                    .put("price_history", JSONArray(item.priceHistoryJson.ifBlank { "[]" }))
            )
        }
        root.put("items", itemsArray)

        val logsArray = JSONArray()
        for (log in logs.take(20)) {
            logsArray.put(
                JSONObject()
                    .put("timestamp", log.timestampLabel)
                    .put("mode", log.sourceMode)
                    .put("updated", log.updatedCount)
                    .put("unchanged", log.unchangedCount)
                    .put("unavailable", log.unavailableCount)
                    .put("errors", log.errorCount)
                    .put("summary", log.summaryMessage)
            )
        }
        root.put("sync_logs", logsArray)

        return root.toString(2)
    }

    fun exportExcelCsv(items: List<CatalogItemEntity>): String {
        val sb = StringBuilder()
        // UTF-8 BOM ensures Microsoft Excel displays Persian characters properly
        sb.append('\uFEFF')
        sb.appendLine(
            listOf(
                "شناسه",
                "عنوان",
                "نوع",
                "دوره",
                "سال",
                "امضا / مدل",
                "تعداد موجودی",
                "قیمت واحد (تومان)",
                "ارزش کل (تومان)",
                "وضعیت",
                "آخرین بروزرسانی",
                "یادداشت شخصی",
                "لینک ایران آنتیک",
            ).joinToString(",") { PersianFormatters.escapeCsv(it) }
        )

        for (item in items) {
            val total = item.ownedCount.toLong() * item.effectivePriceToman
            sb.appendLine(
                listOf(
                    item.id,
                    item.title,
                    item.itemType.labelFa,
                    item.era,
                    item.year,
                    item.signatureOrModel,
                    item.ownedCount.toString(),
                    item.effectivePriceToman.toString(),
                    total.toString(),
                    item.statusEnum.labelFa,
                    item.lastUpdated,
                    item.personalNote,
                    item.sourceUrl,
                ).joinToString(",") { PersianFormatters.escapeCsv(it) }
            )
        }
        return sb.toString()
    }
}
