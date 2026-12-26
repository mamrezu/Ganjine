package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CatalogItemEntity
import com.example.data.CollectionRepository
import com.example.data.ItemSyncStatus
import com.example.data.ItemType
import com.example.data.PersianFormatters
import com.example.data.SyncLogEntity
import com.example.data.SyncResultSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

enum class AppTab {
    DASHBOARD,
    CATALOG,
    TOOLS,
}

enum class TypeFilter(val labelFa: String) {
    ALL("همه"),
    COIN("سکه"),
    BANKNOTE("اسکناس"),
    OWNED("داشته‌های من"),
    REVIEW("نیازمند بررسی"),
}

data class DashboardStats(
    val totalCoins: Int = 0,
    val totalBanknotes: Int = 0,
    val totalEstimatedValueToman: Long = 0L,
    val distinctOwnedCount: Int = 0,
    val reviewItemsCount: Int = 0,
    val ownedReviewCount: Int = 0,
    val lastSyncLabel: String = "هنوز بررسی نشده",
    val lastSyncSummary: String = "",
    val lastSyncHadError: Boolean = false,
)

data class FilterState(
    val query: String = "",
    val typeFilter: TypeFilter = TypeFilter.ALL,
    val selectedEra: String = "همه",
    val selectedSignature: String = "همه",
)

data class MainUiState(
    val isLoading: Boolean = true,
    val currentTab: AppTab = AppTab.DASHBOARD,
    val selectedItemId: String? = null,
    val allItems: List<CatalogItemEntity> = emptyList(),
    val filteredItems: List<CatalogItemEntity> = emptyList(),
    val ownedPreviewItems: List<CatalogItemEntity> = emptyList(),
    val availableEras: List<String> = listOf("همه"),
    val availableSignatures: List<String> = listOf("همه"),
    val filters: FilterState = FilterState(),
    val stats: DashboardStats = DashboardStats(),
    val syncLogs: List<SyncLogEntity> = emptyList(),
    val isSyncing: Boolean = false,
    val isOnlineSearching: Boolean = false,
    val syncProgressText: String = "",
    val pendingZeroConfirmItem: CatalogItemEntity? = null,
    val lastSyncResult: SyncResultSummary? = null,
) {
    val selectedItem: CatalogItemEntity?
        get() = selectedItemId?.let { id -> allItems.firstOrNull { it.id == id } }
}

