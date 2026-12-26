package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ItemType(val wireValue: String, val labelFa: String) {
    COIN("COIN", "سکه"),
    BANKNOTE("BANKNOTE", "اسکناس");

    companion object {
        fun fromWire(raw: String?): ItemType =
            if (raw.equals("BANKNOTE", ignoreCase = true) || raw == "اسکناس") BANKNOTE else COIN
    }
}

enum class ItemSyncStatus(val wireValue: String, val labelFa: String) {
    AVAILABLE("AVAILABLE", "موجود در کاتالوگ"),
    UPDATED("UPDATED", "قیمت بروز شد"),
    UNCHANGED("UNCHANGED", "بدون تغییر"),
    UNAVAILABLE_NEEDS_REVIEW("UNAVAILABLE_NEEDS_REVIEW", "ناموجود / نیازمند بررسی");

    companion object {
        fun fromWire(raw: String?): ItemSyncStatus = entries.firstOrNull {
            it.wireValue.equals(raw, ignoreCase = true)
        } ?: AVAILABLE
    }
}

data class PricePoint(
    val date: String,
    val priceToman: Long,
)

@Entity(tableName = "catalog_items")
data class CatalogItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String, // "COIN" | "BANKNOTE"
    val era: String,
    val year: String,
    val signatureOrModel: String,
    val thumbnailKey: String, // "coin_gold" | "coin_silver" | "banknote"
    val thumbnailUrl: String,
    val sourceUrl: String,
    val latestPriceToman: Long,
    val lastValidPriceToman: Long,
    val lastUpdated: String,
    val syncStatus: String, // ItemSyncStatus.wireValue
    val priceHistoryJson: String,
    val ownedCount: Int = 0,
    val personalNote: String = "",
    val reviewReason: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
) {
    val itemType: ItemType get() = ItemType.fromWire(type)
    val statusEnum: ItemSyncStatus get() = ItemSyncStatus.fromWire(syncStatus)
    val effectivePriceToman: Long get() = if (latestPriceToman > 0L) latestPriceToman else lastValidPriceToman
    val needsReview: Boolean get() = statusEnum == ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW
}

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val timestampLabel: String,
    val sourceMode: String, // "LIVE_CHECK" | "JSON_IMPORT" | "BACKUP_RESTORE" | "INITIAL_CACHE"
    val updatedCount: Int,
    val unchangedCount: Int,
    val unavailableCount: Int,
    val errorCount: Int,
    val summaryMessage: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

data class SyncResultSummary(
    val success: Boolean,
    val updatedCount: Int,
    val unchangedCount: Int,
    val unavailableCount: Int,
    val errorCount: Int,
    val messageFa: String,
)
