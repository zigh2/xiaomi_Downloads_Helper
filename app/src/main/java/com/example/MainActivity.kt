package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExistenceStatus
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.UrlExportScreen
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.XiaomiRecoveryTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.provideFactory((application as XiaomiRecoveryApp).container.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            XiaomiRecoveryTheme {
                XiaomiRecoveryRoot(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiaomiRecoveryRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironmentStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { viewModel.importDatabaseFile(it) }
    }

    val exportMissingTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri?.let { viewModel.exportUrlsToUri(it, ExistenceStatus.MISSING_FROM_DISK) }
    }

    val exportExistingTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri?.let { viewModel.exportUrlsToUri(it, ExistenceStatus.EXISTS_ON_DISK) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Queue service starts regardless; notification shows if permission was granted.
    }

    val ensureNotificationAndEnqueue: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        action()
    }

    val copyToClipboard: (String, String) -> Unit = { text, toastMsg ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("xiaomi_downloads_urls", text))
        viewModel.showMessage(toastMsg)
    }

    val openAllFilesSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            runCatching { context.startActivity(intent) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    val queueBadgeCount = uiState.activeTasks.size + uiState.queuedTasks.size

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = SurfaceDark,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = SurfaceDark,
                        tonalElevation = 0.dp,
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == AppTab.SCANNER,
                            onClick = { viewModel.selectTab(AppTab.SCANNER) },
                            modifier = Modifier.testTag("nav_scanner"),
                            icon = {
                                Icon(Icons.Filled.ManageSearch, contentDescription = null)
                            },
                            label = { Text(stringResource(R.string.tab_scanner)) },
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.QUEUE,
                            onClick = { viewModel.selectTab(AppTab.QUEUE) },
                            modifier = Modifier.testTag("nav_queue"),
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (queueBadgeCount > 0) {
                                            Badge { Text(queueBadgeCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.tab_queue)) },
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.URL_EXPORT,
                            onClick = { viewModel.selectTab(AppTab.URL_EXPORT) },
                            modifier = Modifier.testTag("nav_export"),
                            icon = {
                                Icon(Icons.Filled.Link, contentDescription = null)
                            },
                            label = { Text(stringResource(R.string.tab_export)) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(containerColor = SurfaceDark) {
                        NavigationRailItem(
                            selected = selectedTab == AppTab.SCANNER,
                            onClick = { viewModel.selectTab(AppTab.SCANNER) },
                            icon = { Icon(Icons.Filled.ManageSearch, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_scanner)) },
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.QUEUE,
                            onClick = { viewModel.selectTab(AppTab.QUEUE) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (queueBadgeCount > 0) {
                                            Badge { Text(queueBadgeCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.tab_queue)) },
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.URL_EXPORT,
                            onClick = { viewModel.selectTab(AppTab.URL_EXPORT) },
                            icon = { Icon(Icons.Filled.Link, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_export)) },
                        )
                    }
                }

                val contentModifier = Modifier
                    .weight(1f)
                    .widthIn(max = 760.dp)
                    .align(Alignment.Top)

                when (selectedTab) {
                    AppTab.SCANNER -> ScannerScreen(
                        state = uiState,
                        onRequestShizukuPermission = viewModel::requestShizukuPermission,
                        onScanViaShizuku = viewModel::scanViaShizuku,
                        onScanViaRoot = viewModel::scanViaRoot,
                        onOpenImportPicker = {
                            importDocumentLauncher.launch(arrayOf("*/*"))
                        },
                        onRequestAllFilesAccess = openAllFilesSettings,
                        onRecheckStorage = viewModel::recheckStorage,
                        onFilterSelected = viewModel::setFilter,
                        onSearchChanged = viewModel::setSearchQuery,
                        onRedownloadSingle = { rec ->
                            ensureNotificationAndEnqueue { viewModel.enqueueSingle(rec) }
                        },
                        onRedownloadAllMissing = {
                            ensureNotificationAndEnqueue { viewModel.enqueueAllMissing() }
                        },
                        onOpenRecordDetails = viewModel::openRecordDetails,
                        onCloseRecordDetails = viewModel::closeRecordDetails,
                        onCopyText = copyToClipboard,
                        modifier = contentModifier,
                    )

                    AppTab.QUEUE -> QueueScreen(
                        state = uiState,
                        onNavigateBackToScanner = { viewModel.selectTab(AppTab.SCANNER) },
                        onPauseAll = viewModel::pauseAllQueue,
                        onResumeAll = {
                            ensureNotificationAndEnqueue { viewModel.resumeAllQueue() }
                        },
                        onRetryAllFailed = {
                            ensureNotificationAndEnqueue { viewModel.retryAllFailed() }
                        },
                        onClearFinished = viewModel::clearFinishedTasks,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = { id ->
                            ensureNotificationAndEnqueue { viewModel.resumeTask(id) }
                        },
                        onRetryTask = { id ->
                            ensureNotificationAndEnqueue { viewModel.retryTask(id) }
                        },
                        onCancelTask = viewModel::cancelTask,
                        modifier = contentModifier,
                    )

                    AppTab.URL_EXPORT -> UrlExportScreen(
                        state = uiState,
                        onNavigateBackToScanner = { viewModel.selectTab(AppTab.SCANNER) },
                        onExportMissingTxt = {
                            exportMissingTxtLauncher.launch("xiaomi_missing_urls.txt")
                        },
                        onExportExistingTxt = {
                            exportExistingTxtLauncher.launch("xiaomi_existing_urls.txt")
                        },
                        onCopyMissingUrls = {
                            copyToClipboard(
                                uiState.missingUrls.joinToString("\n"),
                                "تم نسخ ${uiState.missingUrls.size} رابط للملفات المحذوفة",
                            )
                        },
                        onCopyExistingUrls = {
                            copyToClipboard(
                                uiState.existingUrls.joinToString("\n"),
                                "تم نسخ ${uiState.existingUrls.size} رابط للملفات الموجودة",
                            )
                        },
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}
