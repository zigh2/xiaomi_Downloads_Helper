package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.QueueStatus
import com.example.data.local.QueueTaskEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LtrMonoText
import com.example.ui.components.StatMetricTile
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.formatByteSize
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberMissing
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated

@Composable
fun QueueScreen(
    state: MainUiState,
    onNavigateBackToScanner: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onClearFinished: () -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onNavigateBackToScanner)

    val allEmpty = state.activeTasks.isEmpty() &&
        state.queuedTasks.isEmpty() &&
        state.pausedTasks.isEmpty() &&
        state.failedTasks.isEmpty() &&
        state.completedTasks.isEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = SurfaceDark,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "طابور إعادة التنزيل المتتالي",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "يتم تنزيل 3 ملفات بحد أقصى في نفس الوقت والبقية بالانتظار",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPillBadge(
                            text = "${state.activeTasks.size} / 3 نشط",
                            containerColor = CyanContainer,
                            contentColor = OnCyanContainer,
                            icon = Icons.Filled.CloudDownload,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatMetricTile(
                            title = "نشط الآن",
                            value = state.activeTasks.size.toString(),
                            accentColor = CyanPrimary,
                            icon = Icons.Filled.CloudDownload,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            title = "بالانتظار",
                            value = state.queuedTasks.size.toString(),
                            accentColor = AmberMissing,
                            icon = Icons.Filled.HourglassTop,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            title = "مكتمل",
                            value = state.completedTasks.size.toString(),
                            accentColor = EmeraldVerified,
                            icon = Icons.Filled.CheckCircle,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.activeTasks.isNotEmpty() || state.queuedTasks.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onPauseAll,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pause_all_button"),
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إيقاف الكل")
                            }
                        }
                        if (state.pausedTasks.isNotEmpty()) {
                            Button(
                                onClick = onResumeAll,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("resume_all_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("استئناف (${state.pausedTasks.size})")
                            }
                        }
                    }

                    if (state.failedTasks.isNotEmpty() || state.completedTasks.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.failedTasks.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = onRetryAllFailed,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_failed_button"),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = AmberContainer,
                                        contentColor = OnAmberContainer,
                                    ),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إعادة المتعثرة (${state.failedTasks.size})")
                                }
                            }
                            OutlinedButton(
                                onClick = onClearFinished,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_finished_button"),
                            ) {
                                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تنظيف السجل")
                            }
                        }
                    }
                }
            }
        }

        if (allEmpty) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.CloudDownload,
                    title = "طابور التنزيل فارغ حالياً",
                    subtitle = "أضف أي ملف محذوف أو اضغط «إعادة تنزيل كل المحذوفات» من تبويب الفحص ليتم تشغيل 3 تنزيلات متزامنة مع بقاء البقية في الانتظار.",
                    action = {
                        FilledTonalButton(
                            onClick = onNavigateBackToScanner,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("العودة إلى تبويب الفحص")
                        }
                    },
                )
            }
        }

        if (state.activeTasks.isNotEmpty()) {
            item {
                SectionHeading(
                    title = "قيد التنزيل الآن (${state.activeTasks.size} من 3)",
                    accentColor = CyanPrimary,
                )
            }
            items(state.activeTasks, key = { "active_${it.recordId}" }) { task ->
                QueueTaskCard(
                    task = task,
                    queuePosition = null,
                    onPause = { onPauseTask(task.recordId) },
                    onResume = { onResumeTask(task.recordId) },
                    onRetry = { onRetryTask(task.recordId) },
                    onCancel = { onCancelTask(task.recordId) },
                )
            }
        }

        if (state.queuedTasks.isNotEmpty()) {
            item {
                SectionHeading(
                    title = "قائمة الانتظار (${state.queuedTasks.size})",
                    accentColor = AmberMissing,
                )
            }
            items(
                items = state.queuedTasks.mapIndexed { idx, task -> idx + 1 to task },
                key = { "queued_${it.second.recordId}" },
            ) { (position, task) ->
                QueueTaskCard(
                    task = task,
                    queuePosition = position,
                    onPause = { onPauseTask(task.recordId) },
                    onResume = { onResumeTask(task.recordId) },
                    onRetry = { onRetryTask(task.recordId) },
                    onCancel = { onCancelTask(task.recordId) },
                )
            }
        }

        if (state.pausedTasks.isNotEmpty()) {
            item {
                SectionHeading(
                    title = "متوقفة مؤقتاً (${state.pausedTasks.size})",
                    accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(state.pausedTasks, key = { "paused_${it.recordId}" }) { task ->
                QueueTaskCard(
                    task = task,
                    queuePosition = null,
                    onPause = { onPauseTask(task.recordId) },
                    onResume = { onResumeTask(task.recordId) },
                    onRetry = { onRetryTask(task.recordId) },
                    onCancel = { onCancelTask(task.recordId) },
                )
            }
        }

        if (state.failedTasks.isNotEmpty()) {
            item {
                SectionHeading(
                    title = "تعذر تنزيلها (${state.failedTasks.size})",
                    accentColor = CoralError,
                )
            }
            items(state.failedTasks, key = { "failed_${it.recordId}" }) { task ->
                QueueTaskCard(
                    task = task,
                    queuePosition = null,
                    onPause = { onPauseTask(task.recordId) },
                    onResume = { onResumeTask(task.recordId) },
                    onRetry = { onRetryTask(task.recordId) },
                    onCancel = { onCancelTask(task.recordId) },
                )
            }
        }

        if (state.completedTasks.isNotEmpty()) {
            item {
                SectionHeading(
                    title = "تمت استعادتها (${state.completedTasks.size})",
                    accentColor = EmeraldVerified,
                )
            }
            items(state.completedTasks, key = { "done_${it.recordId}" }) { task ->
                QueueTaskCard(
                    task = task,
                    queuePosition = null,
                    onPause = { onPauseTask(task.recordId) },
                    onResume = { onResumeTask(task.recordId) },
                    onRetry = { onRetryTask(task.recordId) },
                    onCancel = { onCancelTask(task.recordId) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    accentColor: androidx.compose.ui.graphics.Color,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = accentColor,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun QueueTaskCard(
    task: QueueTaskEntity,
    queuePosition: Int?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val (badgeBg, badgeFg) = when (task.status) {
        QueueStatus.DOWNLOADING -> CyanContainer to OnCyanContainer
        QueueStatus.QUEUED -> AmberContainer to OnAmberContainer
        QueueStatus.PAUSED -> SurfaceElevated to MaterialTheme.colorScheme.onSurfaceVariant
        QueueStatus.COMPLETED -> EmeraldContainer to OnEmeraldContainer
        QueueStatus.FAILED -> CoralContainer to OnCoralContainer
    }

    Surface(
        color = SurfaceDark,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = if (queuePosition != null) "#$queuePosition  ${task.fileName}" else task.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusPillBadge(
                    text = task.status.labelAr,
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                )
            }

            LtrMonoText(text = task.url, maxLines = 1)

            if (task.status == QueueStatus.DOWNLOADING) {
                if (task.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = CyanPrimary,
                        trackColor = SurfaceElevated,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = CyanPrimary,
                        trackColor = SurfaceElevated,
                    )
                }
            }

            if (!task.errorMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = CoralError,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = task.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnCoralContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val progressText = when (task.status) {
                    QueueStatus.DOWNLOADING -> {
                        val pct = if (task.totalBytes > 0L) "${(progress * 100).toInt()}%" else "..."
                        "${formatByteSize(task.downloadedBytes)} / ${formatByteSize(task.totalBytes)} ($pct)"
                    }
                    QueueStatus.COMPLETED -> "اكتمل • ${formatByteSize(task.downloadedBytes)}"
                    else -> "الحجم المتوقع: ${formatByteSize(task.totalBytes)}"
                }
                Text(
                    text = progressText,
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        QueueStatus.DOWNLOADING, QueueStatus.QUEUED -> {
                            IconButton(onClick = onPause) {
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.cd_pause_task),
                                    tint = CyanPrimary,
                                )
                            }
                        }
                        QueueStatus.PAUSED -> {
                            IconButton(onClick = onResume) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_resume_task),
                                    tint = EmeraldVerified,
                                )
                            }
                        }
                        QueueStatus.FAILED -> {
                            IconButton(onClick = onRetry) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_retry_task),
                                    tint = AmberMissing,
                                )
                            }
                        }
                        QueueStatus.COMPLETED -> Unit
                    }
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_cancel_task),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
