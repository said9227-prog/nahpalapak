package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.SupplierEntity
import com.example.export.ExpiryWindowFilter
import com.example.export.SmartSelectionFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartSelectionFilterSheet(
    currentFilter: SmartSelectionFilter,
    suppliers: List<SupplierEntity>,
    dosageForms: List<String>,
    onApplyFilter: (SmartSelectionFilter) -> Unit,
    onResetFilters: () -> Unit,
    onBulkSelectSupplier: (Long) -> Unit,
    onBulkSelectDosageForm: (String) -> Unit,
    onBulkSelectExpiry: (ExpiryWindowFilter) -> Unit,
    onBulkSelectPriceRange: (String, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentFilter) { mutableStateOf(currentFilter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الفلاتر والتحديد الذكي",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "فلتر النتائج أو حدّد مجموعات كاملة بضغطة واحدة دون مسح اختياراتك السابقة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        draft = SmartSelectionFilter()
                        onResetFilters()
                    },
                    modifier = Modifier.testTag("smart_filter_reset_btn")
                ) {
                    Icon(Icons.Outlined.FilterAltOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إعادة ضبط")
                }
            }

            // 1. Multi-term search helper
            OutlinedTextField(
                value = draft.searchQuery,
                onValueChange = { draft = draft.copy(searchQuery = it) },
                label = { Text("بحث متعدد (افصل بين الأسماء بفاصلة)") },
                placeholder = { Text("مثال: سيفترياكسون، أموكسيسيلين، باراسيتامول") },
                supportingText = {
                    val count = draft.parsedTerms.size
                    if (count > 1) {
                        Text("سيتم البحث عن $count أصناف/مصطلحات معًا في نفس الوقت.")
                    } else {
                        Text("يمكنك البحث بالاسم العربي/الإنجليزي، المادة العلمية، التركيز، أو المورد.")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_filter_multi_search")
            )

            HorizontalDivider()

            // 2. Smart Bulk Select by Supplier
            SectionTitle(icon = Icons.Outlined.Business, title = "تحديد سريع حسب المورد")
            if (suppliers.isEmpty()) {
                Text(
                    "لا يوجد موردون مضافون حاليًا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suppliers.forEach { sup ->
                        OutlinedButton(
                            onClick = { onBulkSelectSupplier(sup.id) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("smart_select_supplier_${sup.id}")
                        ) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تحديد: ${sup.name}")
                        }
                    }
                }
            }

            HorizontalDivider()

            // 3. Dosage Form Filter + One-Tap Bulk Select
            SectionTitle(icon = Icons.Outlined.Category, title = "التصنيف (الشكل العلاجي)")
            if (dosageForms.isEmpty()) {
                Text(
                    "لا توجد أشكال علاجية مسجلة في الأصناف الحالية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = draft.dosageFormAr.isNullOrBlank(),
                        onClick = { draft = draft.copy(dosageFormAr = null) },
                        label = { Text("الكل") }
                    )
                    dosageForms.forEach { form ->
                        FilterChip(
                            selected = draft.dosageFormAr == form,
                            onClick = {
                                draft = draft.copy(dosageFormAr = if (draft.dosageFormAr == form) null else form)
                            },
                            label = { Text(form) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
                draft.dosageFormAr?.let { selectedForm ->
                    OutlinedButton(
                        onClick = { onBulkSelectDosageForm(selectedForm) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("smart_bulk_select_dosage_btn")
                    ) {
                        Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحديد جميع أصناف ($selectedForm) دفعة واحدة")
                    }
                }
            }

            HorizontalDivider()

            // 4. Expiry Window Filter + One-Tap Bulk Select
            SectionTitle(icon = Icons.Outlined.EventNote, title = "تصفية وتحديد حسب الصلاحية")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpiryWindowFilter.entries.forEach { window ->
                    FilterChip(
                        selected = draft.expiryWindow == window,
                        onClick = { draft = draft.copy(expiryWindow = window) },
                        label = { Text(window.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("smart_expiry_chip_${window.name}")
                    )
                }
            }
            if (draft.expiryWindow != ExpiryWindowFilter.ALL) {
                OutlinedButton(
                    onClick = { onBulkSelectExpiry(draft.expiryWindow) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("smart_bulk_select_expiry_btn")
                ) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تحديد جميع الأصناف (${draft.expiryWindow.labelAr})")
                }
            }

            HorizontalDivider()

            // 5. Price Range Filter + Bulk Select
            SectionTitle(icon = Icons.Outlined.Payments, title = "النطاق السعري")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.minPriceText,
                    onValueChange = { draft = draft.copy(minPriceText = it) },
                    label = { Text("السعر من") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("smart_price_min_input")
                )
                OutlinedTextField(
                    value = draft.maxPriceText,
                    onValueChange = { draft = draft.copy(maxPriceText = it) },
                    label = { Text("السعر إلى") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("smart_price_max_input")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(null to "كل العملات", "YER" to "YER", "SAR" to "SAR", "USD" to "USD").forEach { (code, label) ->
                    FilterChip(
                        selected = draft.priceCurrencyCode == code,
                        onClick = { draft = draft.copy(priceCurrencyCode = code) },
                        label = { Text(label) }
                    )
                }
            }
            if (draft.minPriceText.isNotBlank() || draft.maxPriceText.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        onBulkSelectPriceRange(draft.minPriceText, draft.maxPriceText, draft.priceCurrencyCode)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("smart_bulk_select_price_btn")
                ) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تحديد الأصناف ضمن هذا النطاق السعري")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(0.8f)
                        .height(50.dp)
                ) {
                    Text("إغلاق")
                }
                Button(
                    onClick = {
                        onApplyFilter(draft)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("smart_filter_apply_btn")
                ) {
                    Text("تطبيق الفلاتر")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
