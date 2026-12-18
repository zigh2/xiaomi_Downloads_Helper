package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.ExistenceStatus
import com.example.data.local.QueueStatus
import com.example.data.local.QueueTaskEntity
import com.example.data.repository.RecoveryRepository
import com.example.data.repository.ScanSummary
import com.example.domain.ShizukuConnectionState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab {
    SCANNER,
    QUEUE,
    URL_EXPORT,
}

enum class ScannerFilter(val labelAr: String) {
    ALL("الكل"),
    MISSING("المحذوفة"),
    EXISTS("الموجودة"),
}

data class MainUiState(
    val allRecords: List<DownloadRecordEntity> = emptyList(),
    val filteredRecords: List<DownloadRecordEntity> = emptyList(),
    val selectedFilter: ScannerFilter = ScannerFilter.ALL,
    val searchQuery: String = "",
    val totalCount: Int = 0,
    val existingCount: Int = 0,
    val missingCount: Int = 0,
    val activeTasks: List<QueueTaskEntity> = emptyList(),
    val queuedTasks: List<QueueTaskEntity> = emptyList(),
    val pausedTasks: List<QueueTaskEntity> = emptyList(),
    val failedTasks: List<QueueTaskEntity> = emptyList(),
    val completedTasks: List<QueueTaskEntity> = emptyList(),
    val existingUrls: List<String> = emptyList(),
    val missingUrls: List<String> = emptyList(),
    val shizukuState: ShizukuConnectionState = ShizukuConnectionState.UNAVAILABLE,
    val isRootAvailable: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val isScanning: Boolean = false,
    val lastScanSummary: ScanSummary? = null,
    val selectedRecord: DownloadRecordEntity? = null,
)

