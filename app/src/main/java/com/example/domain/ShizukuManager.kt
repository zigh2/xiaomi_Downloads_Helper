package com.example.domain

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.BuildConfig
import com.example.shizuku.IDownloadsShellService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuConnectionState(val labelAr: String) {
    UNAVAILABLE("غير متاح أو غير مشغّل"),
    NEEDS_PERMISSION("يتطلب منح الصلاحية"),
    READY("متصل وجاهز"),
}

class ShizukuManager(private val context: Context) {

    private val _state = MutableStateFlow(evaluateCurrentState())
    val state: StateFlow<ShizukuConnectionState> = _state.asStateFlow()

    private var userService: IDownloadsShellService? = null
    private var pendingServiceReady: CompletableDeferred<IDownloadsShellService?>? = null
    private var isBound = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        isBound = false
        _state.value = ShizukuConnectionState.UNAVAILABLE
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                refreshState()
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                val iface = IDownloadsShellService.Stub.asInterface(binder)
                userService = iface
                isBound = true
                pendingServiceReady?.complete(iface)
            } else {
                pendingServiceReady?.complete(null)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            isBound = false
        }
    }

    fun register() {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshState()
    }

    fun unregister() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
    }

    fun refreshState(): ShizukuConnectionState {
        val current = evaluateCurrentState()
        _state.value = current
        return current
    }

    private fun evaluateCurrentState(): ShizukuConnectionState {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) return ShizukuConnectionState.UNAVAILABLE
        val granted = runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuConnectionState.READY else ShizukuConnectionState.NEEDS_PERMISSION
    }

    fun requestPermission() {
        if (runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)) {
            runCatching { Shizuku.requestPermission(REQUEST_CODE_SHIZUKU) }
        }
    }

    private suspend fun ensureService(): IDownloadsShellService? {
        if (refreshState() != ShizukuConnectionState.READY) return null
        val existing = userService
        if (existing != null && existing.asBinder().pingBinder()) return existing

        val deferred = CompletableDeferred<IDownloadsShellService?>()
        pendingServiceReady = deferred

        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, DownloadsUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("downloads_shell")
            .debuggable(BuildConfig.DEBUG)
            .tag(SERVICE_TAG)
            .version(BuildConfig.VERSION_CODE)

        runCatching {
            Shizuku.bindUserService(args, serviceConnection)
        }.onFailure {
            deferred.complete(null)
        }

        return withTimeoutOrNull(4500L) { deferred.await() }
    }

    suspend fun extractXiaomiDownloads(): Result<List<RawDownloadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val service = ensureService()
                ?: error("تعذر الاتصال بخدمة Shizuku. تأكد من تشغيل تطبيق Shizuku ومنح الصلاحية.")
            val json = service.queryAllDownloadsJson()
            XiaomiDownloadsParser.parseJson(json)
        }
    }

    suspend fun checkFileSizeViaShizuku(path: String): Long? = withContext(Dispatchers.IO) {
        val service = userService?.takeIf { it.asBinder().pingBinder() } ?: return@withContext null
        runCatching { service.checkFileSize(path) }.getOrNull()?.takeIf { it >= 0L }
    }

    companion object {
        private const val REQUEST_CODE_SHIZUKU = 4091
        private const val SERVICE_TAG = "XiaomiDownloadsUserService"
    }
}
