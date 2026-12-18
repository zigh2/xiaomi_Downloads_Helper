package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.ExistenceStatus
import com.example.domain.ShizukuConnectionState
import com.example.ui.MainUiState
import com.example.ui.ScannerFilter
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LtrMonoText
import com.example.ui.components.StatMetricTile
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.formatByteSize
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberMissing
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    state: MainUiState,
    onRequestShizukuPermission: () -> Unit,
    onScanViaShizuku: () -> Unit,
    onScanViaRoot: () -> Unit,
    onOpenImportPicker: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRecheckStorage: () -> Unit,
    onFilterSelected: (ScannerFilter) -> Unit,
    onSearchChanged: (String) -> Unit,
    onRedownloadSingle: (DownloadRecordEntity) -> Unit,
    onRedownloadAllMissing: () -> Unit,
    onOpenRecordDetails: (DownloadRecordEntity) -> Unit,
    onCloseRecordDetails: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showGuideDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScannerHeroHeader(
                state = state,
                onOpenGuide = { showGuideDialog = true },
                onRequestAllFilesAccess = onRequestAllFilesAccess,
                onRequestShizukuPermission = onRequestShizukuPermission,
                onScanViaShizuku = onScanViaShizuku,
                onScanViaRoot = onScanViaRoot,
                onOpenImportPicker = onOpenImportPicker,
                onRecheckStorage = onRecheckStorage,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatMetricTile(
                    title = "إجمالي السجل",
                    value = state.totalCount.toString(),
                    accentColor = CyanPrimary,
                    icon = Icons.Filled.Storage,
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    title = "موجودة بالذاكرة",
                    value = state.existingCount.toString(),
                    accentColor = EmeraldVerified,
                    icon = Icons.Filled.CheckCircle,
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    title = "محذوفة / مفقودة",
                    value = state.missingCount.toString(),
                    accentColor = AmberMissing,
                    icon = Icons.Filled.WarningAmber,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (state.missingCount > 0) {
            item {
                Button(
                    onClick = onRedownloadAllMissing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("redownload_all_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberMissing,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "إعادة تنزيل كل المحذوفات (${state.missingCount}) — 3 متزامنة",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input"),
                    placeholder = {
                        Text(
                            text = "ابحث باسم الملف، الرابط، أو المسار...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChanged("") },
                                modifier = Modifier.testTag("clear_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedContainerColor = SurfaceDark,
                        unfocusedContainerColor = SurfaceDark,
                    ),
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(ScannerFilter.entries) { filter ->
                        val count = when (filter) {
                            ScannerFilter.ALL -> state.totalCount
                            ScannerFilter.MISSING -> state.missingCount
                            ScannerFilter.EXISTS -> state.existingCount
                        }
                        val selected = state.selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onFilterSelected(filter) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("filter_${filter.name.lowercase()}"),
                            label = {
                                Text(
                                    text = "${filter.labelAr} ($count)",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = OnCyanContainer,
                                containerColor = SurfaceDark,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = BorderSubtle,
                                selectedBorderColor = CyanPrimary.copy(alpha = 0.5f),
                            ),
                        )
                    }
                }
            }
        }

        if (state.filteredRecords.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = if (state.totalCount == 0) Icons.Filled.FolderOpen else Icons.Filled.Search,
                    title = if (state.totalCount == 0) {
                        "ابدأ بفحص سجل تنزيلات شاومي"
                    } else {
                        "لا توجد نتائج مطابقة"
                    },
                    subtitle = if (state.totalCount == 0) {
                        "اضغط على فحص عبر Shizuku أو صلاحية Root لقراءة سجل com.android.providers.downloads.ui، أو استورد ملف downloads.db يدوياً."
                    } else {
                        "جرّب تغيير كلمة البحث أو التبديل بين تبويبات المحذوفة والموجودة."
                    },
                )
            }
        } else {
            items(
                items = state.filteredRecords,
                key = { it.id },
            ) { record ->
                DownloadRecordCard(
                    record = record,
                    onCardClick = { onOpenRecordDetails(record) },
                    onRedownload = { onRedownloadSingle(record) },
                    onCopyUrl = { onCopyText(record.url, "تم نسخ رابط الملف") },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    state.selectedRecord?.let { record ->
        ModalBottomSheet(
            onDismissRequest = onCloseRecordDetails,
            containerColor = SurfaceDark,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            RecordDetailSheetContent(
                record = record,
                onCopyUrl = { onCopyText(record.url, "تم نسخ الرابط") },
                onCopyPath = { onCopyText(record.localPath, "تم نسخ مسار الملف") },
                onRedownload = {
                    onRedownloadSingle(record)
                    onCloseRecordDetails()
                },
            )
        }
    }

    if (showGuideDialog) {
        XiaomiDbGuideDialog(
            onDismiss = { showGuideDialog = false },
            onCopyDbPath = {
                onCopyText(
                    "/data/data/com.android.providers.downloads/databases/downloads.db",
                    "تم نسخ مسار قاعدة بيانات شاومي",
                )
            },
        )
    }
}

@Composable
private fun ScannerHeroHeader(
    state: MainUiState,
    onOpenGuide: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onScanViaShizuku: () -> Unit,
    onScanViaRoot: () -> Unit,
    onOpenImportPicker: () -> Unit,
    onRecheckStorage: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            CyanContainer.copy(alpha = 0.42f),
                            SurfaceDark,
                            SurfaceElevated,
                        )
                    )
                )
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "محرك فحص تنزيلات شاومي",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LtrMonoText(
                            text = "com.android.providers.downloads.ui",
                            color = CyanPrimary,
                        )
                    }
                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.testTag("guide_info_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "دليل الوصول لقاعدة البيانات",
                            tint = CyanPrimary,
                        )
                    }
                }

                // Environment badges row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        val (bg, fg) = when (state.shizukuState) {
                            ShizukuConnectionState.READY -> EmeraldContainer to OnEmeraldContainer
                            ShizukuConnectionState.NEEDS_PERMISSION -> AmberContainer to OnAmberContainer
                            ShizukuConnectionState.UNAVAILABLE -> SurfaceHighest to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        StatusPillBadge(
                            text = "Shizuku: ${state.shizukuState.labelAr}",
                            containerColor = bg,
                            contentColor = fg,
                            icon = Icons.Filled.Security,
                        )
                    }
                    item {
                        StatusPillBadge(
                            text = if (state.isRootAvailable) "Root: متاح" else "Root: غير متاح",
                            containerColor = if (state.isRootAvailable) EmeraldContainer else SurfaceHighest,
                            contentColor = if (state.isRootAvailable) OnEmeraldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            icon = Icons.Filled.Terminal,
                        )
                    }
                    item {
                        StatusPillBadge(
                            text = if (state.hasAllFilesAccess) "فحص الذاكرة: مفعل" else "فحص الذاكرة: مقيد",
                            containerColor = if (state.hasAllFilesAccess) EmeraldContainer else AmberContainer,
                            contentColor = if (state.hasAllFilesAccess) OnEmeraldContainer else OnAmberContainer,
                            icon = Icons.Filled.AdminPanelSettings,
                        )
                    }
                }

                if (!state.hasAllFilesAccess) {
                    OutlinedButton(
                        onClick = onRequestAllFilesAccess,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("grant_all_files_button"),
                        border = BorderStroke(1.dp, AmberMissing.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OnAmberContainer),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تفعيل صلاحية الوصول للملفات للتحقق الدقيق من الذاكرة")
                    }
                }

                // Primary Scan Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val shizukuAction = {
                        if (state.shizukuState == ShizukuConnectionState.NEEDS_PERMISSION) {
                            onRequestShizukuPermission()
                        } else {
                            onScanViaShizuku()
                        }
                    }
                    Button(
                        onClick = shizukuAction,
                        enabled = !state.isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("scan_shizuku_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.shizukuState == ShizukuConnectionState.NEEDS_PERMISSION) {
                                "منح Shizuku"
                            } else {
                                "فحص Shizuku"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FilledTonalButton(
                        onClick = onScanViaRoot,
                        enabled = !state.isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("scan_root_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فحص Root", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenImportPicker,
                        enabled = !state.isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("import_db_button"),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, BorderSubtle),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استيراد downloads.db", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    AnimatedVisibility(visible = state.totalCount > 0) {
                        OutlinedButton(
                            onClick = onRecheckStorage,
                            enabled = !state.isScanning,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("recheck_storage_button"),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, BorderSubtle),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_scan_action),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إعادة التحقق")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRecordCard(
    record: DownloadRecordEntity,
    onCardClick: () -> Unit,
    onRedownload: () -> Unit,
    onCopyUrl: () -> Unit,
) {
    val isMissing = record.existenceStatus == ExistenceStatus.MISSING_FROM_DISK
    val borderColor = if (isMissing) AmberMissing.copy(alpha = 0.35f) else BorderSubtle

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick)
            .testTag("record_card_${record.id.take(8)}"),
        color = SurfaceDark,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isMissing) Icons.Filled.DeleteForever else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (isMissing) AmberMissing else EmeraldVerified,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = record.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPillBadge(
                    text = if (isMissing) "محذوف" else "موجود",
                    containerColor = if (isMissing) AmberContainer else EmeraldContainer,
                    contentColor = if (isMissing) OnAmberContainer else OnEmeraldContainer,
                )
            }

            LtrMonoText(
                text = record.url,
                color = CyanPrimary.copy(alpha = 0.9f),
                maxLines = 1,
            )

            LtrMonoText(
                text = record.localPath,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val sizeLabel = if (isMissing) {
                    "الحجم المسجل: ${formatByteSize(record.expectedBytes)}"
                } else {
                    "الحجم الفعلي: ${formatByteSize(record.actualBytes)}"
                }
                Text(
                    text = "$sizeLabel • ${record.accessSource.labelAr}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopyUrl) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_url),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (isMissing) {
                        FilledTonalButton(
                            onClick = onRedownload,
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AmberContainer,
                                contentColor = OnAmberContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = stringResource(R.string.cd_redownload_item),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تنزيل")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordDetailSheetContent(
    record: DownloadRecordEntity,
    onCopyUrl: () -> Unit,
    onCopyPath: () -> Unit,
    onRedownload: () -> Unit,
) {
    val isMissing = record.existenceStatus == ExistenceStatus.MISSING_FROM_DISK
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = record.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        StatusPillBadge(
            text = if (isMissing) "الملف غير موجود في الذاكرة" else "الملف موجود وسليم في الذاكرة",
            containerColor = if (isMissing) AmberContainer else EmeraldContainer,
            contentColor = if (isMissing) OnAmberContainer else OnEmeraldContainer,
            icon = if (isMissing) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
        )

        Surface(
            color = SurfaceElevated,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("رابط التنزيل:", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                LtrMonoText(text = record.url, maxLines = 4, color = MaterialTheme.colorScheme.onSurface)
                Text("مسار التخزين:", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                LtrMonoText(text = record.localPath, maxLines = 3)
                Text(
                    text = "الحجم المتوقع: ${formatByteSize(record.expectedBytes)}  |  الحجم الفعلي: ${formatByteSize(record.actualBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCopyUrl,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نسخ الرابط")
            }
            OutlinedButton(
                onClick = onCopyPath,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نسخ المسار")
            }
        }

        if (isMissing) {
            Button(
                onClick = onRedownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("إضافة إلى طابور إعادة التنزيل")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun XiaomiDbGuideDialog(
    onDismiss: () -> Unit,
    onCopyDbPath: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Text(
                text = "مصادر قراءة تنزيلات شاومي",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "يحفظ تطبيق Downloads في شاومي (com.android.providers.downloads.ui) سجلاته في قاعدة بيانات محمية بالنظام:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Surface(
                    color = SurfaceElevated,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LtrMonoText(
                        text = "/data/data/com.android.providers.downloads/databases/downloads.db",
                        maxLines = 3,
                        color = CyanPrimary,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                Text(
                    text = "• عبر Shizuku: شغّل تطبيق Shizuku عبر تصحيح ADB اللاسلكي ثم اضغط فحص Shizuku.\n• عبر Root: امنح صلاحية su ليتم نسخ وقراءة downloads.db مباشرة.\n• استيراد يدوي: اختر ملف downloads.db أو JSON أو CSV/TXT من ذاكرة الهاتف.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onCopyDbPath,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("نسخ المسار")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("إغلاق")
            }
        },
    )
}
