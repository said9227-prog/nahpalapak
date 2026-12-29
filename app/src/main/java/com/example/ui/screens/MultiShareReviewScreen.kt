package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.ProductListItem
import com.example.export.MultiProductPdfExporter
import com.example.export.MultiProductShareBundle
import com.example.export.MultiProductShareHelper
import com.example.export.ProductShareHelper
import com.example.export.ShareExportConfig
import com.example.export.SupplierProductGroup
import com.example.ui.components.ExpiryStatusBadge
import com.example.ui.components.ImageZoomViewerDialog
import com.example.ui.components.MultiProductShareSheet
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ShareOrganizationTabContent
import com.example.ui.components.ShareTotalsAndInsightsTabContent
import com.example.ui.viewmodel.NahbalViewModel
import com.example.util.DateUtils
import com.example.util.FormatUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun MultiShareReviewScreen(
    viewModel: NahbalViewModel,
    onNavigateBackToSelection: () -> Unit,
    onAddMoreFromInventory: () -> Unit,
    onShareFinishedReturnToInventory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val fullBundle by viewModel.selectedShareBundle.collectAsStateWithLifecycle()
    val filteredBundle by viewModel.filteredReviewBundle.collectAsStateWithLifecycle()
    val reviewQuery by viewModel.reviewSearchQuery.collectAsStateWithLifecycle()
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()
    val shareConfig by viewModel.shareConfig.collectAsStateWithLifecycle()
    val templates by viewModel.shareTemplates.collectAsStateWithLifecycle()
    val activeSavedListId by viewModel.activeSavedListId.collectAsStateWithLifecycle()
    val activeSavedListName by viewModel.activeSavedListName.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var readyShareBundle by remember { mutableStateOf<MultiProductShareBundle?>(null) }
    var previewPdfFile by remember { mutableStateOf<Pair<File, String>?>(null) }
    var isBuildingPreview by remember { mutableStateOf(false) }
    var showSaveListDialog by remember { mutableStateOf(false) }
    var zoomedProduct by remember { mutableStateOf<ProductListItem?>(null) }

    val imageCount = remember(fullBundle) {
        MultiProductShareHelper.collectImageFiles(fullBundle).size
    }
    val insightCount = fullBundle.duplicateWarnings.size + fullBundle.priceComparisons.size
    val canReorder = reviewQuery.isBlank()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onNavigateBackToSelection,
                                modifier = Modifier.testTag("review_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "العودة"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeSavedListName.isNotBlank()) activeSavedListName else "مراجعة المشاركة",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (fullBundle.isEmpty) {
                                        "لا توجد أصناف محددة"
                                    } else {
                                        val listTag = if (activeSavedListId > 0L) " • قائمة محفوظة" else ""
                                        "${fullBundle.totalProducts} صنف • ${fullBundle.totalSuppliers} مورد$listTag"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!fullBundle.isEmpty) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showSaveListDialog = true },
                                    modifier = Modifier.testTag("review_save_list_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.BookmarkAdd,
                                        contentDescription = "حفظ كقائمة مشاركة",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::clearAllSelections,
                                    modifier = Modifier.testTag("review_clear_all_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "مسح جميع الأصناف المحددة",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    if (!fullBundle.isEmpty) {
                        Spacer(modifier = Modifier.height(6.dp))

                        // Compact Summary Strip
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                SummaryStat(label = "الأصناف", value = "${fullBundle.totalProducts}")
                                SummaryStat(label = "الموردون", value = "${fullBundle.totalSuppliers}")
                                SummaryStat(label = "الصور", value = "$imageCount/${fullBundle.totalProducts}")
                                Column(horizontalAlignment = Alignment.End) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = shareConfig.layoutMode.labelAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (shareConfig.reportTitle.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = shareConfig.reportTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        PrimaryTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                text = {
                                    Text(
                                        text = "الأصناف",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("review_tab_items")
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = {
                                    Text(
                                        text = "التنظيم والأعمدة",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("review_tab_organize")
                            )
                            Tab(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                text = {
                                    Text(
                                        text = if (insightCount > 0) "الإجماليات ($insightCount)" else "الإجماليات",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("review_tab_totals")
                            )
                        }
                    }
                }
            }

            // Body Area
            if (fullBundle.isEmpty) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "قائمة المشاركة فارغة",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "اختر صنفًا واحدًا أو أكثر من مورد واحد أو عدة موردين لتنظيمها ومعاينتها ومشاركتها.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onAddMoreFromInventory,
                        modifier = Modifier.testTag("review_empty_back_btn")
                    ) {
                        Text("تحديد أصناف للمشاركة")
                    }
                }
            } else {
                when (selectedTab) {
                    0 -> ReviewItemsTabContent(
                        fullBundle = fullBundle,
                        filteredBundle = filteredBundle,
                        shareConfig = shareConfig,
                        alertSettings = alertSettings,
                        reviewQuery = reviewQuery,
                        canReorder = canReorder,
                        onQueryChange = viewModel::setReviewSearchQuery,
                        onMoveSupplier = viewModel::moveSupplierOrder,
                        onMoveItem = viewModel::moveItemOrder,
                        onRemoveProduct = viewModel::removeProductFromSelection,
                        onZoomImage = { zoomedProduct = it },
                        modifier = Modifier.weight(1f)
                    )

                    1 -> Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 104.dp)
                    ) {
                        ShareOrganizationTabContent(
                            config = shareConfig,
                            templates = templates,
                            onUpdateConfig = viewModel::updateShareConfig,
                            onApplyTemplate = viewModel::applyShareTemplate,
                            onSaveAsTemplate = viewModel::saveCurrentConfigAsTemplate,
                            onDeleteCustomTemplate = viewModel::deleteCustomTemplate
                        )
                    }

                    2 -> Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 104.dp)
                    ) {
                        ShareTotalsAndInsightsTabContent(
                            bundle = fullBundle,
                            onRemoveProduct = viewModel::removeProductFromSelection
                        )
                    }
                }
            }
        }

        // Sticky Bottom Action Bar
        if (!fullBundle.isEmpty) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onAddMoreFromInventory,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("review_add_more_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إضافة", maxLines = 1)
                    }

                    OutlinedButton(
                        enabled = !isBuildingPreview,
                        onClick = {
                            viewModel.prepareFreshShareBundle { freshBundle ->
                                isBuildingPreview = true
                                scope.launch {
                                    try {
                                        val file = MultiProductPdfExporter.exportBundlePdf(
                                            context = context,
                                            bundle = freshBundle,
                                            settings = alertSettings,
                                            mediaStorage = viewModel.mediaStorage
                                        )
                                        val docTitle = freshBundle.config.reportTitle.ifBlank {
                                            activeSavedListName.ifBlank { "تقرير الأصناف المحددة" }
                                        }
                                        previewPdfFile = file to docTitle
                                    } catch (_: Exception) {
                                        viewModel.showFeedback("تعذر تجهيز معاينة ملف PDF.", isError = true)
                                    } finally {
                                        isBuildingPreview = false
                                    }
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("review_preview_pdf_btn")
                    ) {
                        if (isBuildingPreview) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("معاينة PDF", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            viewModel.prepareFreshShareBundle { freshBundle ->
                                readyShareBundle = freshBundle
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("multi_share_confirm_btn")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "مشاركة",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showSaveListDialog) {
        SaveShareListDialog(
            existingId = activeSavedListId,
            initialName = activeSavedListName.ifBlank { shareConfig.reportTitle },
            onSave = { name, saveAsNew ->
                viewModel.saveCurrentAsShareList(listName = name, saveAsNew = saveAsNew)
                showSaveListDialog = false
            },
            onDismiss = { showSaveListDialog = false }
        )
    }

    previewPdfFile?.let { (file, title) ->
        PdfPreviewDialog(
            pdfFile = file,
            title = title,
            onShareFile = { pdf ->
                val ok = ProductShareHelper.shareExportedFile(
                    context = context,
                    file = pdf,
                    mimeType = "application/pdf",
                    chooserTitle = "مشاركة تقرير PDF للأصناف",
                    mediaStorage = viewModel.mediaStorage
                )
                if (!ok) {
                    viewModel.showFeedback("تعذر فتح نافذة مشاركة ملف PDF.", isError = true)
                }
                previewPdfFile = null
            },
            onDismiss = { previewPdfFile = null }
        )
    }

    readyShareBundle?.let { bundleToShare ->
        MultiProductShareSheet(
            bundle = bundleToShare,
            settings = alertSettings,
            mediaStorage = viewModel.mediaStorage,
            onFeedback = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
            onShareLaunched = {
                readyShareBundle = null
                viewModel.exitSelectionMode(clearSelections = true)
                viewModel.showFeedback("تم تجهيز مشاركة ${bundleToShare.totalProducts} صنف من ${bundleToShare.totalSuppliers} مورد.")
                onShareFinishedReturnToInventory()
            },
            onDismiss = { readyShareBundle = null }
        )
    }

    zoomedProduct?.let { target ->
        ImageZoomViewerDialog(
            imagePath = target.product.imagePath,
            fallbackThumbnailPath = target.product.thumbnailPath,
            title = target.product.nameAr.ifBlank { target.product.nameEn },
            onDismiss = { zoomedProduct = null }
        )
    }
}

@Composable
private fun ReviewItemsTabContent(
    fullBundle: MultiProductShareBundle,
    filteredBundle: MultiProductShareBundle,
    shareConfig: ShareExportConfig,
    alertSettings: ExpiryAlertSettingsEntity,
    reviewQuery: String,
    canReorder: Boolean,
    onQueryChange: (String) -> Unit,
    onMoveSupplier: (Long, Boolean) -> Unit,
    onMoveItem: (Long, List<ProductListItem>, Boolean) -> Unit,
    onRemoveProduct: (Long) -> Unit,
    onZoomImage: (ProductListItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Multi-term Search Bar inside selected items
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                .height(48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (reviewQuery.isEmpty()) {
                        Text(
                            text = "بحث داخل الأصناف المحددة (افصل بفاصلة لعدة أصناف)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = reviewQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_search_input")
                    )
                }
                if (reviewQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("review_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "مسح البحث",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (filteredBundle.isEmpty) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "لا توجد أصناف مطابقة للبحث داخل القائمة المحددة",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = { onQueryChange("") }) {
                    Text("إظهار جميع الأصناف المحددة")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (shareConfig.groupBySupplier) {
                    filteredBundle.groups.forEachIndexed { gIdx, group ->
                        item(key = "supplier_header_${group.supplierId}") {
                            SupplierGroupHeaderCard(
                                group = group,
                                groupNumber = gIdx + 1,
                                isSingleSupplier = filteredBundle.isSingleSupplier && fullBundle.isSingleSupplier,
                                canMoveUp = canReorder && gIdx > 0,
                                canMoveDown = canReorder && gIdx < filteredBundle.groups.lastIndex,
                                showReorder = canReorder && filteredBundle.groups.size > 1,
                                onMoveUp = { onMoveSupplier(group.supplierId, true) },
                                onMoveDown = { onMoveSupplier(group.supplierId, false) }
                            )
                        }
                        itemsIndexed(
                            items = group.items,
                            key = { _, item -> "grp_${group.supplierId}_${item.product.id}" }
                        ) { idx, item ->
                            ReviewProductCard(
                                item = item,
                                config = shareConfig,
                                settings = alertSettings,
                                canMoveUp = canReorder && idx > 0,
                                canMoveDown = canReorder && idx < group.items.lastIndex,
                                showReorder = canReorder && group.items.size > 1,
                                onMoveUp = { onMoveItem(item.product.id, group.items, true) },
                                onMoveDown = { onMoveItem(item.product.id, group.items, false) },
                                onRemove = { onRemoveProduct(item.product.id) },
                                onZoomImage = { onZoomImage(item) }
                            )
                        }
                        if (gIdx < filteredBundle.groups.lastIndex) {
                            item(key = "group_spacer_${group.supplierId}") {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }
                } else {
                    val flat = filteredBundle.allItems
                    itemsIndexed(items = flat, key = { _, item -> "flat_${item.product.id}" }) { idx, item ->
                        ReviewProductCard(
                            item = item,
                            config = shareConfig,
                            settings = alertSettings,
                            canMoveUp = canReorder && idx > 0,
                            canMoveDown = canReorder && idx < flat.lastIndex,
                            showReorder = canReorder && flat.size > 1,
                            onMoveUp = { onMoveItem(item.product.id, flat, true) },
                            onMoveDown = { onMoveItem(item.product.id, flat, false) },
                            onRemove = { onRemoveProduct(item.product.id) },
                            onZoomImage = { onZoomImage(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveShareListDialog(
    existingId: Long,
    initialName: String,
    onSave: (name: String, saveAsNew: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var listName by remember { mutableStateOf(initialName) }
    val isEditingExisting = existingId > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditingExisting) "حفظ تعديلات القائمة" else "حفظ كقائمة مشاركة")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "يمكنك إعادة فتح هذه القائمة ومشاركتها أو تعديلها في أي وقت من شاشة «قوائم المشاركة» دون إعادة البحث.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = listName,
                    onValueChange = { listName = it },
                    label = { Text("اسم القائمة") },
                    placeholder = { Text("مثال: طلبية شهر ديسمبر") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_share_list_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(listName, false) },
                enabled = listName.isNotBlank(),
                modifier = Modifier.testTag("save_share_list_confirm_btn")
            ) {
                Text(if (isEditingExisting) "تحديث القائمة" else "حفظ القائمة")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEditingExisting) {
                    TextButton(
                        onClick = { onSave(listName, true) },
                        enabled = listName.isNotBlank()
                    ) {
                        Text("حفظ كجديدة")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("إلغاء")
                }
            }
        }
    )
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SupplierGroupHeaderCard(
    group: SupplierProductGroup,
    groupNumber: Int,
    isSingleSupplier: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    showReorder: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_supplier_group_${group.supplierId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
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
                        text = if (isSingleSupplier) {
                            "المورد: ${group.supplierName}"
                        } else {
                            "المورد $groupNumber: ${group.supplierName}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        append("${group.items.size} صنف")
                        if (group.totalsByCurrency.isNotEmpty()) {
                            append(" • ")
                            append(
                                group.totalsByCurrency.joinToString(" | ") {
                                    "${FormatUtils.formatGrouped(it.totalValue)} ${it.currencyCode}"
                                }
                            )
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showReorder) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.testTag("supplier_move_up_${group.supplierId}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowUpward,
                            contentDescription = "رفع ترتيب المورد",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.testTag("supplier_move_down_${group.supplierId}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDownward,
                            contentDescription = "خفض ترتيب المورد",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewProductCard(
    item: ProductListItem,
    config: ShareExportConfig,
    settings: ExpiryAlertSettingsEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    showReorder: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onZoomImage: () -> Unit
) {
    val p = item.product
    val strengthText = FormatUtils.formatStrength(p.strengthValue, p.strengthUnit)
    val eval = remember(p.expiryDateEpochDay, settings) {
        ExpiryEvaluator.evaluate(p.expiryDateEpochDay, settings)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_product_card_${p.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (config.showImages) {
                        ProductThumbnail(
                            imagePath = p.imagePath,
                            thumbnailPath = p.thumbnailPath,
                            sizeDp = 56,
                            onImageClick = onZoomImage
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = p.nameAr.ifBlank { FormatUtils.ltr(p.nameEn) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (p.nameAr.isNotBlank() && p.nameEn.isNotBlank()) {
                            Text(
                                text = FormatUtils.ltr(p.nameEn),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showReorder) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier.testTag("item_move_up_${p.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = "رفع ترتيب الصنف",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier.testTag("item_move_down_${p.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = "خفض ترتيب الصنف",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("review_remove_product_${p.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RemoveCircleOutline,
                            contentDescription = "إزالة الصنف من قائمة المشاركة",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Badges row: Supplier, Strength, Dosage form
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = item.supplierName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (config.showStrength && strengthText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = strengthText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (config.showDosageForm && p.dosageFormAr.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = p.dosageFormAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (config.showIngredient) {
                val ingredientText = buildString {
                    if (p.ingredientAr.isNotBlank()) append(p.ingredientAr)
                    if (p.ingredientAr.isNotBlank() && p.ingredientEn.isNotBlank()) append(" / ")
                    if (p.ingredientEn.isNotBlank()) append(FormatUtils.ltr(p.ingredientEn))
                }
                if (ingredientText.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Science,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = ingredientText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (config.showQuantity || config.showPrice) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (config.showQuantity) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "الكمية: ${FormatUtils.formatQuantity(p.quantity)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (config.showPrice) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Payments,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = FormatUtils.formatPrice(p.price, p.currencyCode),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (config.showExpiry && p.expiryDateEpochDay != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "الانتهاء: ${FormatUtils.ltr(DateUtils.formatFullDate(p.expiryDateEpochDay))}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    ExpiryStatusBadge(evaluation = eval, compact = true)
                }
            }
        }
    }
}
