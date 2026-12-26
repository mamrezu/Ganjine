package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppDatabase
import com.example.data.CollectionRepository
import com.example.ui.AppTab
import com.example.ui.CollectionViewModel
import com.example.ui.components.ZeroConfirmDialog
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ItemDetailScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.getInstance(applicationContext)
        val repository = CollectionRepository(applicationContext, db.catalogDao())

        setContent {
            MyApplicationTheme {
                val vm: CollectionViewModel = viewModel(
                    factory = CollectionViewModel.Factory(repository)
                )
                GanjinehAppRoot(viewModel = vm)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navDestinations = listOf(
    NavDestination(
        tab = AppTab.DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_dashboard",
    ),
    NavDestination(
        tab = AppTab.CATALOG,
        labelRes = R.string.nav_catalog,
        selectedIcon = Icons.Filled.CollectionsBookmark,
        unselectedIcon = Icons.Outlined.CollectionsBookmark,
        testTag = "nav_catalog",
    ),
    NavDestination(
        tab = AppTab.TOOLS,
        labelRes = R.string.nav_tools,
        selectedIcon = Icons.Filled.Backup,
        unselectedIcon = Icons.Outlined.Backup,
        testTag = "nav_tools",
    ),
)

@Composable
private fun GanjinehAppRoot(viewModel: CollectionViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var pendingScraperSave by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Zero-permission Storage Access Framework launchers
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
        }.onSuccess { text ->
            if (!text.isNullOrBlank()) {
                viewModel.importJsonContent(text)
            } else {
                viewModel.notifyMessage("فایل انتخاب‌شده خالی بود.")
            }
        }.onFailure {
            viewModel.notifyMessage("خواندن فایل انجام نشد.")
        }
    }

    val exportBackupJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = viewModel.generateBackupJson()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(content)
                }
            }.onSuccess {
                viewModel.notifyMessage("فایل پشتیبان JSON با موفقیت ذخیره شد.")
            }.onFailure {
                viewModel.notifyMessage("ذخیره فایل پشتیبان ناموفق بود.")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = viewModel.generateExcelCsv()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(content)
                }
            }.onSuccess {
                viewModel.notifyMessage("خروجی اکسل / CSV با موفقیت ذخیره شد.")
            }.onFailure {
                viewModel.notifyMessage("ذخیره فایل اکسل ناموفق بود.")
            }
        }
    }

    val saveScraperFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val pending = pendingScraperSave
        pendingScraperSave = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        val text = viewModel.getScraperAssetContent(pending.first)
        runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(text)
            }
        }.onSuccess {
            viewModel.notifyMessage("فایل ${pending.first} ذخیره شد.")
        }.onFailure {
            viewModel.notifyMessage("ذخیره فایل ${pending.first} ناموفق بود.")
        }
    }

    val triggerImportJson = {
        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    // Confirmation dialog when reducing quantity from 1 to 0
    state.pendingZeroConfirmItem?.let { target ->
        ZeroConfirmDialog(
            item = target,
            onConfirm = viewModel::confirmReduceToZero,
            onDismiss = viewModel::dismissZeroConfirm,
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val showingDetail = state.selectedItem != null

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && !showingDetail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                    ) {
                        navDestinations.forEach { dest ->
                            val selected = state.currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && !showingDetail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    ) {
                        navDestinations.forEach { dest ->
                            val selected = state.currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)

                    when {
                        state.isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        showingDetail -> {
                            val detailItem = state.selectedItem!!
                            ItemDetailScreen(
                                item = detailItem,
                                onBack = viewModel::closeItemDetail,
                                onIncreaseQty = { viewModel.onIncreaseQuantity(detailItem) },
                                onDecreaseQty = { viewModel.onDecreaseQuantity(detailItem) },
                                onSaveNote = { note -> viewModel.saveNote(detailItem.id, note) },
                                modifier = contentModifier,
                            )
                        }
                        state.currentTab == AppTab.DASHBOARD -> {
                            DashboardScreen(
                                state = state,
                                onManualRefresh = viewModel::triggerManualPriceRefresh,
                                onFullArchiveSync = viewModel::triggerFullArchiveSync,
                                onCancelSync = viewModel::cancelSync,
                                onImportCatalogClick = triggerImportJson,
                                onOpenCatalogFilter = viewModel::openCatalogWithFilter,
                                onOpenItemDetail = viewModel::openItemDetail,
                                onIncreaseQty = viewModel::onIncreaseQuantity,
                                onDecreaseQty = viewModel::onDecreaseQuantity,
                                modifier = contentModifier,
                            )
                        }
                        state.currentTab == AppTab.CATALOG -> {
                            CatalogScreen(
                                state = state,
                                onQueryChange = viewModel::updateSearchQuery,
                                onOnlineArchiveSearch = viewModel::searchArchiveOnline,
                                onTypeFilterChange = viewModel::updateTypeFilter,
                                onEraFilterChange = viewModel::updateEraFilter,
                                onSignatureFilterChange = viewModel::updateSignatureFilter,
                                onClearFilters = viewModel::clearFilters,
                                onOpenItemDetail = viewModel::openItemDetail,
                                onIncreaseQty = viewModel::onIncreaseQuantity,
                                onDecreaseQty = viewModel::onDecreaseQuantity,
                                modifier = contentModifier,
                            )
                        }
                        else -> {
                            ToolsScreen(
                                state = state,
                                onExportBackupJson = {
                                    exportBackupJsonLauncher.launch("ganjineh_backup.json")
                                },
                                onExportExcelCsv = {
                                    exportCsvLauncher.launch("ganjineh_collection.csv")
                                },
                                onRestoreBackupJson = triggerImportJson,
                                onImportDailyCatalog = triggerImportJson,
                                onLoadScraperFile = viewModel::getScraperAssetContent,
                                onSaveScraperFile = { fileName, mimeType ->
                                    pendingScraperSave = fileName to mimeType
                                    saveScraperFileLauncher.launch(fileName)
                                },
                                onNotify = viewModel::notifyMessage,
                                modifier = contentModifier,
                            )
                        }
                    }
                }
            }
        }
    }
}
