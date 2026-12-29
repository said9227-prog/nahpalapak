package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.search.DosageFormFilterOption
import com.example.search.OriginFilterOption
import com.example.search.SearchSupplierGroup
import com.example.util.FormatUtils
import com.example.util.TextNormalizer

@Composable
fun OriginFilterPickerDialog(
    availableOrigins: List<OriginFilterOption>,
    selectedOrigin: OriginFilterOption?,
    onSelect: (OriginFilterOption?) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(availableOrigins, search) {
        val norm = TextNormalizer.normalize(search)
        if (norm.isEmpty()) availableOrigins
        else availableOrigins.filter {
            TextNormalizer.normalize(it.nameAr).contains(norm) ||
                TextNormalizer.normalize(it.nameEn).contains(norm)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("بلد المنشأ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = FormatUtils.ltr("Country of Origin"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (availableOrigins.size > 4) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("ابحث عن الدولة بالعربية أو الإنجليزية...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("origin_filter_search_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "all_origins") {
                        PickerOptionRow(
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            title = "جميع البلدان",
                            subtitle = FormatUtils.ltr("All Countries"),
                            countBadge = null,
                            selected = selectedOrigin == null,
                            testTag = "origin_option_all",
                            onClick = {
                                onSelect(null)
                                onDismiss()
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }

                    if (filtered.isEmpty()) {
                        item(key = "empty_origins") {
                            Text(
                                text = if (availableOrigins.isEmpty()) {
                                    "لا توجد بلدان منشأ مسجلة في الأصناف بعد."
                                } else {
                                    "لا توجد دولة مطابقة للبحث."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { "${it.nameEn}_${it.nameAr}" }) { opt ->
                            val isSelected = selectedOrigin != null &&
                                selectedOrigin.nameEn.equals(opt.nameEn, ignoreCase = true)
                            PickerOptionRow(
                                leadingIcon = {
                                    if (opt.flag.isNotEmpty()) {
                                        Text(opt.flag, style = MaterialTheme.typography.titleMedium)
                                    } else {
                                        Icon(
                                            Icons.Outlined.Public,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                title = opt.nameAr,
                                subtitle = if (!opt.nameEn.equals(opt.nameAr, ignoreCase = true)) FormatUtils.ltr(opt.nameEn) else null,
                                countBadge = opt.productCount,
                                selected = isSelected,
                                testTag = "origin_option_${opt.nameEn}",
                                onClick = {
                                    onSelect(opt)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun DosageFormFilterPickerDialog(
    availableForms: List<DosageFormFilterOption>,
    selectedForm: DosageFormFilterOption?,
    onSelect: (DosageFormFilterOption?) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(availableForms, search) {
        val norm = TextNormalizer.normalize(search)
        if (norm.isEmpty()) availableForms
        else availableForms.filter {
            TextNormalizer.normalize(it.nameAr).contains(norm) ||
                TextNormalizer.normalize(it.nameEn).contains(norm)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("الشكل الصيدلاني", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = FormatUtils.ltr("Dosage Form"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (availableForms.size > 4) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("ابحث: حقن، شراب، أقراص، Syrup...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dosage_filter_search_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "all_forms") {
                        PickerOptionRow(
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Medication,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            title = "جميع الأشكال",
                            subtitle = FormatUtils.ltr("All Dosage Forms"),
                            countBadge = null,
                            selected = selectedForm == null,
                            testTag = "dosage_option_all",
                            onClick = {
                                onSelect(null)
                                onDismiss()
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }

                    if (filtered.isEmpty()) {
                        item(key = "empty_forms") {
                            Text(
                                text = if (availableForms.isEmpty()) {
                                    "لا توجد أشكال صيدلانية مرتبطة بالأصناف بعد."
                                } else {
                                    "لا يوجد شكل صيدلاني مطابق للبحث."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { "${it.dosageFormId ?: -1}_${it.nameAr}_${it.nameEn}" }) { form ->
                            val isSelected = selectedForm != null && (
                                (form.dosageFormId != null && selectedForm.dosageFormId == form.dosageFormId) ||
                                    (form.dosageFormId == null && selectedForm.dosageFormId == null && selectedForm.nameAr == form.nameAr)
                                )
                            PickerOptionRow(
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Medication,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                title = form.nameAr,
                                subtitle = if (!form.nameEn.equals(form.nameAr, ignoreCase = true)) FormatUtils.ltr(form.nameEn) else null,
                                countBadge = form.productCount,
                                selected = isSelected,
                                testTag = "dosage_option_${form.nameEn}",
                                onClick = {
                                    onSelect(form)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
private fun PickerOptionRow(
    leadingIcon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    countBadge: Int?,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            leadingIcon()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (countBadge != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "$countBadge",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "محدد",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SearchSupplierGroupHeader(
    group: SearchSupplierGroup,
    onOpenSupplierProducts: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_supplier_group_${group.supplierId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Business,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.supplierName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${group.matches.size} صنف مطابق")
                            if (group.supplierPhone.isNotBlank()) append(" • ${FormatUtils.ltr(group.supplierPhone)}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onOpenSupplierProducts,
                modifier = Modifier.testTag("search_group_filter_supplier_${group.supplierId}")
            ) {
                Text("عرض المورد", style = MaterialTheme.typography.labelSmall)
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = "عرض جميع أصناف المورد",
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
