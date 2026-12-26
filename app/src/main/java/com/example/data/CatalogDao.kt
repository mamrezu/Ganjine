package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {

    @Query("SELECT * FROM catalog_items ORDER BY ownedCount DESC, type ASC, latestPriceToman DESC")
    fun observeAllItems(): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items")
    suspend fun getAllItemsOnce(): List<CatalogItemEntity>

    @Query("SELECT COUNT(*) FROM catalog_items")
    suspend fun getItemCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<CatalogItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: CatalogItemEntity)

    @Query("DELETE FROM catalog_items WHERE id IN (:ids)")
    suspend fun deleteItemsByIds(ids: List<String>)

    @Query("UPDATE catalog_items SET ownedCount = :newCount, updatedAtEpochMs = :nowMs WHERE id = :itemId")
    suspend fun updateOwnedCount(itemId: String, newCount: Int, nowMs: Long)

    @Query("UPDATE catalog_items SET personalNote = :note, updatedAtEpochMs = :nowMs WHERE id = :itemId")
    suspend fun updatePersonalNote(itemId: String, note: String, nowMs: Long)

    @Query("SELECT * FROM sync_logs ORDER BY createdAtEpochMs DESC LIMIT 25")
    fun observeRecentSyncLogs(): Flow<List<SyncLogEntity>>

    @Query("SELECT * FROM sync_logs ORDER BY createdAtEpochMs DESC LIMIT 50")
    suspend fun getSyncLogsOnce(): List<SyncLogEntity>

    @Insert
    suspend fun insertSyncLog(log: SyncLogEntity)
}
