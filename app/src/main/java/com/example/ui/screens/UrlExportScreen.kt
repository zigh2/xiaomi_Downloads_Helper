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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LtrMonoText
import com.example.ui.components.StatusPillBadge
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

@Composable
fun UrlExportScreen(
    state: MainUiState,
    onNavigateBackToScanner: () -> Unit,
    onExportMissingTxt: () -> Unit,
    onExportExistingTxt: () -> Unit,
    onCopyMissingUrls: () -> Unit,
    onCopyExistingUrls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onNavigateBackToScanner)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = CyanPrimary,
                        )
                        Text(
                            text = "استخراج وتصنيف الروابط",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Text(
                        text = "يفصل التطبيق روابط الملفات الموجودة فعلياً في الذاكرة عن روابط الملفات المحذوفة، مع إمكانية تصدير كل فئة في ملف .txt منفصل.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusPillBadge(
                        text = "إجمالي الروابط المستخرجة: ${state.missingUrls.size + state.existingUrls.size}",
                        containerColor = CyanContainer,
                        contentColor = OnCyanContainer,
                        icon = Icons.Filled.Description,
                    )
                }
            }
        }

        if (state.totalCount == 0) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Link,
                    title = "لا توجد روابط مستخرجة بعد",
                    subtitle = "قم بفحص تنزيلات شاومي أو استيراد قاعدة البيانات من تبويب الفحص أولاً لتصنيف الروابط تلقائياً.",
                    action = {
                        FilledTonalButton(
                            onClick = onNavigateBackToScanner,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("الانتقال إلى الفحص")
                        }
                    },
                )
            }
        } else {
            item {
                UrlCategoryExportCard(
                    title = "روابط الملفات المحذوفة (غير موجودة بالذاكرة)",
                    subtitle = "ملف نصي مستقل يحتوي على روابط الملفات التي تم حذفها وتحتاج إعادة تنزيل.",
                    urls = state.missingUrls,
                    accentColor = AmberMissing,
                    containerColor = AmberContainer,
                    onContainerColor = OnAmberContainer,
                    icon = Icons.Filled.WarningAmber,
                    exportButtonLabel = "تصدير ملف .txt للمحذوفة (${state.missingUrls.size})",
                    exportButtonTag = "export_missing_txt_button",
                    copyButtonTag = "copy_missing_urls_button",
                    onExportClick = onExportMissingTxt,
                    onCopyClick = onCopyMissingUrls,
                )
            }

            item {
                UrlCategoryExportCard(
                    title = "روابط الملفات الموجودة في الذاكرة",
                    subtitle = "ملف نصي مستقل يحتوي على روابط الملفات التي تم التحقق من وجودها سليمة.",
                    urls = state.existingUrls,
                    accentColor = EmeraldVerified,
                    containerColor = EmeraldContainer,
                    onContainerColor = OnEmeraldContainer,
                    icon = Icons.Filled.CheckCircle,
                    exportButtonLabel = "تصدير ملف .txt للموجودة (${state.existingUrls.size})",
                    exportButtonTag = "export_existing_txt_button",
                    copyButtonTag = "copy_existing_urls_button",
                    onExportClick = onExportExistingTxt,
                    onCopyClick = onCopyExistingUrls,
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun UrlCategoryExportCard(
    title: String,
    subtitle: String,
    urls: List<String>,
    accentColor: Color,
    containerColor: Color,
    onContainerColor: Color,
    icon: ImageVector,
    exportButtonLabel: String,
    exportButtonTag: String,
    copyButtonTag: String,
    onExportClick: () -> Unit,
    onCopyClick: () -> Unit,
) {
    Surface(
        color = SurfaceDark,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                StatusPillBadge(
                    text = "${urls.size} رابط",
                    containerColor = containerColor,
                    contentColor = onContainerColor,
                )
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                color = SurfaceElevated,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (urls.isEmpty()) {
                    Text(
                        text = "لا توجد روابط في هذه الفئة حالياً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    val previewLines = urls.take(5)
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        previewLines.forEach { url ->
                            LtrMonoText(
                                text = url,
                                maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (urls.size > 5) {
                            Text(
                                text = "+ ${urls.size - 5} رابط إضافي عند التصدير أو النسخ",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onExportClick,
                    enabled = urls.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(exportButtonTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(exportButtonLabel, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onCopyClick,
                    enabled = urls.isNotEmpty(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(copyButtonTag),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "نسخ",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("نسخ")
                }
            }
        }
    }
}