class CollectionViewModel(
    private val repository: CollectionRepository,
) : ViewModel() {

    private val currentTab = MutableStateFlow(AppTab.DASHBOARD)
    private val selectedItemId = MutableStateFlow<String?>(null)
    private val filters = MutableStateFlow(FilterState())
    private val isSyncing = MutableStateFlow(false)
    private val isOnlineSearching = MutableStateFlow(false)
    private val syncProgressText = MutableStateFlow("")
    private val pendingZeroConfirm = MutableStateFlow<CatalogItemEntity?>(null)
    private val lastSyncResult = MutableStateFlow<SyncResultSummary?>(null)
    private val cancelRequested = AtomicBoolean(false)
    private var syncJob: Job? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        repository.allItemsFlow,
        repository.syncLogsFlow,
        currentTab,
        selectedItemId,
        filters,
    ) { items, logs, tab, detailId, filterState ->
        buildIntermediateState(items, logs, tab, detailId, filterState)
    }.combine(
        combine(isSyncing, isOnlineSearching, syncProgressText, pendingZeroConfirm, lastSyncResult) { syncing, searching, progress, pendingZero, result ->
            SyncOverlayState(syncing, searching, progress, pendingZero, result)
        }
    ) { base, overlay ->
        base.copy(
            isSyncing = overlay.isSyncing,
            isOnlineSearching = overlay.isOnlineSearching,
            syncProgressText = overlay.progressText,
            pendingZeroConfirmItem = overlay.pendingZero,
            lastSyncResult = overlay.lastResult,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(isLoading = true),
    )

    private data class SyncOverlayState(
        val isSyncing: Boolean,
        val isOnlineSearching: Boolean,
        val progressText: String,
        val pendingZero: CatalogItemEntity?,
        val lastResult: SyncResultSummary?,
    )

    init {
        viewModelScope.launch {
            repository.ensureSeededFromAssets()
            // Quick auto-sync on first launch or when older than 12 hours (preserves full cached archive!)
            if (repository.shouldAutoSyncNow()) {
                runLiveRefreshInternal(maxPages = 3, isFullArchive = false, isAutoLaunch = true)
            }
        }
    }

    private fun buildIntermediateState(
        items: List<CatalogItemEntity>,
        logs: List<SyncLogEntity>,
        tab: AppTab,
        detailId: String?,
        filterState: FilterState,
    ): MainUiState {
        val eras = listOf("همه") + items.map { it.era }.distinct().sorted()
        val signatures = listOf("همه") + items
            .map { it.signatureOrModel }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val queryTokens = PersianFormatters.normalizeForSearch(filterState.query)
            .split(" ")
            .filter { it.isNotEmpty() }

        val filtered = items.filter { item ->
            val typeOk = when (filterState.typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.COIN -> item.itemType == ItemType.COIN
                TypeFilter.BANKNOTE -> item.itemType == ItemType.BANKNOTE
                TypeFilter.OWNED -> item.ownedCount > 0
                TypeFilter.REVIEW -> item.needsReview
            }
            val eraOk = filterState.selectedEra == "همه" || item.era == filterState.selectedEra
            val sigOk = filterState.selectedSignature == "همه" || item.signatureOrModel == filterState.selectedSignature
            val queryOk = if (queryTokens.isEmpty()) {
                true
            } else {
                val searchable = PersianFormatters.normalizeForSearch(
                    "${item.title} ${item.era} ${item.year} ${item.signatureOrModel} ${item.personalNote} ${item.itemType.labelFa}"
                )
                queryTokens.all { token -> searchable.contains(token) }
            }
            typeOk && eraOk && sigOk && queryOk
        }

        val totalCoins = items.filter { it.itemType == ItemType.COIN }.sumOf { it.ownedCount }
        val totalBanknotes = items.filter { it.itemType == ItemType.BANKNOTE }.sumOf { it.ownedCount }
        val totalValue = items.sumOf { it.ownedCount.toLong() * it.effectivePriceToman }
        val ownedItems = items.filter { it.ownedCount > 0 }
        val reviewCount = items.count { it.needsReview }
        val ownedReviewCount = items.count { it.needsReview && it.ownedCount > 0 }
        val lastLog = logs.firstOrNull()

        return MainUiState(
            isLoading = false,
            currentTab = tab,
            selectedItemId = detailId,
            allItems = items,
            filteredItems = filtered,
            ownedPreviewItems = ownedItems.sortedByDescending { it.ownedCount.toLong() * it.effectivePriceToman }.take(5),
            availableEras = eras,
            availableSignatures = signatures,
            filters = filterState,
            stats = DashboardStats(
                totalCoins = totalCoins,
                totalBanknotes = totalBanknotes,
                totalEstimatedValueToman = totalValue,
                distinctOwnedCount = ownedItems.size,
                reviewItemsCount = reviewCount,
                ownedReviewCount = ownedReviewCount,
                lastSyncLabel = lastLog?.timestampLabel ?: "کش محلی آماده",
                lastSyncSummary = lastLog?.summaryMessage ?: "",
                lastSyncHadError = (lastLog?.errorCount ?: 0) > 0,
            ),
            syncLogs = logs,
        )
    }

    fun selectTab(tab: AppTab) {
        currentTab.value = tab
        selectedItemId.value = null
    }

    fun openCatalogWithFilter(typeFilter: TypeFilter) {
        filters.value = FilterState(typeFilter = typeFilter)
        currentTab.value = AppTab.CATALOG
        selectedItemId.value = null
    }

    fun openItemDetail(itemId: String) {
        selectedItemId.value = itemId
    }

    fun closeItemDetail() {
        selectedItemId.value = null
    }

    fun updateSearchQuery(query: String) {
        filters.value = filters.value.copy(query = query)
    }

    fun updateTypeFilter(typeFilter: TypeFilter) {
        filters.value = filters.value.copy(typeFilter = typeFilter)
    }

    fun updateEraFilter(era: String) {
        filters.value = filters.value.copy(selectedEra = era)
    }

    fun updateSignatureFilter(signature: String) {
        filters.value = filters.value.copy(selectedSignature = signature)
    }

    fun clearFilters() {
        filters.value = FilterState()
    }

    fun onIncreaseQuantity(item: CatalogItemEntity) {
        viewModelScope.launch {
            repository.setOwnedCount(item.id, item.ownedCount + 1)
        }
    }

    fun onDecreaseQuantity(item: CatalogItemEntity) {
        when {
            item.ownedCount <= 0 -> return
            item.ownedCount == 1 -> pendingZeroConfirm.value = item
            else -> viewModelScope.launch {
                repository.setOwnedCount(item.id, item.ownedCount - 1)
            }
        }
    }

    fun confirmReduceToZero() {
        val target = pendingZeroConfirm.value ?: return
        pendingZeroConfirm.value = null
        viewModelScope.launch {
            repository.setOwnedCount(target.id, 0)
            _messages.emit("تعداد «${target.title}» به صفر رسید (یادداشت حفظ شد).")
        }
    }

    fun dismissZeroConfirm() {
        pendingZeroConfirm.value = null
    }

    fun saveNote(itemId: String, note: String) {
        viewModelScope.launch {
            repository.savePersonalNote(itemId, note)
            _messages.emit("یادداشت شخصی ذخیره شد.")
        }
    }

    fun triggerManualPriceRefresh() {
        runLiveRefreshInternal(maxPages = 3, isFullArchive = false, isAutoLaunch = false)
    }

    fun triggerFullArchiveSync() {
        runLiveRefreshInternal(maxPages = 250, isFullArchive = true, isAutoLaunch = false)
    }

    fun cancelSync() {
        cancelRequested.set(true)
        syncProgressText.value = "در حال توقف… موارد دریافت‌شده ذخیره می‌مانند."
    }

    fun searchArchiveOnline() {
        val q = filters.value.query.trim()
        if (q.isEmpty() || isOnlineSearching.value) return
        viewModelScope.launch {
            isOnlineSearching.value = true
            val result = repository.searchSiteArchive(q)
            isOnlineSearching.value = false
            _messages.emit(result.messageFa)
        }
    }

    private fun runLiveRefreshInternal(maxPages: Int, isFullArchive: Boolean, isAutoLaunch: Boolean) {
        if (isSyncing.value) return
        cancelRequested.set(false)
        syncJob = viewModelScope.launch {
            isSyncing.value = true
            syncProgressText.value = if (isFullArchive) {
                "در حال شروع دریافت کامل همه سکه‌ها و اسکناس‌ها (موجود و ناموجود)…"
            } else {
                "در حال اتصال مستقیم به iranantiq.com…"
            }
            val result = repository.runManualPriceRefresh(
                maxPagesPerCategory = maxPages,
                isFullArchive = isFullArchive,
                isAutoLaunch = isAutoLaunch,
                isCancelled = { cancelRequested.get() },
                onProgress = { status -> syncProgressText.value = status },
            )
            lastSyncResult.value = result
            syncProgressText.value = ""
            isSyncing.value = false
            _messages.emit(result.messageFa)
        }
    }

    fun importJsonContent(rawJson: String) {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val result = repository.importJsonFileContent(rawJson)
            lastSyncResult.value = result
            isSyncing.value = false
            _messages.emit(result.messageFa)
        }
    }

    suspend fun generateBackupJson(): String = repository.buildBackupJson()

    suspend fun generateExcelCsv(): String = repository.buildExcelCsv()

    fun getScraperAssetContent(fileName: String): String =
        repository.readBundledScraperAsset(fileName)

    fun notifyMessage(msg: String) {
        viewModelScope.launch { _messages.emit(msg) }
    }

    class Factory(private val repository: CollectionRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollectionViewModel(repository) as T
        }
    }
}
