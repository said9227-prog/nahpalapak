package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ShareTemplateEntity
import com.example.export.MultiProductShareBundle
import com.example.export.ShareExportConfig
import com.example.export.ShareLayoutMode
import com.example.export.ShareSortOption
import com.example.util.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareOrganizationTabContent(
    config: ShareExportConfig,
    templates: List<ShareTemplateEntity>,
    onUpdateConfig: ((ShareExportConfig) -> ShareExportConfig) -> Unit,
    onApplyTemplate: (ShareTemplateEntity) -> Unit,
    onSaveAsTemplate: (String) -> Unit,
    onDeleteCustomTemplate: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveTemplateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Templates section
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("قوالب المشاركة الجاهزة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { showSaveTemplateDialog = true },
                        modifier = Modifier.testTag("save_template_btn")
                    ) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("حفظ كقالب")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    templates.forEach { tmpl ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 4.dp, end = if (tmpl.isBuiltIn) 8.dp else 0.dp)
                            ) {
                                TextButton(onClick = { onApplyTemplate(tmpl) }) {
                                    Text(tmpl.name, style = MaterialTheme.typography.labelLarge)
                                }
                                if (!tmpl.isBuiltIn) {
                                    IconButton(onClick = { onDeleteCustomTemplate(tmpl.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "حذف القالب",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Title & General Notes
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("عنوان وملاحظات المشاركة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = config.reportTitle,
                    onValueChange = { txt -> onUpdateConfig { it.copy(reportTitle = txt) } },
                    label = { Text("عنوان التقرير / المشاركة") },
                    placeholder = { Text("مثال: طلبية شهر ديسمبر أو قائمة أسعار جديدة") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_report_title_input")
                )
                OutlinedTextField(
                    value = config.generalNotes,
                    onValueChange = { txt -> onUpdateConfig { it.copy(generalNotes = txt) } },
                    label = { Text("ملاحظات عامة تظهر في ملف المشاركة") },
                    placeholder = { Text("مثال: يرجى تأكيد التوفر والأسعار وتاريخ الصلاحية") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_general_notes_input")
                )
            }
        }

        // 3. Layout Mode, Grouping & Sorting
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("شكل العرض وترتيب الأصناف", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareLayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.layoutMode == mode,
                            onClick = { onUpdateConfig { it.copy(layoutMode = mode) } },
                            label = { Text(mode.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("share_layout_${mode.name}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تضمين بيانات المورد", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (config.includeSupplierInfo) "مشاركة مع اسم المورد وأرقام الهواتف"
                            else "مشاركة بدون اسم أو أرقام الموردين",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.includeSupplierInfo,
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(includeSupplierInfo = checked) } },
                        modifier = Modifier.testTag("share_include_supplier_info_switch")
                    )
                }

                if (config.includeSupplierInfo) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تجميع تلقائي حسب المورد", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "إظهار أصناف كل مورد تحت اسمه في مجموعات مستقلة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.groupBySupplier,
                            onCheckedChange = { checked -> onUpdateConfig { it.copy(groupBySupplier = checked) } },
                            modifier = Modifier.testTag("share_group_by_supplier_switch")
                        )
                    }
                }

                HorizontalDivider()

                Text("ترتيب الأصناف حسب:", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ShareSortOption.entries.forEach { opt ->
                        FilterChip(
                            selected = config.sortOption == opt,
                            onClick = { onUpdateConfig { it.copy(sortOption = opt) } },
                            label = { Text(opt.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("share_sort_${opt.name}")
                        )
                    }
                }
            }
        }

        // 4. Column / Field Visibility Toggles
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("إظهار وإخفاء البيانات والأعمدة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "اختر الحقول التي ترغب بظهورها في النص وPDF وExcel:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ColumnToggleChip("صور الأصناف", config.showImages, "col_images") { v -> onUpdateConfig { it.copy(showImages = v) } }
                    ColumnToggleChip("التركيز", config.showStrength, "col_strength") { v -> onUpdateConfig { it.copy(showStrength = v) } }
                    ColumnToggleChip("المادة العلمية", config.showIngredient, "col_ingredient") { v -> onUpdateConfig { it.copy(showIngredient = v) } }
                    ColumnToggleChip("الشكل العلاجي", config.showDosageForm, "col_dosage") { v -> onUpdateConfig { it.copy(showDosageForm = v) } }
                    ColumnToggleChip("الكمية", config.showQuantity, "col_qty") { v -> onUpdateConfig { it.copy(showQuantity = v) } }
                    ColumnToggleChip("السعر والعملة", config.showPrice, "col_price") { v -> onUpdateConfig { it.copy(showPrice = v) } }
                    ColumnToggleChip("تاريخ الصلاحية", config.showExpiry, "col_expiry") { v -> onUpdateConfig { it.copy(showExpiry = v) } }
                    ColumnToggleChip("بلد المنشأ", config.showOrigin, "col_origin") { v -> onUpdateConfig { it.copy(showOrigin = v) } }
                    ColumnToggleChip("الملاحظات", config.showNotes, "col_notes") { v -> onUpdateConfig { it.copy(showNotes = v) } }
                    ColumnToggleChip("الإجماليات", config.showTotals, "col_totals") { v -> onUpdateConfig { it.copy(showTotals = v) } }
                }
            }
        }
    }

    if (showSaveTemplateDialog) {
        var templateName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            title = { Text("حفظ كقالب مشاركة") },
            text = {
                OutlinedTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    label = { Text("اسم القالب") },
                    placeholder = { Text("مثال: طلبية الصيدلية الشهرية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (templateName.isNotBlank()) {
                            onSaveAsTemplate(templateName)
                            showSaveTemplateDialog = false
                        }
                    },
                    enabled = templateName.isNotBlank()
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveTemplateDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ColumnToggleChip(
    label: String,
    checked: Boolean,
    tag: String,
    onToggle: (Boolean) -> Unit
) {
    FilterChip(
        selected = checked,
        onClick = { onToggle(!checked) },
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
fun ShareTotalsAndInsightsTabContent(
    bundle: MultiProductShareBundle,
    onRemoveProduct: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Grand Totals by Currency
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("الإجمالي الكلي مفصولًا حسب العملة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "يتم حساب القيمة (السعر × الكمية) لكل صنف، أو السعر إذا كانت الكمية غير محددة، دون خلط العملات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                bundle.totalsByCurrency.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(t.currencyCode, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("${t.itemCount} صنف • إجمالي الكمية: ${FormatUtils.formatQuantity(t.totalQuantity)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = FormatUtils.ltr("${FormatUtils.formatGrouped(t.totalValue)} ${t.currencyCode}"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 2. Per-Supplier Totals Breakdown
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Business, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Text("إجمالي الأصناف حسب كل مورد", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                bundle.totalsBySupplier.forEachIndexed { idx, sup ->
                    if (idx > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sup.supplierName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text("${sup.itemCount} صنف", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            sup.totalsByCurrency.forEach { t ->
                                Text(
                                    text = FormatUtils.ltr("${FormatUtils.formatGrouped(t.totalValue)} ${t.currencyCode}"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Duplicate / Similar Items Alert
        if (bundle.duplicateWarnings.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                        Text("تنبيه: أصناف متشابهة أو مكررة (${bundle.duplicateWarnings.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    bundle.duplicateWarnings.forEach { dup ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(dup.reasonAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold)
                                dup.items.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${item.product.nameAr.ifBlank { item.product.nameEn }} (${item.supplierName})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                FormatUtils.formatPrice(item.product.price, item.product.currencyCode),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onRemoveProduct(item.product.id) }) {
                                            Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "إزالة الصنف", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Cross-Supplier Price Comparison
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("مقارنة أسعار الموردين", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                if (bundle.priceComparisons.isEmpty()) {
                    Text(
                        "عند اختيار الصنف نفسه (نفس المادة العلمية والتركيز) من موردين مختلفين ستظهر المقارنة وأقل سعر تلقائيًا هنا.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bundle.priceComparisons.forEach { cmp ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (cmp.strengthLabel.isNotBlank()) "${cmp.displayName} — ${cmp.strengthLabel}" else cmp.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                cmp.currencyRanges.forEach { r ->
                                    Text(
                                        text = "الأقل: ${FormatUtils.formatGrouped(r.minPrice)} ${r.currencyCode} (${r.cheapestSupplierName})  •  الأعلى: ${FormatUtils.formatGrouped(r.maxPrice)} ${r.currencyCode} (${r.highestSupplierName})  •  الفرق: ${FormatUtils.formatGrouped(r.difference)} ${r.currencyCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                cmp.items.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (idx == 0) "★ ${item.supplierName} (الأقل)" else "• ${item.supplierName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = FormatUtils.formatPrice(item.product.price, item.product.currencyCode),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
