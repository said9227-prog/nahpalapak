package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.export.MultiProductExcelExporter
import com.example.export.MultiProductPdfExporter
import com.example.export.MultiProductShareBundle
import com.example.export.MultiProductShareHelper
import com.example.export.ProductShareHelper
import com.example.media.MediaStorageManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiProductShareSheet(
    bundle: MultiProductShareBundle,
    settings: ExpiryAlertSettingsEntity,
    mediaStorage: MediaStorageManager,
    onFeedback: (String, Boolean) -> Unit,
    onShareLaunched: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var busyOption by remember { mutableStateOf<String?>(null) }

    val imageCount = remember(bundle) {
        MultiProductShareHelper.collectImageFiles(bundle).size
    }

    val summarySubtitle = remember(bundle, imageCount) {
        val base = if (bundle.isSingleSupplier) {
            "${bundle.totalProducts} صنف • مورد واحد: ${bundle.groups.first().supplierName}"
        } else {
            "${bundle.totalProducts} صنف • ${bundle.totalSuppliers} مورد (مرتبة حسب كل مورد)"
        }
        if (imageCount > 0) "$base • $imageCount صورة" else base
    }

    ModalBottomSheet(
        onDismissRequest = { if (busyOption == null) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "مشاركة الأصناف",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summarySubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // 1. Formatted Text via Android Sharesheet
            MultiShareOptionCard(
                icon = Icons.Outlined.Description,
                iconBg = Color(0xFFE3F0F6),
                iconTint = Color(0xFF2B5B6C),
                title = "مشاركة كنص منسق",
                subtitle = if (bundle.isSingleSupplier) {
                    "رسالة مرتبة تتضمن اسم المورد مرة واحدة وجميع الأصناف تحته"
                } else {
                    "رسالة مرتبة تقسّم الأصناف في مجموعات مستقلة لكل مورد"
                },
                isLoading = busyOption == "text",
                enabled = busyOption == null,
                testTag = "multi_share_text_option",
                onClick = {
                    busyOption = "text"
                    val formatted = MultiProductShareHelper.buildFormattedText(bundle, settings)
                    val ok = MultiProductShareHelper.sharePlainText(
                        context = context,
                        text = formatted,
                        chooserTitle = "مشاركة قائمة الأصناف كنص منسق"
                    )
                    busyOption = null
                    if (ok) {
                        onShareLaunched()
                    } else {
                        onFeedback("تعذر فتح نافذة مشاركة النص.", true)
                    }
                }
            )

            // 2. Professional Multi-Page PDF
            MultiShareOptionCard(
                icon = Icons.Outlined.PictureAsPdf,
                iconBg = Color(0xFFFDECEB),
                iconTint = Color(0xFFB3261E),
                title = "مشاركة كملف PDF احترافي",
                subtitle = if (bundle.config.showImages && imageCount > 0) {
                    "تقرير A4 عربي RTL يتضمن صور الأصناف ($imageCount صورة) وكامل المواصفات"
                } else {
                    "تقرير A4 عربي RTL متعدد الصفحات مجمّع حسب المورد مع كامل التفاصيل"
                },
                isLoading = busyOption == "pdf",
                enabled = busyOption == null,
                testTag = "multi_share_pdf_option",
                onClick = {
                    busyOption = "pdf"
                    scope.launch {
                        try {
                            val file = MultiProductPdfExporter.exportBundlePdf(
                                context = context,
                                bundle = bundle,
                                settings = settings,
                                mediaStorage = mediaStorage
                            )
                            val ok = ProductShareHelper.shareExportedFile(
                                context = context,
                                file = file,
                                mimeType = "application/pdf",
                                chooserTitle = "مشاركة تقرير PDF للأصناف",
                                mediaStorage = mediaStorage
                            )
                            if (ok) {
                                onShareLaunched()
                            } else {
                                onFeedback("تعذر فتح نافذة مشاركة ملف PDF.", true)
                            }
                        } catch (_: Exception) {
                            onFeedback("تعذر إنشاء ملف PDF للأصناف المحددة.", true)
                        } finally {
                            busyOption = null
                        }
                    }
                }
            )

            // 3. Real Excel (.xlsx) Workbook
            MultiShareOptionCard(
                icon = Icons.Outlined.TableChart,
                iconBg = Color(0xFFE3F5EE),
                iconTint = Color(0xFF0E7A56),
                title = "مشاركة كملف Excel (.xlsx)",
                subtitle = if (bundle.config.showImages && imageCount > 0) {
                    "جدول RTL منسق مع تضمين صور الأصناف ($imageCount صورة) داخل الصفوف"
                } else {
                    "جدول RTL منسق مع مجموعات الموردين وعمود مستقل لكل مورد"
                },
                isLoading = busyOption == "excel",
                enabled = busyOption == null,
                testTag = "multi_share_excel_option",
                onClick = {
                    busyOption = "excel"
                    scope.launch {
                        try {
                            val file = MultiProductExcelExporter.exportBundleExcel(
                                context = context,
                                bundle = bundle,
                                settings = settings,
                                mediaStorage = mediaStorage
                            )
                            val ok = ProductShareHelper.shareExportedFile(
                                context = context,
                                file = file,
                                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                chooserTitle = "مشاركة ملف Excel للأصناف",
                                mediaStorage = mediaStorage
                            )
                            if (ok) {
                                onShareLaunched()
                            } else {
                                onFeedback("تعذر فتح نافذة مشاركة ملف Excel.", true)
                            }
                        } catch (_: Exception) {
                            onFeedback("تعذر إنشاء ملف Excel للأصناف المحددة.", true)
                        } finally {
                            busyOption = null
                        }
                    }
                }
            )

            // 3b. Share All Selected Product Images Together
            MultiShareOptionCard(
                icon = Icons.Outlined.Collections,
                iconBg = Color(0xFFE0F2FE),
                iconTint = Color(0xFF0369A1),
                title = if (imageCount > 0) "مشاركة صور جميع الأصناف ($imageCount)" else "مشاركة صور جميع الأصناف",
                subtitle = if (imageCount > 0) {
                    "إرسال صور كل الأصناف المحددة دفعة واحدة مع تفاصيل القائمة عبر واتساب أو أي تطبيق آخر"
                } else {
                    "لا توجد صور مرفقة للأصناف المحددة حاليًا"
                },
                isLoading = busyOption == "images",
                enabled = busyOption == null && imageCount > 0,
                testTag = "multi_share_images_option",
                onClick = {
                    busyOption = "images"
                    val ok = MultiProductShareHelper.shareMultipleProductImages(
                        context = context,
                        bundle = bundle,
                        settings = settings,
                        mediaStorage = mediaStorage
                    )
                    busyOption = null
                    if (ok) {
                        onShareLaunched()
                    } else {
                        onFeedback("تعذر مشاركة صور الأصناف المحددة.", true)
                    }
                }
            )

            // 4. WhatsApp Direct Share
            MultiShareOptionCard(
                icon = Icons.AutoMirrored.Outlined.Chat,
                iconBg = Color(0xFFE2F7EA),
                iconTint = Color(0xFF15803D),
                title = "مشاركة عبر WhatsApp",
                subtitle = "إرسال القائمة المنسقة مباشرة إلى واتساب (أو عرض التطبيقات عند عدم التوفر)",
                isLoading = busyOption == "whatsapp",
                enabled = busyOption == null,
                testTag = "multi_share_whatsapp_option",
                onClick = {
                    busyOption = "whatsapp"
                    val formatted = MultiProductShareHelper.buildFormattedText(bundle, settings)
                    val ok = MultiProductShareHelper.launchWhatsAppText(context, formatted)
                    busyOption = null
                    if (ok) {
                        onShareLaunched()
                    } else {
                        onFeedback("تعذر فتح WhatsApp أو تطبيقات المشاركة.", true)
                    }
                }
            )

            // 5. Other Installed Apps via Android Sharesheet
            MultiShareOptionCard(
                icon = Icons.Outlined.Share,
                iconBg = Color(0xFFEDE9FE),
                iconTint = Color(0xFF5B21B6),
                title = "مشاركة عبر التطبيقات الأخرى",
                subtitle = "فتح قائمة Android Sharesheet لاختيار أي تطبيق مثبت في الهاتف",
                isLoading = busyOption == "other",
                enabled = busyOption == null,
                testTag = "multi_share_other_option",
                onClick = {
                    busyOption = "other"
                    val formatted = MultiProductShareHelper.buildFormattedText(bundle, settings)
                    val ok = MultiProductShareHelper.sharePlainText(
                        context = context,
                        text = formatted,
                        chooserTitle = "مشاركة الأصناف عبر تطبيق آخر"
                    )
                    busyOption = null
                    if (ok) {
                        onShareLaunched()
                    } else {
                        onFeedback("تعذر فتح قائمة المشاركة.", true)
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MultiShareOptionCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    isLoading: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = iconBg,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            color = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
