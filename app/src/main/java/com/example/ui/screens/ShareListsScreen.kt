package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ShareListWithMeta
import com.example.data.local.ShareTemplateEntity
import com.example.export.MultiProductShareBundle
import com.example.export.ShareLayoutMode
import com.example.export.ShareSortOption
import com.example.ui.components.MultiProductShareSheet
import com.example.ui.viewmodel.NahbalViewModel
import com.example.util.DateUtils

@Composable
fun ShareListsScreen(
    viewModel: NahbalViewModel,
    onNavigateBack: () -> Unit,
    onCreateNewList: () -> Unit,
    onOpenListInReview: () -> Unit,
    onTemplateAppliedStartSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val savedLists by viewModel.savedShareLists.collectAsStateWithLifecycle()
    val templates by viewModel.shareTemplates.collectAsStateWithLifecycle()
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var directShareBundle by remember { mutableStateOf<MultiProductShareBundle?>(null) }
    var renameTarget by remember { mutableStateOf<ShareListWithMeta?>(null) }
    var deleteTarget by remember { mutableStateOf<ShareListWithMeta?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("share_lists_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "رجوع"
                            )
                        }
                        Column {
                            Text(
                                text = "قوائم المشاركة",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${savedLists.size} قائمة محفوظة • ${templates.size} قالب جاهز",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Button(
                        onClick = onCreateNewList,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("share_lists_new_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("قائمة جديدة")
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("القوائم المحفوظة (${savedLists.size})") },
                        modifier = Modifier.testTag("share_lists_tab_saved")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("القوالب الجاهزة (${templates.size})") },
                        modifier = Modifier.testTag("share_lists_tab_templates")
                    )
                }
            }
        }

        // Content
        when (selectedTab) {
            0 -> {
                if (savedLists.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "لا توجد قوائم مشاركة محفوظة بعد",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "أنشئ قائمة جديدة واجمع أصنافًا من مورد واحد أو عدة موردين، واحفظها لإعادة مشاركتها أو تعديلها لاحقًا بضغطة واحدة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onCreateNewList) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إنشاء أول قائمة مشاركة")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(savedLists, key = { it.list.id }) { entry ->
                            SavedShareListCard(
                                entry = entry,
                                onOpenEdit = {
                                    viewModel.loadSavedShareListForReview(entry.list.id) {
                                        onOpenListInReview()
                                    }
                                },
                                onDirectShare = {
                                    viewModel.prepareSavedShareListBundle(entry.list.id) { bundle ->
                                        directShareBundle = bundle
                                    }
                                },
                                onDuplicate = { viewModel.duplicateSavedShareList(entry.list.id) },
                                onRename = { renameTarget = entry },
                                onDelete = { deleteTarget = entry }
                            )
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(templates, key = { it.id }) { template ->
                        ShareTemplateCard(
                            template = template,
                            onApply = {
                                viewModel.applyShareTemplate(template)
                                onTemplateAppliedStartSelection()
                            },
                            onDelete = {
                                viewModel.deleteCustomTemplate(template.id)
                            }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newName by remember(target.list.id) { mutableStateOf(target.list.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("إعادة تسمية القائمة") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("الاسم الجديد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameSavedShareList(target.list.id, newName)
                        renameTarget = null
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("إلغاء") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف قائمة المشاركة؟") },
            text = {
                Text("سيتم حذف قائمة «${target.list.name}» فقط. لن يتم حذف أي صنف أو مورد من قاعدة البيانات.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSavedShareList(target.list.id)
                        deleteTarget = null
                    }
                ) {
                    Text("حذف القائمة")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("إلغاء") }
            }
        )
    }

    directShareBundle?.let { bundle ->
        MultiProductShareSheet(
            bundle = bundle,
            settings = alertSettings,
            mediaStorage = viewModel.mediaStorage,
            onFeedback = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
            onShareLaunched = {
                directShareBundle = null
                viewModel.showFeedback("تم تجهيز مشاركة ${bundle.totalProducts} صنف من ${bundle.totalSuppliers} مورد.")
            },
            onDismiss = { directShareBundle = null }
        )
    }
}

@Composable
private fun SavedShareListCard(
    entry: ShareListWithMeta,
    onOpenEdit: () -> Unit,
    onDirectShare: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val list = entry.list
    val layoutLabel = ShareLayoutMode.fromName(list.layoutMode).labelAr

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_share_list_card_${list.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = list.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (list.reportTitle.isNotBlank() && list.reportTitle != list.name) {
                        Text(
                            text = "العنوان: ${list.reportTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = layoutLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.itemCount} صنف • ${entry.supplierCount} مورد",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "آخر تحديث: ${DateUtils.formatDateTime(list.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("saved_list_open_${list.id}")
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("فتح وتعديل", maxLines = 1)
                }
                Button(
                    onClick = onDirectShare,
                    enabled = entry.itemCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("saved_list_share_${list.id}")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشاركة", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier.testTag("saved_list_duplicate_${list.id}")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ القائمة", modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = onRename,
                    modifier = Modifier.testTag("saved_list_rename_${list.id}")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = "إعادة تسمية القائمة", modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("saved_list_delete_${list.id}")
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "حذف القائمة",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareTemplateCard(
    template: ShareTemplateEntity,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val visibleFields = buildList {
        if (template.showStrength) add("التركيز")
        if (template.showIngredient) add("المادة العلمية")
        if (template.showDosageForm) add("الشكل")
        if (template.showQuantity) add("الكمية")
        if (template.showPrice) add("السعر")
        if (template.showExpiry) add("الصلاحية")
        if (template.showOrigin) add("المنشأ")
        if (template.showNotes) add("الملاحظات")
        if (template.showTotals) add("الإجماليات")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_template_card_${template.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Style,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = template.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${ShareLayoutMode.fromName(template.layoutMode).labelAr} • ترتيب: ${ShareSortOption.fromName(template.sortOrder).labelAr}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (template.isBuiltIn) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = if (template.isBuiltIn) "قالب أساسي" else "مخصص",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (template.defaultTitle.isNotBlank()) {
                Text(
                    text = "العنوان الافتراضي: ${template.defaultTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleFields.forEach { label ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onApply,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("apply_template_${template.id}")
                ) {
                    Text("استخدام القالب وتحديد الأصناف")
                }
                if (!template.isBuiltIn) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "حذف القالب المخصص",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