class MainViewModel(
    private val repository: RecoveryRepository,
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(ScannerFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _isScanning = MutableStateFlow(false)
    private val _isRootAvailable = MutableStateFlow(false)
    private val _hasAllFilesAccess = MutableStateFlow(repository.storageChecker.hasAllFilesAccess())
    private val _lastScanSummary = MutableStateFlow<ScanSummary?>(null)
    private val _selectedRecord = MutableStateFlow<DownloadRecordEntity?>(null)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _selectedTab = MutableStateFlow(AppTab.SCANNER)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val environmentFlow = combine(
        repository.shizukuState,
        _isRootAvailable,
        _hasAllFilesAccess,
        _isScanning,
        _lastScanSummary,
    ) { shizuku, root, allFiles, scanning, summary ->
        EnvironmentSnapshot(shizuku, root, allFiles, scanning, summary)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.allRecords,
        repository.queueTasks,
        _selectedFilter,
        _searchQuery,
        environmentFlow,
        _selectedRecord,
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val records = args[0] as List<DownloadRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val tasks = args[1] as List<QueueTaskEntity>
        val filter = args[2] as ScannerFilter
        val query = args[3] as String
        val env = args[4] as EnvironmentSnapshot
        val selectedRecord = args[5] as DownloadRecordEntity?

        val trimmedQuery = query.trim()
        val filtered = records.filter { rec ->
            val matchesFilter = when (filter) {
                ScannerFilter.ALL -> true
                ScannerFilter.MISSING -> rec.existenceStatus == ExistenceStatus.MISSING_FROM_DISK
                ScannerFilter.EXISTS -> rec.existenceStatus == ExistenceStatus.EXISTS_ON_DISK
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                rec.fileName.contains(trimmedQuery, ignoreCase = true) ||
                rec.title.contains(trimmedQuery, ignoreCase = true) ||
                rec.url.contains(trimmedQuery, ignoreCase = true) ||
                rec.localPath.contains(trimmedQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        val existingRecords = records.filter { it.existenceStatus == ExistenceStatus.EXISTS_ON_DISK }
        val missingRecords = records.filter { it.existenceStatus == ExistenceStatus.MISSING_FROM_DISK }

        MainUiState(
            allRecords = records,
            filteredRecords = filtered,
            selectedFilter = filter,
            searchQuery = query,
            totalCount = records.size,
            existingCount = existingRecords.size,
            missingCount = missingRecords.size,
            activeTasks = tasks.filter { it.status == QueueStatus.DOWNLOADING },
            queuedTasks = tasks.filter { it.status == QueueStatus.QUEUED },
            pausedTasks = tasks.filter { it.status == QueueStatus.PAUSED },
            failedTasks = tasks.filter { it.status == QueueStatus.FAILED },
            completedTasks = tasks.filter { it.status == QueueStatus.COMPLETED },
            existingUrls = existingRecords.map { it.url }.distinct(),
            missingUrls = missingRecords.map { it.url }.distinct(),
            shizukuState = env.shizukuState,
            isRootAvailable = env.isRootAvailable,
            hasAllFilesAccess = env.hasAllFilesAccess,
            isScanning = env.isScanning,
            lastScanSummary = env.lastScanSummary,
            selectedRecord = selectedRecord,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState(),
    )

    init {
        refreshEnvironmentStatus()
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun setFilter(filter: ScannerFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openRecordDetails(record: DownloadRecordEntity) {
        _selectedRecord.value = record
    }

    fun closeRecordDetails() {
        _selectedRecord.value = null
    }

    fun refreshEnvironmentStatus() {
        repository.shizukuManager.refreshState()
        _hasAllFilesAccess.value = repository.storageChecker.hasAllFilesAccess()
        viewModelScope.launch {
            _isRootAvailable.value = repository.rootExtractor.isRootAvailable()
        }
    }

    fun requestShizukuPermission() {
        repository.shizukuManager.requestPermission()
    }

    fun scanViaShizuku() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val result = repository.scanViaShizuku()
            _isScanning.value = false
            result.onSuccess { summary ->
                _lastScanSummary.value = summary
                _snackbarEvents.tryEmit(
                    "تم فحص ${summary.totalExtracted} ملف عبر Shizuku (${summary.missingCount} محذوف)"
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "تعذر الفحص عبر Shizuku")
            }
        }
    }

    fun scanViaRoot() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val result = repository.scanViaRoot()
            _isScanning.value = false
            result.onSuccess { summary ->
                _lastScanSummary.value = summary
                _snackbarEvents.tryEmit(
                    "تم فحص ${summary.totalExtracted} ملف عبر Root (${summary.missingCount} محذوف)"
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "تعذر الفحص عبر صلاحية Root")
            }
        }
    }

    fun importDatabaseFile(uri: Uri) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val result = repository.importFromDocumentUri(uri)
            _isScanning.value = false
            result.onSuccess { summary ->
                _lastScanSummary.value = summary
                _snackbarEvents.tryEmit(
                    "تم استيراد ${summary.totalExtracted} رابط (${summary.missingCount} مفقود، ${summary.existingCount} موجود)"
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "فشل قراءة الملف المستورد")
            }
        }
    }

    fun recheckStorage() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val result = repository.scanLocalDownloadFolderFallback()
            _isScanning.value = false
            result.onSuccess { summary ->
                _lastScanSummary.value = summary
                _snackbarEvents.tryEmit(
                    "تم تحديث الحالة: ${summary.existingCount} موجود • ${summary.missingCount} محذوف"
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "تعذر إعادة فحص التخزين")
            }
        }
    }

    fun enqueueSingle(record: DownloadRecordEntity) {
        viewModelScope.launch {
            repository.enqueueSingleRecord(record)
            _snackbarEvents.tryEmit("تمت إضافة ${record.fileName} إلى طابور التنزيل")
        }
    }

    fun enqueueAllMissing() {
        viewModelScope.launch {
            val added = repository.enqueueAllMissingRecords()
            if (added > 0) {
                _snackbarEvents.tryEmit("تمت إضافة $added ملف محذوف للطابور (3 تنزيلات متزامنة)")
                _selectedTab.value = AppTab.QUEUE
            } else {
                _snackbarEvents.tryEmit("كل الملفات المحذوفة موجودة بالفعل في الطابور أو لا توجد ملفات محذوفة")
            }
        }
    }

    fun pauseTask(recordId: String) {
        viewModelScope.launch { repository.pauseTask(recordId) }
    }

    fun resumeTask(recordId: String) {
        viewModelScope.launch { repository.resumeTask(recordId) }
    }

    fun retryTask(recordId: String) {
        viewModelScope.launch { repository.retryTask(recordId) }
    }

    fun cancelTask(recordId: String) {
        viewModelScope.launch { repository.cancelTask(recordId) }
    }

    fun pauseAllQueue() {
        viewModelScope.launch {
            repository.pauseAllQueue()
            _snackbarEvents.tryEmit("تم إيقاف طابور التنزيل مؤقتاً")
        }
    }

    fun resumeAllQueue() {
        viewModelScope.launch {
            repository.resumeAllQueue()
            _snackbarEvents.tryEmit("تم استئناف طابور التنزيل")
        }
    }

    fun retryAllFailed() {
        viewModelScope.launch {
            repository.retryAllFailed()
            _snackbarEvents.tryEmit("تتم إعادة محاولة الملفات المتعثرة")
        }
    }

    fun clearFinishedTasks() {
        viewModelScope.launch {
            repository.clearFinishedTasks()
            _snackbarEvents.tryEmit("تم تنظيف المهام المكتملة والفاشلة من السجل")
        }
    }

    fun exportUrlsToUri(uri: Uri, status: ExistenceStatus) {
        viewModelScope.launch {
            val result = repository.writeUrlsToUri(uri, status)
            result.onSuccess { count ->
                val label = if (status == ExistenceStatus.MISSING_FROM_DISK) "المحذوفة" else "الموجودة"
                _snackbarEvents.tryEmit("تم تصدير $count رابط للملفات $label بنجاح")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "فشل تصدير ملف الروابط")
            }
        }
    }

    fun showMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private data class EnvironmentSnapshot(
        val shizukuState: ShizukuConnectionState,
        val isRootAvailable: Boolean,
        val hasAllFilesAccess: Boolean,
        val isScanning: Boolean,
        val lastScanSummary: ScanSummary?,
    )

    companion object {
        fun provideFactory(repository: RecoveryRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository) as T
                }
            }
    }
}
